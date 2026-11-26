package com.example.ui.profile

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
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Subject
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.Business
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Calendar

private val ProfileBgLavender = Color(0xFFF3F4FA)
private val ProfileDivider = Color(0xFFEEEEF6)
private val ProfileAccent = Color(0xFF4F46E5)
private val ProfileTextDark = Color(0xFF1F2437)
private val ProfileTextMuted = Color(0xFF7B8197)

private enum class ProfileEditDialog {
    PHONE,
    EMAIL,
    GST,
    PAN,
    ADDRESS,
    TDS_TCS,
    INDUSTRY_TYPE,
    BUSINESS_TYPE,
    EXTRA_DETAILS,
    CLOSE_FY
}

@Composable
fun BusinessLogoImage(
    business: Business?,
    modifier: Modifier = Modifier,
    contentDescription: String = "Business Logo",
    contentScale: ContentScale? = null
) {
    val rawBase64 = business?.logoBase64.orEmpty()
    val decodedBitmap = remember(rawBase64) {
        if (rawBase64.isBlank()) null
        else runCatching {
            val bytes = Base64.decode(rawBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    if (decodedBitmap != null) {
        Image(
            bitmap = decodedBitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale ?: ContentScale.Fit
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.md_logo),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale ?: ContentScale.Fit
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessProfileScreen(
    language: AppLanguage,
    business: Business?,
    onBack: () -> Unit,
    onAddNewBusiness: () -> Unit,
    onUpdateBusiness: (updated: Business, message: String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val active = business ?: Business(name = "MD Business Manager")

    var businessNameInput by remember(active.id, active.name) { mutableStateOf(active.name) }
    var activeDialog by remember { mutableStateOf<ProfileEditDialog?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = encodeResizedBusinessPhoto(context, uri)
                if (encoded != null) {
                    onUpdateBusiness(
                        active.copy(logoBase64 = encoded),
                        "Business photo updated"
                    )
                }
            }
        }
    }

    fun launchPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun saveNameIfChanged() {
        val trimmed = businessNameInput.trim()
        if (trimmed.isNotBlank() && trimmed != active.name) {
            focusManager.clearFocus()
            onUpdateBusiness(active.copy(name = trimmed), "Business name updated")
        }
    }

    val isHindi = language == AppLanguage.HI

    Scaffold(
        containerColor = ProfileBgLavender,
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
                        modifier = Modifier.testTag("profile_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = ProfileAccent
                        )
                    }
                    Text(
                        text = if (isHindi) "बिजनेस प्रोफाइल" else "Business & GST",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ProfileTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onAddNewBusiness,
                        modifier = Modifier.testTag("profile_add_new_business")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = ProfileAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (isHindi) "नया बिजनेस" else "Add New Business",
                            color = ProfileAccent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Business Photo + Business Name Card
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .testTag("profile_business_photo")
                                .clickable { launchPhotoPicker() }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE5E7F1)),
                                modifier = Modifier
                                    .size(84.dp)
                                    .align(Alignment.TopStart)
                            ) {
                                BusinessLogoImage(
                                    business = active,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(if (active.logoBase64.isBlank()) 8.dp else 0.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                shadowElevation = 3.dp,
                                border = BorderStroke(1.dp, Color(0xFFDADDF0)),
                                modifier = Modifier
                                    .size(30.dp)
                                    .align(Alignment.BottomEnd)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit business photo",
                                        tint = ProfileAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "बिजनेस का नाम" else "Business Name",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = ProfileTextMuted
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = businessNameInput,
                                onValueChange = { businessNameInput = it },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { saveNameIfChanged() }
                                ),
                                trailingIcon = {
                                    if (businessNameInput.trim() != active.name && businessNameInput.isNotBlank()) {
                                        IconButton(
                                            onClick = { saveNameIfChanged() },
                                            modifier = Modifier.testTag("profile_save_name_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Save business name",
                                                tint = ProfileAccent
                                            )
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = ProfileAccent,
                                    unfocusedBorderColor = Color(0xFFD5D9EA)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_business_name_input")
                            )
                        }
                    }
                }

            // Group 1: Business Phone Number + Business Email
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ProfileFieldRow(
                            icon = Icons.Outlined.Phone,
                            label = "Business Phone Number",
                            value = active.phone,
                            testTag = "profile_row_phone",
                            onClick = { activeDialog = ProfileEditDialog.PHONE }
                        )
                        HorizontalDivider(color = ProfileDivider, thickness = 1.dp)
                        ProfileFieldRow(
                            icon = Icons.Outlined.Email,
                            label = "Business Email",
                            value = active.email,
                            testTag = "profile_row_email",
                            onClick = { activeDialog = ProfileEditDialog.EMAIL }
                        )
                    }
                }

            // Group 2: GST Number + PAN Number + Business Address
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ProfileFieldRow(
                            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                            label = "GST Number",
                            value = active.gstin,
                            testTag = "profile_row_gst",
                            onClick = { activeDialog = ProfileEditDialog.GST }
                        )
                        HorizontalDivider(color = ProfileDivider, thickness = 1.dp)
                        ProfileFieldRow(
                            icon = Icons.Outlined.Badge,
                            label = "PAN Number",
                            value = active.panNumber,
                            testTag = "profile_row_pan",
                            onClick = { activeDialog = ProfileEditDialog.PAN }
                        )
                        HorizontalDivider(color = ProfileDivider, thickness = 1.dp)
                        ProfileFieldRow(
                            icon = Icons.Outlined.Apartment,
                            label = "Business Address",
                            value = active.address,
                            maxValueLines = 3,
                            testTag = "profile_row_address",
                            onClick = { activeDialog = ProfileEditDialog.ADDRESS }
                        )
                    }
                }

            // Group 3: TDS/TCS
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    ProfileFieldRow(
                        icon = Icons.Outlined.Percent,
                        label = "TDS/TCS",
                        value = active.tdsTcs,
                        testTag = "profile_row_tds",
                        onClick = { activeDialog = ProfileEditDialog.TDS_TCS }
                    )
                }

            // Group 4: Industry Type + Business Type
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ProfileFieldRow(
                            icon = Icons.AutoMirrored.Outlined.Subject,
                            label = "Industry Type",
                            value = active.industryType.ifBlank { "Textiles" },
                            testTag = "profile_row_industry",
                            onClick = { activeDialog = ProfileEditDialog.INDUSTRY_TYPE }
                        )
                        HorizontalDivider(color = ProfileDivider, thickness = 1.dp)
                        ProfileFieldRow(
                            icon = Icons.AutoMirrored.Outlined.Subject,
                            label = "Business Type",
                            value = active.businessType,
                            maxValueLines = 2,
                            testTag = "profile_row_business_type",
                            onClick = { activeDialog = ProfileEditDialog.BUSINESS_TYPE }
                        )
                    }
                }

            // Group 5: Add Business Details (MSME number, Website etc.)
            val summarySubtitle = buildList {
                    if (active.msmeNumber.isNotBlank()) add("MSME: ${active.msmeNumber}")
                    if (active.website.isNotBlank()) add(active.website)
                    if (active.extraDetails.isNotBlank()) add(active.extraDetails)
                }.joinToString(" • ").ifBlank {
                    "Add additional business information such as MSME number, Website etc."
                }
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    ProfileSubtitleRow(
                        icon = Icons.AutoMirrored.Outlined.Subject,
                        title = "Add Business Details",
                        subtitle = summarySubtitle,
                        testTag = "profile_row_extra_details",
                        onClick = { activeDialog = ProfileEditDialog.EXTRA_DETAILS }
                    )
                }

            // Group 6: Close Financial Year
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    ProfileFieldRow(
                        icon = Icons.Outlined.Book,
                        label = "Close Financial Year",
                        value = active.financialYearClosed,
                        testTag = "profile_row_close_fy",
                        onClick = { activeDialog = ProfileEditDialog.CLOSE_FY }
                    )
                }
        }
    }

    when (activeDialog) {
        ProfileEditDialog.PHONE -> SingleValueEditDialog(
            title = "Business Phone Number",
            label = "Phone Number",
            initial = active.phone,
            keyboardType = KeyboardType.Phone,
            onDismiss = { activeDialog = null },
            onSave = {
                onUpdateBusiness(active.copy(phone = it.trim()), "Phone number updated")
                activeDialog = null
            }
        )

        ProfileEditDialog.EMAIL -> SingleValueEditDialog(
            title = "Business Email",
            label = "Email Address",
            initial = active.email,
            keyboardType = KeyboardType.Email,
            onDismiss = { activeDialog = null },
            onSave = {
                onUpdateBusiness(active.copy(email = it.trim()), "Business email updated")
                activeDialog = null
            }
        )

        ProfileEditDialog.GST -> SingleValueEditDialog(
            title = "GST Number",
            label = "15-digit GSTIN",
            initial = active.gstin,
            capitalization = KeyboardCapitalization.Characters,
            onDismiss = { activeDialog = null },
            onSave = {
                onUpdateBusiness(active.copy(gstin = it.trim().uppercase()), "GST number updated")
                activeDialog = null
            }
        )

        ProfileEditDialog.PAN -> SingleValueEditDialog(
            title = "PAN Number",
            label = "10-character PAN",
            initial = active.panNumber,
            capitalization = KeyboardCapitalization.Characters,
            onDismiss = { activeDialog = null },
            onSave = {
                onUpdateBusiness(active.copy(panNumber = it.trim().uppercase()), "PAN number updated")
                activeDialog = null
            }
        )

        ProfileEditDialog.ADDRESS -> SingleValueEditDialog(
            title = "Business Address",
            label = "Full Address",
            initial = active.address,
            singleLine = false,
            onDismiss = { activeDialog = null },
            onSave = {
                onUpdateBusiness(active.copy(address = it.trim()), "Business address updated")
                activeDialog = null
            }
        )

        ProfileEditDialog.TDS_TCS -> {
            val initialEnabled = active.tdsTcs.isNotBlank() && !active.tdsTcs.equals("Off", ignoreCase = true)
            var enabled by remember { mutableStateOf(initialEnabled) }
            var detail by remember { mutableStateOf(if (initialEnabled) active.tdsTcs else "TDS 1% / TCS 0.1%") }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("TDS / TCS Settings", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enable TDS / TCS")
                            Switch(checked = enabled, onCheckedChange = { enabled = it })
                        }
                        if (enabled) {
                            OutlinedTextField(
                                value = detail,
                                onValueChange = { detail = it },
                                label = { Text("Rate / Section Details") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val valueToSave = if (enabled) detail.trim().ifBlank { "Enabled" } else ""
                        onUpdateBusiness(active.copy(tdsTcs = valueToSave), "TDS/TCS updated")
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        ProfileEditDialog.INDUSTRY_TYPE -> {
            val presets = listOf("Textiles", "Garments", "Retail", "Wholesale", "FMCG", "Electronics", "Manufacturing", "Services")
            var text by remember { mutableStateOf(active.industryType.ifBlank { "Textiles" }) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Industry Type", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = text.equals(preset, ignoreCase = true),
                                    onClick = { text = preset },
                                    label = { Text(preset) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("Industry Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateBusiness(active.copy(industryType = text.trim()), "Industry type updated")
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        ProfileEditDialog.BUSINESS_TYPE -> {
            val options = listOf("Retailer", "Wholesaler", "Distributor", "Manufacturer", "Services")
            val initialSelected = active.businessType
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
            var selected by remember { mutableStateOf(initialSelected) }
            var customText by remember { mutableStateOf(active.businessType) }

            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Business Type", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            options.forEach { opt ->
                                val isSel = selected.any { it.equals(opt, ignoreCase = true) }
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        val next = if (isSel) {
                                            selected.filterNot { it.equals(opt, ignoreCase = true) }.toSet()
                                        } else {
                                            selected + opt
                                        }
                                        selected = next
                                        customText = next.joinToString(", ")
                                    },
                                    label = { Text(opt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { customText = it },
                            label = { Text("Business Type") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateBusiness(active.copy(businessType = customText.trim()), "Business type updated")
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        ProfileEditDialog.EXTRA_DETAILS -> {
            var msme by remember { mutableStateOf(active.msmeNumber) }
            var website by remember { mutableStateOf(active.website) }
            var extra by remember { mutableStateOf(active.extraDetails) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Add Business Details", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = msme,
                            onValueChange = { msme = it },
                            label = { Text("MSME / Udyam Number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = website,
                            onValueChange = { website = it },
                            label = { Text("Website") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = extra,
                            onValueChange = { extra = it },
                            label = { Text("Additional Information / Tagline") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateBusiness(
                            active.copy(
                                msmeNumber = msme.trim(),
                                website = website.trim(),
                                extraDetails = extra.trim()
                            ),
                            "Additional business details updated"
                        )
                        activeDialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { activeDialog = null }) { Text("Cancel") } }
            )
        }

        ProfileEditDialog.CLOSE_FY -> {
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val suggestedFy = "FY ${year - 1}-${year.toString().takeLast(2)}"
            var fyLabel by remember { mutableStateOf(active.financialYearClosed.ifBlank { suggestedFy }) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp),
                properties = DialogProperties(usePlatformDefaultWidth = false),
                title = { Text("Close Financial Year", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Record the financial year closing marker for your books. Your invoices, stock, and ledger balances remain safely preserved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ProfileTextMuted
                        )
                        OutlinedTextField(
                            value = fyLabel,
                            onValueChange = { fyLabel = it },
                            label = { Text("Financial Year Label") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateBusiness(
                            active.copy(financialYearClosed = fyLabel.trim()),
                            "Financial year closing recorded"
                        )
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
private fun ProfileFieldRow(
    icon: ImageVector,
    label: String,
    value: String,
    maxValueLines: Int = 1,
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
            tint = ProfileAccent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = ProfileTextDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = ProfileTextMuted,
            textAlign = TextAlign.End,
            maxLines = maxValueLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = ProfileAccent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ProfileSubtitleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ProfileAccent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = ProfileTextDark
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ProfileTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = ProfileAccent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SingleValueEditDialog(
    title: String,
    label: String,
    initial: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    singleLine: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 420.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(label) },
                    singleLine = singleLine,
                    maxLines = if (singleLine) 1 else 4,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        capitalization = capitalization
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_single_value_input")
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private suspend fun encodeResizedBusinessPhoto(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return@withContext null
        val maxDim = 320
        val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
        val targetW = (original.width * scale).toInt().coerceAtLeast(1)
        val targetH = (original.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(original, targetW, targetH, true)
        } else {
            original
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (scaled !== original) scaled.recycle()
        original.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()
}
