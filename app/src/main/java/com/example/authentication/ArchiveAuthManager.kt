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
   * using their active session cookie. Falls back gracefully if manual entry is needed.
   */
  suspend fun tryFetchS3KeysFromSession(): Result<Pair<String, String>> =
    withContext(Dispatchers.IO) {
      val cookie = getEncryptedCookieHeader()
        ?: return@withContext Result.failure(IllegalStateException("Sign in first to load your S3 keys."))
      runCatching {
        val request = Request.Builder()
          .url("https://archive.org/account/s3.php?output=json")
          .header("Cookie", cookie)
          .build()
        okHttpClient.newCall(request).execute().use { response ->
          val raw = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            throw IllegalStateException("Could not load S3 keys automatically (HTTP ${response.code}).")
          }
          val json = runCatching { JSONObject(raw) }.getOrNull()
          val access = json?.optString("key")?.takeIf { it.isNotBlank() }
            ?: json?.optString("access_key")?.takeIf { it.isNotBlank() }
            ?: Regex("Your S3 access key[^A-Za-z0-9]{0,20}([A-Za-z0-9]{12,})", RegexOption.IGNORE_CASE)
              .find(raw)?.groupValues?.getOrNull(1)
          val secret = json?.optString("secret")?.takeIf { it.isNotBlank() }
            ?: json?.optString("secret_key")?.takeIf { it.isNotBlank() }
            ?: Regex("Your S3 secret key[^A-Za-z0-9]{0,20}([A-Za-z0-9]{12,})", RegexOption.IGNORE_CASE)
              .find(raw)?.groupValues?.getOrNull(1)
          if (access.isNullOrBlank() || secret.isNullOrBlank()) {
            throw IllegalStateException("Open archive.org/account/s3.php to copy your S3 keys and paste them below.")
          }
          saveS3Keys(access, secret)
          access to secret
        }
      }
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
