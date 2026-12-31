package com.example.authentication

import android.content.Context
import android.webkit.CookieManager
import com.example.core.FormatUtils
import com.example.domain.model.UserAccount
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Manages Internet Archive authentication without ever persisting plaintext passwords.
 * Session cookies/tokens are encrypted via Android Keystore before saving to private SharedPreferences.
 */
class ArchiveAuthManager(
  context: Context,
  private val okHttpClient: OkHttpClient
) {
  private val prefs = context.getSharedPreferences("librix_secure_auth", Context.MODE_PRIVATE)

  private val _account = MutableStateFlow(UserAccount())
  val account: StateFlow<UserAccount> = _account.asStateFlow()

  private val authStateListeners = CopyOnWriteArrayList<() -> Unit>()

  fun addAuthStateListener(listener: () -> Unit) {
    authStateListeners.addIfAbsent(listener)
  }

  fun removeAuthStateListener(listener: () -> Unit) {
    authStateListeners.remove(listener)
  }

  private fun notifyAuthStateChanged() {
    authStateListeners.forEach { listener ->
      runCatching { listener() }
    }
  }

  fun isArchiveHost(host: String): Boolean = FormatUtils.isArchiveHost(host)

  init {
    restoreSession()
  }

  private fun restoreSession() {
    val encCookie = prefs.getString(KEY_ENC_COOKIE, null)
    val screenName = prefs.getString(KEY_SCREEN_NAME, "") ?: ""
    val username = prefs.getString(KEY_USERNAME, "") ?: ""
    val email = prefs.getString(KEY_EMAIL, "") ?: ""
    if (!encCookie.isNullOrBlank()) {
      val decrypted = KeystoreCrypto.decrypt(encCookie)
      if (!decrypted.isNullOrBlank() && username.isNotBlank()) {
        _account.value = UserAccount(
          isSignedIn = true,
          username = username,
          screenName = screenName.ifBlank { username },
          email = email
        )
      }
    }
  }

  fun getEncryptedCookieHeader(): String? {
    val enc = prefs.getString(KEY_ENC_COOKIE, null) ?: return null
    return KeystoreCrypto.decrypt(enc)
  }

  fun saveS3Keys(accessKey: String, secretKey: String) {
    val access = accessKey.trim()
    val secret = secretKey.trim()
    if (access.isBlank() || secret.isBlank()) return
    prefs.edit()
      .putString(KEY_ENC_S3_ACCESS, KeystoreCrypto.encrypt(access))
      .putString(KEY_ENC_S3_SECRET, KeystoreCrypto.encrypt(secret))
      .apply()
  }

  fun getS3Keys(): Pair<String, String>? {
    val encA = prefs.getString(KEY_ENC_S3_ACCESS, null) ?: return null
    val encS = prefs.getString(KEY_ENC_S3_SECRET, null) ?: return null
    val a = KeystoreCrypto.decrypt(encA)?.trim().orEmpty()
    val s = KeystoreCrypto.decrypt(encS)?.trim().orEmpty()
    return if (a.isNotBlank() && s.isNotBlank()) a to s else null
  }

  fun clearS3Keys() {
    prefs.edit()
      .remove(KEY_ENC_S3_ACCESS)
      .remove(KEY_ENC_S3_SECRET)
      .apply()
  }

  /**
   * Attempts to retrieve the signed-in user's IAS3 keys from archive.org/account/s3.php
   * using their active session cookie. Supports JSON responses, HTML pages with nested
   * tags/inputs, and optional first-time generation when no keys exist yet.
   */
  suspend fun tryFetchS3KeysFromSession(
    allowGenerateIfMissing: Boolean = false
  ): Result<Pair<String, String>> =
    withContext(Dispatchers.IO) {
      val cookie = getEncryptedCookieHeader()
        ?: return@withContext Result.failure(IllegalStateException("Sign in first to load your S3 keys."))
      runCatching {
        val browserUa = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

        // 1) Try JSON endpoint first
        val jsonReq = Request.Builder()
          .url("https://archive.org/account/s3.php?output=json")
          .header("Cookie", cookie)
          .header("Accept", "application/json, text/html, */*")
          .header("User-Agent", browserUa)
          .build()
        okHttpClient.newCall(jsonReq).execute().use { response ->
          val finalPath = response.request.url.encodedPath
          if (finalPath.contains("/login", ignoreCase = true)) {
            throw IllegalStateException("Your Internet Archive session expired. Please sign in again.")
          }
          val raw = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            extractS3KeysFromRaw(raw)?.let { (a, s) ->
              saveS3Keys(a, s)
              return@withContext Result.success(a to s)
            }
          }
        }

        // 2) Fallback: fetch full HTML page at /account/s3.php
        val htmlReq = Request.Builder()
          .url("https://archive.org/account/s3.php")
          .header("Cookie", cookie)
          .header("Accept", "text/html, application/xhtml+xml, */*")
          .header("User-Agent", browserUa)
          .build()
        val pageHtml = okHttpClient.newCall(htmlReq).execute().use { response ->
          val finalPath = response.request.url.encodedPath
          if (finalPath.contains("/login", ignoreCase = true)) {
            throw IllegalStateException("Your Internet Archive session expired. Please sign in again.")
          }
          if (!response.isSuccessful) {
            throw IllegalStateException("Could not load S3 keys automatically (HTTP ${response.code}).")
          }
          response.body?.string().orEmpty()
        }

        extractS3KeysFromRaw(pageHtml)?.let { (a, s) ->
          saveS3Keys(a, s)
          return@withContext Result.success(a to s)
        }

        // 3) Optional first-time generation ONLY when page explicitly shows no keys exist yet
        val hasGeneratePrompt = pageHtml.contains("generate", ignoreCase = true) &&
          (pageHtml.contains("Generate New Keys", ignoreCase = true) ||
            pageHtml.contains("create new keys", ignoreCase = true) ||
            pageHtml.contains("do not have", ignoreCase = true))
        if (allowGenerateIfMissing && hasGeneratePrompt) {
          val formBody = FormBody.Builder()
            .add("generate", "1")
            .add("confirm", "1")
          // Preserve hidden fields (e.g. CSRF token) from the s3.php form
          val hiddenInputRegex = Regex(
            "<input[^>]*type=[\"']?hidden[\"']?[^>]*>",
            RegexOption.IGNORE_CASE
          )
          val nameRegex = Regex("name=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
          val valRegex = Regex("value=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
          hiddenInputRegex.findAll(pageHtml).forEach { match ->
            val tag = match.value
            val name = nameRegex.find(tag)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val value = valRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            if (name.isNotBlank() && name != "generate" && name != "confirm") {
              formBody.add(name, value)
            }
          }
          val genReq = Request.Builder()
            .url("https://archive.org/account/s3.php")
            .header("Cookie", cookie)
            .header("Accept", "application/json, text/html, */*")
            .header("Origin", "https://archive.org")
            .header("Referer", "https://archive.org/account/s3.php")
            .header("User-Agent", browserUa)
            .post(formBody.build())
            .build()
          okHttpClient.newCall(genReq).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.isSuccessful) {
              extractS3KeysFromRaw(raw)?.let { (a, s) ->
                saveS3Keys(a, s)
                return@withContext Result.success(a to s)
              }
            }
          }
        }

        throw IllegalStateException(
          "Could not read S3 keys automatically. Try \"Browser Import\" to capture them directly from archive.org/account/s3.php."
        )
      }
    }

  /**
   * Extracts an Internet Archive S3 (access, secret) key pair from JSON, raw HTML,
   * or rendered DOM text returned by archive.org/account/s3.php.
   */
  fun extractS3KeysFromRaw(raw: String): Pair<String, String>? {
    if (raw.isBlank()) return null

    // A) Try structured JSON parsing (flat and nested IA response variants)
    val trimmed = raw.trim()
    if (trimmed.startsWith("{")) {
      runCatching { JSONObject(trimmed) }.getOrNull()?.let { root ->
        extractS3KeysFromJson(root)?.let { return it }
      }
    }

    // B) Embedded JSON / JS properties inside HTML
    val jsonAccess = Regex(
      "\"(?:s3accesskey|s3_access_key|access_key|accesskey|s3_access)\"\\s*:\\s*\"([A-Za-z0-9]{10,64})\"",
      RegexOption.IGNORE_CASE
    ).find(raw)?.groupValues?.getOrNull(1)
    val jsonSecret = Regex(
      "\"(?:s3secretkey|s3_secret_key|secret_key|secretkey|s3_secret)\"\\s*:\\s*\"([A-Za-z0-9]{10,64})\"",
      RegexOption.IGNORE_CASE
    ).find(raw)?.groupValues?.getOrNull(1)
    if (isValidS3KeyToken(jsonAccess) && isValidS3KeyToken(jsonSecret)) {
      return requireNotNull(jsonAccess) to requireNotNull(jsonSecret)
    }

    // C) HTML <input> value attributes
    val inputAccess = Regex(
      "<input[^>]*name=[\"'][^\"']*access[^\"']*[\"'][^>]*value=[\"']([A-Za-z0-9]{10,64})[\"']",
      RegexOption.IGNORE_CASE
    ).find(raw)?.groupValues?.getOrNull(1)
      ?: Regex(
        "<input[^>]*value=[\"']([A-Za-z0-9]{10,64})[\"'][^>]*name=[\"'][^\"']*access[^\"']*[\"']",
        RegexOption.IGNORE_CASE
      ).find(raw)?.groupValues?.getOrNull(1)
    val inputSecret = Regex(
      "<input[^>]*name=[\"'][^\"']*secret[^\"']*[\"'][^>]*value=[\"']([A-Za-z0-9]{10,64})[\"']",
      RegexOption.IGNORE_CASE
    ).find(raw)?.groupValues?.getOrNull(1)
      ?: Regex(
        "<input[^>]*value=[\"']([A-Za-z0-9]{10,64})[\"'][^>]*name=[\"'][^\"']*secret[^\"']*[\"']",
        RegexOption.IGNORE_CASE
      ).find(raw)?.groupValues?.getOrNull(1)
    if (isValidS3KeyToken(inputAccess) && isValidS3KeyToken(inputSecret)) {
      return requireNotNull(inputAccess) to requireNotNull(inputSecret)
    }

    // D) Strip HTML tags cleanly so patterns match across <strong>, <code>, <span>, <td>, etc.
    val stripped = raw
      .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
      .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
      .replace(Regex("<[^>]+>"), " ")
      .replace("&nbsp;", " ")
      .replace("&#160;", " ")
      .replace(Regex("\\s+"), " ")

    val textAccess = Regex(
      "(?:Your\\s+)?S3\\s+access\\s+key\\s*[:\\-]?\\s*([A-Za-z0-9]{10,64})",
      RegexOption.IGNORE_CASE
    ).find(stripped)?.groupValues?.getOrNull(1)
      ?: Regex(
        "Access\\s+key\\s*[:\\-]\\s*([A-Za-z0-9]{10,64})",
        RegexOption.IGNORE_CASE
      ).find(stripped)?.groupValues?.getOrNull(1)
    val textSecret = Regex(
      "(?:Your\\s+)?S3\\s+secret\\s+key\\s*[:\\-]?\\s*([A-Za-z0-9]{10,64})",
      RegexOption.IGNORE_CASE
    ).find(stripped)?.groupValues?.getOrNull(1)
      ?: Regex(
        "Secret\\s+key\\s*[:\\-]\\s*([A-Za-z0-9]{10,64})",
        RegexOption.IGNORE_CASE
      ).find(stripped)?.groupValues?.getOrNull(1)

    if (isValidS3KeyToken(textAccess) && isValidS3KeyToken(textSecret)) {
      return requireNotNull(textAccess) to requireNotNull(textSecret)
    }

    return null
  }

  private fun extractS3KeysFromJson(obj: JSONObject): Pair<String, String>? {
    val accessKeys = listOf("s3accesskey", "s3_access_key", "access_key", "accesskey", "access", "key")
    val secretKeys = listOf("s3secretkey", "s3_secret_key", "secret_key", "secretkey", "secret")

    fun pickString(target: JSONObject, names: List<String>): String? {
      names.forEach { n ->
        val raw = target.opt(n)
        if (raw is String && isValidS3KeyToken(raw.trim())) {
          return raw.trim()
        }
      }
      return null
    }

    val directA = pickString(obj, accessKeys)
    val directS = pickString(obj, secretKeys)
    if (directA != null && directS != null) {
      return directA to directS
    }

    listOf("key", "s3", "value", "values", "data", "keys").forEach { nestedName ->
      val nested = obj.optJSONObject(nestedName) ?: return@forEach
      extractS3KeysFromJson(nested)?.let { return it }
    }
    return null
  }

  private fun isValidS3KeyToken(candidate: String?): Boolean {
    if (candidate.isNullOrBlank()) return false
    val c = candidate.trim()
    if (c.length !in 10..64) return false
    if (!c.all { it.isLetterOrDigit() }) return false
    // Avoid matching generic English labels
    val lower = c.lowercase()
    return lower !in setOf("youraccesskey", "yoursecretkey", "s3accesskey", "s3secretkey")
  }

  /**
   * Authenticates against Internet Archive's official xauthn API (used by official IA clients)
   * without storing the password anywhere.
   */
  suspend fun signInWithCredentials(email: String, password: String): Result<UserAccount> =
    withContext(Dispatchers.IO) {
      if (email.isBlank() || password.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Email and password are required."))
      }
      runCatching {
        val body = FormBody.Builder()
          .add("email", email.trim())
          .add("password", password)
          .build()
        val request = Request.Builder()
          .url("https://archive.org/services/xauthn/?op=login")
          .post(body)
          .build()

        okHttpClient.newCall(request).execute().use { response ->
          val raw = response.body?.string().orEmpty()
          val json = runCatching { JSONObject(raw) }.getOrNull()
          val success = json?.optBoolean("success", false) == true
          if (!response.isSuccessful || !success) {
            val errMsg = json?.optJSONObject("values")?.optString("reason")
              ?.takeIf { it.isNotBlank() }
              ?: json?.optString("error")?.takeIf { it.isNotBlank() }
              ?: "Sign-in failed (HTTP ${response.code}). You can also try Browser Sign-In."
            throw IllegalStateException(errMsg)
          }
          val values = json.optJSONObject("values")
          val cookiesObj = values?.optJSONObject("cookies")
          val loggedInUser = cookiesObj?.optString("logged-in-user").orEmpty()
          val loggedInSig = cookiesObj?.optString("logged-in-sig").orEmpty()
          val itemname = values?.optString("itemname").orEmpty()
          val screenname = values?.optString("screenname").orEmpty()

          if (loggedInUser.isBlank() || loggedInSig.isBlank()) {
            throw IllegalStateException("Internet Archive did not return session tokens.")
          }

          val cookieHeader = "logged-in-user=$loggedInUser; logged-in-sig=$loggedInSig"
          val username = itemname.ifBlank { loggedInUser.substringBefore(";") }.removePrefix("@")
          saveSession(
            cookieHeader = cookieHeader,
            username = username,
            screenName = screenname.ifBlank { username },
            email = email.trim()
          )
        }
      }
    }

  /**
   * Captures verified Internet Archive session cookies after the user completes login
   * inside the official https://archive.org/account/login WebView handoff.
   */
  fun importWebViewSessionCookies(cookieString: String): Result<UserAccount> {
    if (!cookieString.contains("logged-in-user=") || !cookieString.contains("logged-in-sig=")) {
      return Result.failure(IllegalStateException("No active Internet Archive session cookie detected yet."))
    }
    val userCookie = cookieString.split(";")
      .map { it.trim() }
      .firstOrNull { it.startsWith("logged-in-user=") }
      ?.substringAfter("logged-in-user=")
      ?.trim()
      .orEmpty()
    val sigCookie = cookieString.split(";")
      .map { it.trim() }
      .firstOrNull { it.startsWith("logged-in-sig=") }
      ?.substringAfter("logged-in-sig=")
      ?.trim()
      .orEmpty()
    if (userCookie.isBlank() || sigCookie.isBlank()) {
      return Result.failure(IllegalStateException("Incomplete session cookie."))
    }
    val decodedEmail = runCatching { java.net.URLDecoder.decode(userCookie, "UTF-8") }
      .getOrDefault(userCookie)
      .substringBefore(";")
      .trim()
    val handle = decodedEmail.substringBefore("@").ifBlank { "Archive Member" }
    val account = saveSession(
      cookieHeader = "logged-in-user=$userCookie; logged-in-sig=$sigCookie",
      username = handle,
      screenName = handle,
      email = decodedEmail
    )
    return Result.success(account)
  }

  private fun saveSession(
    cookieHeader: String,
    username: String,
    screenName: String,
    email: String
  ): UserAccount {
    val encrypted = KeystoreCrypto.encrypt(cookieHeader)
    prefs.edit()
      .putString(KEY_ENC_COOKIE, encrypted)
      .putString(KEY_USERNAME, username)
      .putString(KEY_SCREEN_NAME, screenName)
      .putString(KEY_EMAIL, email)
      .apply()
    val acct = UserAccount(
      isSignedIn = true,
      username = username,
      screenName = screenName,
      email = email
    )
    _account.value = acct
    notifyAuthStateChanged()
    return acct
  }

  fun signOut() {
    prefs.edit().clear().apply()
    runCatching {
      CookieManager.getInstance().removeAllCookies(null)
      CookieManager.getInstance().flush()
    }
    _account.value = UserAccount()
    notifyAuthStateChanged()
  }

  companion object {
    private const val KEY_ENC_COOKIE = "enc_cookie"
    private const val KEY_ENC_S3_ACCESS = "enc_s3_access"
    private const val KEY_ENC_S3_SECRET = "enc_s3_secret"
    private const val KEY_USERNAME = "username"
    private const val KEY_SCREEN_NAME = "screen_name"
    private const val KEY_EMAIL = "email"
  }
}
