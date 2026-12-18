package com.example.network

import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.Retrofit

object NetworkModule {

  private const val USER_AGENT = "Librix/1.0 (Android; Native Internet Archive Client)"

  private class ArchiveRateLimitInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val request = chain.request().newBuilder()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json, */*")
        .build()

      var response = chain.proceed(request)
      var attempt = 0
      while ((response.code == 429 || response.code == 503) && attempt < 2) {
        attempt++
        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 8L) ?: (attempt * 2L)
        response.close()
        try {
          Thread.sleep(retryAfterSec * 1000L)
        } catch (_: InterruptedException) {
          break
        }
        response = chain.proceed(request)
      }
      return response
    }
  }

  val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .addInterceptor(ArchiveRateLimitInterceptor())
      .build()
  }

  val downloadOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .addInterceptor { chain ->
        val req = chain.request().newBuilder()
          .header("User-Agent", USER_AGENT)
          .build()
        chain.proceed(req)
      }
      .build()
  }

  val archiveRetrofit: Retrofit by lazy {
    Retrofit.Builder()
      .baseUrl("https://archive.org/")
      .client(okHttpClient)
      .build()
  }

  val waybackRetrofit: Retrofit by lazy {
    Retrofit.Builder()
      .baseUrl("https://web.archive.org/")
      .client(okHttpClient)
      .build()
  }

  val archiveApiService: ArchiveApiService by lazy {
    archiveRetrofit.create(ArchiveApiService::class.java)
  }

  val waybackCdxService: WaybackCdxApiService by lazy {
    waybackRetrofit.create(WaybackCdxApiService::class.java)
  }
}

fun ResponseBody.safeString(): String = use { it.string() }
