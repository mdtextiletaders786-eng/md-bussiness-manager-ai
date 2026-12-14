package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class InvalidPin(val attemptsRemaining: Int) : PinVerifyResult
    data class LockedOut(val remainingSeconds: Long) : PinVerifyResult
}

data class AppLockUiState(
    val isInitialized: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val isLockEnabled: Boolean = true,
    val isUnlocked: Boolean = false,
    val lockOnBackground: Boolean = true,
    val screenShieldEnabled: Boolean = true,
    val allowDeviceUnlock: Boolean = true,
    val failedAttempts: Int = 0,
    val lockoutUntilEpoch: Long = 0L
)

class AppLockManager internal constructor(
    private val baseFilesDir: File,
    private val crypto: VaultCrypto = VaultCrypto(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    constructor(
        context: Context,
        crypto: VaultCrypto = VaultCrypto(),
        clock: () -> Long = { System.currentTimeMillis() }
    ) : this(context.applicationContext.filesDir, crypto, clock)

    private val configFile: File
        get() = File(VaultCrypto.vaultFolder(baseFilesDir), LOCK_CONFIG_FILENAME)

    private var pinSalt: String = ""
    private var pinHash: String = ""

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AppLockUiState> = _state.asStateFlow()

    private fun loadInitialState(): AppLockUiState {
        return try {
            val plain = crypto.readEncryptedFile(configFile)
            if (plain == null) {
                AppLockUiState(
                    isInitialized = true,
                    hasPinConfigured = false,
                    isLockEnabled = true,
                    isUnlocked = false,
                    lockOnBackground = true,
                    screenShieldEnabled = true,
                    allowDeviceUnlock = true
                )
            } else {
                val json = JSONObject(String(plain, Charsets.UTF_8))
                pinSalt = json.optString("pinSalt", "")
                pinHash = json.optString("pinHash", "")
                val hasPin = pinSalt.isNotBlank() && pinHash.isNotBlank()
                val lockEnabled = json.optBoolean("isLockEnabled", hasPin)
                val failed = json.optInt("failedAttempts", 0)
                val lockoutUntil = json.optLong("lockoutUntilEpoch", 0L)
                AppLockUiState(
                    isInitialized = true,
                    hasPinConfigured = hasPin,
                    isLockEnabled = lockEnabled,
                    isUnlocked = !hasPin || !lockEnabled,
                    lockOnBackground = json.optBoolean("lockOnBackground", true),
                    screenShieldEnabled = json.optBoolean("screenShieldEnabled", true),
                    allowDeviceUnlock = json.optBoolean("allowDeviceUnlock", true),
                    failedAttempts = failed,
                    lockoutUntilEpoch = lockoutUntil
                )
            }
        } catch (_: Exception) {
            AppLockUiState(
                isInitialized = true,
                hasPinConfigured = false,
                isLockEnabled = true,
                isUnlocked = false
            )
        }
    }

    @Synchronized
    fun setupPin(pin: String) {
        val clean = pin.trim()
        require(clean.length in 4..6 && clean.all { it.isDigit() }) {
            "PIN must be 4 to 6 digits."
        }
        val salt = crypto.generateSaltBase64()
        val hash = crypto.hashPin(clean, salt)
        pinSalt = salt
        pinHash = hash
        val next = _state.value.copy(
            isInitialized = true,
            hasPinConfigured = true,
            isLockEnabled = true,
            isUnlocked = true,
            failedAttempts = 0,
            lockoutUntilEpoch = 0L
        )
        persist(next)
        _state.value = next
    }

    @Synchronized
    fun verifyAndUnlock(pin: String): PinVerifyResult {
        val current = _state.value
        val now = clock()
        if (current.lockoutUntilEpoch > now) {
            val remainingSec = ((current.lockoutUntilEpoch - now) / 1000L).coerceAtLeast(1L)
            return PinVerifyResult.LockedOut(remainingSec)
        }

        if (!current.hasPinConfigured) {
            val next = current.copy(isUnlocked = true, failedAttempts = 0, lockoutUntilEpoch = 0L)
            _state.value = next
            return PinVerifyResult.Success
        }

        val ok = crypto.verifyPin(pin.trim(), pinSalt, pinHash)
        return if (ok) {
            val next = current.copy(
                isUnlocked = true,
                failedAttempts = 0,
                lockoutUntilEpoch = 0L
            )
            persist(next)
            _state.value = next
            PinVerifyResult.Success
        } else {
            val nextFailed = current.failedAttempts + 1
            if (nextFailed >= MAX_FAILED_ATTEMPTS) {
                val lockoutUntil = now + LOCKOUT_DURATION_MS
                val next = current.copy(
                    failedAttempts = 0,
                    lockoutUntilEpoch = lockoutUntil
                )
                persist(next)
                _state.value = next
                PinVerifyResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
            } else {
                val next = current.copy(failedAttempts = nextFailed)
                persist(next)
                _state.value = next
                PinVerifyResult.InvalidPin(MAX_FAILED_ATTEMPTS - nextFailed)
            }
        }
    }

    @Synchronized
    fun unlockWithDeviceCredential() {
        val current = _state.value
        val next = current.copy(
            isUnlocked = true,
            failedAttempts = 0,
            lockoutUntilEpoch = 0L
        )
        persist(next)
        _state.value = next
    }

    @Synchronized
    fun changePin(currentPin: String, newPin: String): Result<Unit> {
        val current = _state.value
        if (current.hasPinConfigured && !crypto.verifyPin(currentPin.trim(), pinSalt, pinHash)) {
            return Result.failure(IllegalArgumentException("Current PIN is incorrect."))
        }
        val cleanNew = newPin.trim()
        if (cleanNew.length !in 4..6 || !cleanNew.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("New PIN must be 4 to 6 digits."))
        }
        val salt = crypto.generateSaltBase64()
        val hash = crypto.hashPin(cleanNew, salt)
        pinSalt = salt
        pinHash = hash
        val next = current.copy(
            hasPinConfigured = true,
            isLockEnabled = true,
            failedAttempts = 0,
            lockoutUntilEpoch = 0L
        )
        persist(next)
        _state.value = next
        return Result.success(Unit)
    }

    @Synchronized
    fun setLockEnabled(enabled: Boolean) {
        val current = _state.value
        if (enabled && !current.hasPinConfigured) return
        val next = current.copy(
            isLockEnabled = enabled,
            isUnlocked = if (!enabled) true else current.isUnlocked
        )
        persist(next)
        _state.value = next
    }

    @Synchronized
    fun setLockOnBackground(enabled: Boolean) {
        val next = _state.value.copy(lockOnBackground = enabled)
        persist(next)
        _state.value = next
    }

    @Synchronized
    fun setScreenShieldEnabled(enabled: Boolean) {
        val next = _state.value.copy(screenShieldEnabled = enabled)
        persist(next)
        _state.value = next
    }

    @Synchronized
    fun setAllowDeviceUnlock(enabled: Boolean) {
        val next = _state.value.copy(allowDeviceUnlock = enabled)
        persist(next)
        _state.value = next
    }

    @Synchronized
    fun lockNow() {
        val current = _state.value
        if (current.hasPinConfigured) {
            val next = current.copy(isLockEnabled = true, isUnlocked = false)
            persist(next)
            _state.value = next
        }
    }

    @Synchronized
    fun onAppBackgrounded() {
        val current = _state.value
        if (current.hasPinConfigured && current.isLockEnabled && current.lockOnBackground && current.isUnlocked) {
            _state.value = current.copy(isUnlocked = false)
        }
    }

    private fun persist(state: AppLockUiState) {
        val json = JSONObject().apply {
            put("pinSalt", pinSalt)
            put("pinHash", pinHash)
            put("isLockEnabled", state.isLockEnabled)
            put("lockOnBackground", state.lockOnBackground)
            put("screenShieldEnabled", state.screenShieldEnabled)
            put("allowDeviceUnlock", state.allowDeviceUnlock)
            put("failedAttempts", state.failedAttempts)
            put("lockoutUntilEpoch", state.lockoutUntilEpoch)
            put("updatedAt", clock())
        }
        crypto.writeEncryptedFileAtomic(configFile, json.toString().toByteArray(Charsets.UTF_8))
    }

    companion object {
        const val LOCK_CONFIG_FILENAME = "lock_config.enc"
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L
    }
}
