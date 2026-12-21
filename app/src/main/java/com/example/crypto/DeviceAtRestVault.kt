package com.example.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed AES-256-GCM at-rest key manager for SQLCipher Room database passphrases
 * and private NFT image vault encryption (`DTRA-ENC1`).
 */
object DeviceAtRestVault {

    private const val PREFS_NAME = "dtra_at_rest_vault_v1"
    private const val KEYSTORE_ALIAS = "dtra_device_at_rest_master_v1"
    private const val KEY_WRAPPED_DB_PASS = "wrapped_sqlcipher_pass_v1"
    private const val KEY_FALLBACK_SW_MASTER = "fallback_sw_master_v1"

    private val FILE_MAGIC = byteArrayOf(
        'D'.code.toByte(),
        'T'.code.toByte(),
        'R'.code.toByte(),
        'A'.code.toByte(),
        '-'.code.toByte(),
        'E'.code.toByte(),
        'N'.code.toByte(),
        'C'.code.toByte(),
        '1'.code.toByte()
    )

    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedMasterKey: SecretKey? = null

    @Volatile
    private var cachedAppContext: Context? = null

    fun init(context: Context) {
        cachedAppContext = context.applicationContext
        runCatching { getOrCreateMasterKey(context.applicationContext) }
    }

    @Synchronized
    fun getOrCreateDatabasePassphrase(context: Context): ByteArray {
        val appCtx = context.applicationContext
        cachedAppContext = appCtx
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(KEY_WRAPPED_DB_PASS, null)
        if (!wrapped.isNullOrBlank()) {
            val existing = runCatching {
                val packed = Base64.decode(wrapped, Base64.NO_WRAP)
                decryptWithMaster(appCtx, packed)
            }.getOrNull()
            if (existing != null && existing.size >= 32) {
                return existing
            }
        }
        val freshPass = ByteArray(32).also { secureRandom.nextBytes(it) }
        val encrypted = encryptWithMaster(appCtx, freshPass)
        prefs.edit()
            .putString(KEY_WRAPPED_DB_PASS, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
        return freshPass
    }

    fun isEncryptedBlob(bytes: ByteArray): Boolean {
        if (bytes.size <= FILE_MAGIC.size + 13) return false
        for (i in FILE_MAGIC.indices) {
            if (bytes[i] != FILE_MAGIC[i]) return false
        }
        return true
    }

    fun encryptBytes(context: Context?, plainBytes: ByteArray): ByteArray {
        val ctx = context?.applicationContext ?: cachedAppContext
        val payload = encryptWithMaster(ctx, plainBytes)
        val out = ByteArray(FILE_MAGIC.size + payload.size)
        System.arraycopy(FILE_MAGIC, 0, out, 0, FILE_MAGIC.size)
        System.arraycopy(payload, 0, out, FILE_MAGIC.size, payload.size)
        return out
    }

    fun decryptBytes(context: Context?, storedBytes: ByteArray): ByteArray {
        if (!isEncryptedBlob(storedBytes)) {
            return storedBytes
        }
        val ctx = context?.applicationContext ?: cachedAppContext
        val packed = storedBytes.copyOfRange(FILE_MAGIC.size, storedBytes.size)
        return runCatching { decryptWithMaster(ctx, packed) }.getOrDefault(storedBytes)
    }

    private fun encryptWithMaster(context: Context?, plainBytes: ByteArray): ByteArray {
        val key = getOrCreateMasterKey(context)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainBytes)
        val packed = ByteArray(1 + iv.size + ciphertext.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ciphertext, 0, packed, 1 + iv.size, ciphertext.size)
        return packed
    }

    private fun decryptWithMaster(context: Context?, packed: ByteArray): ByteArray {
        require(packed.size > 13) { "Corrupted encrypted payload header." }
        val key = getOrCreateMasterKey(context)
        val ivLen = packed[0].toInt() and 0xFF
        require(ivLen in 12..16 && packed.size > 1 + ivLen) { "Invalid AES-GCM IV length." }
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ciphertext = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    @Synchronized
    private fun getOrCreateMasterKey(context: Context?): SecretKey {
        cachedMasterKey?.let { return it }

        val keystoreKey = runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            runCatching {
                if (ks.containsAlias(KEYSTORE_ALIAS)) {
                    val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
                    if (existing != null) return@runCatching existing
                }
            }.onFailure {
                // If key is invalidated or corrupted, delete alias and regenerate
                runCatching { ks.deleteEntry(KEYSTORE_ALIAS) }
            }

            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val strongBoxAttempt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val spec = KeyGenParameterSpec.Builder(
                        KEYSTORE_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .setIsStrongBoxBacked(true)
                        .build()
                    gen.init(spec)
                    gen.generateKey()
                }.getOrNull()
            } else {
                null
            }
            strongBoxAttempt ?: run {
                val spec = KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                gen.init(spec)
                gen.generateKey()
            }
        }.getOrNull()

        if (keystoreKey != null) {
            cachedMasterKey = keystoreKey
            return keystoreKey
        }

        // Fallback software key if AndroidKeyStore fails on device
        val appCtx = context?.applicationContext ?: cachedAppContext
        val prefs = appCtx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingRaw = prefs?.getString(KEY_FALLBACK_SW_MASTER, null)
        val keyBytes = if (!existingRaw.isNullOrBlank()) {
            runCatching { Base64.decode(existingRaw, Base64.NO_WRAP) }.getOrNull()
        } else {
            null
        } ?: ByteArray(32).also { fresh ->
            secureRandom.nextBytes(fresh)
            prefs?.edit()
                ?.putString(KEY_FALLBACK_SW_MASTER, Base64.encodeToString(fresh, Base64.NO_WRAP))
                ?.apply()
        }
        return SecretKeySpec(keyBytes, "AES").also { cachedMasterKey = it }
    }
}
