package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts user-supplied custom provider API keys using Android Keystore (AES-256-GCM)
 * before storing them in private app preferences. Never stores plain keys in Room or logs.
 */
class SecureKeyStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  fun saveApiKey(providerId: String, plainApiKey: String) {
    val trimmed = plainApiKey.trim()
    if (trimmed.isEmpty()) {
      deleteApiKey(providerId)
      return
    }
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
    val iv = cipher.iv
    val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
    val payload = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
      Base64.encodeToString(encrypted, Base64.NO_WRAP)
    prefs.edit().putString(keyPref(providerId), payload).apply()
  }

  fun getApiKey(providerId: String): String? {
    val payload = prefs.getString(keyPref(providerId), null) ?: return null
    val parts = payload.split(":", limit = 2)
    if (parts.size != 2) return null
    return try {
      val iv = Base64.decode(parts[0], Base64.NO_WRAP)
      val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
      String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    } catch (_: Exception) {
      null
    }
  }

  fun deleteApiKey(providerId: String) {
    prefs.edit().remove(keyPref(providerId)).apply()
  }

  fun maskKey(plainApiKey: String): String {
    val trimmed = plainApiKey.trim()
    return when {
      trimmed.isEmpty() -> ""
      trimmed.length <= 8 -> "••••"
      else -> "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
    }
  }

  private fun keyPref(providerId: String): String = "enc_key_$providerId"

  companion object {
    private const val PREFS_NAME = "nova_secure_keys"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "nova_provider_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}
