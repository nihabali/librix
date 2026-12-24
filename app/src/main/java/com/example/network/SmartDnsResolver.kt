package com.example.network

import com.example.domain.model.DnsProvider
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class DnsConfig(
  val provider: DnsProvider = DnsProvider.CLOUDFLARE,
  val preferIpv4: Boolean = true,
  val fastCacheMode: Boolean = true
)

/**
 * Zero-dependency DNS-over-HTTPS (DoH) resolver with in-memory TTL caching,
 * bootstrap IP pinning (preserving real TLS hostname verification),
 * IPv4-first address ordering, and automatic fallback to [Dns.SYSTEM].
 */
class SmartDnsResolver(
  @Volatile private var config: DnsConfig = DnsConfig()
) : Dns {

  private data class CacheEntry(
    val addresses: List<InetAddress>,
    val expiresAtMs: Long
  )

  private data class DohEndpoint(
    val url: String,
    val host: String,
    val bootstrapIps: List<String>
  )

  private val cache = ConcurrentHashMap<String, CacheEntry>()

  private val endpoints: Map<DnsProvider, DohEndpoint> = mapOf(
    DnsProvider.CLOUDFLARE to DohEndpoint(
      url = "https://cloudflare-dns.com/dns-query",
      host = "cloudflare-dns.com",
      bootstrapIps = listOf("1.1.1.1", "1.0.0.1")
    ),
    DnsProvider.GOOGLE to DohEndpoint(
      url = "https://dns.google/resolve",
      host = "dns.google",
      bootstrapIps = listOf("8.8.8.8", "8.8.4.4")
    ),
    DnsProvider.QUAD9 to DohEndpoint(
      url = "https://dns.quad9.net/dns-query",
      host = "dns.quad9.net",
      bootstrapIps = listOf("9.9.9.9", "149.112.112.112")
    ),
    DnsProvider.ADGUARD to DohEndpoint(
      url = "https://dns.adguard-dns.com/dns-query",
      host = "dns.adguard-dns.com",
      bootstrapIps = listOf("94.140.14.14", "94.140.15.15")
    )
  )

  private val bootstrapAddresses: Map<String, List<InetAddress>> = endpoints.values.associate { ep ->
    ep.host to ep.bootstrapIps.mapNotNull { parseLiteralIp(ep.host, it) }
  }

  private val dohClient: OkHttpClient = OkHttpClient.Builder()
    .dns(object : Dns {
      override fun lookup(hostname: String): List<InetAddress> {
        return bootstrapAddresses[hostname.lowercase()]?.takeIf { it.isNotEmpty() }
          ?: Dns.SYSTEM.lookup(hostname)
      }
    })
    .connectionPool(ConnectionPool(2, 3, TimeUnit.MINUTES))
    .connectTimeout(2500, TimeUnit.MILLISECONDS)
    .readTimeout(2500, TimeUnit.MILLISECONDS)
    .callTimeout(3200, TimeUnit.MILLISECONDS)
    .retryOnConnectionFailure(true)
    .build()

  fun updateConfig(newConfig: DnsConfig) {
    val providerChanged = config.provider != newConfig.provider
    val ipv4Changed = config.preferIpv4 != newConfig.preferIpv4
    config = newConfig
    if (providerChanged || ipv4Changed) {
      cache.clear()
    }
  }

  fun clearCache() {
    cache.clear()
  }

  override fun lookup(hostname: String): List<InetAddress> {
    val cleanHost = hostname.trim().lowercase()
    if (cleanHost.isEmpty()) throw UnknownHostException("Empty hostname")

    // Fast path for literal IPv4 / IPv6 addresses
    parseLiteralIp(cleanHost, cleanHost)?.let { return listOf(it) }

    val activeConfig = config
    val endpoint = endpoints[activeConfig.provider]

    if (endpoint == null || cleanHost == endpoint.host) {
      return orderAddresses(Dns.SYSTEM.lookup(cleanHost), activeConfig.preferIpv4)
    }

    val now = System.currentTimeMillis()
    val cached = cache[cleanHost]
    if (cached != null && cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
      return cached.addresses
    }

    val dohResult = runCatching {
      val ipv4 = queryDoh(endpoint, cleanHost, type = "A", expectedTypeCode = 1)
      val combined = when {
        ipv4.first.isNotEmpty() && activeConfig.preferIpv4 -> ipv4
        ipv4.first.isNotEmpty() -> {
          val ipv6 = runCatching {
            queryDoh(endpoint, cleanHost, type = "AAAA", expectedTypeCode = 28)
          }.getOrNull()
          val all = ipv4.first + ipv6?.first.orEmpty()
          val minTtl = minOf(ipv4.second, ipv6?.second ?: ipv4.second)
          all to minTtl
        }
        else -> {
          val ipv6 = queryDoh(endpoint, cleanHost, type = "AAAA", expectedTypeCode = 28)
          ipv6
        }
      }
      combined
    }.getOrNull()

    if (dohResult != null && dohResult.first.isNotEmpty()) {
      val ordered = orderAddresses(dohResult.first, activeConfig.preferIpv4)
      val ttlMs = dohResult.second.coerceIn(60L, 3600L) * 1000L
      if (cache.size > 256) {
        val iterator = cache.entries.iterator()
        while (iterator.hasNext()) {
          if (iterator.next().value.expiresAtMs <= now) iterator.remove()
        }
        if (cache.size > 256) cache.clear()
      }
      cache[cleanHost] = CacheEntry(ordered, now + ttlMs)
      return ordered
    }

    // Automatic resilient fallback to system DNS if DoH is blocked or unreachable
    return orderAddresses(Dns.SYSTEM.lookup(cleanHost), activeConfig.preferIpv4)
  }

  private fun queryDoh(
    endpoint: DohEndpoint,
    hostname: String,
    type: String,
    expectedTypeCode: Int
  ): Pair<List<InetAddress>, Long> {
    val encodedName = URLEncoder.encode(hostname, "UTF-8")
    val url = "${endpoint.url}?name=$encodedName&type=$type"
    val request = Request.Builder()
      .url(url)
      .header("Accept", "application/dns-json")
      .header("User-Agent", "Librix/1.0")
      .build()

    dohClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) return emptyList<InetAddress>() to 60L
      val body = response.body?.string().orEmpty()
      if (body.isBlank()) return emptyList<InetAddress>() to 60L
      val root = JSONObject(body)
      if (root.optInt("Status", -1) != 0) return emptyList<InetAddress>() to 60L
      val answers = root.optJSONArray("Answer") ?: return emptyList<InetAddress>() to 60L

      val result = mutableListOf<InetAddress>()
      var minTtl = Long.MAX_VALUE
      for (i in 0 until answers.length()) {
        val ans = answers.optJSONObject(i) ?: continue
        if (ans.optInt("type", -1) != expectedTypeCode) continue
        val data = ans.optString("data").trim()
        val addr = parseLiteralIp(hostname, data) ?: continue
        result.add(addr)
        val ttl = ans.optLong("TTL", 300L)
        if (ttl in 1L until minTtl) minTtl = ttl
      }
      val effectiveTtl = if (minTtl == Long.MAX_VALUE) 300L else minTtl
      return result to effectiveTtl
    }
  }

  private fun orderAddresses(
    addresses: List<InetAddress>,
    preferIpv4: Boolean
  ): List<InetAddress> {
    if (!preferIpv4 || addresses.size <= 1) return addresses
    val v4 = addresses.filterIsInstance<Inet4Address>()
    val v6 = addresses.filterIsInstance<Inet6Address>()
    return if (v4.isNotEmpty() && v6.isNotEmpty()) v4 + v6 else addresses
  }

  private fun parseLiteralIp(hostname: String, ipLiteral: String): InetAddress? {
    val s = ipLiteral.trim()
    if (s.isEmpty()) return null
    // Parse IPv4 directly into bytes so InetAddress never triggers a reverse DNS lookup
    val parts = s.split('.')
    if (parts.size == 4) {
      val bytes = ByteArray(4)
      for (i in 0..3) {
        val octet = parts[i].toIntOrNull() ?: return null
        if (octet !in 0..255) return null
        bytes[i] = octet.toByte()
      }
      return runCatching { InetAddress.getByAddress(hostname, bytes) }.getOrNull()
    }
    // Parse literal IPv6 safely (contains ':')
    if (s.contains(':')) {
      val cleaned = s.removePrefix("[").removeSuffix("]")
      val isValidChars = cleaned.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
      if (!isValidChars) return null
      return runCatching {
        val parsed = InetAddress.getByName(cleaned)
        InetAddress.getByAddress(hostname, parsed.address)
      }.getOrNull()
    }
    return null
  }
}
