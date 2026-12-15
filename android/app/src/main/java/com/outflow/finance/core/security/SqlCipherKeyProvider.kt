package com.outflow.finance.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SqlCipherKeyProvider @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val keyFile: File
        get() = File(context.noBackupFilesDir, KEY_FILE_NAME)

    /**
     * Returns the 256-bit SQLCipher database key. Generates and wraps a new key on first launch.
     * Uses a non-auth-bound AndroidKeyStore AES-GCM key so background SMS/Notification ingestion
     * can persist transactions while the device is locked.
     */
    @Synchronized
    fun getOrCreatePassphrase(): ByteArray {
        return if (keyFile.exists() && keyFile.length() > 1) {
            unwrapStoredKey()
        } else {
            generateAndStoreKey()
        }
    }

    private fun generateAndStoreKey(): ByteArray {
        val rawKey = ByteArray(KEY_LENGTH_BYTES)
        SecureRandom().nextBytes(rawKey)

        val secretKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(rawKey)

        val payload = ByteArray(1 + iv.size + encrypted.size)
        try {
            payload[0] = iv.size.toByte()
            System.arraycopy(iv, 0, payload, 1, iv.size)
            System.arraycopy(encrypted, 0, payload, 1 + iv.size, encrypted.size)

            val tempFile = File(context.noBackupFilesDir, "$KEY_FILE_NAME.tmp")
            tempFile.writeBytes(payload)
            if (!tempFile.renameTo(keyFile)) {
                keyFile.writeBytes(payload)
                tempFile.delete()
            }
        } finally {
            payload.fill(0)
            encrypted.fill(0)
        }

        return rawKey
    }

    private fun unwrapStoredKey(): ByteArray {
        val payload = keyFile.readBytes()
        try {
            require(payload.size > 1) { "Corrupted wrapped key file" }
            val ivLength = payload[0].toInt() and 0xFF
            require(payload.size > 1 + ivLength) { "Invalid wrapped key payload" }

            val iv = payload.copyOfRange(1, 1 + ivLength)
            val encrypted = payload.copyOfRange(1 + ivLength, payload.size)
            try {
                val secretKey = getOrCreateMasterKey()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                return cipher.doFinal(encrypted)
            } finally {
                iv.fill(0)
                encrypted.fill(0)
            }
        } finally {
            payload.fill(0)
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "outflow_sqlcipher_master_key_v1"
        private const val KEY_FILE_NAME = "outflow_db_key_v1.bin"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_LENGTH_BYTES = 32
        private const val GCM_TAG_BITS = 128
    }
}
