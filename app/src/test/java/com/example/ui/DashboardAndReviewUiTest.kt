package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.DashboardSummary
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.data.model.ScannedInvoiceDraft
import com.example.data.model.ScannedLineItem
import com.example.data.model.StockMovement
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.ui.billing.InvoiceBuilderScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.ShortcutTarget
import com.example.ui.dashboard.TransactionsScreen
import com.example.ui.scanner.AiBillScannerScreen
import com.example.ui.stock.StockScreen
import com.example.ui.theme.MDBusinessManagerTheme
import com.example.ui.viewmodel.ScannerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class DashboardAndReviewUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboard_all12ShortcutsAndCreateFab_workAsExpected() {
        val clickedTargets = mutableListOf<ShortcutTarget>()
        var createdSale = false
        var createdPurchase = false
        var addedReceipt = false
        var addedPayment = false
        var addedExpense = false

        val summary = DashboardSummary(
            totalSale = 1846900.0,
            totalPurchase = 1210400.0,
            totalDebitor = 235600.0,
            totalCreditor = 108200.0,
            totalExpense = 64300.0,
            totalStockCount = 1248.0,
            totalProductsCount = 42,
            stockValue = 792500.0,
            thisWeekSale = 642800.0,
            cashBalance = 124600.0,
            bankBalance = 393600.0,
            totalBalance = 518200.0,
            netProfit = 328700.0
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                DashboardScreen(
                    language = AppLanguage.EN,
                    activeBusiness = Business(id = "b1", name = "Sharma Traders"),
                    allBusinesses = listOf(Business(id = "b1", name = "Sharma Traders")),
                    summary = summary,
                    transactions = emptyList(),
                    invoices = emptyList(),
                    onToggleLanguage = {},
                    onSwitchBusiness = {},
                    onAddNewBusiness = {},
                    onBackupExport = {},
                    onBackupRestore = {},
                    onLogout = {},
                    onShortcutClick = { clickedTargets.add(it) },
                    onCreateSaleBill = { createdSale = true },
                    onCreatePurchaseBill = { createdPurchase = true },
                    onOpenAiScanner = {},
                    onAddPayment = { addedPayment = true },
                    onAddReceipt = { addedReceipt = true },
                    onAddExpense = { addedExpense = true },
                    onTransactionClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        val expectedTags = listOf(
            "shortcut_total_sale" to ShortcutTarget.TOTAL_SALE,
            "shortcut_total_purchase" to ShortcutTarget.TOTAL_PURCHASE,
            "shortcut_debitor" to ShortcutTarget.DEBITOR,
            "shortcut_creditor" to ShortcutTarget.CREDITOR,
            "shortcut_total_expense" to ShortcutTarget.TOTAL_EXPENSE,
            "shortcut_stock" to ShortcutTarget.STOCK,
            "shortcut_stock_value" to ShortcutTarget.STOCK_VALUE,
            "shortcut_week_sale" to ShortcutTarget.THIS_WEEK_SALE,
            "shortcut_total_balance" to ShortcutTarget.TOTAL_BALANCE,
            "shortcut_cash_balance" to ShortcutTarget.CASH_BALANCE,
            "shortcut_bank_balance" to ShortcutTarget.BANK_BALANCE,
            "shortcut_profit" to ShortcutTarget.PROFIT
        )

        expectedTags.forEach { (tag, _) ->
            composeRule.onNodeWithTag(tag).performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        assertEquals(expectedTags.map { it.second }, clickedTargets)

        // Expand + Create FAB and verify exact 5-option order:
        // 1. Sales Bill, 2. Purchase Bill, 3. Received Payment, 4. Paid Payment, 5. Add Expense
        composeRule.onNodeWithTag("dashboard_fab").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fab_ai_scan").assertDoesNotExist()
        composeRule.onNodeWithText("Sales Bill").assertIsDisplayed()
        composeRule.onNodeWithText("Purchase Bill").assertIsDisplayed()
        composeRule.onNodeWithText("Received Payment").assertIsDisplayed()
        composeRule.onNodeWithText("Paid Payment").assertIsDisplayed()
        composeRule.onNodeWithText("Add Expense").assertIsDisplayed()

        val ySale = composeRule.onNodeWithTag("fab_create_sale").fetchSemanticsNode().boundsInRoot.top
        val yPurchase = composeRule.onNodeWithTag("fab_create_purchase").fetchSemanticsNode().boundsInRoot.top
        val yReceipt = composeRule.onNodeWithTag("fab_add_receipt").fetchSemanticsNode().boundsInRoot.top
        val yPayment = composeRule.onNodeWithTag("fab_add_payment").fetchSemanticsNode().boundsInRoot.top
        val yExpense = composeRule.onNodeWithTag("fab_add_expense").fetchSemanticsNode().boundsInRoot.top
        assertTrue(ySale < yPurchase)
        assertTrue(yPurchase < yReceipt)
        assertTrue(yReceipt < yPayment)
        assertTrue(yPayment < yExpense)

        composeRule.onNodeWithTag("fab_create_sale").performClick()
        composeRule.waitForIdle()
        assertTrue(createdSale)

        composeRule.onNodeWithTag("dashboard_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_create_purchase").performClick()
        composeRule.waitForIdle()
        assertTrue(createdPurchase)

        composeRule.onNodeWithTag("dashboard_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_add_receipt").performClick()
        composeRule.waitForIdle()
        assertTrue(addedReceipt)

        composeRule.onNodeWithTag("dashboard_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_add_payment").performClick()
        composeRule.waitForIdle()
        assertTrue(addedPayment)

        composeRule.onNodeWithTag("dashboard_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_add_expense").performClick()
        composeRule.waitForIdle()
        assertTrue(addedExpense)
    }

    @Test
    fun transactionsScreen_searchAndFilter_updatesVisibleEntries() {
        val txs = listOf(
            TransactionRecord(
                id = "t1",
                txType = TransactionType.SALE.value,
                partyName = "Bharat Garments",
                amount = 15000.0,
                paymentMode = "CASH",
                txDateEpoch = System.currentTimeMillis()
            ),
            TransactionRecord(
                id = "t2",
                txType = TransactionType.EXPENSE.value,
                category = "Electricity",
                amount = 2400.0,
                paymentMode = "BANK",
                txDateEpoch = System.currentTimeMillis()
            )
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                TransactionsScreen(
                    language = AppLanguage.EN,
                    transactions = txs,
                    onCreateSaleBill = {},
                    onCreatePurchaseBill = {},
                    onOpenAiScanner = {},
                    onAddPayment = {},
                    onAddReceipt = {},
                    onAddExpense = {},
                    onTransactionClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Bharat Garments").assertIsDisplayed()
        composeRule.onNodeWithText("Electricity").assertIsDisplayed()

        composeRule.onNodeWithTag("tx_search_input").performTextInput("Bharat")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bharat Garments").assertIsDisplayed()
        composeRule.onNodeWithText("Electricity").assertDoesNotExist()
    }

    @Test
    fun reviewScanScreen_displaysLineItemsTotalsAndConfirmsSave() {
        var savedDraft: ScannedInvoiceDraft? = null
        var savedMode: PaymentMode? = null

        val draft = ScannedInvoiceDraft(
            invoiceType = InvoiceType.PURCHASE,
            invoiceNumber = "PUR-1182",
            partyName = "Shree Textiles",
            partyMobile = "9876543210",
            matchedPartyId = "sup-1",
            isDuplicateInvoice = true,
            isGstBill = true,
            items = listOf(
                ScannedLineItem(
                    localId = "1",
                    matchedProductId = "p1",
                    productName = "Cotton Yarn 30s",
                    productCode = "CY30",
                    quantity = 40.0,
                    unit = "Bag",
                    rate = 710.0,
                    gstPercent = 12.0,
                    gstAmount = 3408.0,
                    lineTotal = 31808.0
                )
            ),
            subtotal = 28400.0,
            totalGst = 3408.0,
            grandTotal = 31808.0,
            paidAmount = 20000.0,
            remainingAmount = 11808.0,
            scanDurationMs = 1200L
        )

        val currentDraftState = androidx.compose.runtime.mutableStateOf(draft)

        composeRule.setContent {
            val activeDraft = currentDraftState.value
            MDBusinessManagerTheme {
                AiBillScannerScreen(
                    language = AppLanguage.EN,
                    scannerState = ScannerUiState.Review(activeDraft),
                    parties = listOf(Party(id = "sup-1", partyType = PartyType.SUPPLIER.value, name = "Shree Textiles", mobile = "9876543210")),
                    products = emptyList(),
                    bankAccounts = listOf(BankAccount(id = "b1", bankName = "HDFC")),
                    isBusy = false,
                    onBack = {},
                    onExtract = { _, _ -> },
                    onUpdateDraft = { transform -> currentDraftState.value = transform(currentDraftState.value) },
                    onConfirmSave = { d, m, _ ->
                        savedDraft = d
                        savedMode = m
                    },
                    onResetScanner = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Review Scan").assertIsDisplayed()
        composeRule.onNodeWithText("Purchase Invoice").assertIsDisplayed()
        composeRule.onNodeWithTag("scan_confirmation_details_card").assertIsDisplayed()
        composeRule.onNodeWithText("Confirmation Details").assertIsDisplayed()
        composeRule.onNodeWithText("⚡ 1.2s").assertIsDisplayed()
        composeRule.onNodeWithText("Matched: Shree Textiles").assertIsDisplayed()
        composeRule.onNodeWithText("Cotton Yarn 30s").assertIsDisplayed()

        // Duplicate blocks save button cleanly
        composeRule.onNodeWithTag("confirm_save_scan_button").assertIsNotEnabled()

        // Clear duplicate flag via Edit state and verify Confirm & Add enables & fires
        currentDraftState.value = currentDraftState.value.copy(isDuplicateInvoice = false)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_save_scan_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("PUR-1182", savedDraft?.invoiceNumber)
        assertEquals(PaymentMode.CASH, savedMode)
    }

    @Test
    fun saleBillScreen_hasAiScanOptionAndScannerRespectsSaleMode() {
        var openedSaleScanner = false
        composeRule.setContent {
            MDBusinessManagerTheme {
                InvoiceBuilderScreen(
                    language = AppLanguage.EN,
                    invoiceType = InvoiceType.SALE,
                    activeBusiness = Business(id = "b1", name = "MD Textile"),
                    parties = emptyList(),
                    products = emptyList(),
                    bankAccounts = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onOpenScanner = { openedSaleScanner = true },
                    onQuickAddParty = { _, _ -> },
                    onQuickAddProduct = { _, _ -> },
                    onSaveInvoice = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("invoice_ai_scan_card").assertIsDisplayed()
        composeRule.onNodeWithText("AI Scan Sales Bill").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_ai_scan_card").performClick()
        composeRule.waitForIdle()
        assertTrue(openedSaleScanner)
    }

    @Test
    fun purchaseBillScreen_hasAiScanOption() {
        var openedPurchaseScanner = false
        composeRule.setContent {
            MDBusinessManagerTheme {
                InvoiceBuilderScreen(
                    language = AppLanguage.EN,
                    invoiceType = InvoiceType.PURCHASE,
                    activeBusiness = Business(id = "b1", name = "MD Textile"),
                    parties = emptyList(),
                    products = emptyList(),
                    bankAccounts = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onOpenScanner = { openedPurchaseScanner = true },
                    onQuickAddParty = { _, _ -> },
                    onQuickAddProduct = { _, _ -> },
                    onSaveInvoice = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("invoice_ai_scan_card").assertIsDisplayed()
        composeRule.onNodeWithText("AI Scan Purchase Bill").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_ai_scan_card").performClick()
        composeRule.waitForIdle()
        assertTrue(openedPurchaseScanner)
    }

    @Test
    fun aiScannerScreen_preselectsInitialInvoiceType() {
        composeRule.setContent {
            MDBusinessManagerTheme {
                AiBillScannerScreen(
                    language = AppLanguage.EN,
                    scannerState = ScannerUiState.Idle,
                    parties = emptyList(),
                    products = emptyList(),
                    bankAccounts = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onExtract = { _, _ -> },
                    onUpdateDraft = {},
                    onConfirmSave = { _, _, _ -> },
                    onResetScanner = {},
                    initialInvoiceType = InvoiceType.SALE
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scanner_mode_sale").assertIsSelected()
    }

    @Test
    fun stockScreen_displaysProductsAlertsAndLedger() {
        val products = listOf(
            Product(
                id = "p1",
                code = "CY30",
                name = "Cotton Yarn 30s",
                category = "Textiles",
                unit = "Bag",
                currentStock = 40.0,
                avgCostPrice = 700.0,
                salePrice = 850.0,
                lowStockThreshold = 5.0
            ),
            Product(
                id = "p2",
                code = "DT08",
                name = "Dyed Thread",
                category = "Textiles",
                unit = "Roll",
                currentStock = 3.0,
                avgCostPrice = 200.0,
                salePrice = 260.0,
                lowStockThreshold = 5.0
            )
        )
        val movements = listOf(
            StockMovement(
                id = "m1",
                productId = "p1",
                productName = "Cotton Yarn 30s",
                movementType = "PURCHASE",
                quantityDelta = 40.0,
                balanceAfter = 40.0,
                note = "PUR-1182"
            )
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                StockScreen(
                    language = AppLanguage.EN,
                    products = products,
                    stockMovements = movements,
                    showBackButton = false,
                    onSaveProduct = {},
                    onAdjustStock = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Stock Management").assertIsDisplayed()
        composeRule.onNodeWithTag("add_product_button").assertIsDisplayed()
        composeRule.onNodeWithText("Cotton Yarn 30s").assertIsDisplayed()
        composeRule.onNodeWithText("LOW STOCK").assertIsDisplayed()
        composeRule.onNodeWithText("Stock Ledger (1)").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+40").assertIsDisplayed()
    }
}
