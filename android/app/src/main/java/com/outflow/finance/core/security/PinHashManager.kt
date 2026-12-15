package com.outflow.finance.core.security

import android.content.Context
import android.content.SharedPreferences
import com.outflow.domain.model.ClockProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class PinHashRecord(
    val hashBase64: String,
    val saltBase64: String
)

sealed interface PinVerificationResult {
    data object Success : PinVerificationResult
    data class Invalid(val failedAttempts: Int, val remainingAttemptsBeforeLockout: Int) : PinVerificationResult
    data class LockedOut(val remainingLockoutMillis: Long) : PinVerificationResult
}

@Singleton
class PinHashManager @Inject constructor(
    @ApplicationContext context: Context,
    private val clockProvider: ClockProvider
) {
    private val lockoutPrefs: SharedPreferences =
        context.getSharedPreferences(LOCKOUT_PREFS_NAME, Context.MODE_PRIVATE)

    private var failedAttempts: Int = lockoutPrefs.getInt(KEY_FAILED_ATTEMPTS, 0)
    private var lockedUntilEpochMs: Long = lockoutPrefs.getLong(KEY_LOCKED_UNTIL_MS, 0L)

    fun hashPin(pin: String): PinHashRecord {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val chars = pin.toCharArray()
        val derived = deriveKey(chars, salt)
        try {
            return PinHashRecord(
                hashBase64 = Base64.getEncoder().encodeToString(derived),
                saltBase64 = Base64.getEncoder().encodeToString(salt)
            )
        } finally {
            chars.fill('\u0000')
            derived.fill(0)
            salt.fill(0)
        }
    }

    @Synchronized
    fun verifyPin(
        candidatePin: String,
        storedHashBase64: String,
        storedSaltBase64: String
    ): PinVerificationResult {
        val remainingLockout = remainingLockoutMillis()
        if (remainingLockout > 0L) {
            return PinVerificationResult.LockedOut(remainingLockout)
        }
        if (storedHashBase64.isBlank() || storedSaltBase64.isBlank()) {
            return PinVerificationResult.Invalid(failedAttempts, MAX_ATTEMPTS_BEFORE_LOCKOUT)
        }

        val expectedHash = Base64.getDecoder().decode(storedHashBase64)
        val salt = Base64.getDecoder().decode(storedSaltBase64)
        val chars = candidatePin.toCharArray()
        val candidateHash = deriveKey(chars, salt)

        val matched = try {
            MessageDigest.isEqual(candidateHash, expectedHash)
        } finally {
            chars.fill('\u0000')
            candidateHash.fill(0)
            expectedHash.fill(0)
            salt.fill(0)
        }

        return if (matched) {
            resetLockout()
            PinVerificationResult.Success
        } else {
            failedAttempts += 1
            if (failedAttempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
                val lockoutDurationMs = when {
                    failedAttempts >= 10 -> 300_000L
                    failedAttempts >= 8 -> 120_000L
                    else -> 30_000L
                }
                lockedUntilEpochMs = clockProvider.nowMillis() + lockoutDurationMs
                persistLockoutState()
                PinVerificationResult.LockedOut(lockoutDurationMs)
            } else {
                persistLockoutState()
                PinVerificationResult.Invalid(
                    failedAttempts = failedAttempts,
                    remainingAttemptsBeforeLockout = (MAX_ATTEMPTS_BEFORE_LOCKOUT - failedAttempts).coerceAtLeast(0)
                )
            }
        }
    }

    @Synchronized
    fun remainingLockoutMillis(): Long {
        val now = clockProvider.nowMillis()
        return (lockedUntilEpochMs - now).coerceAtLeast(0L)
    }

    @Synchronized
    fun currentFailedAttempts(): Int = failedAttempts

    @Synchronized
    fun resetLockout() {
        failedAttempts = 0
        lockedUntilEpochMs = 0L
        persistLockoutState()
    }

    private fun persistLockoutState() {
        lockoutPrefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, failedAttempts)
            .putLong(KEY_LOCKED_UNTIL_MS, lockedUntilEpochMs)
            .commit()
    }

    private fun deriveKey(pinChars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pinChars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val LOCKOUT_PREFS_NAME = "outflow_pin_lockout"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKED_UNTIL_MS = "locked_until_epoch_ms"
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val ITERATIONS = 120_000
        private const val KEY_LENGTH_BITS = 256
        private const val SALT_BYTES = 16
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
    }
}
