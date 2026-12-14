package com.example.ui.auth

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppLockUiState
import com.example.data.local.PinVerifyResult
import com.example.data.model.AppLanguage
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCrimsonBg
import com.example.ui.theme.MdDeepHeroNavy
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.ui.theme.MdGold
import com.example.ui.theme.MdNavy
import com.example.ui.theme.MdRoyalBlue
import com.example.ui.theme.MdTileBg
import com.example.ui.theme.MdTileBorder
import kotlinx.coroutines.delay

enum class AppLockMode {
    SETUP_PIN,
    UNLOCK,
    CHANGE_PIN
}

@Composable
fun AppLockScreen(
    mode: AppLockMode,
    language: AppLanguage,
    lockState: AppLockUiState,
    onToggleLanguage: (() -> Unit)? = null,
    onSetupPin: (String) -> Unit = {},
    onVerifyPin: (String) -> PinVerifyResult = { PinVerifyResult.Success },
    onDeviceCredentialSuccess: () -> Unit = {},
    onChangePin: (currentPin: String, newPin: String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onCancel: (() -> Unit)? = null
) {
    if (onCancel != null) {
        BackHandler { onCancel() }
    }

    val context = LocalContext.current
    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val canUseDeviceLock = remember(lockState.allowDeviceUnlock, keyguardManager) {
        mode == AppLockMode.UNLOCK &&
            lockState.allowDeviceUnlock &&
            keyguardManager?.isDeviceSecure == true
    }

    val deviceLockLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onDeviceCredentialSuccess()
        }
    }

    var pinInput by remember(mode) { mutableStateOf("") }
    var firstPin by remember(mode) { mutableStateOf("") }
    var currentPinVerified by remember(mode) { mutableStateOf("") }
    var step by remember(mode) {
        mutableStateOf(
            when (mode) {
                AppLockMode.SETUP_PIN -> 1 // 1 = enter new PIN, 2 = confirm PIN
                AppLockMode.CHANGE_PIN -> 0 // 0 = verify old PIN, 1 = new PIN, 2 = confirm
                AppLockMode.UNLOCK -> 0
            }
        )
    }
    var errorMsg by remember(mode) { mutableStateOf<String?>(null) }
    var lockoutRemainingSec by remember(lockState.lockoutUntilEpoch) {
        mutableStateOf(
            ((lockState.lockoutUntilEpoch - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        )
    }

    LaunchedEffect(lockState.lockoutUntilEpoch) {
        while (true) {
            val rem = ((lockState.lockoutUntilEpoch - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            lockoutRemainingSec = rem
            if (rem <= 0L) break
            delay(1000L)
        }
    }

    fun handleSubmit() {
        errorMsg = null
        if (pinInput.length < 4) {
            errorMsg = if (language == AppLanguage.HI) "कम से कम 4 अंकों का PIN डालें" else "Enter at least 4 digits"
            return
        }

        when (mode) {
            AppLockMode.UNLOCK -> {
                when (val res = onVerifyPin(pinInput)) {
                    is PinVerifyResult.Success -> {
                        pinInput = ""
                    }
                    is PinVerifyResult.InvalidPin -> {
                        pinInput = ""
                        errorMsg = if (language == AppLanguage.HI) {
                            "गलत PIN • ${res.attemptsRemaining} प्रयास बाकी"
                        } else {
                            "Wrong PIN • ${res.attemptsRemaining} attempts left"
                        }
                    }
                    is PinVerifyResult.LockedOut -> {
                        pinInput = ""
                        lockoutRemainingSec = res.remainingSeconds
                        errorMsg = if (language == AppLanguage.HI) {
                            "बहुत अधिक गलत प्रयास • ${res.remainingSeconds} सेकंड बाद कोशिश करें"
                        } else {
                            "Too many wrong attempts • Wait ${res.remainingSeconds}s"
                        }
                    }
                }
            }
            AppLockMode.SETUP_PIN -> {
                if (step == 1) {
                    firstPin = pinInput
                    pinInput = ""
                    step = 2
                } else {
                    if (pinInput == firstPin) {
                        val confirmed = pinInput
                        pinInput = ""
                        onSetupPin(confirmed)
                    } else {
                        pinInput = ""
                        firstPin = ""
                        step = 1
                        errorMsg = if (language == AppLanguage.HI) {
                            "PIN मेल नहीं खाया, फिर से डालें"
                        } else {
                            "PINs did not match, please try again"
                        }
                    }
                }
            }
            AppLockMode.CHANGE_PIN -> {
                when (step) {
                    0 -> {
                        currentPinVerified = pinInput
                        pinInput = ""
                        step = 1
                    }
                    1 -> {
                        firstPin = pinInput
                        pinInput = ""
                        step = 2
                    }
                    else -> {
                        if (pinInput != firstPin) {
                            pinInput = ""
                            firstPin = ""
                            step = 1
                            errorMsg = if (language == AppLanguage.HI) {
                                "नया PIN मेल नहीं खाया, दोबारा डालें"
                            } else {
                                "New PINs did not match, try again"
                            }
                        } else {
                            val res = onChangePin(currentPinVerified, pinInput)
                            if (res.isFailure) {
                                pinInput = ""
                                firstPin = ""
                                currentPinVerified = ""
                                step = 0
                                errorMsg = res.exceptionOrNull()?.localizedMessage ?: "Failed to update PIN"
                            }
                        }
                    }
                }
            }
        }
    }

    val titleText = when (mode) {
        AppLockMode.UNLOCK -> if (language == AppLanguage.HI) "MD Business Manager लॉक है" else "MD Business Manager Locked"
        AppLockMode.SETUP_PIN -> when (step) {
            1 -> if (language == AppLanguage.HI) "ऐप लॉक PIN सेट करें" else "Set App Lock PIN"
            else -> if (language == AppLanguage.HI) "PIN दोबारा कन्फर्म करें" else "Confirm Your PIN"
        }
        AppLockMode.CHANGE_PIN -> when (step) {
            0 -> if (language == AppLanguage.HI) "पुराना PIN डालें" else "Enter Current PIN"
            1 -> if (language == AppLanguage.HI) "नया PIN डालें (4–6 अंक)" else "Enter New PIN (4–6 Digits)"
            else -> if (language == AppLanguage.HI) "नया PIN कन्फर्म करें" else "Confirm New PIN"
        }
    }

    val subtitleText = when (mode) {
        AppLockMode.UNLOCK -> if (language == AppLanguage.HI) {
            "अनलॉक करने के लिए अपना सुरक्षित PIN डालें"
        } else {
            "Enter your PIN to unlock offline encrypted vault"
        }
        AppLockMode.SETUP_PIN -> if (language == AppLanguage.HI) {
            "सारा डेटा केवल मोबाइल के सुरक्षित फ़ोल्डर (MD Business Manager) में सेव रहेगा — इंटरनेट पर नहीं।"
        } else {
            "All data stays offline & encrypted in mobile folder: MD Business Manager (zero cloud)."
        }
        AppLockMode.CHANGE_PIN -> if (language == AppLanguage.HI) {
            "अपने मोबाइल फ़ोल्डर लॉक के लिए नया 4–6 अंकों का PIN चुनें"
        } else {
            "Choose a 4–6 digit PIN for your local vault"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.White, Color(0xFFF3F7FF), Color(0xFFEAF1FF))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onCancel != null) {
                    IconButton(onClick = onCancel, modifier = Modifier.testTag("lock_cancel_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MdDeepHeroNavy)
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                if (onToggleLanguage != null) {
                    FilledTonalButton(onClick = onToggleLanguage, shape = RoundedCornerShape(18.dp)) {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(language.label)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MdRoyalBlue.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (mode == AppLockMode.UNLOCK) {
                    Image(
                        painter = painterResource(id = R.drawable.md_logo),
                        contentDescription = "MD Business Manager Logo",
                        modifier = Modifier.size(48.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = "App Lock Security",
                        tint = MdRoyalBlue,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MdDeepHeroNavy,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF52637D),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(12.dp))

            // Folder isolation badge
            Surface(
                color = MdEmeraldBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MdEmerald.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MdEmerald, modifier = Modifier.size(15.dp))
                    Text(
                        text = if (language == AppLanguage.HI) {
                            "सुरक्षित फ़ोल्डर: MD Business Manager • AES-256"
                        } else {
                            "Folder: MD Business Manager • AES-256 Encrypted"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MdEmerald
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // PIN Dots Indicator (4-6 digits)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("pin_dots_row")
            ) {
                for (i in 0 until 6) {
                    val filled = i < pinInput.length
                    val optionalSlot = i >= 4 && !filled
                    Surface(
                        modifier = Modifier.size(18.dp),
                        shape = CircleShape,
                        color = when {
                            filled -> MdRoyalBlue
                            optionalSlot -> Color.Transparent
                            else -> Color.White
                        },
                        border = BorderStroke(
                            width = if (filled) 0.dp else 1.5.dp,
                            color = when {
                                filled -> MdRoyalBlue
                                optionalSlot -> MdTileBorder.copy(alpha = 0.55f)
                                else -> MdNavy.copy(alpha = 0.45f)
                            }
                        )
                    ) {}
                }
            }

            Spacer(Modifier.height(10.dp))

            if (lockoutRemainingSec > 0L) {
                Surface(
                    color = MdCrimsonBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Text(
                        text = if (language == AppLanguage.HI) {
                            "लॉकआउट सक्रिय: $lockoutRemainingSec सेकंड प्रतीक्षा करें"
                        } else {
                            "Locked out: wait ${lockoutRemainingSec}s before trying again"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MdCrimson,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else if (errorMsg != null) {
                Surface(
                    color = MdCrimsonBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MdCrimson,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                Text(
                    text = if (language == AppLanguage.HI) "4 से 6 अंक का PIN चुनें" else "Enter 4–6 digit PIN",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B)
                )
            }

            Spacer(Modifier.height(16.dp))

            // Numeric Keypad
            val keys = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("DEL", "0", "OK")
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                keys.forEach { rowKeys ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowKeys.forEach { key ->
                            when (key) {
                                "DEL" -> Surface(
                                    onClick = {
                                        if (pinInput.isNotEmpty()) {
                                            pinInput = pinInput.dropLast(1)
                                            errorMsg = null
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MdTileBg,
                                    border = BorderStroke(1.dp, MdTileBorder),
                                    modifier = Modifier
                                        .size(66.dp)
                                        .testTag("pin_backspace")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = "Backspace",
                                            tint = MdDeepHeroNavy
                                        )
                                    }
                                }
                                "OK" -> {
                                    val enabled = pinInput.length >= 4 && lockoutRemainingSec <= 0L
                                    Surface(
                                        onClick = { if (enabled) handleSubmit() },
                                        enabled = enabled,
                                        shape = CircleShape,
                                        color = if (enabled) MdRoyalBlue else MdTileBorder.copy(alpha = 0.5f),
                                        modifier = Modifier
                                            .size(66.dp)
                                            .testTag("pin_submit")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Confirm PIN",
                                                tint = if (enabled) Color.White else Color(0xFF94A3B8)
                                            )
                                        }
                                    }
                                }
                                else -> Surface(
                                    onClick = {
                                        if (lockoutRemainingSec <= 0L && pinInput.length < 6) {
                                            pinInput += key
                                            errorMsg = null
                                        }
                                    },
                                    enabled = lockoutRemainingSec <= 0L,
                                    shape = CircleShape,
                                    color = Color.White,
                                    border = BorderStroke(1.dp, MdGold.copy(alpha = 0.45f)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .size(66.dp)
                                        .testTag("pin_digit_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 22.sp
                                            ),
                                            color = MdDeepHeroNavy
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = { handleSubmit() },
                enabled = pinInput.length >= 4 && lockoutRemainingSec <= 0L,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pin_confirm_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MdNavy)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (mode) {
                        AppLockMode.UNLOCK -> if (language == AppLanguage.HI) "अनलॉक करें" else "Unlock App"
                        AppLockMode.SETUP_PIN -> if (step == 1) {
                            if (language == AppLanguage.HI) "आगे बढ़ें" else "Continue"
                        } else {
                            if (language == AppLanguage.HI) "PIN सेव करें और शुरू करें" else "Save PIN & Continue"
                        }
                        AppLockMode.CHANGE_PIN -> if (step < 2) {
                            if (language == AppLanguage.HI) "आगे बढ़ें" else "Next"
                        } else {
                            if (language == AppLanguage.HI) "नया PIN अपडेट करें" else "Update PIN"
                        }
                    }
                )
            }

            if (canUseDeviceLock) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        @Suppress("DEPRECATION")
                        val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                            "MD Business Manager",
                            if (language == AppLanguage.HI) "ऐप अनलॉक करने के लिए फ़ोन लॉक सत्यापित करें" else "Verify phone lock to unlock vault"
                        )
                        if (intent != null) {
                            deviceLockLauncher.launch(intent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pin_device_unlock"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (language == AppLanguage.HI) "फ़ोन लॉक / फिंगरप्रिंट से खोलें" else "Use Phone Lock / Fingerprint"
                    )
                }
            }
        }
    }
}
