package com.example.data.local

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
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

class VaultCrypto(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
    private val fallbackTestKey: SecretKey? = null
) {
    private val secureRandom = SecureRandom()

    fun getOrCreateVaultKey(): SecretKey {
        fallbackTestKey?.let { return it }

        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(keyAlias, null) as? SecretKey
            if (existing != null) {
                existing
            } else {
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            }
        } catch (e: Exception) {
            // Only permitted in Robolectric/JVM unit tests where AndroidKeyStore does not exist
            if (isRobolectricRuntime()) {
                robolectricTestSecretKey
            } else {
                throw SecurityException("Hardware/Android Keystore unavailable to protect vault.", e)
            }
        }
    }

    fun encrypt(plainBytes: ByteArray): ByteArray {
        val key = getOrCreateVaultKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv.size == GCM_IV_LENGTH) { "Unexpected GCM IV length: ${iv.size}" }
        val cipherText = cipher.doFinal(plainBytes)

        val out = ByteArray(MAGIC_HEADER.size + iv.size + cipherText.size)
        System.arraycopy(MAGIC_HEADER, 0, out, 0, MAGIC_HEADER.size)
        System.arraycopy(iv, 0, out, MAGIC_HEADER.size, iv.size)
        System.arraycopy(cipherText, 0, out, MAGIC_HEADER.size + iv.size, cipherText.size)
        return out
    }

    fun decrypt(encryptedBytes: ByteArray): ByteArray {
        val minSize = MAGIC_HEADER.size + GCM_IV_LENGTH + 16
        require(encryptedBytes.size >= minSize) { "Vault file is corrupted or incomplete." }
        for (i in MAGIC_HEADER.indices) {
            if (encryptedBytes[i] != MAGIC_HEADER[i]) {
                throw SecurityException("Invalid encrypted vault header.")
            }
        }
        val iv = encryptedBytes.copyOfRange(MAGIC_HEADER.size, MAGIC_HEADER.size + GCM_IV_LENGTH)
        val cipherText = encryptedBytes.copyOfRange(MAGIC_HEADER.size + GCM_IV_LENGTH, encryptedBytes.size)
        val key = getOrCreateVaultKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    fun writeEncryptedFileAtomic(targetFile: File, plainBytes: ByteArray) {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val encrypted = encrypt(plainBytes)
        val tmpFile = File(parent, "${targetFile.name}.tmp")
        FileOutputStream(tmpFile).use { fos ->
            fos.write(encrypted)
            fos.flush()
            fos.fd.sync()
        }
        if (!tmpFile.renameTo(targetFile)) {
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
        }
    }

    fun readEncryptedFile(targetFile: File): ByteArray? {
        if (!targetFile.exists() || targetFile.length() == 0L) return null
        val bytes = targetFile.readBytes()
        return decrypt(bytes)
    }

    fun generateSaltBase64(): String {
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        return salt.toHex()
    }

    fun hashPin(pin: String, saltHex: String): String {
        val salt = hexToBytes(saltHex)
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val hash = factory.generateSecret(spec).encoded
            hash.toHex()
        } finally {
            spec.clearPassword()
        }
    }

    fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val actualHash = hexToBytes(hashPin(pin, saltHex))
        val expectedHash = hexToBytes(expectedHashHex)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        const val VAULT_FOLDER_NAME = "MD Business Manager"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "MD_BUSINESS_MANAGER_VAULT_KEY"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val PBKDF2_ITERATIONS = 65_536
        private val MAGIC_HEADER = byteArrayOf('M'.code.toByte(), 'D'.code.toByte(), 'B'.code.toByte(), 'V'.code.toByte(), 1)

        private val robolectricTestSecretKey: SecretKey by lazy {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("MD_BUSINESS_MANAGER_ROBOLECTRIC_TEST_KEY".toByteArray(Charsets.UTF_8))
            SecretKeySpec(digest, "AES")
        }

        private fun isRobolectricRuntime(): Boolean =
            "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) ||
                (Build.PRODUCT?.contains("robolectric", ignoreCase = true) == true)

        /**
         * Returns the app-private sandboxed folder strictly named after the app ("MD Business Manager").
         * Located under Context.filesDir so Android Linux/SELinux UID isolation blocks WhatsApp,
         * file browsers, and any compromised external apps from reading or listing it.
         */
        fun vaultFolder(context: Context): File =
            vaultFolder(context.applicationContext.filesDir)

        fun vaultFolder(filesDir: File): File {
            val dir = File(filesDir, VAULT_FOLDER_NAME)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val nomedia = File(dir, ".nomedia")
            if (!nomedia.exists()) {
                try {
                    nomedia.createNewFile()
                } catch (_: Exception) {
                }
            }
            return dir
        }
    }
}
