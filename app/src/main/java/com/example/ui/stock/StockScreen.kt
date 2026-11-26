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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.MdAmber
import com.example.ui.theme.MdAmberBg
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCrimsonBg
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.utils.FormatUtils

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
    onAdjustStock: (productId: String, delta: Double, note: String) -> Unit
) {
    if (showBackButton) BackHandler(onBack = onBack)
    val strings = stringsFor(language)
    var tabIndex by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var stockFilter by remember { mutableStateOf(StockFilter.ALL) }
    var showProductDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var adjustTarget by remember { mutableStateOf<Product?>(null) }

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
                                    Row {
                                        IconButton(onClick = { adjustTarget = prod }) {
                                            Icon(Icons.Default.Tune, contentDescription = "Adjust Stock")
                                        }
                                        IconButton(onClick = {
                                            editingProduct = prod
                                            showProductDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Product")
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
            initial = editingProduct,
            onDismiss = { showProductDialog = false },
            onSave = { p ->
                onSaveProduct(p)
                showProductDialog = false
            }
        )
    }

    adjustTarget?.let { prod ->
        var deltaText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustTarget = null },
            title = { Text("Adjust Stock: ${prod.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Current Stock: ${FormatUtils.formatQty(prod.currentStock)} ${prod.unit}")
                    OutlinedTextField(
                        value = deltaText,
                        onValueChange = { deltaText = it },
                        label = { Text("Quantity Change (+5 or -2)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Reason") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val delta = deltaText.toDoubleOrNull() ?: 0.0
                    if (delta != 0.0) {
                        onAdjustStock(prod.id, delta, note)
                        adjustTarget = null
                    }
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { adjustTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProductFormDialog(
    initial: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "General") }
    var unit by remember { mutableStateOf(initial?.unit ?: "Pcs") }
    var purchasePrice by remember { mutableStateOf((initial?.purchasePrice ?: 0.0).toString()) }
    var salePrice by remember { mutableStateOf((initial?.salePrice ?: 0.0).toString()) }
    var gst by remember { mutableStateOf((initial?.gstPercent ?: 18.0).toString()) }
    var openingStock by remember { mutableStateOf((initial?.openingStock ?: 0.0).toString()) }
    var threshold by remember { mutableStateOf((initial?.lowStockThreshold ?: 5.0).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Product" else "Edit Product") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Product Code / HSN") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = purchasePrice, onValueChange = { purchasePrice = it }, label = { Text("Purchase ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = salePrice, onValueChange = { salePrice = it }, label = { Text("Sale ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = gst, onValueChange = { gst = it }, label = { Text("GST %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = threshold, onValueChange = { threshold = it }, label = { Text("Low Stock Alert") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                }
                if (initial == null) {
                    OutlinedTextField(value = openingStock, onValueChange = { openingStock = it }, label = { Text("Opening Stock Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    onSave(
                        (initial ?: Product()).copy(
                            code = code.trim(),
                            name = name.trim(),
                            category = category.trim().ifBlank { "General" },
                            unit = unit.trim().ifBlank { "Pcs" },
                            purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                            salePrice = salePrice.toDoubleOrNull() ?: 0.0,
                            gstPercent = gst.toDoubleOrNull() ?: 0.0,
                            openingStock = openingStock.toDoubleOrNull() ?: 0.0,
                            lowStockThreshold = threshold.toDoubleOrNull() ?: 5.0
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
