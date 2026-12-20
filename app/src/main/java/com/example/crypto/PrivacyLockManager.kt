package com.example.crypto

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class PinVerificationOutcome {
    UNLOCK,
    DURESS,
    INVALID,
    UNCONFIGURED
}

data class PrivacyLockStatus(
    val hasPrimaryPin: Boolean,
    val hasDuressPin: Boolean,
    val biometricEnabled: Boolean
)

/**
 * Salted PBKDF2-HMAC-SHA256 App Lock PIN + Duress Wipe PIN manager.
 * Plaintext PINs are never persisted; hashes are compared in constant time via MessageDigest.isEqual.
 */
class PrivacyLockManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    fun status(): PrivacyLockStatus {
        val primaryHash = prefs.getString(KEY_PRIMARY_HASH, null)
        val duressHash = prefs.getString(KEY_DURESS_HASH, null)
        val bio = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        return PrivacyLockStatus(
            hasPrimaryPin = !primaryHash.isNullOrBlank(),
            hasDuressPin = !duressHash.isNullOrBlank(),
            biometricEnabled = bio
        )
    }

    fun configureLock(
        primaryPin: String,
        duressPin: String?,
        biometricEnabled: Boolean
    ): Result<PrivacyLockStatus> = runCatching {
        val cleanPrimary = primaryPin.trim()
        require(cleanPrimary.length in MIN_PIN_LEN..MAX_PIN_LEN) {
            "Unlock PIN must be $MIN_PIN_LEN–$MAX_PIN_LEN characters."
        }
        val cleanDuress = duressPin?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanDuress != null) {
            require(cleanDuress.length in MIN_PIN_LEN..MAX_PIN_LEN) {
                "Duress PIN must be $MIN_PIN_LEN–$MAX_PIN_LEN characters."
            }
            require(cleanDuress != cleanPrimary) {
                "Duress PIN must differ from the primary Unlock PIN."
            }
        }

        val primarySalt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val primaryHash = pbkdf2Hash(cleanPrimary, primarySalt)

        val editor = prefs.edit()
            .putString(KEY_PRIMARY_SALT, Base64.encodeToString(primarySalt, Base64.NO_WRAP))
            .putString(KEY_PRIMARY_HASH, Base64.encodeToString(primaryHash, Base64.NO_WRAP))
            .putBoolean(KEY_BIOMETRIC_ENABLED, biometricEnabled)

        if (cleanDuress != null) {
            val duressSalt = ByteArray(16).also { secureRandom.nextBytes(it) }
            val duressHash = pbkdf2Hash(cleanDuress, duressSalt)
            editor
                .putString(KEY_DURESS_SALT, Base64.encodeToString(duressSalt, Base64.NO_WRAP))
                .putString(KEY_DURESS_HASH, Base64.encodeToString(duressHash, Base64.NO_WRAP))
        } else {
            editor.remove(KEY_DURESS_SALT).remove(KEY_DURESS_HASH)
        }
        editor.apply()
        status()
    }

    fun disableLock(): PrivacyLockStatus {
        prefs.edit().clear().apply()
        return status()
    }

    fun verifyPin(candidate: String): PinVerificationOutcome {
        val primarySaltB64 = prefs.getString(KEY_PRIMARY_SALT, null)
        val primaryHashB64 = prefs.getString(KEY_PRIMARY_HASH, null)
        if (primarySaltB64.isNullOrBlank() || primaryHashB64.isNullOrBlank()) {
            return PinVerificationOutcome.UNCONFIGURED
        }
        val clean = candidate.trim()
        if (clean.isEmpty()) return PinVerificationOutcome.INVALID

        val duressSaltB64 = prefs.getString(KEY_DURESS_SALT, null)
        val duressHashB64 = prefs.getString(KEY_DURESS_HASH, null)
        if (!duressSaltB64.isNullOrBlank() && !duressHashB64.isNullOrBlank()) {
            val matchesDuress = runCatching {
                val salt = Base64.decode(duressSaltB64, Base64.NO_WRAP)
                val expected = Base64.decode(duressHashB64, Base64.NO_WRAP)
                val actual = pbkdf2Hash(clean, salt)
                MessageDigest.isEqual(expected, actual)
            }.getOrDefault(false)
            if (matchesDuress) return PinVerificationOutcome.DURESS
        }

        val matchesPrimary = runCatching {
            val salt = Base64.decode(primarySaltB64, Base64.NO_WRAP)
            val expected = Base64.decode(primaryHashB64, Base64.NO_WRAP)
            val actual = pbkdf2Hash(clean, salt)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)

        return if (matchesPrimary) PinVerificationOutcome.UNLOCK else PinVerificationOutcome.INVALID
    }

    private fun pbkdf2Hash(pin: String, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return factory.generateSecret(spec).encoded
    }

    companion object {
        private const val PREFS_NAME = "dtra_privacy_lock_v1"
        private const val KEY_PRIMARY_SALT = "primary_salt"
        private const val KEY_PRIMARY_HASH = "primary_hash"
        private const val KEY_DURESS_SALT = "duress_salt"
        private const val KEY_DURESS_HASH = "duress_hash"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val PBKDF2_ITERATIONS = 120_000
        const val MIN_PIN_LEN = 4
        const val MAX_PIN_LEN = 12
    }
}
