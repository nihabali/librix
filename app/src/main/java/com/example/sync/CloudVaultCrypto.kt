package com.example.sync

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * Portable, cross-device AES-256-GCM encryption for the user's Librix Cloud Sync Vault.
 *
 * Unlike Android Keystore keys (which cannot leave the device), the vault key is derived via
 * PBKDF2-HMAC-SHA256 from credentials unique to the signed-in Internet Archive account
 * (account ID + private S3 access/secret keys) plus an optional user-supplied passphrase.
 * Anyone discovering the opaque `noindex` vault item on Archive.org cannot decrypt it
 * without the user's private credentials (and passphrase, if configured).
 */
object CloudVaultCrypto {
  private const val ENVELOPE_VERSION = 1
  private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
  private const val KDF_LABEL = "PBKDF2-HMAC-SHA256"
  private const val KDF_ITERATIONS = 120_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16
  private const val IV_BYTES = 12
  private const val GCM_TAG_BITS = 128
  private const val TRANSFORMATION = "AES/GCM/NoPadding"

  const val VAULT_FILE_NAME = "vault_v1.enc"

  /**
   * Produces a deterministic, non-reversible Archive.org bucket identifier scoped to this account.
   */
  fun computeVaultBucketId(accountId: String): String {
    val normalized = accountId.trim().lowercase()
    val digest = MessageDigest.getInstance("SHA-256")
      .digest("librix-sync-vault-v1:$normalized".toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }.take(20)
    return "librix-vault-$hex"
  }

  /**
   * Combines private IA S3 keys, normalized account ID, and optional custom passphrase into
   * key material used by PBKDF2.
   */
  private fun buildSecretChars(
    accountId: String,
    s3AccessKey: String,
    s3SecretKey: String,
    customPassphrase: String
  ): CharArray {
    val normalizedId = accountId.trim().lowercase()
    val material = if (customPassphrase.isNotBlank()) {
      "v1|pass:${customPassphrase}|acct:${normalizedId}|a:${s3AccessKey.trim()}|s:${s3SecretKey.trim()}"
    } else {
      "v1|acct:${normalizedId}|a:${s3AccessKey.trim()}|s:${s3SecretKey.trim()}"
    }
    return material.toCharArray()
  }

  private fun deriveKey(secretChars: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
    val spec = PBEKeySpec(secretChars, salt, iterations, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
    return try {
      val keyBytes = factory.generateSecret(spec).encoded
      SecretKeySpec(keyBytes, "AES")
    } finally {
      spec.clearPassword()
      secretChars.fill('\u0000')
    }
  }

  fun encrypt(
    plaintextJson: String,
    accountId: String,
    s3AccessKey: String,
    s3SecretKey: String,
    customPassphrase: String = ""
  ): String {
    val rng = SecureRandom()
    val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
    val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
    val secretChars = buildSecretChars(accountId, s3AccessKey, s3SecretKey, customPassphrase)
    val secretKey = deriveKey(secretChars, salt, KDF_ITERATIONS)

    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
    val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))

    return JSONObject()
      .put("v", ENVELOPE_VERSION)
      .put("alg", "AES-256-GCM")
      .put("kdf", KDF_LABEL)
      .put("iter", KDF_ITERATIONS)
      .put("hasPassphrase", customPassphrase.isNotBlank())
      .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
      .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
      .put("ct", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
      .toString()
  }

  sealed interface DecryptResult {
    data class Success(val plaintextJson: String) : DecryptResult
    data class WrongKeyOrPassphrase(val requiresPassphrase: Boolean) : DecryptResult
    data object CorruptedVault : DecryptResult
  }

  fun decrypt(
    envelopeText: String,
    accountId: String,
    s3AccessKey: String,
    s3SecretKey: String,
    customPassphrase: String = ""
  ): DecryptResult {
    val envelope = runCatching { JSONObject(envelopeText.trim()) }.getOrNull()
      ?: return DecryptResult.CorruptedVault
    val version = envelope.optInt("v", 0)
    if (version != ENVELOPE_VERSION) return DecryptResult.CorruptedVault
    val requiresPassphrase = envelope.optBoolean("hasPassphrase", false)
    val iterations = envelope.optInt("iter", KDF_ITERATIONS).coerceIn(50_000, 500_000)
    val salt = runCatching { Base64.decode(envelope.getString("salt"), Base64.NO_WRAP) }.getOrNull()
      ?: return DecryptResult.CorruptedVault
    val iv = runCatching { Base64.decode(envelope.getString("iv"), Base64.NO_WRAP) }.getOrNull()
      ?: return DecryptResult.CorruptedVault
    val ct = runCatching { Base64.decode(envelope.getString("ct"), Base64.NO_WRAP) }.getOrNull()
      ?: return DecryptResult.CorruptedVault

    return try {
      val secretChars = buildSecretChars(accountId, s3AccessKey, s3SecretKey, customPassphrase)
      val secretKey = deriveKey(secretChars, salt, iterations)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      val plaintext = cipher.doFinal(ct)
      DecryptResult.Success(String(plaintext, Charsets.UTF_8))
    } catch (_: Exception) {
      DecryptResult.WrongKeyOrPassphrase(requiresPassphrase = requiresPassphrase)
    }
  }
}
