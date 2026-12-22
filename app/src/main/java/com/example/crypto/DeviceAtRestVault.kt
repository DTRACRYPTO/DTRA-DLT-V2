package com.example.crypto

import android.content.Context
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
    private const val KEY_WRAPPED_DB_PASS_QUARANTINE = "wrapped_sqlcipher_pass_quarantine_v1"
    private const val KEY_FALLBACK_SW_MASTER = "fallback_sw_master_v1"
    private const val KEY_WRAP_MODE = "vault_wrap_mode_v1"
    private const val WRAP_MODE_KEYSTORE = "ks"
    private const val WRAP_MODE_SOFTWARE = "sw"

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
            val packed = runCatching { Base64.decode(wrapped, Base64.NO_WRAP) }.getOrNull()
            if (packed != null) {
                // Try primary configured master key first
                val primaryDecrypted = runCatching { decryptWithMaster(appCtx, packed) }.getOrNull()
                if (primaryDecrypted != null && primaryDecrypted.size >= 32) {
                    return primaryDecrypted
                }
                // Cross-try AndroidKeyStore and software fallback key in case an older APK switched modes
                val ksKey = loadExistingKeystoreKey()
                if (ksKey != null) {
                    val ksDecrypted = runCatching { decryptWithKey(ksKey, packed) }.getOrNull()
                    if (ksDecrypted != null && ksDecrypted.size >= 32) {
                        cachedMasterKey = ksKey
                        prefs.edit().putString(KEY_WRAP_MODE, WRAP_MODE_KEYSTORE).commit()
                        return ksDecrypted
                    }
                }
                val swKey = loadExistingSoftwareKey(appCtx)
                if (swKey != null) {
                    val swDecrypted = runCatching { decryptWithKey(swKey, packed) }.getOrNull()
                    if (swDecrypted != null && swDecrypted.size >= 32) {
                        cachedMasterKey = swKey
                        prefs.edit().putString(KEY_WRAP_MODE, WRAP_MODE_SOFTWARE).commit()
                        return swDecrypted
                    }
                }
            }
            // Quarantine corrupt/unreadable blob rather than silently discarding it
            prefs.edit()
                .putString(KEY_WRAPPED_DB_PASS_QUARANTINE, wrapped)
                .commit()
            android.util.Log.e(
                "DeviceAtRestVault",
                "Quarantined unreadable wrapped SQLCipher passphrase blob instead of silent loss."
            )
        }
        val freshPass = ByteArray(32).also { secureRandom.nextBytes(it) }
        val encrypted = encryptWithMaster(appCtx, freshPass)
        val mode = if (cachedMasterKey is SecretKeySpec) WRAP_MODE_SOFTWARE else WRAP_MODE_KEYSTORE
        prefs.edit()
            .putString(KEY_WRAPPED_DB_PASS, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_WRAP_MODE, mode)
            .commit()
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
        val primary = runCatching { decryptWithMaster(ctx, packed) }.getOrNull()
        if (primary != null) return primary
        loadExistingKeystoreKey()?.let { ksKey ->
            runCatching { decryptWithKey(ksKey, packed) }.getOrNull()?.let { return it }
        }
        loadExistingSoftwareKey(ctx)?.let { swKey ->
            runCatching { decryptWithKey(swKey, packed) }.getOrNull()?.let { return it }
        }
        return storedBytes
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
        val key = getOrCreateMasterKey(context)
        return decryptWithKey(key, packed)
    }

    private fun decryptWithKey(key: SecretKey, packed: ByteArray): ByteArray {
        require(packed.size > 13) { "Corrupted encrypted payload header." }
        val ivLen = packed[0].toInt() and 0xFF
        require(ivLen in 12..16 && packed.size > 1 + ivLen) { "Invalid AES-GCM IV length." }
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ciphertext = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun loadExistingKeystoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(KEYSTORE_ALIAS)) {
            ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        } else null
    }.getOrNull()

    private fun loadExistingSoftwareKey(context: Context?): SecretKey? {
        val appCtx = context?.applicationContext ?: cachedAppContext ?: return null
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingRaw = prefs.getString(KEY_FALLBACK_SW_MASTER, null) ?: return null
        val keyBytes = runCatching { Base64.decode(existingRaw, Base64.NO_WRAP) }.getOrNull() ?: return null
        if (keyBytes.size != 32) return null
        return SecretKeySpec(keyBytes, "AES")
    }

    @Synchronized
    private fun getOrCreateMasterKey(context: Context?): SecretKey {
        cachedMasterKey?.let { return it }

        val appCtx = context?.applicationContext ?: cachedAppContext
        val prefs = appCtx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recordedMode = prefs?.getString(KEY_WRAP_MODE, null)

        if (recordedMode == WRAP_MODE_SOFTWARE) {
            loadExistingSoftwareKey(appCtx)?.let { swKey ->
                cachedMasterKey = swKey
                return swKey
            }
        }

        val keystoreKey = runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val hadExistingAlias = runCatching { ks.containsAlias(KEYSTORE_ALIAS) }.getOrDefault(false)
            if (hadExistingAlias) {
                val existing = runCatching { ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey }.getOrNull()
                if (existing != null) return@runCatching existing
                if (prefs?.contains(KEY_WRAPPED_DB_PASS) == true) {
                    android.util.Log.e("DeviceAtRestVault", "Existing AndroidKeyStore alias unreadable; refusing to delete/overwrite.")
                    return@runCatching null
                }
            }
            if (recordedMode == WRAP_MODE_KEYSTORE && prefs?.contains(KEY_WRAPPED_DB_PASS) == true) {
                android.util.Log.e("DeviceAtRestVault", "Previously keystore-wrapped DB pass present without readable alias.")
                return@runCatching null
            }

            // Use TEE-backed AndroidKeyStore (avoiding StrongBox key invalidation across updates on some devices)
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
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
        }.getOrNull()

        if (keystoreKey != null) {
            prefs?.edit()?.putString(KEY_WRAP_MODE, WRAP_MODE_KEYSTORE)?.commit()
            cachedMasterKey = keystoreKey
            return keystoreKey
        }

        // Persistent fallback software key if AndroidKeyStore is unavailable
        loadExistingSoftwareKey(appCtx)?.let { swKey ->
            prefs?.edit()?.putString(KEY_WRAP_MODE, WRAP_MODE_SOFTWARE)?.commit()
            cachedMasterKey = swKey
            return swKey
        }

        val fresh = ByteArray(32).also { secureRandom.nextBytes(it) }
        prefs?.edit()
            ?.putString(KEY_FALLBACK_SW_MASTER, Base64.encodeToString(fresh, Base64.NO_WRAP))
            ?.putString(KEY_WRAP_MODE, WRAP_MODE_SOFTWARE)
            ?.commit()
        return SecretKeySpec(fresh, "AES").also { cachedMasterKey = it }
    }
}
