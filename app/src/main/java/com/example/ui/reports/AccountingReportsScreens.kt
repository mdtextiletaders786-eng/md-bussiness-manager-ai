package com.example.ui.reports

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.ProfitLossReport
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.domain.AccountingCalculator
import com.example.ui.dashboard.TransactionCardItem
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdRoyalBlue
import com.example.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashAndBankScreen(
    language: AppLanguage,
    business: Business?,
    bankAccounts: List<BankAccount>,
    transactions: List<TransactionRecord>,
    onBack: () -> Unit,
    onTransfer: (TransactionType, Double, String, String) -> Unit,
    onAddBankAccount: (bankName: String, last4: String, ifsc: String, openingBalance: Double) -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = stringsFor(language)
    var activeOp by remember { mutableStateOf<TransactionType?>(null) }
    var showAddBank by remember { mutableStateOf(false) }

    val cashBal = business?.cashBalance ?: 0.0
    val bankBal = business?.totalBankBalance ?: 0.0

    val cashBankTxs = remember(transactions) {
        transactions.filter {
            it.paymentMode == PaymentMode.CASH.value ||
                it.paymentMode == PaymentMode.BANK.value ||
                it.txType in listOf(
                    TransactionType.CASH_IN.value,
                    TransactionType.CASH_OUT.value,
                    TransactionType.BANK_DEPOSIT.value,
                    TransactionType.BANK_WITHDRAWAL.value
                )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.cashAndBank) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { showAddBank = true }) { Text("+ Bank") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ElevatedCard(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(strings.kpiCashBalance, style = MaterialTheme.typography.bodySmall)
                            Text(FormatUtils.formatInr(cashBal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MdEmerald)
                        }
                    }
                    ElevatedCard(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(strings.kpiBankBalance, style = MaterialTheme.typography.bodySmall)
                            Text(FormatUtils.formatInr(bankBal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MdRoyalBlue)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.kpiTotalBalance, style = MaterialTheme.typography.titleMedium)
                        Text(FormatUtils.formatInr(cashBal + bankBal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { activeOp = TransactionType.CASH_IN }, modifier = Modifier.weight(1f)) { Text(strings.cashIn) }
                    OutlinedButton(onClick = { activeOp = TransactionType.CASH_OUT }, modifier = Modifier.weight(1f)) { Text(strings.cashOut) }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { activeOp = TransactionType.BANK_DEPOSIT }, modifier = Modifier.weight(1f)) { Text(strings.bankDeposit) }
                    OutlinedButton(onClick = { activeOp = TransactionType.BANK_WITHDRAWAL }, modifier = Modifier.weight(1f)) { Text(strings.bankWithdrawal) }
                }
            }

            item { Text("Bank Accounts (${bankAccounts.size})", style = MaterialTheme.typography.titleMedium) }
            items(bankAccounts, key = { it.id }) { bank ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MdRoyalBlue)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(bank.bankName, fontWeight = FontWeight.SemiBold)
                                if (bank.accountLast4.isNotBlank() || bank.ifsc.isNotBlank()) {
                                    Text("••${bank.accountLast4} ${bank.ifsc}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Text(FormatUtils.formatInr(bank.currentBalance), fontWeight = FontWeight.Bold)
                    }
                }
            }

            item { Text("Cash & Bank Ledger (${cashBankTxs.size})", style = MaterialTheme.typography.titleMedium) }
            items(cashBankTxs, key = { it.id }) { tx ->
                TransactionCardItem(tx = tx, onClick = {})
            }
        }
    }

    activeOp?.let { op ->
        var amtText by remember { mutableStateOf("") }
        var bankId by remember(bankAccounts) { mutableStateOf(bankAccounts.firstOrNull()?.id.orEmpty()) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeOp = null },
            title = { Text(op.value.replace('_', ' ')) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    if ((op == TransactionType.BANK_DEPOSIT || op == TransactionType.BANK_WITHDRAWAL) && bankAccounts.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            bankAccounts.forEach { b ->
                                FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amtText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        onTransfer(op, amt, bankId, note)
                        activeOp = null
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { activeOp = null }) { Text("Cancel") } }
        )
    }

    if (showAddBank) {
        var name by remember { mutableStateOf("") }
        var last4 by remember { mutableStateOf("") }
        var ifsc by remember { mutableStateOf("") }
        var openBal by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddBank = false },
            title = { Text("Add Bank Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Bank Name *") }, singleLine = true)
                    OutlinedTextField(value = last4, onValueChange = { last4 = it }, label = { Text("Account Last 4 Digits") }, singleLine = true)
                    OutlinedTextField(value = ifsc, onValueChange = { ifsc = it }, label = { Text("IFSC Code") }, singleLine = true)
                    OutlinedTextField(value = openBal, onValueChange = { openBal = it }, label = { Text("Opening Balance (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddBankAccount(name.trim(), last4.trim(), ifsc.trim(), openBal.toDoubleOrNull() ?: 0.0)
                        showAddBank = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddBank = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    language: AppLanguage,
    expenses: List<Expense>,
    bankAccounts: List<BankAccount>,
    onBack: () -> Unit,
    onAddExpense: (category: String, amount: Double, mode: PaymentMode, bankId: String, note: String) -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = stringsFor(language)
    var showAdd by remember { mutableStateOf(false) }

    val monthStart = AccountingCalculator.startOfMonthMillis(System.currentTimeMillis())
    val monthlyTotal = remember(expenses) { expenses.filter { it.expenseDateEpoch >= monthStart }.sumOf { it.amount } }
    val byCategory = remember(expenses) {
        expenses.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.kpiTotalExpense) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    Button(onClick = { showAdd = true }, modifier = Modifier.padding(end = 8.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addExpense)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("This Month's Expenses", style = MaterialTheme.typography.bodySmall)
                        Text(FormatUtils.formatInr(monthlyTotal), style = MaterialTheme.typography.headlineMedium, color = MdCrimson, fontWeight = FontWeight.Bold)
                        HorizontalDivider()
                        byCategory.forEach { (cat, sum) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cat)
                                Text(FormatUtils.formatInr(sum), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            item { Text("Expense History (${expenses.size})", style = MaterialTheme.typography.titleMedium) }
            items(expenses, key = { it.id }) { exp ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exp.category, fontWeight = FontWeight.SemiBold)
                            Text("${FormatUtils.formatDate(exp.expenseDateEpoch)} • ${exp.paymentMode} • ${exp.note}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(FormatUtils.formatInr(exp.amount), color = MdCrimson, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddExpenseDialog(
            bankAccounts = bankAccounts,
            onDismiss = { showAdd = false },
            onSave = { cat, amt, mode, bankId, note ->
                onAddExpense(cat, amt, mode, bankId, note)
                showAdd = false
            }
        )
    }
}

@Composable
fun AddExpenseDialog(
    bankAccounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (category: String, amount: Double, mode: PaymentMode, bankId: String, note: String) -> Unit
) {
    val categories = listOf("Rent", "Electricity", "Salary", "Transport", "Packaging", "Tea & Office", "Misc")
    var category by remember { mutableStateOf(categories.first()) }
    var amountText by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(PaymentMode.CASH) }
    var bankId by remember(bankAccounts) { mutableStateOf(bankAccounts.firstOrNull()?.id.orEmpty()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Expense") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category *") }, singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(3).forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == PaymentMode.CASH, onClick = { mode = PaymentMode.CASH }, label = { Text("CASH") })
                    FilterChip(selected = mode == PaymentMode.BANK, onClick = { mode = PaymentMode.BANK }, label = { Text("BANK") })
                }
                if (mode == PaymentMode.BANK && bankAccounts.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bankAccounts.forEach { b ->
                            FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (category.isNotBlank() && amt > 0.0) onSave(category.trim(), amt, mode, bankId, note)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfitLossScreen(
    language: AppLanguage,
    report: ProfitLossReport,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {}
) {
    if (showBackButton) BackHandler(onBack = onBack)
    val strings = stringsFor(language)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.profitAndLoss) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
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
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Accounting Statement (COGS Method)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    ReportRow("Total Sales (Net of Tax)", report.totalSales, MdEmerald)
                    ReportRow("Less: ${strings.cogsLabel}", report.costOfGoodsSold, MdCrimson)
                    HorizontalDivider()
                    ReportRow(strings.grossProfit, report.grossProfit, if (report.grossProfit >= 0) MdEmerald else MdCrimson, bold = true)
                    ReportRow("Less: Operating Expenses", report.totalExpenses, MdCrimson)
                    HorizontalDivider()
                    ReportRow(strings.netProfit, report.netProfit, if (report.netProfit >= 0) MdEmerald else MdCrimson, bold = true)
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inventory & Purchase Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ReportRow("Total Purchases (Net of Tax)", report.totalPurchases, MaterialTheme.colorScheme.onSurface)
                    ReportRow("Closing Stock Value (WAC)", report.closingStockValue, MdRoyalBlue, bold = true)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PeriodProfitCard("Today", report.dailyProfit, Modifier.weight(1f))
                PeriodProfitCard("This Month", report.monthlyProfit, Modifier.weight(1f))
                PeriodProfitCard("This Year", report.yearlyProfit, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: Double, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(FormatUtils.formatInr(value), color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold)
    }
}

@Composable
private fun PeriodProfitCard(label: String, amount: Double, modifier: Modifier) {
    ElevatedCard(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                FormatUtils.formatInr(amount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (amount >= 0) MdEmerald else MdCrimson
            )
        }
    }
}

@Composable
fun QuickPaymentOrReceiptDialog(
    isReceiptFromCustomer: Boolean,
    parties: List<Party>,
    bankAccounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSubmit: (partyId: String, amount: Double, mode: PaymentMode, bankId: String, note: String) -> Unit
) {
    var selectedPartyId by remember(parties) { mutableStateOf(parties.firstOrNull()?.id.orEmpty()) }
    var amountText by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(PaymentMode.CASH) }
    var bankId by remember(bankAccounts) { mutableStateOf(bankAccounts.firstOrNull()?.id.orEmpty()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isReceiptFromCustomer) "Add Receipt (Customer)" else "Add Payment (Supplier)") },
        text = {
            if (parties.isEmpty()) {
                Text(if (isReceiptFromCustomer) "No customers found. Add a customer first." else "No suppliers found. Add a supplier first.")
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isReceiptFromCustomer) "Select Customer:" else "Select Supplier:", style = MaterialTheme.typography.labelMedium)
                    parties.take(6).forEach { p ->
                        FilterChip(
                            selected = selectedPartyId == p.id,
                            onClick = { selectedPartyId = p.id },
                            label = { Text("${p.name} (Bal ${FormatUtils.formatInr(p.currentBalance)})") }
                        )
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mode == PaymentMode.CASH, onClick = { mode = PaymentMode.CASH }, label = { Text("CASH") })
                        FilterChip(selected = mode == PaymentMode.BANK, onClick = { mode = PaymentMode.BANK }, label = { Text("BANK") })
                    }
                    if (mode == PaymentMode.BANK && bankAccounts.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            bankAccounts.forEach { b ->
                                FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            if (parties.isNotEmpty()) {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (selectedPartyId.isNotBlank() && amt > 0.0) {
                        onSubmit(selectedPartyId, amt, mode, bankId, note)
                    }
                }) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
