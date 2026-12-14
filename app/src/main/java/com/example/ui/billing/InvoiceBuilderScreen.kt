package com.example.ui.billing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.domain.AccountingCalculator
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCrimsonBg
import com.example.ui.theme.MdDeepHeroNavy
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.ui.theme.MdRoyalBlue
import com.example.ui.theme.MdViolet
import com.example.utils.FormatUtils
import com.example.utils.InvoicePdfExporter
import com.example.utils.PdfPaperFormat
import java.util.UUID

private data class DraftBillLine(
    val uid: String = UUID.randomUUID().toString(),
    val product: Product,
    val quantityText: String = "1",
    val rateText: String,
    val discountText: String = "0",
    val gstText: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceBuilderScreen(
    language: AppLanguage,
    invoiceType: InvoiceType,
    activeBusiness: Business?,
    parties: List<Party>, // strictly pre-filtered: Customers for SALE, Suppliers for PURCHASE
    products: List<Product>,
    bankAccounts: List<BankAccount>,
    isBusy: Boolean,
    editingInvoice: Invoice? = null,
    onBack: () -> Unit,
    onOpenScanner: () -> Unit,
    onQuickAddParty: (Party, (String) -> Unit) -> Unit,
    onQuickAddProduct: (Product, (String) -> Unit) -> Unit,
    onSaveInvoice: (
        invoiceNumber: String,
        dateEpoch: Long,
        partyId: String,
        isGstBill: Boolean,
        isInterState: Boolean,
        items: List<InvoiceLineItem>,
        paidAmount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        notes: String
    ) -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = stringsFor(language)
    val editKey = editingInvoice?.id

    val defaultNum = remember(invoiceType, activeBusiness) {
        if (invoiceType == InvoiceType.SALE) {
            val prefix = activeBusiness?.saleInvoicePrefix?.ifBlank { "INV-" } ?: "INV-"
            "$prefix${1000 + (activeBusiness?.saleInvoiceCounter ?: 1L)}"
        } else {
            val prefix = activeBusiness?.purchaseInvoicePrefix?.ifBlank { "PUR-" } ?: "PUR-"
            "$prefix${1000 + (activeBusiness?.purchaseInvoiceCounter ?: 1L)}"
        }
    }

    var invoiceNumber by remember(editKey, defaultNum) { mutableStateOf(editingInvoice?.invoiceNumber ?: defaultNum) }
    var invoiceDateEpoch by remember(editKey) {
        mutableStateOf(editingInvoice?.invoiceDateEpoch?.takeIf { it > 0L } ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedPartyId by remember(editKey) { mutableStateOf(editingInvoice?.partyId.orEmpty()) }
    var isGstBill by remember(editKey, activeBusiness?.id, activeBusiness?.defaultGstBill) {
        mutableStateOf(editingInvoice?.isGstBill ?: (activeBusiness?.defaultGstBill ?: true))
    }
    var isInterState by remember(editKey, activeBusiness?.id, activeBusiness?.defaultInterState) {
        mutableStateOf(editingInvoice?.isInterState ?: (activeBusiness?.defaultInterState ?: false))
    }
    var paymentMode by remember(editKey) {
        mutableStateOf(editingInvoice?.let { PaymentMode.fromValue(it.paymentMode) } ?: PaymentMode.CASH)
    }
    var selectedBankId by remember(editKey, bankAccounts) {
        mutableStateOf(editingInvoice?.bankAccountId?.takeIf { it.isNotBlank() } ?: bankAccounts.firstOrNull()?.id.orEmpty())
    }
    var paidAmountText by remember(editKey) {
        mutableStateOf(editingInvoice?.let { if (it.paidAmount > 0.0) it.paidAmount.toString() else "0" } ?: "")
    }
    var notes by remember(editKey, activeBusiness?.id, activeBusiness?.defaultInvoiceTerms) {
        mutableStateOf(editingInvoice?.notes ?: activeBusiness?.defaultInvoiceTerms.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val originalQtyByProduct = remember(editKey) {
        editingInvoice?.items
            ?.groupBy { it.productId }
            ?.mapValues { entry -> entry.value.sumOf { it.quantity } }
            ?: emptyMap()
    }

    val lines = remember(editKey) {
        mutableStateListOf<DraftBillLine>().apply {
            editingInvoice?.items?.forEach { item ->
                val matchedProd = products.firstOrNull { it.id == item.productId }
                    ?: Product(
                        id = item.productId,
                        code = item.productCode,
                        name = item.productName,
                        unit = item.unit.ifBlank { "Pcs" },
                        purchasePrice = item.rate,
                        avgCostPrice = item.costAtSale,
                        salePrice = item.rate,
                        gstPercent = item.gstPercent,
                        currentStock = 0.0
                    )
                add(
                    DraftBillLine(
                        product = matchedProd,
                        quantityText = FormatUtils.formatQty(item.quantity),
                        rateText = item.rate.toString(),
                        discountText = item.discountAmount.toString(),
                        gstText = item.gstPercent.toString()
                    )
                )
            }
        }
    }
    var showProductPicker by remember { mutableStateOf(false) }
    var showQuickPartyDialog by remember { mutableStateOf(false) }
    var showQuickProductDialog by remember { mutableStateOf(false) }
    var showBillPreview by remember { mutableStateOf(false) }
    var partyExpanded by remember { mutableStateOf(false) }

    val selectedParty = parties.firstOrNull { it.id == selectedPartyId }

    val computedItems = lines.map { line ->
        val qty = line.quantityText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val rate = line.rateText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val disc = line.discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val gst = line.gstText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        AccountingCalculator.computeLineItem(
            productId = line.product.id,
            productCode = line.product.code,
            productName = line.product.name,
            unit = line.product.unit,
            quantity = qty,
            rate = rate,
            discountAmount = disc,
            gstPercent = gst,
            isGstBill = isGstBill,
            costAtSale = line.product.avgCostPrice
        )
    }

    val subtotal = AccountingCalculator.round2(computedItems.sumOf { it.quantity * it.rate })
    val totalDiscount = AccountingCalculator.round2(computedItems.sumOf { it.discountAmount })
    val totalGst = AccountingCalculator.round2(computedItems.sumOf { it.gstAmount })
    val grandTotal = AccountingCalculator.round2(computedItems.sumOf { it.lineTotal })
    val paidVal = if (paymentMode == PaymentMode.CREDIT) 0.0
    else (paidAmountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grandTotal)
    val remaining = AccountingCalculator.round2((grandTotal - paidVal).coerceAtLeast(0.0))

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val headerText = if (editingInvoice != null) {
                        if (invoiceType == InvoiceType.SALE) {
                            if (language == AppLanguage.HI) "बिक्री बिल संपादित करें" else "Edit Sale Invoice"
                        } else {
                            if (language == AppLanguage.HI) "खरीद बिल संपादित करें" else "Edit Purchase Invoice"
                        }
                    } else {
                        if (invoiceType == InvoiceType.SALE) strings.saleInvoiceTitle else strings.purchaseInvoiceTitle
                    }
                    Text(headerText)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (editingInvoice == null) {
                        TextButton(
                            onClick = onOpenScanner,
                            modifier = Modifier.testTag("invoice_top_ai_scan_button")
                        ) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.aiScanBill)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (editingInvoice == null) {
                // Prominent AI Scan Bill Option for both Sales Bill & Purchase Bill
            Surface(
                onClick = onOpenScanner,
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MdRoyalBlue.copy(alpha = 0.25f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invoice_ai_scan_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFFEEF2FF), Color(0xFFF5F3FF), Color.White)
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MdViolet.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MdViolet,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (invoiceType == InvoiceType.SALE) {
                                if (language == AppLanguage.HI) "AI से बिक्री बिल स्कैन करें" else "AI Scan Sales Bill"
                            } else {
                                if (language == AppLanguage.HI) "AI से खरीद बिल स्कैन करें" else "AI Scan Purchase Bill"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MdDeepHeroNavy
                        )
                        Text(
                            text = if (language == AppLanguage.HI) {
                                "कैमरा, फोटो या PDF से तेज़ स्कैन — जोड़ने से पहले पुष्टि विवरण देखें"
                            } else {
                                "Fast scan from camera, photo or PDF — review confirmation details before adding"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MdRoyalBlue
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = strings.aiScanBill,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }
            }

            // Invoice Header
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = invoiceNumber,
                            onValueChange = { invoiceNumber = it },
                            label = { Text(strings.invoiceNumber) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("invoice_number_input")
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = FormatUtils.formatDate(invoiceDateEpoch),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(if (language == AppLanguage.HI) "दिनांक" else "Date") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showDatePicker = true },
                                        modifier = Modifier.testTag("invoice_date_picker_btn")
                                    ) {
                                        Icon(Icons.Default.CalendarToday, contentDescription = "Change Invoice Date")
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("invoice_date_field")
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { showDatePicker = true }
                            )
                        }
                    }

                    // Strict Customer/Supplier Selector
                    ExposedDropdownMenuBox(
                        expanded = partyExpanded,
                        onExpandedChange = { partyExpanded = !partyExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedParty?.let { "${it.name} (${it.mobile.ifBlank { it.partyCode }})" } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = {
                                Text(if (invoiceType == InvoiceType.SALE) strings.selectCustomer else strings.selectSupplier)
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("invoice_party_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = partyExpanded,
                            onDismissRequest = { partyExpanded = false }
                        ) {
                            parties.forEach { party ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(party.name, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${party.mobile} • Bal: ${FormatUtils.formatInr(party.currentBalance)}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedPartyId = party.id
                                        partyExpanded = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("+ ${strings.addNewParty}", color = MaterialTheme.colorScheme.secondary) },
                                onClick = {
                                    partyExpanded = false
                                    showQuickPartyDialog = true
                                }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (language == AppLanguage.HI) "बिल प्रकार चुनें (GST / बिना GST)" else "Bill Tax Type",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = isGstBill,
                                onClick = { isGstBill = true },
                                label = { Text(if (language == AppLanguage.HI) "GST बिल" else strings.gstBill) },
                                modifier = Modifier.weight(1f).testTag("bill_mode_gst")
                            )
                            FilterChip(
                                selected = !isGstBill,
                                onClick = { isGstBill = false },
                                label = { Text(if (language == AppLanguage.HI) "बिना GST" else strings.nonGstBill) },
                                modifier = Modifier.weight(1f).testTag("bill_mode_without_gst")
                            )
                        }
                        if (isGstBill) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !isInterState,
                                    onClick = { isInterState = false },
                                    label = { Text("CGST + SGST") }
                                )
                                FilterChip(
                                    selected = isInterState,
                                    onClick = { isInterState = true },
                                    label = { Text("IGST") }
                                )
                            }
                        }
                    }
                }
            }

            // Line Items
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (language == AppLanguage.HI) "उत्पाद विवरण (${lines.size})" else "Products (${lines.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showQuickProductDialog = true }) {
                        Text(if (language == AppLanguage.HI) "+ नया उत्पाद" else "+ New Item")
                    }
                    Button(
                        onClick = { showProductPicker = true },
                        modifier = Modifier.testTag("add_bill_item_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addItem)
                    }
                }
            }

            if (lines.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = if (language == AppLanguage.HI) "बिल में उत्पाद जोड़ने के लिए ऊपर '+ Add Product' दबाएं" else "Tap '+ Add Product' to add items to this invoice.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                lines.forEachIndexed { idx, line ->
                    val comp = computedItems[idx]
                    val liveProd = products.firstOrNull { it.id == line.product.id } ?: line.product
                    val maxAllowedStock = liveProd.currentStock +
                        (if (editingInvoice != null && invoiceType == InvoiceType.SALE) (originalQtyByProduct[line.product.id] ?: 0.0) else 0.0)
                    val totalReqForProd = lines.filter { it.product.id == line.product.id }
                        .sumOf { it.quantityText.toDoubleOrNull() ?: 0.0 }
                    val stockExceeded = invoiceType == InvoiceType.SALE && totalReqForProd > maxAllowedStock + 1e-6
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.product.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Stock: ${FormatUtils.formatQty(maxAllowedStock)} ${line.product.unit} • ${line.product.code}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (stockExceeded) MdCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { lines.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove Item", tint = MdCrimson)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = line.quantityText,
                                    onValueChange = { lines[idx] = line.copy(quantityText = it) },
                                    label = { Text("Qty (${line.product.unit})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    isError = stockExceeded,
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = line.rateText,
                                    onValueChange = { lines[idx] = line.copy(rateText = it) },
                                    label = { Text("Rate (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = line.discountText,
                                    onValueChange = { lines[idx] = line.copy(discountText = it) },
                                    label = { Text("Disc (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isGstBill) {
                                    OutlinedTextField(
                                        value = line.gstText,
                                        onValueChange = { lines[idx] = line.copy(gstText = it) },
                                        label = { Text("GST %") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text("Line Total", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        FormatUtils.formatInr(comp.lineTotal),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (stockExceeded) {
                                val liveProdErr = products.firstOrNull { it.id == line.product.id } ?: line.product
                                val maxAvail = liveProdErr.currentStock +
                                    (if (editingInvoice != null && invoiceType == InvoiceType.SALE) (originalQtyByProduct[line.product.id] ?: 0.0) else 0.0)
                                Text(
                                    text = "Insufficient stock! Available: ${FormatUtils.formatQty(maxAvail)}",
                                    color = MdCrimson,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            // Payment & Totals Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FormatUtils.formatInr(subtotal))
                    }
                    if (totalDiscount > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Discount", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("-${FormatUtils.formatInr(totalDiscount)}")
                        }
                    }
                    if (isGstBill) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isInterState) "IGST" else "CGST + SGST", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.formatInr(totalGst))
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Grand Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            FormatUtils.formatInr(grandTotal),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text("Payment Mode", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaymentMode.entries.forEach { mode ->
                            FilterChip(
                                selected = paymentMode == mode,
                                onClick = {
                                    paymentMode = mode
                                    if (mode != PaymentMode.CREDIT && paidAmountText.isBlank()) {
                                        paidAmountText = grandTotal.toString()
                                    }
                                },
                                label = { Text(mode.name) }
                            )
                        }
                    }

                    if (paymentMode == PaymentMode.BANK && bankAccounts.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            bankAccounts.forEach { bank ->
                                FilterChip(
                                    selected = selectedBankId == bank.id,
                                    onClick = { selectedBankId = bank.id },
                                    label = { Text(bank.bankName) }
                                )
                            }
                        }
                    }

                    if (paymentMode != PaymentMode.CREDIT) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = paidAmountText,
                                onValueChange = { paidAmountText = it },
                                label = { Text(strings.paidAmount) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("invoice_paid_input")
                            )
                            TextButton(onClick = { paidAmountText = grandTotal.toString() }) {
                                Text("Full Paid")
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.remainingBalance, fontWeight = FontWeight.Medium)
                        Text(
                            FormatUtils.formatInr(remaining),
                            color = if (remaining > 0) MdCrimson else MdEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (validationError != null) {
                Surface(color = MdCrimsonBg, shape = MaterialTheme.shapes.small) {
                    Text(validationError.orEmpty(), color = MdCrimson, modifier = Modifier.padding(12.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showBillPreview = true },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(54.dp)
                        .testTag("preview_bill_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (language == AppLanguage.HI) "प्रीव्यू" else "Preview")
                }

                Button(
                    onClick = {
                        val hasInvalidQty = computedItems.any { it.quantity <= 0.0 }
                        val stockMissing = invoiceType == InvoiceType.SALE && lines.groupBy { it.product.id }.any { (pid, group) ->
                            val req = group.sumOf { it.quantityText.toDoubleOrNull() ?: 0.0 }
                            val liveProd = products.firstOrNull { it.id == pid } ?: group.first().product
                            val avail = liveProd.currentStock + (if (editingInvoice != null) (originalQtyByProduct[pid] ?: 0.0) else 0.0)
                            req > avail + 1e-6
                        }
                        when {
                            invoiceNumber.isBlank() -> validationError = "Enter invoice number."
                            selectedPartyId.isBlank() -> validationError = "Please select a ${if (invoiceType == InvoiceType.SALE) "Customer" else "Supplier"}."
                            computedItems.isEmpty() -> validationError = "Add at least one product."
                            hasInvalidQty -> validationError = "All quantities must be greater than zero."
                            stockMissing -> validationError = "One or more items exceed available stock."
                            else -> {
                                validationError = null
                                onSaveInvoice(
                                    invoiceNumber.trim(),
                                    invoiceDateEpoch,
                                    selectedPartyId,
                                    isGstBill,
                                    isInterState,
                                    computedItems,
                                    paidVal,
                                    if (paidVal <= 0.0) PaymentMode.CREDIT else paymentMode,
                                    selectedBankId,
                                    notes.trim()
                                )
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(54.dp)
                        .testTag("save_invoice_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        val btnLabel = if (editingInvoice != null) {
                            if (language == AppLanguage.HI) "बिल अपडेट करें" else "Update Invoice"
                        } else {
                            strings.saveInvoice
                        }
                        Text(btnLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = FormatUtils.localEpochToUtcDateMillis(invoiceDateEpoch)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            invoiceDateEpoch = FormatUtils.utcDateMillisToLocalMidday(picked)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("confirm_invoice_date_btn")
                ) {
                    Text(if (language == AppLanguage.HI) "चुनें" else "OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(if (language == AppLanguage.HI) "रद्द करें" else "Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showBillPreview) {
        val previewInv = Invoice(
            invoiceType = invoiceType.value,
            invoiceNumber = invoiceNumber.trim().ifBlank { defaultNum },
            invoiceDateEpoch = invoiceDateEpoch,
            partyId = selectedPartyId,
            partyName = selectedParty?.name ?: "Sample Customer",
            partyMobile = selectedParty?.mobile.orEmpty(),
            isGstBill = isGstBill,
            isInterState = isInterState,
            items = computedItems,
            subtotal = subtotal,
            totalDiscount = totalDiscount,
            totalGst = totalGst,
            grandTotal = grandTotal,
            paidAmount = paidVal,
            remainingAmount = remaining,
            paymentMode = paymentMode.value,
            bankAccountId = selectedBankId,
            notes = notes.trim()
        )
        val previewBank = bankAccounts.firstOrNull { it.id == selectedBankId } ?: bankAccounts.firstOrNull()
        AlertDialog(
            onDismissRequest = { showBillPreview = false },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).widthIn(max = 520.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = {
                Text(
                    text = if (isGstBill) "Tax Invoice Preview (GST)" else "Bill Preview (Without GST)",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemedInvoiceBillView(
                        business = activeBusiness ?: Business(name = "MD Business Manager"),
                        invoice = previewInv,
                        party = selectedParty,
                        bankAccount = previewBank,
                        compact = false,
                        modifier = Modifier.testTag("builder_bill_preview_sheet")
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showBillPreview = false }) { Text("Close") }
            }
        )
    }

    if (showProductPicker) {
        AlertDialog(
            onDismissRequest = { showProductPicker = false },
            title = { Text("Select Product") },
            text = {
                if (products.isEmpty()) {
                    Text("No products in inventory yet. Add a product first.")
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(products, key = { it.id }) { prod ->
                            ListItemRow(
                                title = prod.name,
                                subtitle = "Stock: ${FormatUtils.formatQty(prod.currentStock)} ${prod.unit} • Rate: ${FormatUtils.formatInr(if (invoiceType == InvoiceType.SALE) prod.salePrice else prod.purchasePrice)}",
                                onClick = {
                                    val defaultRate = if (invoiceType == InvoiceType.SALE) prod.salePrice else prod.purchasePrice
                                    lines.add(
                                        DraftBillLine(
                                            product = prod,
                                            quantityText = "1",
                                            rateText = defaultRate.toString(),
                                            gstText = prod.gstPercent.toString()
                                        )
                                    )
                                    showProductPicker = false
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showProductPicker = false
                    showQuickProductDialog = true
                }) { Text("+ New Product") }
            },
            dismissButton = {
                TextButton(onClick = { showProductPicker = false }) { Text("Close") }
            }
        )
    }

    if (showQuickPartyDialog) {
        QuickAddPartyDialog(
            partyType = if (invoiceType == InvoiceType.SALE) PartyType.CUSTOMER else PartyType.SUPPLIER,
            onDismiss = { showQuickPartyDialog = false },
            onSave = { p ->
                onQuickAddParty(p) { newId ->
                    selectedPartyId = newId
                    showQuickPartyDialog = false
                }
            }
        )
    }

    if (showQuickProductDialog) {
        QuickAddProductDialog(
            onDismiss = { showQuickProductDialog = false },
            onSave = { prod ->
                onQuickAddProduct(prod) { newId ->
                    val created = prod.copy(id = newId, currentStock = prod.openingStock, avgCostPrice = prod.purchasePrice)
                    val defaultRate = if (invoiceType == InvoiceType.SALE) created.salePrice else created.purchasePrice
                    lines.add(
                        DraftBillLine(
                            product = created,
                            quantityText = "1",
                            rateText = defaultRate.toString(),
                            gstText = created.gstPercent.toString()
                        )
                    )
                    showQuickProductDialog = false
                }
            }
        )
    }
}

@Composable
private fun ListItemRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun QuickAddPartyDialog(
    partyType: PartyType,
    onDismiss: () -> Unit,
    onSave: (Party) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (partyType == PartyType.CUSTOMER) "Add Customer" else "Add Supplier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true)
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN (Optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(Party(partyType = partyType.value, name = name.trim(), mobile = mobile.trim(), gstin = gstin.trim()))
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun QuickAddProductDialog(
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("Pcs") }
    var purchasePrice by remember { mutableStateOf("0") }
    var salePrice by remember { mutableStateOf("0") }
    var gst by remember { mutableStateOf("18") }
    var opening by remember { mutableStateOf("0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Product") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true)
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (Pcs, Kg, Meter)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it },
                        label = { Text("Purchase ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = salePrice,
                        onValueChange = { salePrice = it },
                        label = { Text("Sale ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gst,
                        onValueChange = { gst = it },
                        label = { Text("GST %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = opening,
                        onValueChange = { opening = it },
                        label = { Text("Opening Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            Product(
                                name = name.trim(),
                                unit = unit.ifBlank { "Pcs" },
                                purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                                salePrice = salePrice.toDoubleOrNull() ?: 0.0,
                                gstPercent = gst.toDoubleOrNull() ?: 0.0,
                                openingStock = opening.toDoubleOrNull() ?: 0.0
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceListScreen(
    title: String,
    invoiceType: InvoiceType,
    activeBusiness: Business?,
    invoices: List<Invoice>,
    bankAccounts: List<BankAccount> = emptyList(),
    parties: List<Party> = emptyList(),
    weeklyOnly: Boolean = false,
    onBack: () -> Unit,
    onCreateNew: () -> Unit,
    onEditInvoice: (Invoice) -> Unit = {},
    onDeleteInvoice: (Invoice) -> Unit = {},
    onCancelInvoice: (invoiceId: String, reason: String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedInvoice by remember { mutableStateOf<Invoice?>(null) }
    var cancelTarget by remember { mutableStateOf<Invoice?>(null) }
    var deleteTarget by remember { mutableStateOf<Invoice?>(null) }

    val weekStart = AccountingCalculator.startOfWeekMillis(System.currentTimeMillis())
    val filtered = remember(invoices, invoiceType, weeklyOnly, search) {
        invoices.filter { inv ->
            val typeOk = inv.invoiceType == invoiceType.value
            val dateOk = !weeklyOnly || inv.invoiceDateEpoch >= weekStart
            val q = search.trim().lowercase()
            val qOk = q.isEmpty() || inv.invoiceNumber.lowercase().contains(q) || inv.partyName.lowercase().contains(q)
            typeOk && dateOk && qOk
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(onClick = onCreateNew, modifier = Modifier.padding(end = 8.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search invoice # or party...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )

            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { inv ->
                    val cancelled = inv.status == "CANCELLED"
                    ElevatedCard(
                        onClick = { selectedInvoice = inv },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (cancelled) {
                                        Surface(color = MdCrimsonBg, shape = RoundedCornerShape(6.dp)) {
                                            Text("CANCELLED", color = MdCrimson, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (inv.source == "AI_SCAN") {
                                        Surface(color = MdEmeraldBg, shape = RoundedCornerShape(6.dp)) {
                                            Text("AI SCAN", color = MdEmerald, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text(inv.partyName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${FormatUtils.formatDate(inv.invoiceDateEpoch)} • ${inv.items.size} items • ${inv.paymentMode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(FormatUtils.formatInr(inv.grandTotal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (inv.remainingAmount > 0 && !cancelled) {
                                        Text("Due ${FormatUtils.formatInr(inv.remainingAmount)}", style = MaterialTheme.typography.bodySmall, color = MdCrimson)
                                    }
                                }
                                if (!cancelled) {
                                    IconButton(
                                        onClick = { onEditInvoice(inv) },
                                        modifier = Modifier.testTag("edit_invoice_${inv.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Invoice", tint = MdRoyalBlue)
                                    }
                                }
                                IconButton(
                                    onClick = { deleteTarget = inv },
                                    modifier = Modifier.testTag("delete_invoice_${inv.id}")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Invoice", tint = MdCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedInvoice?.let { inv ->
        val matchedParty = parties.firstOrNull { it.id == inv.partyId }
        val matchedBank = bankAccounts.firstOrNull { it.id == inv.bankAccountId } ?: bankAccounts.firstOrNull()
        val defaultFormat = InvoicePdfExporter.defaultPaperFormatFor(activeBusiness)
        val biz = activeBusiness ?: Business(name = "MD Business Manager")

        AlertDialog(
            onDismissRequest = { selectedInvoice = null },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).widthIn(max = 520.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${inv.invoiceNumber} • ${inv.partyName}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Surface(
                        color = if (inv.isGstBill) MdEmeraldBg else MdCrimsonBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (inv.isGstBill) "GST" else "Without GST",
                            color = if (inv.isGstBill) MdEmerald else MdCrimson,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ThemedInvoiceBillView(
                        business = biz,
                        invoice = inv,
                        party = matchedParty,
                        bankAccount = matchedBank,
                        compact = false,
                        modifier = Modifier.testTag("saved_invoice_themed_view")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val file = InvoicePdfExporter.generateInvoicePdf(context, biz, inv, PdfPaperFormat.A4, matchedBank, matchedParty)
                                InvoicePdfExporter.printPdf(context, file, inv.invoiceNumber)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (defaultFormat == PdfPaperFormat.A4) "A4 Print ★" else "A4 Print")
                        }
                        OutlinedButton(
                            onClick = {
                                val chosenFmt = if (defaultFormat == PdfPaperFormat.THERMAL_80MM) PdfPaperFormat.THERMAL_80MM else PdfPaperFormat.A4
                                val file = InvoicePdfExporter.generateInvoicePdf(context, biz, inv, chosenFmt, matchedBank, matchedParty)
                                InvoicePdfExporter.sharePdf(context, file, "Share ${inv.invoiceNumber}")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share PDF")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (inv.status == "ACTIVE") {
                            OutlinedButton(
                                onClick = {
                                    selectedInvoice = null
                                    onEditInvoice(inv)
                                },
                                modifier = Modifier.weight(1f).testTag("dialog_edit_invoice_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit Bill")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                selectedInvoice = null
                                deleteTarget = inv
                            },
                            modifier = Modifier.weight(1f).testTag("dialog_delete_invoice_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MdCrimson, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = MdCrimson)
                        }
                    }
                }
            },
            confirmButton = {
                if (inv.status == "ACTIVE") {
                    TextButton(onClick = {
                        selectedInvoice = null
                        cancelTarget = inv
                    }) {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = MdCrimson, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel & Reverse", color = MdCrimson)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedInvoice = null }) { Text("Close") }
            }
        )
    }

    cancelTarget?.let { inv ->
        var reason by remember { mutableStateOf("Cancelled by user") }
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("Reverse Invoice ${inv.invoiceNumber}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cancelling creates reversal entries for stock, party balance, and cash/bank.")
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCancelInvoice(inv.id, reason)
                    cancelTarget = null
                }) { Text("Confirm Reversal") }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) { Text("Back") }
            }
        )
    }

    deleteTarget?.let { inv ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Invoice ${inv.invoiceNumber}?") },
            text = {
                Text(
                    if (inv.status == "ACTIVE") {
                        "Deleting this active invoice will reverse its stock, party balance, and cash/bank impact, and permanently remove the invoice and linked ledger records."
                    } else {
                        "This will permanently remove the cancelled invoice and its linked ledger entries."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteInvoice(inv)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("confirm_delete_invoice_btn")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}
