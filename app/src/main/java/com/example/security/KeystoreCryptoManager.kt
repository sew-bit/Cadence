package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object KeystoreCryptoManager {
  private const val ANDROID_KEYSTORE = "AndroidKeyStore"
  private const val DB_KEY_ALIAS = "cadence_db_master_key"
  private const val PREFS_NAME = "cadence_secure_vault"
  private const val KEY_DB_CT = "db_key_ct"
  private const val KEY_DB_IV = "db_key_iv"
  private const val GCM_TAG_BITS = 128
  private const val PBKDF2_ITERATIONS = 120_000
  private const val FILE_MAGIC = "CADENCE1"

  fun getOrCreateDatabasePassphrase(context: Context): ByteArray {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existingCt = prefs.getString(KEY_DB_CT, null)
    val existingIv = prefs.getString(KEY_DB_IV, null)
    if (existingCt != null && existingIv != null) {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      val iv = Base64.decode(existingIv, Base64.NO_WRAP)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
      return cipher.doFinal(Base64.decode(existingCt, Base64.NO_WRAP))
    }

    val rawBytes = ByteArray(32)
    SecureRandom().nextBytes(rawBytes)
    val hexPassphrase = rawBytes.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.UTF_8)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
    val ct = cipher.doFinal(hexPassphrase)
    val iv = cipher.iv

    prefs.edit()
      .putString(KEY_DB_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
      .putString(KEY_DB_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
      .apply()
    return hexPassphrase
  }

  private fun getOrCreateKeystoreKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    keyStore.getKey(DB_KEY_ALIAS, null)?.let { return it as SecretKey }

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      DB_KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  fun generateSaltHex(): String {
    val salt = ByteArray(16)
    SecureRandom().nextBytes(salt)
    return salt.joinToString("") { "%02x".format(it) }
  }

  fun hashPin(pin: String, saltHex: String): String {
    val saltBytes = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    val spec = PBEKeySpec(pin.toCharArray(), saltBytes, 30_000, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val hash = factory.generateSecret(spec).encoded
    return hash.joinToString("") { "%02x".format(it) }
  }

  fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
    if (saltHex.isEmpty() || expectedHashHex.isEmpty()) return false
    val candidate = hashPin(pin, saltHex).toByteArray(Charsets.UTF_8)
    val expected = expectedHashHex.toByteArray(Charsets.UTF_8)
    return MessageDigest.isEqual(candidate, expected)
  }

  fun encryptBackup(plainBytes: ByteArray, passphrase: String): ByteArray {
    require(passphrase.isNotBlank()) { "Passphrase cannot be empty" }
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
    val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
    val key = deriveAesKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    val ciphertext = cipher.doFinal(plainBytes)

    val magicBytes = FILE_MAGIC.toByteArray(Charsets.UTF_8)
    val buffer = ByteBuffer.allocate(magicBytes.size + salt.size + iv.size + ciphertext.size)
    buffer.put(magicBytes)
    buffer.put(salt)
    buffer.put(iv)
    buffer.put(ciphertext)
    return buffer.array()
  }

  fun decryptBackup(payload: ByteArray, passphrase: String): ByteArray {
    val magicBytes = FILE_MAGIC.toByteArray(Charsets.UTF_8)
    require(payload.size > magicBytes.size + 16 + 12) { "Invalid backup file" }
    val header = payload.copyOfRange(0, magicBytes.size)
    require(header.contentEquals(magicBytes)) { "Unrecognized backup format" }

    var offset = magicBytes.size
    val salt = payload.copyOfRange(offset, offset + 16)
    offset += 16
    val iv = payload.copyOfRange(offset, offset + 12)
    offset += 12
    val ciphertext = payload.copyOfRange(offset, payload.size)

    val key = deriveAesKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    return cipher.doFinal(ciphertext)
  }

  private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKey {
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val bytes = factory.generateSecret(spec).encoded
    return SecretKeySpec(bytes, "AES")
  }
}
