package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.AiBillScannerRepository
import com.example.data.firebase.BusinessRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.model.AppLanguage
import com.example.data.model.InvoiceType
import com.example.data.model.PartyType
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.ui.auth.BusinessSetupScreen
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.WelcomeScreen
import com.example.ui.auth.signOutUser
import com.example.ui.billing.InvoiceBuilderScreen
import com.example.ui.billing.InvoiceListScreen
import com.example.ui.billing.InvoiceSettingsScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.MoreMenuScreen
import com.example.ui.dashboard.ShortcutTarget
import com.example.ui.dashboard.TransactionsScreen
import com.example.ui.i18n.stringsFor
import com.example.ui.navigation.MdBottomNavigationBar
import com.example.ui.navigation.MdNavItem
import com.example.ui.navigation.MdNavTabIcon
import com.example.ui.parties.PartiesScreen
import com.example.ui.profile.BusinessProfileScreen
import com.example.ui.reports.AddExpenseDialog
import com.example.ui.reports.CashAndBankScreen
import com.example.ui.reports.ExpensesScreen
import com.example.ui.reports.ProfitLossScreen
import com.example.ui.reports.QuickPaymentOrReceiptDialog
import com.example.ui.scanner.AiBillScannerScreen
import com.example.ui.stock.StockScreen
import com.example.ui.theme.MDBusinessManagerTheme
import com.example.ui.viewmodel.BusinessViewModel
import com.example.ui.viewmodel.UiEvent
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_TRANSACTIONS = "transactions"
const val ROUTE_PARTIES_CUSTOMERS = "parties_customers"
const val ROUTE_PARTIES_SUPPLIERS = "parties_suppliers"
const val ROUTE_STOCK = "stock"
const val ROUTE_REPORTS_PL = "reports_pl"
const val ROUTE_MORE = "more"
const val ROUTE_CREATE_SALE = "create_sale"
const val ROUTE_CREATE_PURCHASE = "create_purchase"
const val ROUTE_AI_SCANNER = "ai_scanner"
const val ROUTE_SALES_LIST = "sales_list"
const val ROUTE_WEEKLY_SALES = "weekly_sales"
const val ROUTE_PURCHASE_LIST = "purchase_list"
const val ROUTE_CASH_BANK = "cash_bank"
const val ROUTE_EXPENSES = "expenses"
const val ROUTE_ADD_BUSINESS = "add_business"
const val ROUTE_BUSINESS_PROFILE = "business_profile"
const val ROUTE_INVOICE_SETTINGS = "invoice_settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE
            )
        )

        // Configure App Check before any AI or Firestore ViewModels are instantiated
        configureAppCheck(applicationContext, intent)

        setContent {
            MDBusinessManagerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var showWelcome by rememberSaveable { mutableStateOf(true) }
    var preAuthLanguage by rememberSaveable { mutableStateOf(AppLanguage.EN) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        if (showWelcome) {
            WelcomeScreen(
                language = preAuthLanguage,
                onToggleLanguage = {
                    preAuthLanguage = if (preAuthLanguage == AppLanguage.EN) AppLanguage.HI else AppLanguage.EN
                },
                onGetStarted = { showWelcome = false }
            )
        } else {
            LoginScreen(
                language = preAuthLanguage,
                onToggleLanguage = {
                    preAuthLanguage = if (preAuthLanguage == AppLanguage.EN) AppLanguage.HI else AppLanguage.EN
                },
                onBackToWelcome = { showWelcome = true },
                onAuthSuccess = { currentUser = auth.currentUser }
            )
        }
    } else {
        key(user.uid) {
            val viewModel: BusinessViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        BusinessViewModel(
                            repository = BusinessRepository(app.applicationContext),
                            scannerRepository = AiBillScannerRepository(),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            LaunchedEffect(user.uid) {
                viewModel.initializeUserSession(
                    displayName = user.displayName.orEmpty(),
                    email = user.email.orEmpty()
                )
            }
            AuthenticatedAppRoot(
                viewModel = viewModel,
                onLogout = {
                    signOutUser(credentialManager, scope) {
                        showWelcome = true
                    }
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppRoot(
    viewModel: BusinessViewModel,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val language by viewModel.language.collectAsStateWithLifecycle()
    val businessesState by viewModel.businessesState.collectAsStateWithLifecycle()
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val parties by viewModel.parties.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val stockMovements by viewModel.stockMovements.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val summary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val profitLoss by viewModel.profitLossReport.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var currentRoute by rememberSaveable { mutableStateOf(ROUTE_DASHBOARD) }
    var reportsReturnRoute by rememberSaveable { mutableStateOf(ROUTE_MORE) }
    var profileReturnRoute by rememberSaveable { mutableStateOf(ROUTE_DASHBOARD) }
    var scannerReturnRoute by rememberSaveable { mutableStateOf(ROUTE_DASHBOARD) }
    var scannerInitialType by rememberSaveable { mutableStateOf(InvoiceType.PURCHASE) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showReceiptDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.generateBackupJson()
                if (json != null) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    snackbarHostState.showSnackbar("Backup exported successfully.")
                }
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!json.isNullOrBlank()) {
                    viewModel.restoreBackupJson(json)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.InvoiceSaved -> {
                    snackbarHostState.showSnackbar("${event.invoiceType.name} Invoice saved & synced!")
                }
            }
        }
    }

    when (val state = businessesState) {
        is UiState.Loading -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return
        }
        is UiState.Error -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Error loading business: ${state.message}")
            }
            return
        }
        is UiState.Success -> {
            if (state.data.isEmpty() || currentRoute == ROUTE_ADD_BUSINESS) {
                if (currentRoute == ROUTE_ADD_BUSINESS) {
                    BackHandler { currentRoute = ROUTE_DASHBOARD }
                }
                BusinessSetupScreen(
                    language = language,
                    isBusy = isBusy,
                    isSecondaryBusiness = state.data.isNotEmpty(),
                    onCancel = if (state.data.isNotEmpty()) { { currentRoute = ROUTE_DASHBOARD } } else null,
                    onCreateBusiness = { name, type, gstin, phone, address, cash, bankName, bankBal ->
                        viewModel.createBusiness(name, type, gstin, phone, address, cash, bankName, bankBal) {
                            currentRoute = ROUTE_DASHBOARD
                        }
                    }
                )
                return
            }
        }
    }

    val allBusinesses = (businessesState as? UiState.Success)?.data.orEmpty()
    val strings = stringsFor(language)
    val showMainNav = currentRoute in setOf(
        ROUTE_DASHBOARD,
        ROUTE_TRANSACTIONS,
        ROUTE_STOCK,
        ROUTE_PARTIES_CUSTOMERS,
        ROUTE_PARTIES_SUPPLIERS,
        ROUTE_MORE
    )

    if (showMainNav && currentRoute != ROUTE_DASHBOARD) {
        BackHandler { currentRoute = ROUTE_DASHBOARD }
    }

    val navItems = listOf(
        MdNavItem(ROUTE_DASHBOARD, strings.navDashboard, "nav_dashboard"),
        MdNavItem(ROUTE_TRANSACTIONS, strings.navTransactions, "nav_transactions"),
        MdNavItem(ROUTE_STOCK, strings.navStock, "nav_stock"),
        MdNavItem(ROUTE_PARTIES_CUSTOMERS, strings.navParties, "nav_parties"),
        MdNavItem(ROUTE_MORE, strings.navMore, "nav_more")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (showMainNav && !useRail) {
                    MdBottomNavigationBar(
                        items = navItems,
                        currentRoute = currentRoute,
                        onSelect = { currentRoute = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (showMainNav && useRail) {
                    NavigationRail {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route ||
                                (item.route == ROUTE_PARTIES_CUSTOMERS && currentRoute == ROUTE_PARTIES_SUPPLIERS)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentRoute = item.route },
                                icon = {
                                    MdNavTabIcon(
                                        route = item.route,
                                        selected = selected,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentRoute) {
                        ROUTE_DASHBOARD -> DashboardScreen(
                            language = language,
                            activeBusiness = activeBusiness,
                            allBusinesses = allBusinesses,
                            summary = summary,
                            transactions = transactions,
                            invoices = invoices,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSwitchBusiness = { viewModel.switchBusiness(it) },
                            onAddNewBusiness = { currentRoute = ROUTE_ADD_BUSINESS },
                            onBackupExport = { exportBackupLauncher.launch("md_business_backup.json") },
                            onBackupRestore = { restoreBackupLauncher.launch(arrayOf("application/json")) },
                            onLogout = onLogout,
                            onShortcutClick = { target ->
                                currentRoute = when (target) {
                                    ShortcutTarget.TOTAL_SALE -> ROUTE_SALES_LIST
                                    ShortcutTarget.THIS_WEEK_SALE -> ROUTE_WEEKLY_SALES
                                    ShortcutTarget.TOTAL_PURCHASE -> ROUTE_PURCHASE_LIST
                                    ShortcutTarget.DEBITOR -> ROUTE_PARTIES_CUSTOMERS
                                    ShortcutTarget.CREDITOR -> ROUTE_PARTIES_SUPPLIERS
                                    ShortcutTarget.TOTAL_EXPENSE -> ROUTE_EXPENSES
                                    ShortcutTarget.STOCK, ShortcutTarget.STOCK_VALUE -> ROUTE_STOCK
                                    ShortcutTarget.TOTAL_BALANCE, ShortcutTarget.CASH_BALANCE, ShortcutTarget.BANK_BALANCE -> ROUTE_CASH_BANK
                                    ShortcutTarget.PROFIT -> {
                                        reportsReturnRoute = ROUTE_DASHBOARD
                                        ROUTE_REPORTS_PL
                                    }
                                }
                            },
                            onCreateSaleBill = { currentRoute = ROUTE_CREATE_SALE },
                            onCreatePurchaseBill = { currentRoute = ROUTE_CREATE_PURCHASE },
                            onOpenAiScanner = {
                                viewModel.resetScanner()
                                scannerInitialType = InvoiceType.PURCHASE
                                scannerReturnRoute = ROUTE_DASHBOARD
                                currentRoute = ROUTE_AI_SCANNER
                            },
                            onAddPayment = { showPaymentDialog = true },
                            onAddReceipt = { showReceiptDialog = true },
                            onAddExpense = { showExpenseDialog = true },
                            onTransactionClick = { tx ->
                                currentRoute = when (TransactionType.fromValue(tx.txType)) {
                                    TransactionType.SALE -> ROUTE_SALES_LIST
                                    TransactionType.PURCHASE -> ROUTE_PURCHASE_LIST
                                    TransactionType.EXPENSE -> ROUTE_EXPENSES
                                    TransactionType.PAYMENT -> ROUTE_PARTIES_SUPPLIERS
                                    TransactionType.RECEIPT -> ROUTE_PARTIES_CUSTOMERS
                                    else -> ROUTE_CASH_BANK
                                }
                            },
                            onOpenTransactions = { currentRoute = ROUTE_TRANSACTIONS },
                            onOpenBusinessProfile = {
                                profileReturnRoute = ROUTE_DASHBOARD
                                currentRoute = ROUTE_BUSINESS_PROFILE
                            }
                        )

                        ROUTE_TRANSACTIONS -> TransactionsScreen(
                            language = language,
                            transactions = transactions,
                            onCreateSaleBill = { currentRoute = ROUTE_CREATE_SALE },
                            onCreatePurchaseBill = { currentRoute = ROUTE_CREATE_PURCHASE },
                            onOpenAiScanner = {
                                viewModel.resetScanner()
                                scannerInitialType = InvoiceType.PURCHASE
                                scannerReturnRoute = ROUTE_TRANSACTIONS
                                currentRoute = ROUTE_AI_SCANNER
                            },
                            onAddPayment = { showPaymentDialog = true },
                            onAddReceipt = { showReceiptDialog = true },
                            onAddExpense = { showExpenseDialog = true },
                            onTransactionClick = { tx ->
                                currentRoute = when (TransactionType.fromValue(tx.txType)) {
                                    TransactionType.SALE -> ROUTE_SALES_LIST
                                    TransactionType.PURCHASE -> ROUTE_PURCHASE_LIST
                                    TransactionType.EXPENSE -> ROUTE_EXPENSES
                                    TransactionType.PAYMENT -> ROUTE_PARTIES_SUPPLIERS
                                    TransactionType.RECEIPT -> ROUTE_PARTIES_CUSTOMERS
                                    else -> ROUTE_CASH_BANK
                                }
                            }
                        )

                        ROUTE_PARTIES_CUSTOMERS, ROUTE_PARTIES_SUPPLIERS -> PartiesScreen(
                            language = language,
                            customers = customers,
                            suppliers = suppliers,
                            invoices = invoices,
                            transactions = transactions,
                            bankAccounts = bankAccounts,
                            initialTab = if (currentRoute == ROUTE_PARTIES_SUPPLIERS) 1 else 0,
                            onSaveParty = { viewModel.saveParty(it) },
                            onDeleteParty = { viewModel.deleteParty(it) },
                            onRecordSettlement = { isRec, pid, amt, mode, bId, note ->
                                viewModel.recordPaymentOrReceipt(isRec, pid, amt, mode, bId, note)
                            },
                            onImportPhoneContact = { type, name, mobile ->
                                viewModel.importPhoneContact(type, name, mobile)
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )

                        ROUTE_STOCK -> StockScreen(
                            language = language,
                            products = products,
                            stockMovements = stockMovements,
                            showBackButton = false,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onSaveProduct = { viewModel.saveProduct(it) },
                            onAdjustStock = { pid, delta, note -> viewModel.adjustStock(pid, delta, note) }
                        )

                        ROUTE_REPORTS_PL -> ProfitLossScreen(
                            language = language,
                            report = profitLoss,
                            showBackButton = true,
                            onBack = { currentRoute = reportsReturnRoute }
                        )

                        ROUTE_MORE -> MoreMenuScreen(
                            language = language,
                            activeBusiness = activeBusiness,
                            allBusinesses = allBusinesses,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onSwitchBusiness = { viewModel.switchBusiness(it) },
                            onAddNewBusiness = { currentRoute = ROUTE_ADD_BUSINESS },
                            onOpenStock = { currentRoute = ROUTE_STOCK },
                            onOpenAiScanner = {
                                viewModel.resetScanner()
                                scannerInitialType = InvoiceType.PURCHASE
                                scannerReturnRoute = ROUTE_MORE
                                currentRoute = ROUTE_AI_SCANNER
                            },
                            onOpenCashBank = { currentRoute = ROUTE_CASH_BANK },
                            onOpenExpenses = { currentRoute = ROUTE_EXPENSES },
                            onOpenSalesList = { currentRoute = ROUTE_SALES_LIST },
                            onOpenPurchaseList = { currentRoute = ROUTE_PURCHASE_LIST },
                            onOpenReports = {
                                reportsReturnRoute = ROUTE_MORE
                                currentRoute = ROUTE_REPORTS_PL
                            },
                            onOpenBusinessProfile = {
                                profileReturnRoute = ROUTE_MORE
                                currentRoute = ROUTE_BUSINESS_PROFILE
                            },
                            onOpenInvoiceSettings = {
                                currentRoute = ROUTE_INVOICE_SETTINGS
                            },
                            onBackupExport = { exportBackupLauncher.launch("md_business_backup.json") },
                            onBackupRestore = { restoreBackupLauncher.launch(arrayOf("application/json")) },
                            onLogout = onLogout
                        )

                        ROUTE_INVOICE_SETTINGS -> InvoiceSettingsScreen(
                            language = language,
                            business = activeBusiness,
                            bankAccounts = bankAccounts,
                            isBusy = isBusy,
                            onBack = { currentRoute = ROUTE_MORE },
                            onSaveSettings = { updated ->
                                viewModel.saveInvoiceSettings(updated)
                            }
                        )

                        ROUTE_BUSINESS_PROFILE -> BusinessProfileScreen(
                            language = language,
                            business = activeBusiness,
                            onBack = { currentRoute = profileReturnRoute },
                            onAddNewBusiness = { currentRoute = ROUTE_ADD_BUSINESS },
                            onUpdateBusiness = { updated, msg ->
                                viewModel.updateBusinessProfile(updated, msg)
                            }
                        )

                        ROUTE_CREATE_SALE -> InvoiceBuilderScreen(
                            language = language,
                            invoiceType = InvoiceType.SALE,
                            activeBusiness = activeBusiness,
                            parties = customers, // STRICTLY Customers only
                            products = products,
                            bankAccounts = bankAccounts,
                            isBusy = isBusy,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onOpenScanner = {
                                viewModel.resetScanner()
                                scannerInitialType = InvoiceType.SALE
                                scannerReturnRoute = ROUTE_CREATE_SALE
                                currentRoute = ROUTE_AI_SCANNER
                            },
                            onQuickAddParty = { p, cb -> viewModel.saveParty(p.copy(partyType = PartyType.CUSTOMER.value), cb) },
                            onQuickAddProduct = { prod, cb -> viewModel.saveProduct(prod, cb) },
                            onSaveInvoice = { num, date, pid, gst, inter, items, paid, mode, bId, notes ->
                                viewModel.saveInvoice(InvoiceType.SALE, num, date, pid, gst, inter, items, paid, mode, bId, "MANUAL", notes) {
                                    currentRoute = ROUTE_SALES_LIST
                                }
                            }
                        )

                        ROUTE_CREATE_PURCHASE -> InvoiceBuilderScreen(
                            language = language,
                            invoiceType = InvoiceType.PURCHASE,
                            activeBusiness = activeBusiness,
                            parties = suppliers, // STRICTLY Sellers/Suppliers only
                            products = products,
                            bankAccounts = bankAccounts,
                            isBusy = isBusy,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onOpenScanner = {
                                viewModel.resetScanner()
                                scannerInitialType = InvoiceType.PURCHASE
                                scannerReturnRoute = ROUTE_CREATE_PURCHASE
                                currentRoute = ROUTE_AI_SCANNER
                            },
                            onQuickAddParty = { p, cb -> viewModel.saveParty(p.copy(partyType = PartyType.SUPPLIER.value), cb) },
                            onQuickAddProduct = { prod, cb -> viewModel.saveProduct(prod, cb) },
                            onSaveInvoice = { num, date, pid, gst, inter, items, paid, mode, bId, notes ->
                                viewModel.saveInvoice(InvoiceType.PURCHASE, num, date, pid, gst, inter, items, paid, mode, bId, "MANUAL", notes) {
                                    currentRoute = ROUTE_PURCHASE_LIST
                                }
                            }
                        )

                        ROUTE_AI_SCANNER -> AiBillScannerScreen(
                            language = language,
                            scannerState = scannerState,
                            parties = parties,
                            products = products,
                            bankAccounts = bankAccounts,
                            isBusy = isBusy,
                            onBack = { currentRoute = scannerReturnRoute },
                            onExtract = { pages, type -> viewModel.extractInvoice(context, pages, type) },
                            onUpdateDraft = { viewModel.updateScannedDraft(it) },
                            onConfirmSave = { draft, mode, bId ->
                                viewModel.confirmScannedDraft(draft, mode, bId) {
                                    currentRoute = if (draft.invoiceType == InvoiceType.SALE) ROUTE_SALES_LIST else ROUTE_PURCHASE_LIST
                                }
                            },
                            onResetScanner = { viewModel.resetScanner() },
                            initialInvoiceType = scannerInitialType
                        )

                        ROUTE_SALES_LIST, ROUTE_WEEKLY_SALES -> InvoiceListScreen(
                            title = if (currentRoute == ROUTE_WEEKLY_SALES) strings.kpiThisWeekSale else strings.kpiTotalSale,
                            invoiceType = InvoiceType.SALE,
                            activeBusiness = activeBusiness,
                            invoices = invoices,
                            bankAccounts = bankAccounts,
                            parties = parties,
                            weeklyOnly = currentRoute == ROUTE_WEEKLY_SALES,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onCreateNew = { currentRoute = ROUTE_CREATE_SALE },
                            onCancelInvoice = { id, reason -> viewModel.cancelInvoice(id, reason) }
                        )

                        ROUTE_PURCHASE_LIST -> InvoiceListScreen(
                            title = strings.kpiTotalPurchase,
                            invoiceType = InvoiceType.PURCHASE,
                            activeBusiness = activeBusiness,
                            invoices = invoices,
                            bankAccounts = bankAccounts,
                            parties = parties,
                            weeklyOnly = false,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onCreateNew = { currentRoute = ROUTE_CREATE_PURCHASE },
                            onCancelInvoice = { id, reason -> viewModel.cancelInvoice(id, reason) }
                        )

                        ROUTE_CASH_BANK -> CashAndBankScreen(
                            language = language,
                            business = activeBusiness,
                            bankAccounts = bankAccounts,
                            transactions = transactions,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onTransfer = { type, amt, bId, note -> viewModel.recordCashBankTransfer(type, amt, bId, note) },
                            onAddBankAccount = { n, l4, ifsc, bal -> viewModel.addBankAccount(n, l4, ifsc, bal) }
                        )

                        ROUTE_EXPENSES -> ExpensesScreen(
                            language = language,
                            expenses = expenses,
                            bankAccounts = bankAccounts,
                            onBack = { currentRoute = ROUTE_DASHBOARD },
                            onAddExpense = { cat, amt, mode, bId, note -> viewModel.recordExpense(cat, amt, mode, bId, note) }
                        )
                    }
                }
            }
        }
    }

    if (showPaymentDialog) {
        QuickPaymentOrReceiptDialog(
            isReceiptFromCustomer = false,
            parties = suppliers,
            bankAccounts = bankAccounts,
            onDismiss = { showPaymentDialog = false },
            onSubmit = { pid, amt, mode, bId, note ->
                viewModel.recordPaymentOrReceipt(false, pid, amt, mode, bId, note)
                showPaymentDialog = false
            }
        )
    }

    if (showReceiptDialog) {
        QuickPaymentOrReceiptDialog(
            isReceiptFromCustomer = true,
            parties = customers,
            bankAccounts = bankAccounts,
            onDismiss = { showReceiptDialog = false },
            onSubmit = { pid, amt, mode, bId, note ->
                viewModel.recordPaymentOrReceipt(true, pid, amt, mode, bId, note)
                showReceiptDialog = false
            }
        )
    }

    if (showExpenseDialog) {
        AddExpenseDialog(
            bankAccounts = bankAccounts,
            onDismiss = { showExpenseDialog = false },
            onSave = { cat, amt, mode, bId, note ->
                viewModel.recordExpense(cat, amt, mode, bId, note)
                showExpenseDialog = false
            }
        )
    }
}

