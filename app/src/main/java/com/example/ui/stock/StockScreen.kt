package com.example.ui.stock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.domain.AccountingCalculator
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.MdAmber
import com.example.ui.theme.MdAmberBg
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCrimsonBg
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.utils.FormatUtils
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class StockFilter { ALL, LOW, OUT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    language: AppLanguage,
    products: List<Product>,
    stockMovements: List<StockMovement>,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
    onSaveProduct: (Product) -> Unit,
    onAdjustStock: (productId: String, delta: Double, note: String) -> Unit,
    onDeleteProduct: (Product) -> Unit = {},
    onAdjustStockWithAmount: ((productId: String, delta: Double, unitPurchaseRate: Double?, totalPurchaseAmount: Double?, note: String) -> Unit)? = null
) {
    if (showBackButton) BackHandler(onBack = onBack)
    val strings = stringsFor(language)
    val isHi = language == AppLanguage.HI
    var tabIndex by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var stockFilter by remember { mutableStateOf(StockFilter.ALL) }
    var showProductDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var adjustTarget by remember { mutableStateOf<Product?>(null) }
    var deleteTarget by remember { mutableStateOf<Product?>(null) }

    val totalValue = remember(products) { products.sumOf { (it.currentStock * it.avgCostPrice).coerceAtLeast(0.0) } }
    val lowCount = remember(products) { products.count { it.currentStock > 0.0 && it.currentStock <= it.lowStockThreshold } }
    val outCount = remember(products) { products.count { it.currentStock <= 0.0 } }

    val filteredProducts = remember(products, search, stockFilter) {
        products.filter { p ->
            val q = search.trim().lowercase()
            val qOk = q.isEmpty() || p.name.lowercase().contains(q) || p.code.lowercase().contains(q) || p.category.lowercase().contains(q)
            val fOk = when (stockFilter) {
                StockFilter.ALL -> true
                StockFilter.LOW -> p.currentStock > 0.0 && p.currentStock <= p.lowStockThreshold
                StockFilter.OUT -> p.currentStock <= 0.0
            }
            qOk && fOk
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.stockManagement) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            editingProduct = null
                            showProductDialog = true
                        },
                        modifier = Modifier.padding(end = 8.dp).testTag("add_product_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addProduct)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(strings.kpiStockValue, style = MaterialTheme.typography.bodySmall)
                        Text(FormatUtils.formatInr(totalValue), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Alerts", style = MaterialTheme.typography.bodySmall)
                        Text("$lowCount Low • $outCount Out", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (lowCount + outCount > 0) MdCrimson else MdEmerald)
                    }
                }
            }

            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Products (${products.size})") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Stock Ledger (${stockMovements.size})") })
            }

            if (tabIndex == 0) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search product name, SKU, category...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = stockFilter == StockFilter.ALL, onClick = { stockFilter = StockFilter.ALL }, label = { Text("All (${products.size})") })
                        FilterChip(selected = stockFilter == StockFilter.LOW, onClick = { stockFilter = StockFilter.LOW }, label = { Text("${strings.lowStockAlert} ($lowCount)") })
                        FilterChip(selected = stockFilter == StockFilter.OUT, onClick = { stockFilter = StockFilter.OUT }, label = { Text("${strings.outOfStock} ($outCount)") })
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredProducts, key = { it.id }) { prod ->
                        val isOut = prod.currentStock <= 0.0
                        val isLow = !isOut && prod.currentStock <= prod.lowStockThreshold
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${prod.code} • ${prod.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (isOut) {
                                        Surface(color = MdCrimsonBg, shape = RoundedCornerShape(8.dp)) {
                                            Text("OUT OF STOCK", color = MdCrimson, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    } else if (isLow) {
                                        Surface(color = MdAmberBg, shape = RoundedCornerShape(8.dp)) {
                                            Text("LOW STOCK", color = MdAmber, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Qty: ${FormatUtils.formatQty(prod.currentStock)} ${prod.unit}", fontWeight = FontWeight.SemiBold)
                                    Text("Avg Cost: ${FormatUtils.formatInr(prod.avgCostPrice)} • Sale: ${FormatUtils.formatInr(prod.salePrice)}", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Value: ${FormatUtils.formatInr(prod.currentStock * prod.avgCostPrice)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        FilledTonalButton(
                                            onClick = { adjustTarget = prod },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("adjust_stock_${prod.id}")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Add or Adjust Stock", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isHi) "स्टॉक" else "Stock", style = MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton(onClick = {
                                            editingProduct = prod
                                            showProductDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Product")
                                        }
                                        IconButton(
                                            onClick = { deleteTarget = prod },
                                            modifier = Modifier.testTag("delete_product_${prod.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Product", tint = MdCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(stockMovements, key = { it.id }) { mov ->
                        val isIn = mov.quantityDelta >= 0
                        val movVal = AccountingCalculator.round2(abs(mov.quantityDelta) * mov.unitCost)
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mov.productName, style = MaterialTheme.typography.titleSmall)
                                    Text("${mov.movementType} • ${FormatUtils.formatDate(mov.movementDateEpoch)} • ${mov.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = (if (isIn) "+" else "") + FormatUtils.formatQty(mov.quantityDelta),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isIn) MdEmerald else MdCrimson
                                    )
                                    Text("Bal: ${FormatUtils.formatQty(mov.balanceAfter)}", style = MaterialTheme.typography.bodySmall)
                                    if (movVal > 0.0) {
                                        Text(
                                            text = FormatUtils.formatInr(movVal),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProductDialog) {
        ProductFormDialog(
            language = language,
            initial = editingProduct,
            onDismiss = { showProductDialog = false },
            onSave = { p ->
                onSaveProduct(p)
                showProductDialog = false
            }
        )
    }

    adjustTarget?.let { prod ->
        StockAdjustDialog(
            language = language,
            product = prod,
            onDismiss = { adjustTarget = null },
            onApply = { signedDelta, unitRate, totalAmount, note ->
                if (onAdjustStockWithAmount != null) {
                    onAdjustStockWithAmount(prod.id, signedDelta, unitRate, totalAmount, note)
                } else {
                    onAdjustStock(prod.id, signedDelta, note)
                }
                adjustTarget = null
            }
        )
    }

    deleteTarget?.let { prod ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(if (isHi) "प्रोडक्ट हटाएं?" else "Delete Product?") },
            text = {
                Text(
                    if (isHi) {
                        "क्या आप \"${prod.name}\" को हटाना चाहते हैं? इसकी स्टॉक हिस्ट्री भी हट जाएगी।"
                    } else {
                        "Are you sure you want to delete \"${prod.name}\"? Its stock movement ledger entries will also be removed."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProduct(prod)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("confirm_delete_product_button")
                ) { Text(if (isHi) "हटाएं" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(if (isHi) "रद्द करें" else "Cancel") }
            }
        )
    }
}

@Composable
private fun StockAdjustDialog(
    language: AppLanguage,
    product: Product,
    onDismiss: () -> Unit,
    onApply: (signedDelta: Double, unitPurchaseRate: Double?, totalPurchaseAmount: Double?, note: String) -> Unit
) {
    val isHi = language == AppLanguage.HI
    var isAddMode by remember { mutableStateOf(true) }
    var qtyText by remember { mutableStateOf("") }
    var unitRateText by remember {
        mutableStateOf(
            if (product.purchasePrice > 0.0) formatDecimalInput(product.purchasePrice)
            else if (product.avgCostPrice > 0.0) formatDecimalInput(product.avgCostPrice)
            else ""
        )
    }
    var totalPurchaseText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val qty = max(0.0, qtyText.toDoubleOrNull() ?: 0.0)
    val unitRate = max(0.0, unitRateText.toDoubleOrNull() ?: 0.0)
    val totalPurchase = max(0.0, totalPurchaseText.toDoubleOrNull() ?: (qty * unitRate))
    val signedDelta = if (isAddMode) qty else -qty

    val effectiveUnitCost = when {
        !isAddMode -> product.avgCostPrice
        qty > 0.0 && totalPurchaseText.isNotBlank() -> AccountingCalculator.round2(totalPurchase / qty)
        else -> AccountingCalculator.round2(unitRate)
    }
    val effectivePurchaseTotal = if (isAddMode) {
        if (totalPurchaseText.isNotBlank()) AccountingCalculator.round2(totalPurchase)
        else AccountingCalculator.round2(qty * effectiveUnitCost)
    } else 0.0

    val previewNextStock = AccountingCalculator.round2(product.currentStock + signedDelta)
    val previewNextAvg = if (isAddMode && qty > 0.0) {
        if (product.currentStock <= 0.0) effectiveUnitCost
        else AccountingCalculator.computeNewWeightedAverageCost(
            existingQty = product.currentStock,
            existingAvgCost = product.avgCostPrice,
            incomingQty = qty,
            incomingUnitCost = effectiveUnitCost
        )
    } else {
        product.avgCostPrice
    }
    val previewNextValue = AccountingCalculator.round2(max(0.0, previewNextStock) * previewNextAvg)
    val currentValue = AccountingCalculator.round2(max(0.0, product.currentStock) * product.avgCostPrice)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isHi) "स्टॉक जोड़ें / बदलें: ${product.name}" else "Add / Adjust Stock: ${product.name}"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isHi) {
                                "मौजूदा स्टॉक: ${FormatUtils.formatQty(product.currentStock)} ${product.unit} • स्टॉक वैल्यू: ${FormatUtils.formatInr(currentValue)}"
                            } else {
                                "Current: ${FormatUtils.formatQty(product.currentStock)} ${product.unit} • Stock Value: ${FormatUtils.formatInr(currentValue)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isAddMode,
                        onClick = {
                            isAddMode = true
                            errorMsg = null
                        },
                        label = { Text(if (isHi) "+ स्टॉक जोड़ें" else "+ Add Stock") },
                        modifier = Modifier.testTag("stock_mode_add")
                    )
                    FilterChip(
                        selected = !isAddMode,
                        onClick = {
                            isAddMode = false
                            errorMsg = null
                        },
                        label = { Text(if (isHi) "- स्टॉक घटाएं" else "- Reduce Stock") },
                        modifier = Modifier.testTag("stock_mode_reduce")
                    )
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { raw ->
                        qtyText = raw
                        errorMsg = null
                        val newQty = raw.toDoubleOrNull() ?: 0.0
                        val rate = unitRateText.toDoubleOrNull() ?: 0.0
                        totalPurchaseText = if (newQty > 0.0 && rate > 0.0) {
                            formatDecimalInput(AccountingCalculator.round2(newQty * rate))
                        } else if (newQty <= 0.0) {
                            ""
                        } else {
                            totalPurchaseText
                        }
                    },
                    label = {
                        Text(
                            if (isAddMode) {
                                if (isHi) "कितना स्टॉक जोड़ना है (${product.unit}) *" else "Quantity to Add (${product.unit}) *"
                            } else {
                                if (isHi) "कितना स्टॉक घटाना है (${product.unit}) *" else "Quantity to Reduce (${product.unit}) *"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stock_qty_input")
                )

                if (isAddMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitRateText,
                            onValueChange = { raw ->
                                unitRateText = raw
                                val rate = raw.toDoubleOrNull()
                                val currentQty = qtyText.toDoubleOrNull() ?: 0.0
                                if (rate != null && currentQty > 0.0) {
                                    totalPurchaseText = formatDecimalInput(AccountingCalculator.round2(currentQty * max(0.0, rate)))
                                } else if (raw.isBlank()) {
                                    totalPurchaseText = ""
                                }
                            },
                            label = { Text(if (isHi) "खरीद रेट / ${product.unit} (₹)" else "Purchase Rate / ${product.unit} (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("stock_unit_rate_input")
                        )

                        OutlinedTextField(
                            value = totalPurchaseText,
                            onValueChange = { raw ->
                                totalPurchaseText = raw
                                val totalAmt = raw.toDoubleOrNull()
                                val currentQty = qtyText.toDoubleOrNull() ?: 0.0
                                if (totalAmt != null && currentQty > 0.0) {
                                    unitRateText = formatDecimalInput(AccountingCalculator.round2(max(0.0, totalAmt) / currentQty))
                                }
                            },
                            label = { Text(if (isHi) "कुल खरीद राशि (₹)" else "Total Purchase Amt (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("stock_total_purchase_input")
                        )
                    }
                }

                // Live Total Purchase & Updated Stock Value Preview
                Surface(
                    color = MdEmeraldBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stock_preview_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isAddMode) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = if (isHi) "कुल खरीद राशि:" else "Total Purchase Amount:",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = FormatUtils.formatInr(effectivePurchaseTotal),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MdEmerald,
                                    modifier = Modifier.testTag("stock_preview_purchase_total")
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (isHi) "नया कुल स्टॉक:" else "New Stock Qty:",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${FormatUtils.formatQty(max(0.0, previewNextStock))} ${product.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (isAddMode) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = if (isHi) "नया औसत रेट:" else "Updated Avg Cost:",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "${FormatUtils.formatInr(previewNextAvg)} / ${product.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (isHi) "अपडेटेड स्टॉक वैल्यू:" else "Updated Stock Value:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = FormatUtils.formatInr(previewNextValue),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("stock_preview_updated_value")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(if (isHi) "विवरण / कारण (वैकल्पिक)" else "Note / Reason (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stock_note_input")
                )

                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MdCrimson, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedQty = qtyText.toDoubleOrNull() ?: 0.0
                    if (parsedQty <= 0.0) {
                        errorMsg = if (isHi) "कृपया सही मात्रा दर्ज करें" else "Please enter a quantity greater than 0"
                    } else if (!isAddMode && parsedQty > product.currentStock) {
                        errorMsg = if (isHi) "पर्याप्त स्टॉक उपलब्ध नहीं है" else "Cannot reduce more than current stock"
                    } else {
                        val delta = if (isAddMode) parsedQty else -parsedQty
                        val rateArg = if (isAddMode && (unitRateText.isNotBlank() || totalPurchaseText.isNotBlank())) effectiveUnitCost else null
                        val totalArg = if (isAddMode && (unitRateText.isNotBlank() || totalPurchaseText.isNotBlank())) effectivePurchaseTotal else null
                        onApply(delta, rateArg, totalArg, note)
                    }
                },
                modifier = Modifier.testTag("apply_stock_adjustment_button")
            ) {
                Text(if (isAddMode) (if (isHi) "स्टॉक जोड़ें" else "Add Stock") else (if (isHi) "स्टॉक घटाएं" else "Apply"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHi) "रद्द करें" else "Cancel") }
        }
    )
}

@Composable
private fun ProductFormDialog(
    language: AppLanguage,
    initial: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    val isHi = language == AppLanguage.HI
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "General") }
    var unit by remember { mutableStateOf(initial?.unit ?: "Pcs") }
    var purchasePrice by remember {
        mutableStateOf(if ((initial?.purchasePrice ?: 0.0) > 0.0) formatDecimalInput(initial!!.purchasePrice) else "")
    }
    var salePrice by remember {
        mutableStateOf(if ((initial?.salePrice ?: 0.0) > 0.0) formatDecimalInput(initial!!.salePrice) else "")
    }
    var gst by remember { mutableStateOf(formatDecimalInput(initial?.gstPercent ?: 18.0)) }
    var openingStock by remember {
        mutableStateOf(if ((initial?.openingStock ?: 0.0) > 0.0) formatDecimalInput(initial!!.openingStock) else "")
    }
    var openingTotalAmount by remember {
        val initTotal = (initial?.openingStock ?: 0.0) * (initial?.purchasePrice ?: 0.0)
        mutableStateOf(if (initTotal > 0.0) formatDecimalInput(AccountingCalculator.round2(initTotal)) else "")
    }
    var threshold by remember { mutableStateOf(formatDecimalInput(initial?.lowStockThreshold ?: 5.0)) }

    val qtyNum = max(0.0, openingStock.toDoubleOrNull() ?: 0.0)
    val purNum = max(0.0, purchasePrice.toDoubleOrNull() ?: 0.0)
    val previewTotal = if (initial == null) {
        AccountingCalculator.round2(openingTotalAmount.toDoubleOrNull()?.coerceAtLeast(0.0) ?: (qtyNum * purNum))
    } else {
        val effectiveRate = if (initial.avgCostPrice <= 0.0 || abs(initial.avgCostPrice - initial.purchasePrice) < 0.01) purNum else initial.avgCostPrice
        AccountingCalculator.round2(initial.currentStock * effectiveRate)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) (if (isHi) "नया प्रोडक्ट जोड़ें" else "Add Product") else (if (isHi) "प्रोडक्ट बदलें" else "Edit Product")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Product Code / HSN") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { raw ->
                            purchasePrice = raw
                            val rate = raw.toDoubleOrNull()
                            val qty = openingStock.toDoubleOrNull() ?: 0.0
                            if (initial == null && rate != null && qty > 0.0) {
                                openingTotalAmount = formatDecimalInput(AccountingCalculator.round2(max(0.0, rate) * qty))
                            }
                        },
                        label = { Text("Purchase ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_purchase_rate_input"),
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
                    OutlinedTextField(value = gst, onValueChange = { gst = it }, label = { Text("GST %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = threshold, onValueChange = { threshold = it }, label = { Text("Low Stock Alert") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                }
                if (initial == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = openingStock,
                            onValueChange = { raw ->
                                openingStock = raw
                                val qty = raw.toDoubleOrNull() ?: 0.0
                                val rate = purchasePrice.toDoubleOrNull() ?: 0.0
                                if (qty > 0.0 && rate > 0.0) {
                                    openingTotalAmount = formatDecimalInput(AccountingCalculator.round2(qty * rate))
                                } else if (qty <= 0.0) {
                                    openingTotalAmount = ""
                                }
                            },
                            label = { Text(if (isHi) "ओपनिंग स्टॉक" else "Opening Stock Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("product_opening_qty_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = openingTotalAmount,
                            onValueChange = { raw ->
                                openingTotalAmount = raw
                                val totalAmt = raw.toDoubleOrNull()
                                val qty = openingStock.toDoubleOrNull() ?: 0.0
                                if (totalAmt != null && qty > 0.0) {
                                    purchasePrice = formatDecimalInput(AccountingCalculator.round2(max(0.0, totalAmt) / qty))
                                }
                            },
                            label = { Text(if (isHi) "कुल खरीद राशि (₹)" else "Total Purchase Amt (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("product_opening_total_input"),
                            singleLine = true
                        )
                    }
                }
                Surface(
                    color = MdEmeraldBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("product_opening_value_preview")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (initial == null) {
                                if (isHi) "कुल ओपनिंग स्टॉक वैल्यू:" else "Total Stock Value:"
                            } else {
                                if (isHi) "अपडेटेड स्टॉक वैल्यू:" else "Stock Value:"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = FormatUtils.formatInr(previewTotal),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MdEmerald
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    val qtyVal = openingStock.toDoubleOrNull() ?: 0.0
                    val explicitTotal = openingTotalAmount.toDoubleOrNull()
                    val unitPurchase = if (initial == null && qtyVal > 0.0 && explicitTotal != null && explicitTotal > 0.0 && (purchasePrice.toDoubleOrNull() ?: 0.0) <= 0.0) {
                        AccountingCalculator.round2(explicitTotal / qtyVal)
                    } else {
                        purchasePrice.toDoubleOrNull() ?: 0.0
                    }
                    onSave(
                        (initial ?: Product()).copy(
                            code = code.trim(),
                            name = name.trim(),
                            category = category.trim().ifBlank { "General" },
                            unit = unit.trim().ifBlank { "Pcs" },
                            purchasePrice = unitPurchase,
                            salePrice = salePrice.toDoubleOrNull() ?: 0.0,
                            gstPercent = gst.toDoubleOrNull() ?: 0.0,
                            openingStock = qtyVal,
                            lowStockThreshold = threshold.toDoubleOrNull() ?: 5.0
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun formatDecimalInput(value: Double): String {
    if (value == value.toLong().toDouble()) return value.toLong().toString()
    return String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

