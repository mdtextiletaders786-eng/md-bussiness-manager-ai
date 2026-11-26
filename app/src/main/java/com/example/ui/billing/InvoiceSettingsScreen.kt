package com.example.ui.billing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Subject
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.ui.i18n.stringsFor
import com.example.utils.PdfPaperFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val SettingsBgWhite = Color(0xFFFFFFFF)
private val SettingsPreviewBg = Color(0xFFF6F7FB)
private val SettingsDivider = Color(0xFFEEEEF6)
private val SettingsAccent = Color(0xFF4F46E5)
private val SettingsTextDark = Color(0xFF1F2437)
private val SettingsTextMuted = Color(0xFF7B8197)
private val ThemeBannerMint = Color(0xFFE0F4E8)
private val ThemeBannerText = Color(0xFF4C6356)

private enum class InvoiceSettingsDialog {
    EWAY_EINV,
    THEME_COLOR,
    PREFIX_NUMBER,
    PHONE_ON_INVOICE,
    EMAIL_ON_INVOICE,
    TERMS_CONDITIONS,
    SIGNATURE,
    BANK_AND_QR,
    DISCOUNT_TYPE,
    CUSTOM_INVOICE_FIELDS,
    COLUMNS_CONFIG,
    PARTY_FIELDS,
    ADDITIONAL_SETTINGS,
    PRINTER_SETTINGS,
    SHARING_SETTINGS
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvoiceSettingsScreen(
    language: AppLanguage,
    business: Business?,
    bankAccounts: List<BankAccount> = emptyList(),
    isBusy: Boolean = false,
    onBack: () -> Unit,
    onSaveSettings: (Business) -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = stringsFor(language)
    val isHindi = language == AppLanguage.HI
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active = business ?: Business(name = "MD TEXTILE TRADER")

    var activeDialog by remember { mutableStateOf<InvoiceSettingsDialog?>(null) }

    val signaturePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = encodeResizedSignature(context, uri)
                if (encoded != null) {
                    onSaveSettings(active.copy(showSignatureOnInvoice = true, signatureBase64 = encoded))
                }
            }
        }
    }

    val discountLabel = if (active.discountType == "BEFORE_TAX") {
        if (isHindi) "टैक्स से पहले छूट" else "Discount Before Tax"
    } else {
        if (isHindi) "टैक्स के बाद छूट" else "Discount After Tax"
    }

    Scaffold(
        containerColor = SettingsBgWhite,
        topBar = {
            Surface(
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("invoice_settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = SettingsAccent
                        )
                    }
                    Text(
                        text = strings.invoiceSettings,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SettingsTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            // Top Banner: Create your own Invoice Theme
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ThemeBannerMint)
                    .clickable { activeDialog = InvoiceSettingsDialog.THEME_COLOR }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .testTag("banner_create_invoice_theme"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "अपनी खुद की इनवॉइस थीम बनाएं" else "Create your own Invoice Theme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ThemeBannerText
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = ThemeBannerText,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Live Invoice Theme Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SettingsPreviewBg)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                InvoiceMiniaturePreviewCard(
                    business = active,
                    bankAccounts = bankAccounts
                )
            }

            // 1. Generate e-Way Bills & e-Invoices
            InvoiceSettingRow(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                title = if (isHindi) "e-Way बिल और e-इनवॉइस बनाएं" else "Generate e-Way Bills & e-Invoices",
                subtitle = if (isHindi) {
                    "सीधे GST इनवॉइस दस्तावेज़ बनाएं और GSP विवरण बदलें"
                } else {
                    "Directly generate GST invoice documents and change added GSP credentials"
                },
                testTag = "row_eway_bills",
                onClick = { activeDialog = InvoiceSettingsDialog.EWAY_EINV }
            )
            HorizontalDivider(color = SettingsDivider)

            // 2. Theme & Color
            InvoiceSettingRow(
                icon = Icons.Outlined.Palette,
                title = if (isHindi) "थीम और रंग" else "Theme & Color",
                trailingValue = active.invoiceThemeStyle,
                testTag = "row_theme_color",
                onClick = { activeDialog = InvoiceSettingsDialog.THEME_COLOR }
            )
            HorizontalDivider(color = SettingsDivider)

            // 3. Invoice Number Prefix
            InvoiceSettingRow(
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                title = if (isHindi) "इनवॉइस नंबर प्रीफ़िक्स" else "Invoice Number Prefix",
                trailingValue = "${active.saleInvoicePrefix.ifBlank { "INV-" }}${1000 + active.saleInvoiceCounter}",
                testTag = "row_invoice_prefix",
                onClick = { activeDialog = InvoiceSettingsDialog.PREFIX_NUMBER }
            )
            HorizontalDivider(color = SettingsDivider)

            // 4. Phone Number on Invoice
            InvoiceSettingRow(
                icon = Icons.Outlined.Phone,
                title = if (isHindi) "इनवॉइस पर फ़ोन नंबर" else "Phone Number on Invoice",
                trailingValue = if (active.showPhoneOnInvoice) {
                    active.invoicePhone.ifBlank { active.phone }
                } else {
                    if (isHindi) "बंद" else "Hidden"
                },
                testTag = "row_phone_on_invoice",
                onClick = { activeDialog = InvoiceSettingsDialog.PHONE_ON_INVOICE }
            )
            HorizontalDivider(color = SettingsDivider)

            // 5. Email on Invoice
            InvoiceSettingRow(
                icon = Icons.Outlined.Email,
                title = if (isHindi) "इनवॉइस पर ईमेल" else "Email on Invoice",
                trailingValue = if (active.showEmailOnInvoice) {
                    active.invoiceEmail.ifBlank { active.email }
                } else {
                    if (isHindi) "बंद" else "Hidden"
                },
                testTag = "row_email_on_invoice",
                onClick = { activeDialog = InvoiceSettingsDialog.EMAIL_ON_INVOICE }
            )
            HorizontalDivider(color = SettingsDivider)

            // 6. Terms and Conditions
            InvoiceSettingRow(
                icon = Icons.Outlined.Description,
                title = if (isHindi) "नियम और शर्तें" else "Terms and Conditions",
                testTag = "row_terms_conditions",
                onClick = { activeDialog = InvoiceSettingsDialog.TERMS_CONDITIONS }
            )
            HorizontalDivider(color = SettingsDivider)

            // 7. Signature
            InvoiceSettingRow(
                icon = Icons.Outlined.Draw,
                title = if (isHindi) "हस्ताक्षर (Signature)" else "Signature",
                trailingValue = if (!active.showSignatureOnInvoice) {
                    if (isHindi) "बंद" else "Hidden"
                } else {
                    active.signatureText.ifBlank { "" }
                },
                testTag = "row_signature",
                onClick = { activeDialog = InvoiceSettingsDialog.SIGNATURE }
            )
            HorizontalDivider(color = SettingsDivider)

            // 8. Bank Account & Payment QR
            InvoiceSettingRow(
                icon = Icons.Outlined.AccountBalance,
                title = if (isHindi) "बैंक खाता और पेमेंट QR" else "Bank Account & Payment QR",
                subtitle = if (isHindi) {
                    "सभी नए इनवॉइस पर दिखने वाला बैंक खाता और पेमेंट QR चुनें।"
                } else {
                    "Choose the bank account and Payment QR, displayed on all new invoices."
                },
                testTag = "row_bank_payment_qr",
                onClick = { activeDialog = InvoiceSettingsDialog.BANK_AND_QR }
            )
            HorizontalDivider(color = SettingsDivider)

            // 9. Discount Type
            InvoiceSettingRow(
                icon = Icons.Outlined.Percent,
                title = if (isHindi) "छूट का प्रकार (Discount Type)" else "Discount Type",
                trailingValue = discountLabel,
                testTag = "row_discount_type",
                onClick = { activeDialog = InvoiceSettingsDialog.DISCOUNT_TYPE }
            )
            HorizontalDivider(color = SettingsDivider)

            // 10. Add Fields to Invoice
            InvoiceSettingRow(
                icon = Icons.AutoMirrored.Outlined.Subject,
                title = if (isHindi) "इनवॉइस में फ़ील्ड जोड़ें" else "Add Fields to Invoice",
                subtitle = if (isHindi) {
                    "अपने इनवॉइस के ऊपर अतिरिक्त फ़ील्ड जोड़ें। जैसे: PO Number, Vehicle Number"
                } else {
                    "Add Additional Fields on top of your Invoice. Ex: PO Number, Vehicle Number"
                },
                testTag = "row_add_invoice_fields",
                onClick = { activeDialog = InvoiceSettingsDialog.CUSTOM_INVOICE_FIELDS }
            )
            HorizontalDivider(color = SettingsDivider)

            // 11. Add/Remove Columns
            InvoiceSettingRow(
                icon = Icons.AutoMirrored.Outlined.Subject,
                title = if (isHindi) "कॉलम जोड़ें / हटाएं" else "Add/Remove Columns",
                subtitle = if (isHindi) {
                    "नए कॉलम जोड़ें जैसे Batch no, Expiry date या Qty, Rate हटाएं।"
                } else {
                    "Add new columns ex. Batch no, Expiry date or remove existing columns ex. Qty, Rate."
                },
                testTag = "row_add_remove_columns",
                onClick = { activeDialog = InvoiceSettingsDialog.COLUMNS_CONFIG }
            )
            HorizontalDivider(color = SettingsDivider)

            // 12. Add Fields to Party
            InvoiceSettingRow(
                icon = Icons.AutoMirrored.Outlined.Subject,
                title = if (isHindi) "पार्टी अनुभाग में फ़ील्ड जोड़ें" else "Add Fields to Party",
                subtitle = if (isHindi) {
                    "इनवॉइस के पार्टी भाग में अतिरिक्त फ़ील्ड जोड़ें। जैसे: Drug Licence No."
                } else {
                    "Add extra fields in party section of invoices. Eg: Drug Licence No. and other Custom Fields"
                },
                testTag = "row_add_party_fields",
                onClick = { activeDialog = InvoiceSettingsDialog.PARTY_FIELDS }
            )
            HorizontalDivider(color = SettingsDivider)

            // 13. Additional Settings
            InvoiceSettingRow(
                icon = Icons.Outlined.MoreHoriz,
                title = if (isHindi) "अतिरिक्त सेटिंग्स" else "Additional Settings",
                subtitle = if (isHindi) {
                    "पार्टी बैलेंस, आइटम विवरण, फ़्री मात्रा, अन्य मुद्रा में बिलिंग"
                } else {
                    "Party balance, Item Description, Free Quantity, Billing in other currency"
                },
                testTag = "row_additional_settings",
                onClick = { activeDialog = InvoiceSettingsDialog.ADDITIONAL_SETTINGS }
            )
            HorizontalDivider(color = SettingsDivider)

            // 14. Printer Settings
            InvoiceSettingRow(
                icon = Icons.Outlined.Print,
                title = if (isHindi) "प्रिंटर सेटिंग्स" else "Printer Settings",
                trailingValue = if (active.defaultPaperFormat == PdfPaperFormat.THERMAL_80MM.name) "80mm Thermal" else "A4",
                testTag = "row_printer_settings",
                onClick = { activeDialog = InvoiceSettingsDialog.PRINTER_SETTINGS }
            )
            HorizontalDivider(color = SettingsDivider)

            // 15. Sharing Settings
            InvoiceSettingRow(
                icon = Icons.Outlined.Share,
                title = if (isHindi) "शेयरिंग सेटिंग्स" else "Sharing Settings",
                testTag = "row_sharing_settings",
                onClick = { activeDialog = InvoiceSettingsDialog.SHARING_SETTINGS }
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    // --- Interactive Edit Dialogs for Each Option ---
    when (activeDialog) {
        InvoiceSettingsDialog.EWAY_EINV -> {
            var enabled by remember { mutableStateOf(active.ewayBillEnabled) }
            var gspUser by remember { mutableStateOf(active.gspUsername) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Generate e-Way Bills & e-Invoices", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enable e-Way / e-Invoice Export", modifier = Modifier.weight(1f))
                            Switch(checked = enabled, onCheckedChange = { enabled = it })
                        }
                        OutlinedTextField(
                            value = gspUser,
                            onValueChange = { gspUser = it },
                            label = { Text("GSP Portal Username / Client ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("dialog_gsp_username_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            onSaveSettings(active.copy(ewayBillEnabled = enabled, gspUsername = gspUser.trim()))
                            activeDialog = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.THEME_COLOR -> {
            val styles = listOf("Classic", "Stylish", "Minimal", "Modern")
            val palette = listOf(
                "Gold" to "#C9A227",
                "Indigo" to "#4F46E5",
                "Emerald" to "#059669",
                "Crimson" to "#DC2626",
                "Navy" to "#1E293B"
            )
            var style by remember { mutableStateOf(active.invoiceThemeStyle.ifBlank { "Classic" }) }
            var colorHex by remember { mutableStateOf(active.invoiceThemeColor.ifBlank { "#C9A227" }) }

            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Theme & Color", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Invoice Style", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            styles.forEach { s ->
                                FilterChip(
                                    selected = style == s,
                                    onClick = { style = s },
                                    label = { Text(s) },
                                    modifier = Modifier.testTag("theme_style_${s.lowercase()}")
                                )
                            }
                        }
                        Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            palette.forEach { (label, hex) ->
                                val parsed = Color(android.graphics.Color.parseColor(hex))
                                val isSel = colorHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(parsed)
                                        .border(
                                            width = if (isSel) 3.dp else 1.dp,
                                            color = if (isSel) SettingsTextDark else Color.LightGray,
                                            shape = CircleShape
                                        )
                                        .clickable { colorHex = hex }
                                        .testTag("theme_color_${label.lowercase()}")
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            onSaveSettings(active.copy(invoiceThemeStyle = style, invoiceThemeColor = colorHex))
                            activeDialog = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.PREFIX_NUMBER -> {
            var salePrefix by remember { mutableStateOf(active.saleInvoicePrefix.ifBlank { "INV-" }) }
            var saleCounter by remember { mutableStateOf(active.saleInvoiceCounter.coerceAtLeast(1L).toString()) }
            var purchasePrefix by remember { mutableStateOf(active.purchaseInvoicePrefix.ifBlank { "PUR-" }) }
            var purchaseCounter by remember { mutableStateOf(active.purchaseInvoiceCounter.coerceAtLeast(1L).toString()) }

            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Invoice Number Prefix", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = salePrefix,
                                onValueChange = { if (it.length <= 16) salePrefix = it },
                                label = { Text("Sale Prefix") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier.weight(1f).testTag("sale_prefix_input")
                            )
                            OutlinedTextField(
                                value = saleCounter,
                                onValueChange = { saleCounter = it.filter(Char::isDigit).take(8) },
                                label = { Text("Next #") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("sale_counter_input")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = purchasePrefix,
                                onValueChange = { if (it.length <= 16) purchasePrefix = it },
                                label = { Text("Purchase Prefix") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier.weight(1f).testTag("purchase_prefix_input")
                            )
                            OutlinedTextField(
                                value = purchaseCounter,
                                onValueChange = { purchaseCounter = it.filter(Char::isDigit).take(8) },
                                label = { Text("Next #") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("purchase_counter_input")
                            )
                        }
                        Text(
                            text = "Preview: ${salePrefix.trim().ifBlank { "INV-" }}${1000 + (saleCounter.toLongOrNull() ?: 1L)}  •  ${purchasePrefix.trim().ifBlank { "PUR-" }}${1000 + (purchaseCounter.toLongOrNull() ?: 1L)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SettingsAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isBusy,
                        modifier = Modifier.testTag("dialog_save_prefix_button"),
                        onClick = {
                            onSaveSettings(
                                active.copy(
                                    saleInvoicePrefix = salePrefix.trim().ifBlank { "INV-" }.take(16),
                                    purchaseInvoicePrefix = purchasePrefix.trim().ifBlank { "PUR-" }.take(16),
                                    saleInvoiceCounter = saleCounter.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                    purchaseInvoiceCounter = purchaseCounter.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                                )
                            )
                            activeDialog = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.PHONE_ON_INVOICE -> {
            var showPhone by remember { mutableStateOf(active.showPhoneOnInvoice) }
            var phone by remember { mutableStateOf(active.invoicePhone.ifBlank { active.phone }) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Phone Number on Invoice", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Phone Number on Bills")
                            Switch(checked = showPhone, onCheckedChange = { showPhone = it })
                        }
                        if (showPhone) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Display Phone Number") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth().testTag("dialog_invoice_phone_input")
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(showPhoneOnInvoice = showPhone, invoicePhone = phone.trim()))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.EMAIL_ON_INVOICE -> {
            var showEmail by remember { mutableStateOf(active.showEmailOnInvoice) }
            var email by remember { mutableStateOf(active.invoiceEmail.ifBlank { active.email }) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Email on Invoice", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Email Address on Bills")
                            Switch(checked = showEmail, onCheckedChange = { showEmail = it })
                        }
                        if (showEmail) {
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Display Email") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.fillMaxWidth().testTag("dialog_invoice_email_input")
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(showEmailOnInvoice = showEmail, invoiceEmail = email.trim()))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.TERMS_CONDITIONS -> {
            var terms by remember {
                mutableStateOf(
                    active.defaultInvoiceTerms.ifBlank {
                        "1. Goods once sold will not be taken back or exchanged.\n2. All disputes are subject to local jurisdiction only."
                    }
                )
            }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Terms and Conditions", fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = terms,
                        onValueChange = { if (it.length <= 500) terms = it },
                        label = { Text("Invoice Terms & Conditions") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("invoice_terms_input")
                    )
                },
                confirmButton = {
                    Button(
                        modifier = Modifier.testTag("dialog_save_terms_button"),
                        onClick = {
                            onSaveSettings(active.copy(defaultInvoiceTerms = terms.trim()))
                            activeDialog = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.SIGNATURE -> {
            var showSig by remember { mutableStateOf(active.showSignatureOnInvoice) }
            var sigText by remember { mutableStateOf(active.signatureText) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Signature", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Signature on Invoice")
                            Switch(checked = showSig, onCheckedChange = { showSig = it })
                        }
                        if (showSig) {
                            OutlinedTextField(
                                value = sigText,
                                onValueChange = { sigText = it },
                                label = { Text("Authorized Signatory Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("dialog_signature_text_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    signaturePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (active.signatureBase64.isBlank()) "Upload Signature Image" else "Change Signature Image")
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(showSignatureOnInvoice = showSig, signatureText = sigText.trim()))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.BANK_AND_QR -> {
            var showBank by remember { mutableStateOf(active.showBankOnInvoice) }
            var selectedBankId by remember { mutableStateOf(active.invoiceBankAccountId.ifBlank { bankAccounts.firstOrNull()?.id.orEmpty() }) }
            var upiId by remember { mutableStateOf(active.paymentUpiId) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Bank Account & Payment QR", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Display Bank & QR on Invoices", modifier = Modifier.weight(1f))
                            Switch(checked = showBank, onCheckedChange = { showBank = it })
                        }
                        if (showBank) {
                            if (bankAccounts.isNotEmpty()) {
                                Text("Select Bank Account", style = MaterialTheme.typography.labelMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    bankAccounts.forEach { bank ->
                                        FilterChip(
                                            selected = selectedBankId == bank.id,
                                            onClick = { selectedBankId = bank.id },
                                            label = { Text(bank.bankName) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = upiId,
                                onValueChange = { upiId = it },
                                label = { Text("UPI ID for Payment QR (e.g. business@upi)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("dialog_upi_input")
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(
                            active.copy(
                                showBankOnInvoice = showBank,
                                invoiceBankAccountId = selectedBankId,
                                paymentUpiId = upiId.trim()
                            )
                        )
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.DISCOUNT_TYPE -> {
            var discType by remember { mutableStateOf(active.discountType) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Discount Type", fontWeight = FontWeight.Bold) },
                text = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = discType != "BEFORE_TAX",
                            onClick = { discType = "AFTER_TAX" },
                            label = { Text("Discount After Tax") },
                            modifier = Modifier.testTag("discount_after_tax_chip")
                        )
                        FilterChip(
                            selected = discType == "BEFORE_TAX",
                            onClick = { discType = "BEFORE_TAX" },
                            label = { Text("Discount Before Tax") },
                            modifier = Modifier.testTag("discount_before_tax_chip")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        modifier = Modifier.testTag("dialog_save_discount_button"),
                        onClick = {
                            onSaveSettings(active.copy(discountType = discType))
                            activeDialog = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.CUSTOM_INVOICE_FIELDS -> {
            val presets = listOf("PO Number", "Vehicle Number", "E-Way Bill No.", "Challan No.")
            var selected by remember {
                mutableStateOf(
                    active.invoiceCustomFields.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
                )
            }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Add Fields to Invoice", fontWeight = FontWeight.Bold) },
                text = {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { f ->
                            val isSel = f in selected
                            FilterChip(
                                selected = isSel,
                                onClick = { selected = if (isSel) selected - f else selected + f },
                                label = { Text(f) }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(invoiceCustomFields = selected.joinToString(", ")))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.COLUMNS_CONFIG -> {
            val allCols = listOf(
                "HSN" to "HSN No.",
                "QTY" to "Qty.",
                "RATE" to "Rate",
                "DISC" to "Disc.",
                "TAX" to "Tax",
                "BATCH" to "Batch No.",
                "EXPIRY" to "Expiry Date"
            )
            var selectedCols by remember {
                mutableStateOf(
                    active.invoiceColumns.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
                )
            }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Add/Remove Columns", fontWeight = FontWeight.Bold) },
                text = {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allCols.forEach { (key, label) ->
                            val isSel = key in selectedCols
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedCols = if (isSel) selectedCols - key else selectedCols + key },
                                label = { Text(label) }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(invoiceColumns = selectedCols.joinToString(",")))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.PARTY_FIELDS -> {
            val presets = listOf("Drug Licence No.", "FSSAI No.", "Transport Name", "State Code")
            var selected by remember {
                mutableStateOf(
                    active.partyCustomFields.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
                )
            }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Add Fields to Party", fontWeight = FontWeight.Bold) },
                text = {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { f ->
                            val isSel = f in selected
                            FilterChip(
                                selected = isSel,
                                onClick = { selected = if (isSel) selected - f else selected + f },
                                label = { Text(f) }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(partyCustomFields = selected.joinToString(", ")))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.ADDITIONAL_SETTINGS -> {
            var defaultGst by remember { mutableStateOf(active.defaultGstBill) }
            var interState by remember { mutableStateOf(active.defaultInterState) }
            var partyBal by remember { mutableStateOf(active.showPartyBalanceOnInvoice) }
            var itemDesc by remember { mutableStateOf(active.showItemDescriptionOnInvoice) }
            var freeQty by remember { mutableStateOf(active.enableFreeQuantity) }
            var currency by remember { mutableStateOf(active.invoiceCurrency) }

            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Additional Settings", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DialogSwitchRow("Enable GST Billing by Default", defaultGst, "default_gst_switch") { defaultGst = it }
                        if (defaultGst) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = !interState, onClick = { interState = false }, label = { Text("CGST + SGST") })
                                FilterChip(selected = interState, onClick = { interState = true }, label = { Text("IGST") })
                            }
                        }
                        DialogSwitchRow("Show Party Balance", partyBal) { partyBal = it }
                        DialogSwitchRow("Show Item Description", itemDesc) { itemDesc = it }
                        DialogSwitchRow("Enable Free Quantity", freeQty) { freeQty = it }
                        Text("Invoice Currency", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("INR", "USD", "EUR", "AED").forEach { cur ->
                                FilterChip(
                                    selected = currency == cur,
                                    onClick = { currency = cur },
                                    label = { Text(cur) }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        modifier = Modifier.testTag("dialog_save_additional_button"),
                        onClick = {
                            onSaveSettings(
                                active.copy(
                                    defaultGstBill = defaultGst,
                                    defaultInterState = interState,
                                    showPartyBalanceOnInvoice = partyBal,
                                    showItemDescriptionOnInvoice = itemDesc,
                                    enableFreeQuantity = freeQty,
                                    invoiceCurrency = currency
                                )
                            )
                            activeDialog = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.PRINTER_SETTINGS -> {
            var paperFormat by remember { mutableStateOf(active.defaultPaperFormat) }
            var autoPrint by remember { mutableStateOf(active.autoPrintOnSave) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Printer Settings", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Default Paper Size", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = paperFormat != PdfPaperFormat.THERMAL_80MM.name,
                                onClick = { paperFormat = PdfPaperFormat.A4.name },
                                label = { Text("A4 Standard") },
                                modifier = Modifier.testTag("paper_format_a4")
                            )
                            FilterChip(
                                selected = paperFormat == PdfPaperFormat.THERMAL_80MM.name,
                                onClick = { paperFormat = PdfPaperFormat.THERMAL_80MM.name },
                                label = { Text("80mm Thermal") },
                                modifier = Modifier.testTag("paper_format_thermal")
                            )
                        }
                        DialogSwitchRow("Auto Print After Saving Invoice", autoPrint) { autoPrint = it }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(defaultPaperFormat = paperFormat, autoPrintOnSave = autoPrint))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        InvoiceSettingsDialog.SHARING_SETTINGS -> {
            var includePdf by remember { mutableStateOf(active.shareIncludePdf) }
            var includePayNote by remember { mutableStateOf(active.shareIncludePaymentNote) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = dialogModifier(),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Sharing Settings", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DialogSwitchRow("Attach Invoice PDF on Share", includePdf) { includePdf = it }
                        DialogSwitchRow("Include Payment / UPI Note", includePayNote) { includePayNote = it }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onSaveSettings(active.copy(shareIncludePdf = includePdf, shareIncludePaymentNote = includePayNote))
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        null -> Unit
    }
}

@Composable
private fun InvoiceMiniaturePreviewCard(
    business: Business,
    bankAccounts: List<BankAccount>
) {
    val previewInvoiceNum = "${business.saleInvoicePrefix.ifBlank { "INV-" }}${1000 + business.saleInvoiceCounter}"
    val isGst = business.defaultGstBill
    val gstAmount = if (isGst) 360.0 else 0.0
    val grandTotal = 2000.0 + gstAmount
    val sampleParty = com.example.data.model.Party(
        id = "preview-party",
        name = "Rakesh Enterprises",
        mobile = "9876543210",
        address = "Sector 6, Mysore, Karnataka",
        gstin = if (isGst) "29BDNPX1234F1Z2" else ""
    )
    val sampleInvoice = Invoice(
        invoiceType = InvoiceType.SALE.value,
        invoiceNumber = previewInvoiceNum,
        invoiceDateEpoch = System.currentTimeMillis(),
        partyId = sampleParty.id,
        partyName = sampleParty.name,
        partyMobile = sampleParty.mobile,
        isGstBill = isGst,
        isInterState = business.defaultInterState,
        items = listOf(
            InvoiceLineItem(
                productCode = "1001",
                productName = "Sample Product",
                unit = "PCS",
                quantity = 10.0,
                rate = 200.0,
                discountAmount = 0.0,
                gstPercent = if (isGst) 18.0 else 0.0,
                gstAmount = gstAmount,
                lineTotal = grandTotal
            )
        ),
        subtotal = 2000.0,
        totalDiscount = 0.0,
        totalGst = gstAmount,
        grandTotal = grandTotal,
        paidAmount = grandTotal,
        remainingAmount = 0.0,
        notes = "Thank you for your business!"
    )
    val selectedBank = bankAccounts.firstOrNull { it.id == business.invoiceBankAccountId }
        ?: bankAccounts.firstOrNull()

    ThemedInvoiceBillView(
        business = business,
        invoice = sampleInvoice,
        party = sampleParty,
        bankAccount = selectedBank,
        compact = true,
        modifier = Modifier.testTag("invoice_live_preview_card")
    )
}

@Composable
private fun InvoiceSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SettingsAccent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = SettingsTextDark
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SettingsTextMuted,
                    lineHeight = 18.sp
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium,
                color = SettingsTextMuted,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = SettingsAccent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DialogSwitchRow(
    label: String,
    checked: Boolean,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

private fun dialogModifier(): Modifier =
    Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp)
        .widthIn(max = 420.dp)

private suspend fun encodeResizedSignature(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return@withContext null
        val maxDim = 240
        val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
        val targetW = (original.width * scale).toInt().coerceAtLeast(1)
        val targetH = (original.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
        if (scaled !== original) scaled.recycle()
        original.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()
}
