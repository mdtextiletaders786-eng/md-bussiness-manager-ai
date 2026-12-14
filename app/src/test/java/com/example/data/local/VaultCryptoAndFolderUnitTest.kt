package com.example.data.local

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec

class VaultCryptoAndFolderUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testCrypto(): VaultCrypto {
        val keyBytes = MessageDigest.getInstance("SHA-256")
            .digest("MD_BUSINESS_MANAGER_UNIT_TEST_KEY".toByteArray(Charsets.UTF_8))
        return VaultCrypto(fallbackTestKey = SecretKeySpec(keyBytes, "AES"))
    }

    @Test
    fun vaultFolder_createsAppNamedDirectoryAndNomedia() {
        val baseDir = tempFolder.newFolder("app_files")
        val dir = VaultCrypto.vaultFolder(baseDir)

        assertTrue(dir.exists() && dir.isDirectory)
        assertEquals("MD Business Manager", dir.name)
        assertEquals(File(baseDir, "MD Business Manager"), dir)
        assertTrue(File(dir, ".nomedia").exists())
    }

    @Test
    fun aesGcmEncryption_protectsDataOnDiskAndDetectsTampering() {
        val baseDir = tempFolder.newFolder("vault_files")
        val dir = VaultCrypto.vaultFolder(baseDir)
        val crypto = testCrypto()
        val vaultFile = File(dir, LocalEncryptedVaultRepository.VAULT_DATA_FILENAME)

        assertNull(crypto.readEncryptedFile(vaultFile))

        val secretPayload = """{"business":"Taj Secret Enterprises","cashBalance":25000.0}"""
            .toByteArray(Charsets.UTF_8)
        crypto.writeEncryptedFileAtomic(vaultFile, secretPayload)

        assertTrue(vaultFile.exists() && vaultFile.length() > secretPayload.size)
        assertFalse("Temp atomic file must not remain", File(dir, "${vaultFile.name}.tmp").exists())

        val diskRaw = vaultFile.readBytes()
        assertEquals("MDBV", diskRaw.copyOfRange(0, 4).toString(Charsets.US_ASCII))
        assertFalse(
            "Plaintext must never appear in encrypted vault file",
            diskRaw.toString(Charsets.ISO_8859_1).contains("Taj Secret Enterprises")
        )

        val decrypted = crypto.readEncryptedFile(vaultFile)!!
        assertArrayEquals(secretPayload, decrypted)

        // Tampering with ciphertext must fail GCM authentication
        val tampered = diskRaw.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        var failed = false
        try {
            crypto.decrypt(tampered)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue("Tampered vault bytes must fail decryption", failed)
    }

    @Test
    fun pinHashing_usesRandomSaltAndConstantTimeVerification() {
        val crypto = testCrypto()
        val salt1 = crypto.generateSaltBase64()
        val salt2 = crypto.generateSaltBase64()
        assertFalse(salt1 == salt2)

        val hash1 = crypto.hashPin("491376", salt1)
        val hash2 = crypto.hashPin("491376", salt2)
        assertEquals(64, hash1.length)
        assertFalse("Same PIN with different salts must produce different hashes", hash1 == hash2)
        assertFalse("Plain PIN must not equal hash", hash1 == "491376")

        assertTrue(crypto.verifyPin("491376", salt1, hash1))
        assertFalse(crypto.verifyPin("123456", salt1, hash1))
        assertFalse(crypto.verifyPin("491376", "", hash1))
    }
}
