package com.example.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ai.ScanMediaPage
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.data.model.ScannedInvoiceDraft
import com.example.data.model.ScannedLineItem
import com.example.domain.AccountingCalculator
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.MdAmber
import com.example.ui.theme.MdAmberBg
import com.example.ui.theme.MdCoolMistBg
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCrimsonBg
import com.example.ui.theme.MdDeepHeroNavy
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.ui.theme.MdNavy
import com.example.ui.theme.MdRateHighlight
import com.example.ui.theme.MdRoyalBlue
import com.example.ui.theme.MdTileBg
import com.example.ui.theme.MdTileBorder
import com.example.ui.viewmodel.ScannerUiState
import com.example.utils.FormatUtils
import java.io.File
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiBillScannerScreen(
    language: AppLanguage,
    scannerState: ScannerUiState,
    parties: List<Party>,
    products: List<Product>,
    bankAccounts: List<BankAccount>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onExtract: (List<ScanMediaPage>, InvoiceType) -> Unit,
    onUpdateDraft: ((ScannedInvoiceDraft) -> ScannedInvoiceDraft) -> Unit,
    onConfirmSave: (ScannedInvoiceDraft, PaymentMode, String) -> Unit,
    onResetScanner: () -> Unit,
    initialInvoiceType: InvoiceType = InvoiceType.PURCHASE
) {
    BackHandler {
        if (scannerState is ScannerUiState.Review) onResetScanner() else onBack()
    }

    val context = LocalContext.current
    val strings = stringsFor(language)
    var invoiceType by remember(initialInvoiceType) { mutableStateOf(initialInvoiceType) }
    val capturedPages = remember { mutableStateListOf<ScanMediaPage>() }
    var showCameraPreview by remember { mutableStateOf(false) }
    var reviewMenuExpanded by remember { mutableStateOf(false) }
    var reviewEditMode by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showCameraPreview = true
    }

    // Zero-permission Photo Picker for multiple JPG/PNG gallery images
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        uris.forEach { uri ->
            capturedPages.add(ScanMediaPage.ImageUri(uri, "Gallery ${capturedPages.size + 1}"))
        }
    }

    // Storage Access Framework document picker for PDF & images
    val pdfAndDocPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.contains("pdf", ignoreCase = true)) {
                capturedPages.add(ScanMediaPage.PdfUri(uri, "PDF ${capturedPages.size + 1}"))
            } else {
                capturedPages.add(ScanMediaPage.ImageUri(uri, "File ${capturedPages.size + 1}"))
            }
        }
    }

    val isReview = scannerState is ScannerUiState.Review && !showCameraPreview

    Scaffold(
        containerColor = if (isReview) MdCoolMistBg else MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                ),
                title = {
                    if (isReview) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.md_logo),
                                contentDescription = "MD Business Manager",
                                modifier = Modifier.height(22.dp).width(32.dp),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = strings.reviewScanTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MdDeepHeroNavy
                            )
                        }
                    } else {
                        Text(strings.aiScanBill)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (showCameraPreview) showCameraPreview = false
                        else if (scannerState is ScannerUiState.Review) onResetScanner()
                        else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MdDeepHeroNavy)
                    }
                },
                actions = {
                    if (isReview) {
                        IconButton(onClick = onResetScanner) {
                            Icon(Icons.Default.Crop, contentDescription = "Rescan Bill", tint = MdNavy)
                        }
                        Box {
                            IconButton(onClick = { reviewMenuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Review Options", tint = MdNavy)
                            }
                            DropdownMenu(
                                expanded = reviewMenuExpanded,
                                onDismissRequest = { reviewMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (reviewEditMode) "Done Editing" else "Edit All Fields") },
                                    onClick = {
                                        reviewMenuExpanded = false
                                        reviewEditMode = !reviewEditMode
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        val isGst = (scannerState as? ScannerUiState.Review)?.draft?.isGstBill == true
                                        Text(if (isGst) "Switch to Non-GST" else "Switch to GST Bill")
                                    },
                                    onClick = {
                                        reviewMenuExpanded = false
                                        onUpdateDraft { recalculateDraft(it.copy(isGstBill = !it.isGstBill)) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rescan / Discard", color = MdCrimson) },
                                    onClick = {
                                        reviewMenuExpanded = false
                                        onResetScanner()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (showCameraPreview) {
            MultiPageCameraCaptureView(
                modifier = Modifier.fillMaxSize().padding(padding),
                capturedCount = capturedPages.size,
                onImageCaptured = { uri ->
                    capturedPages.add(ScanMediaPage.ImageUri(uri, "Page ${capturedPages.size + 1}"))
                },
                onDone = { showCameraPreview = false }
            )
            return@Scaffold
        }

        when (scannerState) {
            is ScannerUiState.Idle, is ScannerUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (language == AppLanguage.HI) "बिल का प्रकार चुनें" else "1. Select Invoice Type",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = invoiceType == InvoiceType.PURCHASE,
                                    onClick = { invoiceType = InvoiceType.PURCHASE },
                                    label = { Text(if (language == AppLanguage.HI) "खरीद बिल (Purchase)" else "Purchase Bill") },
                                    modifier = Modifier.testTag("scanner_mode_purchase")
                                )
                                FilterChip(
                                    selected = invoiceType == InvoiceType.SALE,
                                    onClick = { invoiceType = InvoiceType.SALE },
                                    label = { Text(if (language == AppLanguage.HI) "बिक्री बिल (Sale)" else "Sale Bill") },
                                    modifier = Modifier.testTag("scanner_mode_sale")
                                )
                            }
                            Text(
                                text = if (invoiceType == InvoiceType.SALE) {
                                    "Matches against Customer List & deducts stock upon your confirmation."
                                } else {
                                    "Matches against Seller/Supplier List & adds stock upon your confirmation."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = if (language == AppLanguage.HI) "बिल की फोटो या PDF अपलोड करें" else "2. Capture or Upload Bill Pages",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) showCameraPreview = true
                                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    modifier = Modifier.weight(1f).testTag("scanner_camera_button")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.scanCamera)
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("scanner_gallery_button")
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.pickGallery)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    pdfAndDocPickerLauncher.launch(arrayOf("application/pdf", "image/*"))
                                },
                                modifier = Modifier.fillMaxWidth().testTag("scanner_pdf_button")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${strings.pickPdf} / Multi-Page File")
                            }
                        }
                    }

                    if (capturedPages.isNotEmpty()) {
                        Text("Selected Pages (${capturedPages.size})", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(capturedPages) { idx, page ->
                                Box(modifier = Modifier.size(110.dp)) {
                                    Card(modifier = Modifier.fillMaxSize()) {
                                        when (page) {
                                            is ScanMediaPage.ImageUri -> {
                                                AsyncImage(
                                                    model = page.uri,
                                                    contentDescription = page.label,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            is ScanMediaPage.PdfUri -> {
                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(Icons.Default.PictureAsPdf, contentDescription = "PDF", tint = MdCrimson, modifier = Modifier.size(34.dp))
                                                        Text(page.label, style = MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { capturedPages.removeAt(idx) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.Black.copy(alpha = 0.6f))
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove Page", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (scannerState is ScannerUiState.Error) {
                        Surface(color = MdCrimsonBg, shape = MaterialTheme.shapes.small) {
                            Text(scannerState.message, color = MdCrimson, modifier = Modifier.padding(12.dp))
                        }
                    }

                    Button(
                        onClick = { onExtract(capturedPages.toList(), invoiceType) },
                        enabled = capturedPages.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("extract_bill_ai_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.extractWithAi, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            is ScannerUiState.Extracting -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = MdRoyalBlue)
                        Text(
                            text = if (language == AppLanguage.HI) "तेज़ AI बिल स्कैन हो रहा है..." else "Fast AI is scanning bill items, GST & totals...",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (language == AppLanguage.HI) "जोड़ने से पहले पूरा पुष्टि विवरण दिखाया जाएगा।" else "Confirmation details will appear before adding to your books.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is ScannerUiState.Review -> {
                ScannerReviewScreen(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    language = language,
                    draft = scannerState.draft,
                    capturedPages = capturedPages.toList(),
                    parties = parties.filter {
                        it.partyType == if (scannerState.draft.invoiceType == InvoiceType.SALE) PartyType.CUSTOMER.value else PartyType.SUPPLIER.value
                    },
                    products = products,
                    bankAccounts = bankAccounts,
                    isBusy = isBusy,
                    isEditingAll = reviewEditMode,
                    onToggleEditingAll = { reviewEditMode = !reviewEditMode },
                    confirmLabel = strings.confirmAndSave,
                    onUpdateDraft = onUpdateDraft,
                    onConfirmSave = onConfirmSave
                )
            }
        }
    }
}

@Composable
private fun MultiPageCameraCaptureView(
    modifier: Modifier = Modifier,
    capturedCount: Int,
    onImageCaptured: (Uri) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var isCapturing by remember { mutableStateOf(false) }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener({
                    try {
                        val cameraProvider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture
                        )
                    } catch (e: Exception) {
                        Log.e("CameraScan", "Camera bind failed", e)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pages: $capturedCount", color = Color.White, style = MaterialTheme.typography.titleSmall)
            Button(
                onClick = {
                    if (isCapturing) return@Button
                    isCapturing = true
                    val outFile = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                    imageCapture.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                isCapturing = false
                                onImageCaptured(Uri.fromFile(outFile))
                            }

                            override fun onError(exception: ImageCaptureException) {
                                isCapturing = false
                                Log.e("CameraScan", "Capture failed", exception)
                            }
                        }
                    )
                },
                enabled = !isCapturing
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Capture Page")
            }
            OutlinedButton(onClick = onDone) {
                Text("Done", color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerReviewScreen(
    modifier: Modifier,
    language: AppLanguage,
    draft: ScannedInvoiceDraft,
    capturedPages: List<ScanMediaPage>,
    parties: List<Party>,
    products: List<Product>,
    bankAccounts: List<BankAccount>,
    isBusy: Boolean,
    isEditingAll: Boolean,
    onToggleEditingAll: () -> Unit,
    confirmLabel: String,
    onUpdateDraft: ((ScannedInvoiceDraft) -> ScannedInvoiceDraft) -> Unit,
    onConfirmSave: (ScannedInvoiceDraft, PaymentMode, String) -> Unit
) {
    var paymentMode by remember { mutableStateOf(if (draft.paidAmount > 0.0) PaymentMode.CASH else PaymentMode.CREDIT) }
    var selectedBankId by remember(bankAccounts) { mutableStateOf(bankAccounts.firstOrNull()?.id.orEmpty()) }
    var partyMenuExpanded by remember { mutableStateOf(false) }
    var selectedPageIdx by remember { mutableIntStateOf(0) }
    var showPartyHeaderEditor by remember { mutableStateOf(false) }
    var expandedLineIdx by remember { mutableIntStateOf(-1) }
    var showPaymentEditor by remember { mutableStateOf(false) }
    var showScanDatePicker by remember { mutableStateOf(false) }

    val editHeaderVisible = isEditingAll || showPartyHeaderEditor

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Section: "Purchase Invoice" / "Sale Invoice" + Confirmation Details summary
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (draft.invoiceType == InvoiceType.PURCHASE) {
                            if (language == AppLanguage.HI) "खरीद चालान (Purchase Invoice)" else "Purchase Invoice"
                        } else {
                            if (language == AppLanguage.HI) "बिक्री चालान (Sale Invoice)" else "Sale Invoice"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MdDeepHeroNavy
                    )
                    if (draft.scanDurationMs > 0L) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MdEmeraldBg,
                            border = BorderStroke(1.dp, MdEmerald.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = String.format(Locale.ENGLISH, "⚡ %.1fs", draft.scanDurationMs / 1000.0),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MdEmerald,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = stringsFor(language).reviewBeforeSave,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Confirmation Details Card before adding
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MdRoyalBlue.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scan_confirmation_details_card")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (language == AppLanguage.HI) "पुष्टि विवरण (Confirmation Details)" else "Confirmation Details",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MdDeepHeroNavy
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MdRoyalBlue.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = if (draft.invoiceType == InvoiceType.SALE) "Sales Bill" else "Purchase Bill",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MdRoyalBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MdTileBorder)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Invoice #", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(draft.invoiceNumber.ifBlank { "Auto" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MdDeepHeroNavy)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                draft.invoiceDateText.ifBlank { FormatUtils.formatDate(draft.invoiceDateEpoch) },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MdDeepHeroNavy
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Bill Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.formatInr(draft.grandTotal), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MdRoyalBlue)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${draft.items.size} item(s) • ${if (draft.isGstBill) "GST Bill" else "Non-GST"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Paid: ${FormatUtils.formatInr(draft.paidAmount)} • Due: ${FormatUtils.formatInr(draft.remainingAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MdDeepHeroNavy
                        )
                    }
                }
            }

            // Multi-Page Scanned Previews matching "Page 1 of 2 / Page 2 of 2"
            if (capturedPages.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(capturedPages) { idx, page ->
                        val isSelected = idx == selectedPageIdx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(156.dp)
                                .clickable { selectedPageIdx = idx }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MdRoyalBlue else MdTileBorder
                                ),
                                color = Color(0xFFFFF7ED),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            ) {
                                when (page) {
                                    is ScanMediaPage.ImageUri -> AsyncImage(
                                        model = page.uri,
                                        contentDescription = "Page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    is ScanMediaPage.PdfUri -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = "PDF", tint = MdCrimson, modifier = Modifier.size(34.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(MdRoyalBlue),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    }
                                }
                                Text(
                                    text = "Page ${idx + 1} of ${capturedPages.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) MdDeepHeroNavy else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Matched Party Row matching "Matched: Shree Textiles + Mobile: ..."
            Surface(
                onClick = { showPartyHeaderEditor = !showPartyHeaderEditor },
                shape = RoundedCornerShape(14.dp),
                color = if (draft.matchedPartyId != null) MdEmeraldBg.copy(alpha = 0.55f) else MdAmberBg.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, if (draft.matchedPartyId != null) MdEmerald.copy(alpha = 0.25f) else MdAmber.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = if (draft.matchedPartyId != null) MdEmerald else MdAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                if (draft.matchedPartyId != null) Icons.Default.CheckCircle else Icons.Default.Add,
                                contentDescription = null,
                                tint = if (draft.matchedPartyId != null) MdEmerald else MdAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (draft.matchedPartyId != null) {
                                    "Matched: ${draft.partyName}"
                                } else {
                                    "New ${if (draft.invoiceType == InvoiceType.SALE) "Customer" else "Supplier"}: ${draft.partyName.ifBlank { "Tap to set" }}"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (draft.matchedPartyId != null) Color(0xFF14532D) else Color(0xFF78350F),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val meta = buildString {
                            if (draft.partyMobile.isNotBlank()) append("Mobile: ${draft.partyMobile}")
                            if (draft.invoiceNumber.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append("#${draft.invoiceNumber}")
                            }
                        }
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit Party & Invoice Info",
                        tint = MdNavy,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Duplicate Invoice Warning Strip
            if (draft.isDuplicateInvoice) {
                Surface(
                    onClick = { showPartyHeaderEditor = true },
                    color = MdAmberBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MdAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MdAmber, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Possible duplicate: ${draft.invoiceNumber} (Tap to edit number)",
                            color = Color(0xFF9A3412),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            if (draft.confidenceNote.isNotBlank()) {
                Text(
                    text = "AI Note: ${draft.confidenceNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Expandable Party + Invoice Header Editor
            AnimatedVisibility(visible = editHeaderVisible) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MdTileBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = draft.invoiceNumber,
                                onValueChange = { v -> onUpdateDraft { it.copy(invoiceNumber = v, isDuplicateInvoice = false) } },
                                label = { Text("Invoice #") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = draft.invoiceDateText.ifBlank { FormatUtils.formatDate(draft.invoiceDateEpoch) },
                                onValueChange = { v -> onUpdateDraft { it.copy(invoiceDateText = v) } },
                                label = { Text("Date") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showScanDatePicker = true },
                                        modifier = Modifier.testTag("scan_invoice_date_picker_btn")
                                    ) {
                                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Invoice Date")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                        ExposedDropdownMenuBox(
                            expanded = partyMenuExpanded,
                            onExpandedChange = { partyMenuExpanded = !partyMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = draft.partyName,
                                onValueChange = { v -> onUpdateDraft { it.copy(partyName = v, matchedPartyId = null) } },
                                label = { Text(if (draft.invoiceType == InvoiceType.SALE) "Customer Name" else "Supplier Name") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyMenuExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
                            )
                            ExposedDropdownMenu(expanded = partyMenuExpanded, onDismissRequest = { partyMenuExpanded = false }) {
                                parties.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text("${p.name} (${p.mobile})") },
                                        onClick = {
                                            onUpdateDraft {
                                                it.copy(
                                                    matchedPartyId = p.id,
                                                    partyName = p.name,
                                                    partyMobile = p.mobile,
                                                    partyGstin = p.gstin
                                                )
                                            }
                                            partyMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = draft.partyMobile,
                                onValueChange = { v -> onUpdateDraft { it.copy(partyMobile = v) } },
                                label = { Text("Mobile") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = draft.isGstBill,
                                    onCheckedChange = { gst -> onUpdateDraft { recalculateDraft(it.copy(isGstBill = gst)) } }
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (draft.isGstBill) "GST" else "Without GST",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Line Items Table Header + Card matching the design
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MdTileBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Line Items (${draft.items.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MdDeepHeroNavy
                        )
                        TextButton(
                            onClick = {
                                onUpdateDraft {
                                    val next = it.items + ScannedLineItem(
                                        localId = UUID.randomUUID().toString(),
                                        productName = "New Item",
                                        gstPercent = if (it.isGstBill) 12.0 else 0.0
                                    )
                                    expandedLineIdx = next.lastIndex
                                    recalculateDraft(it.copy(items = next))
                                }
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("+ Add item", color = MdRoyalBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Column Header Row: Product | Code | Qty | Rate | GST
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Product", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(2.0f))
                        Text("Code", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f))
                        Text("Qty", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.0f))
                        Text("Rate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.0f), textAlign = TextAlign.Center)
                        Text("GST", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                    }

                    HorizontalDivider(color = MdTileBorder)

                    draft.items.forEachIndexed { idx, item ->
                        val rowExpanded = isEditingAll || expandedLineIdx == idx
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        expandedLineIdx = if (expandedLineIdx == idx) -1 else idx
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(2.0f).padding(end = 4.dp)) {
                                    Text(
                                        text = item.productName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MdDeepHeroNavy,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (item.matchedProductId != null) "In Stock" else "New Item",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = if (item.matchedProductId != null) MdEmerald else MdAmber
                                    )
                                }
                                Text(
                                    text = item.productCode.ifBlank { "-" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FormatUtils.formatQty(item.quantity)} ${item.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MdDeepHeroNavy,
                                    modifier = Modifier.weight(1.0f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier.weight(1.0f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = MdRateHighlight,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = FormatUtils.formatInr(item.rate),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MdDeepHeroNavy,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.weight(0.9f),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.gstPercent.toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MdDeepHeroNavy
                                    )
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Edit Line",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = rowExpanded) {
                                Surface(
                                    color = MdTileBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = item.productName,
                                                onValueChange = { v ->
                                                    onUpdateDraft { d ->
                                                        val next = d.items.toMutableList()
                                                        next[idx] = item.copy(
                                                            productName = v,
                                                            matchedProductId = products.firstOrNull { it.name.equals(v, true) }?.id
                                                        )
                                                        recalculateDraft(d.copy(items = next))
                                                    }
                                                },
                                                label = { Text("Product Name") },
                                                modifier = Modifier.weight(1f),
                                                singleLine = true
                                            )
                                            IconButton(onClick = {
                                                onUpdateDraft { d ->
                                                    recalculateDraft(d.copy(items = d.items.filterIndexed { i, _ -> i != idx }))
                                                }
                                                expandedLineIdx = -1
                                            }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete Line", tint = MdCrimson)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedTextField(
                                                value = item.productCode,
                                                onValueChange = { v ->
                                                    onUpdateDraft { d ->
                                                        val next = d.items.toMutableList()
                                                        next[idx] = item.copy(productCode = v)
                                                        recalculateDraft(d.copy(items = next))
                                                    }
                                                },
                                                label = { Text("Code") },
                                                modifier = Modifier.weight(1f),
                                                singleLine = true
                                            )
                                            OutlinedTextField(
                                                value = FormatUtils.formatQty(item.quantity),
                                                onValueChange = { v ->
                                                    val q = v.toDoubleOrNull() ?: 0.0
                                                    onUpdateDraft { d ->
                                                        val next = d.items.toMutableList()
                                                        next[idx] = item.copy(quantity = q)
                                                        recalculateDraft(d.copy(items = next))
                                                    }
                                                },
                                                label = { Text("Qty") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(0.9f),
                                                singleLine = true
                                            )
                                            OutlinedTextField(
                                                value = item.rate.toString(),
                                                onValueChange = { v ->
                                                    val r = v.toDoubleOrNull() ?: 0.0
                                                    onUpdateDraft { d ->
                                                        val next = d.items.toMutableList()
                                                        next[idx] = item.copy(rate = r)
                                                        recalculateDraft(d.copy(items = next))
                                                    }
                                                },
                                                label = { Text("Rate ₹") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(1.1f),
                                                singleLine = true
                                            )
                                            OutlinedTextField(
                                                value = item.gstPercent.toString(),
                                                onValueChange = { v ->
                                                    val g = v.toDoubleOrNull() ?: 0.0
                                                    onUpdateDraft { d ->
                                                        val next = d.items.toMutableList()
                                                        next[idx] = item.copy(gstPercent = g)
                                                        recalculateDraft(d.copy(items = next))
                                                    }
                                                },
                                                label = { Text("GST%") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(0.9f),
                                                singleLine = true
                                            )
                                        }
                                    }
                                }
                            }

                            if (idx < draft.items.lastIndex) {
                                HorizontalDivider(color = MdTileBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }

            // Summary Totals Card matching Subtotal / GST / Grand Total / Paid / Remaining
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MdTileBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MdTileBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Calculate,
                                contentDescription = null,
                                tint = MdRoyalBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SummaryAmountRow("Subtotal", FormatUtils.formatInr(draft.subtotal), MdDeepHeroNavy)
                            if (draft.totalDiscount > 0.0) {
                                SummaryAmountRow("Discount", "-${FormatUtils.formatInr(draft.totalDiscount)}", MdAmber)
                            }
                            SummaryAmountRow(
                                label = if (draft.isGstBill) "GST" else "Non-GST",
                                value = FormatUtils.formatInr(draft.totalGst),
                                valueColor = MdDeepHeroNavy
                            )
                            HorizontalDivider(color = MdTileBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Grand Total",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MdDeepHeroNavy
                                )
                                Text(
                                    text = FormatUtils.formatInr(draft.grandTotal),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MdDeepHeroNavy
                                )
                            }
                            SummaryAmountRow(
                                label = "Paid (${paymentMode.name})",
                                value = FormatUtils.formatInr(draft.paidAmount),
                                valueColor = MdEmerald,
                                onClick = { showPaymentEditor = !showPaymentEditor }
                            )
                            SummaryAmountRow(
                                label = "Remaining",
                                value = FormatUtils.formatInr(draft.remainingAmount),
                                valueColor = MdCrimson
                            )
                        }
                    }

                    AnimatedVisibility(visible = isEditingAll || showPaymentEditor) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = MdTileBorder)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PaymentMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = paymentMode == mode,
                                        onClick = {
                                            paymentMode = mode
                                            if (mode == PaymentMode.CREDIT) {
                                                onUpdateDraft { it.copy(paidAmount = 0.0, remainingAmount = it.grandTotal) }
                                            }
                                        },
                                        label = { Text(mode.name) }
                                    )
                                }
                            }
                            if (paymentMode == PaymentMode.BANK && bankAccounts.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    bankAccounts.forEach { b ->
                                        FilterChip(
                                            selected = selectedBankId == b.id,
                                            onClick = { selectedBankId = b.id },
                                            label = { Text(b.bankName) }
                                        )
                                    }
                                }
                            }
                            if (paymentMode != PaymentMode.CREDIT) {
                                OutlinedTextField(
                                    value = draft.paidAmount.toString(),
                                    onValueChange = { v ->
                                        val p = (v.toDoubleOrNull() ?: 0.0).coerceIn(0.0, draft.grandTotal)
                                        onUpdateDraft {
                                            it.copy(paidAmount = p, remainingAmount = AccountingCalculator.round2(it.grandTotal - p))
                                        }
                                    },
                                    label = { Text("Paid Amount (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sticky Pill Action Bar matching "Edit" | "✓ Confirm & Save"
        Surface(
            color = Color.White,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MdTileBorder),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleEditingAll,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MdTileBorder)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp), tint = MdDeepHeroNavy)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isEditingAll) "Done" else "Edit",
                        color = MdDeepHeroNavy,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = { onConfirmSave(draft, paymentMode, selectedBankId) },
                    enabled = !isBusy && draft.items.isNotEmpty() && !draft.isDuplicateInvoice,
                    modifier = Modifier
                        .weight(1.7f)
                        .height(48.dp)
                        .testTag("confirm_save_scan_button"),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MdRoyalBlue)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(confirmLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showScanDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = FormatUtils.localEpochToUtcDateMillis(draft.invoiceDateEpoch)
        )
        DatePickerDialog(
            onDismissRequest = { showScanDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            val localEpoch = FormatUtils.utcDateMillisToLocalMidday(picked)
                            onUpdateDraft {
                                it.copy(
                                    invoiceDateEpoch = localEpoch,
                                    invoiceDateText = FormatUtils.formatDate(localEpoch)
                                )
                            }
                        }
                        showScanDatePicker = false
                    },
                    modifier = Modifier.testTag("confirm_scan_date_btn")
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showScanDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SummaryAmountRow(
    label: String,
    value: String,
    valueColor: Color,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}

private fun recalculateDraft(draft: ScannedInvoiceDraft): ScannedInvoiceDraft {
    val updatedItems = draft.items.map { item ->
        val comp = AccountingCalculator.computeLineItem(
            productId = item.matchedProductId ?: "",
            productCode = item.productCode,
            productName = item.productName,
            unit = item.unit,
            quantity = item.quantity,
            rate = item.rate,
            discountAmount = item.discountAmount,
            gstPercent = item.gstPercent,
            isGstBill = draft.isGstBill,
            costAtSale = item.rate
        )
        item.copy(gstAmount = comp.gstAmount, lineTotal = comp.lineTotal)
    }
    val sub = AccountingCalculator.round2(updatedItems.sumOf { it.quantity * it.rate })
    val disc = AccountingCalculator.round2(updatedItems.sumOf { it.discountAmount })
    val gst = AccountingCalculator.round2(updatedItems.sumOf { it.gstAmount })
    val grand = AccountingCalculator.round2(updatedItems.sumOf { it.lineTotal })
    val paid = draft.paidAmount.coerceIn(0.0, grand)
    return draft.copy(
        items = updatedItems,
        subtotal = sub,
        totalDiscount = disc,
        totalGst = gst,
        grandTotal = grand,
        paidAmount = paid,
        remainingAmount = AccountingCalculator.round2(grand - paid)
    )
}
