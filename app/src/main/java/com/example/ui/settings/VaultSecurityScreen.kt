package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppLockUiState
import com.example.data.local.VaultStorageStats
import com.example.data.model.AppLanguage
import com.example.ui.theme.MdCoolMistBg
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdDeepHeroNavy
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.ui.theme.MdIndigo
import com.example.ui.theme.MdNavy
import com.example.ui.theme.MdRoyalBlue
import com.example.ui.theme.MdTileBg
import com.example.ui.theme.MdTileBorder
import com.example.utils.FormatUtils

@Composable
fun VaultSecurityScreen(
    language: AppLanguage,
    lockState: AppLockUiState,
    vaultStats: VaultStorageStats,
    onBack: () -> Unit,
    onLockNow: () -> Unit,
    onChangePinClick: () -> Unit,
    onToggleLockEnabled: (Boolean) -> Unit,
    onToggleLockOnBackground: (Boolean) -> Unit,
    onToggleScreenShield: (Boolean) -> Unit,
    onToggleAllowDeviceUnlock: (Boolean) -> Unit,
    onBackupExport: () -> Unit,
    onBackupRestore: () -> Unit,
    isRecoveringCloud: Boolean = false,
    previousCloudEmail: String? = null,
    onRecoverCloudData: ((forceAccountPicker: Boolean) -> Unit)? = null
) {
    BackHandler { onBack() }

    val isHi = language == AppLanguage.HI

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MdCoolMistBg)
            .statusBarsPadding()
    ) {
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("vault_security_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MdDeepHeroNavy)
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHi) "फ़ोल्डर सुरक्षा और ऐप लॉक" else "Folder Vault & App Lock",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MdDeepHeroNavy
                    )
                    Text(
                        text = if (isHi) "100% ऑफ़लाइन मोबाइल डेटा सुरक्षा" else "100% Offline Mobile Encrypted Vault",
                        style = MaterialTheme.typography.bodySmall,
                        color = MdEmerald
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Mobile Folder & Zero-Internet Vault Status Card
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().testTag("vault_status_card"),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MdEmeraldBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = MdEmerald, modifier = Modifier.size(24.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHi) "सुरक्षित मोबाइल फ़ोल्डर" else "Protected Mobile Folder",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MdDeepHeroNavy
                                )
                                Text(
                                    text = vaultStats.folderName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MdRoyalBlue
                                )
                            }
                            Surface(
                                color = MdEmeraldBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MdEmerald.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = if (isHi) "सुरक्षित" else "LOCKED",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MdEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        VaultInfoRow(
                            icon = Icons.Default.EnhancedEncryption,
                            label = if (isHi) "डेटा एन्क्रिप्शन" else "Encryption",
                            value = vaultStats.encryptionAlgorithm
                        )
                        VaultInfoRow(
                            icon = Icons.Default.CloudOff,
                            label = if (isHi) "इंटरनेट / क्लाउड सेव" else "Internet / Cloud Sync",
                            value = if (isHi) "0% (डेटा कभी इंटरनेट पर नहीं जाता)" else "Disabled (Zero Cloud Upload)"
                        )
                        VaultInfoRow(
                            icon = Icons.Default.VerifiedUser,
                            label = if (isHi) "WhatsApp और बाहरी ऐप सुरक्षा" else "WhatsApp & App Isolation",
                            value = if (isHi) "अन्य ऐप्स के लिए फ़ोल्डर ब्लॉक है" else "Private Sandbox • Blocked from other apps"
                        )
                        val sizeKb = ((vaultStats.vaultSizeBytes + 1023L) / 1024L).coerceAtLeast(1L)
                        val savedAt = if (vaultStats.lastSavedEpoch > 0L) {
                            FormatUtils.formatDateTime(vaultStats.lastSavedEpoch)
                        } else {
                            if (isHi) "तैयार" else "Ready"
                        }
                        VaultInfoRow(
                            icon = Icons.Default.Lock,
                            label = if (isHi) "तुरंत लोकल सेव" else "Instant Local Save",
                            value = "$savedAt • ${vaultStats.totalRecordsCount} records ($sizeKb KB)"
                        )
                    }
                }
            }

            // 2. App Lock & Security Controls
            item {
                Text(
                    text = if (isHi) "ऐप लॉक सेटिंग्स" else "App Lock & Privacy Shield",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                SecurityToggleRow(
                    icon = Icons.Default.Lock,
                    tint = MdRoyalBlue,
                    title = if (isHi) "ऐप लॉक PIN सक्रिय रखें" else "Enable App Lock PIN",
                    subtitle = if (isHi) "ऐप खोलने पर PIN लॉक मांगेगा" else "Require PIN every time the app opens",
                    checked = lockState.isLockEnabled,
                    onCheckedChange = onToggleLockEnabled,
                    testTag = "toggle_app_lock"
                )
            }

            item {
                Surface(
                    onClick = onChangePinClick,
                    shape = RoundedCornerShape(14.dp),
                    color = MdTileBg,
                    border = BorderStroke(1.dp, MdTileBorder),
                    modifier = Modifier.fillMaxWidth().testTag("change_pin_row")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MdIndigo.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Password, contentDescription = null, tint = MdIndigo)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHi) "ऐप लॉक PIN बदलें" else "Change App Lock PIN",
                                style = MaterialTheme.typography.titleSmall,
                                color = MdDeepHeroNavy
                            )
                            Text(
                                text = if (isHi) "4 से 6 अंक का नया PIN सेट करें" else "Set a new 4–6 digit security PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                SecurityToggleRow(
                    icon = Icons.Default.LockClock,
                    tint = MdNavy,
                    title = if (isHi) "ऐप से बाहर जाते ही ऑटो-लॉक" else "Auto-Lock on Background",
                    subtitle = if (isHi) "किसी भी दूसरे ऐप पर जाने पर तुरंत लॉक" else "Locks automatically when switching apps",
                    checked = lockState.lockOnBackground,
                    onCheckedChange = onToggleLockOnBackground,
                    testTag = "toggle_auto_lock_bg"
                )
            }

            item {
                SecurityToggleRow(
                    icon = Icons.Default.ScreenshotMonitor,
                    tint = MdEmerald,
                    title = if (isHi) "स्क्रीनशॉट व WhatsApp स्क्रीन-शेयर ब्लॉक" else "Screen-Share & Screenshot Shield",
                    subtitle = if (isHi) "रिमोट स्क्रीन-शेयर/स्क्रीनशॉट से डेटा छुपाएं" else "Hides data from screenshots, recents & screen sharing",
                    checked = lockState.screenShieldEnabled,
                    onCheckedChange = onToggleScreenShield,
                    testTag = "toggle_screen_shield"
                )
            }

            item {
                SecurityToggleRow(
                    icon = Icons.Default.Fingerprint,
                    tint = MdRoyalBlue,
                    title = if (isHi) "फ़ोन लॉक / फिंगरप्रिंट से अनलॉक" else "Allow Phone Lock / Fingerprint",
                    subtitle = if (isHi) "लॉक स्क्रीन पर फ़ोन फिंगरप्रिंट का विकल्प दें" else "Show device credential fallback on lock screen",
                    checked = lockState.allowDeviceUnlock,
                    onCheckedChange = onToggleAllowDeviceUnlock,
                    testTag = "toggle_device_unlock"
                )
            }

            item {
                Button(
                    onClick = onLockNow,
                    enabled = lockState.hasPinConfigured,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("security_lock_now_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MdCrimson)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isHi) "अभी ऐप लॉक करें" else "Lock App Now")
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isHi) "मैनुअल लोकल बैकअप" else "Manual Local Backup",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBackupExport,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHi) "एक्सपोर्ट" else "Export")
                    }
                    OutlinedButton(
                        onClick = onBackupRestore,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHi) "रिस्टोर" else "Restore")
                    }
                }
            }

            if (onRecoverCloudData != null) {
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isHi) "पुराना क्लाउड डेटा वापस लाएं" else "Recover Earlier Google Account Data",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MdDeepHeroNavy
                            )
                            Text(
                                text = if (isHi) {
                                    "अगर पहले आपका डेटा ऑनलाइन Google अकाउंट में सेव था, तो यहां से एक बार में इस मोबाइल फ़ोल्डर में वापस ला सकते हैं।"
                                } else {
                                    "If you had data saved in your Google account before switching to the offline folder, import it once into this encrypted folder."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { onRecoverCloudData(false) },
                                enabled = !isRecoveringCloud,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("vault_recover_cloud_data_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MdEmerald)
                            ) {
                                if (isRecoveringCloud) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isHi) "वापस लाया जा रहा है..." else "Importing Cloud Data...")
                                } else {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (!previousCloudEmail.isNullOrBlank()) {
                                            if (isHi) "डेटा वापस लाएं ($previousCloudEmail)" else "Recover from $previousCloudEmail"
                                        } else {
                                            if (isHi) "Google अकाउंट से डेटा वापस लाएं" else "Recover Old Data from Google"
                                        }
                                    )
                                }
                            }
                            if (!previousCloudEmail.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = { onRecoverCloudData(true) },
                                    enabled = !isRecoveringCloud,
                                    modifier = Modifier.fillMaxWidth().height(44.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(if (isHi) "दूसरा Google अकाउंट चुनें" else "Use Another Google Account")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MdRoyalBlue, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MdDeepHeroNavy)
        }
    }
}

@Composable
private fun SecurityToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MdTileBg,
        border = BorderStroke(1.dp, MdTileBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MdDeepHeroNavy)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
