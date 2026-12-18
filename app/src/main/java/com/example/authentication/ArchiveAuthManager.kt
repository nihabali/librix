package com.example.authentication

import android.content.Context
import android.webkit.CookieManager
import com.example.domain.model.UserAccount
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
    return acct
  }

  fun signOut() {
    prefs.edit().clear().apply()
    runCatching {
      CookieManager.getInstance().removeAllCookies(null)
      CookieManager.getInstance().flush()
    }
    _account.value = UserAccount()
  }

  companion object {
    private const val KEY_ENC_COOKIE = "enc_cookie"
    private const val KEY_USERNAME = "username"
    private const val KEY_SCREEN_NAME = "screen_name"
    private const val KEY_EMAIL = "email"
  }
}
