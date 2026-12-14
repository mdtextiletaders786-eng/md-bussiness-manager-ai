package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiBillScannerRepository
import com.example.data.ai.ScanMediaPage
import com.example.data.contacts.ContactDeduplicator
import com.example.data.firebase.CloudRecoveryHelper
import com.example.data.firebase.CloudRecoveryResult
import com.example.data.local.BusinessDataRepository
import com.example.data.local.LocalEncryptedVaultRepository
import com.example.data.local.VaultStorageStats
import com.example.data.model.AppLanguage
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.DashboardSummary
import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.data.model.ProfitLossReport
import com.example.data.model.ScannedInvoiceDraft
import com.example.data.model.StockMovement
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.domain.AccountingCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ScannerUiState {
    data object Idle : ScannerUiState
    data object Extracting : ScannerUiState
    data class Review(val draft: ScannedInvoiceDraft) : ScannerUiState
    data class Error(val message: String) : ScannerUiState
}

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class InvoiceSaved(val invoiceId: String, val invoiceType: InvoiceType) : UiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class BusinessViewModel(
    private val repository: BusinessDataRepository,
    private val scannerRepository: AiBillScannerRepository,
    val currentUserId: String
) : ViewModel() {

    val vaultStats: StateFlow<VaultStorageStats> =
        (repository as? LocalEncryptedVaultRepository)?.vaultStats
            ?: MutableStateFlow(VaultStorageStats()).asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    private val _localLanguage = MutableStateFlow(AppLanguage.EN)
    val language: StateFlow<AppLanguage> = _localLanguage.asStateFlow()

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { err -> unwrapAndLog("observeUserProfile", err) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val businessesState: StateFlow<UiState<List<Business>>> = repository.observeBusinesses(currentUserId)
        .map<List<Business>, UiState<List<Business>>> { UiState.Success(it) }
        .catch { err ->
            val msg = unwrapAndLog("observeBusinesses", err)
            emit(UiState.Error(msg))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeBusiness: StateFlow<Business?> = combine(userProfile, businessesState) { prof, bizState ->
        val list = (bizState as? UiState.Success)?.data.orEmpty()
        if (list.isEmpty()) null
        else list.firstOrNull { it.id == prof?.activeBusinessId } ?: list.first()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private fun <T> activeBizFlow(default: T, block: (String) -> kotlinx.coroutines.flow.Flow<T>): StateFlow<T> =
        activeBusiness
            .map { it?.id.orEmpty() }
            .flatMapLatest { bizId ->
                if (bizId.isBlank()) flowOf(default)
                else block(bizId).catch { err ->
                    unwrapAndLog("bizStream", err)
                    emit(default)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), default)

    val bankAccounts: StateFlow<List<BankAccount>> = activeBizFlow(emptyList()) {
        repository.observeBankAccounts(currentUserId, it)
    }

    val parties: StateFlow<List<Party>> = activeBizFlow(emptyList()) {
        repository.observeParties(currentUserId, it)
    }

    val customers: StateFlow<List<Party>> = parties
        .map { list -> list.filter { it.partyType == PartyType.CUSTOMER.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val suppliers: StateFlow<List<Party>> = parties
        .map { list -> list.filter { it.partyType == PartyType.SUPPLIER.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val products: StateFlow<List<Product>> = activeBizFlow(emptyList()) {
        repository.observeProducts(currentUserId, it)
    }

    val invoices: StateFlow<List<Invoice>> = activeBizFlow(emptyList()) {
        repository.observeInvoices(currentUserId, it)
    }

    val transactions: StateFlow<List<TransactionRecord>> = activeBizFlow(emptyList()) {
        repository.observeTransactions(currentUserId, it)
    }

    val stockMovements: StateFlow<List<StockMovement>> = activeBizFlow(emptyList()) {
        repository.observeStockMovements(currentUserId, it)
    }

    val expenses: StateFlow<List<Expense>> = activeBizFlow(emptyList()) {
        repository.observeExpenses(currentUserId, it)
    }

    val dashboardSummary: StateFlow<DashboardSummary> = combine(
        activeBusiness,
        invoices,
        parties,
        products,
        expenses
    ) { biz, inv, pty, prod, exp ->
        AccountingCalculator.computeDashboardSummary(
            cashBalance = biz?.cashBalance ?: 0.0,
            totalBankBalance = biz?.totalBankBalance ?: 0.0,
            invoices = inv,
            parties = pty,
            products = prod,
            expenses = exp
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardSummary())

    val profitLossReport: StateFlow<ProfitLossReport> = combine(
        invoices,
        products,
        expenses
    ) { inv, prod, exp ->
        AccountingCalculator.computeProfitLossReport(inv, prod, exp)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProfitLossReport())

    init {
        viewModelScope.launch {
            userProfile.collect { prof ->
                if (prof != null) {
                    _localLanguage.value = AppLanguage.fromCode(prof.preferredLanguage)
                }
            }
        }
    }

    fun initializeUserSession(displayName: String, email: String) {
        viewModelScope.launch {
            try {
                repository.ensureUserProfile(currentUserId, displayName, email)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to load user profile"))
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_localLanguage.value == AppLanguage.EN) AppLanguage.HI else AppLanguage.EN
        _localLanguage.value = next
        viewModelScope.launch {
            try {
                repository.updateLanguagePreference(currentUserId, next.code)
            } catch (_: Exception) {
            }
        }
    }

    fun setLanguage(lang: AppLanguage) {
        _localLanguage.value = lang
        viewModelScope.launch {
            try {
                repository.updateLanguagePreference(currentUserId, lang.code)
            } catch (_: Exception) {
            }
        }
    }

    fun switchBusiness(businessId: String) {
        viewModelScope.launch {
            try {
                repository.switchActiveBusiness(currentUserId, businessId)
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to switch business"))
            }
        }
    }

    fun createBusiness(
        name: String,
        businessType: String,
        gstin: String,
        phone: String,
        address: String,
        openingCash: Double,
        openingBankName: String,
        openingBankBalance: Double,
        onComplete: () -> Unit = {}
    ) {
        runAction("Business created") {
            repository.createBusiness(
                uid = currentUserId,
                name = name,
                businessType = businessType,
                gstin = gstin,
                phone = phone,
                address = address,
                openingCash = openingCash,
                openingBankName = openingBankName,
                openingBankBalance = openingBankBalance
            )
            onComplete()
        }
    }

    fun updateBusinessProfile(business: Business, message: String = "Business profile updated") {
        runAction(message) {
            repository.updateBusinessProfile(currentUserId, business)
        }
    }

    fun saveInvoiceSettings(business: Business, message: String = "Invoice settings saved") {
        runAction(message) {
            repository.updateInvoiceSettings(currentUserId, business)
        }
    }

    fun saveParty(party: Party, onComplete: (String) -> Unit = {}) {
        val bizId = activeBusiness.value?.id ?: return
        runAction(if (party.id.isBlank()) "Party added" else "Party updated") {
            val id = repository.saveParty(currentUserId, bizId, party)
            onComplete(id)
        }
    }

    fun importPhoneContact(
        partyType: PartyType,
        name: String,
        mobile: String,
        onComplete: (savedNew: Boolean, partyId: String) -> Unit = { _, _ -> }
    ) {
        val bizId = activeBusiness.value?.id ?: return
        val cleanName = name.trim().ifBlank { mobile.trim() }
        val cleanMobile = mobile.trim()
        if (cleanName.isBlank()) return

        val existingDuplicate = ContactDeduplicator.findExistingDuplicate(
            existingParties = parties.value,
            targetType = partyType,
            contactName = cleanName,
            selectedNumber = cleanMobile
        )
        val categoryLabel = if (partyType == PartyType.CUSTOMER) "Customer" else "Supplier"
        if (existingDuplicate != null) {
            viewModelScope.launch {
                val displayPhone = existingDuplicate.mobile.ifBlank { cleanMobile }
                _events.emit(UiEvent.ShowMessage("${existingDuplicate.name} ($displayPhone) is already saved in $categoryLabel"))
                onComplete(false, existingDuplicate.id)
            }
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                val id = repository.saveParty(
                    uid = currentUserId,
                    bizId = bizId,
                    party = Party(
                        partyType = partyType.value,
                        name = cleanName,
                        mobile = cleanMobile
                    )
                )
                _events.emit(UiEvent.ShowMessage("$cleanName saved as $categoryLabel"))
                onComplete(true, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to save contact"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteParty(party: Party) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Party deleted") {
            repository.deletePartyWithSafeguard(currentUserId, bizId, party)
        }
    }

    fun saveProduct(product: Product, onComplete: (String) -> Unit = {}) {
        val bizId = activeBusiness.value?.id ?: return
        runAction(if (product.id.isBlank()) "Product added" else "Product updated") {
            val id = repository.saveProduct(currentUserId, bizId, product)
            onComplete(id)
        }
    }

    fun adjustStock(
        productId: String,
        deltaQty: Double,
        note: String,
        unitPurchaseRate: Double? = null,
        totalPurchaseAmount: Double? = null
    ) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Stock & Stock Value updated") {
            repository.adjustStock(
                uid = currentUserId,
                bizId = bizId,
                productId = productId,
                deltaQty = deltaQty,
                note = note,
                unitPurchaseRate = unitPurchaseRate,
                totalPurchaseAmount = totalPurchaseAmount
            )
        }
    }

    fun deleteProduct(product: Product) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Product deleted") {
            repository.deleteProduct(currentUserId, bizId, product)
        }
    }

    fun saveInvoice(
        invoiceType: InvoiceType,
        invoiceNumber: String,
        invoiceDateEpoch: Long,
        partyId: String,
        isGstBill: Boolean,
        isInterState: Boolean,
        items: List<InvoiceLineItem>,
        paidAmount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        source: String = "MANUAL",
        notes: String = "",
        onSaved: (String) -> Unit = {}
    ) {
        val bizId = activeBusiness.value?.id ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val invId = repository.saveInvoiceAtomic(
                    uid = currentUserId,
                    bizId = bizId,
                    invoiceType = invoiceType,
                    invoiceNumber = invoiceNumber,
                    invoiceDateEpoch = invoiceDateEpoch,
                    partyId = partyId,
                    isGstBill = isGstBill,
                    isInterState = isInterState,
                    items = items,
                    paidAmount = paidAmount,
                    paymentMode = paymentMode,
                    bankAccountId = bankAccountId,
                    source = source,
                    notes = notes
                )
                _events.emit(UiEvent.InvoiceSaved(invId, invoiceType))
                onSaved(invId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to save invoice"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun cancelInvoice(invoiceId: String, reason: String) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Invoice cancelled & reversed") {
            repository.cancelInvoiceAtomic(currentUserId, bizId, invoiceId, reason)
        }
    }

    fun updateInvoice(
        invoiceId: String,
        invoiceType: InvoiceType,
        invoiceNumber: String,
        invoiceDateEpoch: Long,
        partyId: String,
        isGstBill: Boolean,
        isInterState: Boolean,
        items: List<InvoiceLineItem>,
        paidAmount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        notes: String = "",
        onUpdated: () -> Unit = {}
    ) {
        val bizId = activeBusiness.value?.id ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.updateInvoiceAtomic(
                    uid = currentUserId,
                    bizId = bizId,
                    invoiceId = invoiceId,
                    invoiceNumber = invoiceNumber,
                    invoiceDateEpoch = invoiceDateEpoch,
                    partyId = partyId,
                    isGstBill = isGstBill,
                    isInterState = isInterState,
                    items = items,
                    paidAmount = paidAmount,
                    paymentMode = paymentMode,
                    bankAccountId = bankAccountId,
                    notes = notes
                )
                _events.emit(UiEvent.ShowMessage("${invoiceType.name} Invoice updated & saved locally!"))
                onUpdated()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to update invoice"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteInvoice(invoiceId: String) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Invoice deleted") {
            repository.deleteInvoiceAtomic(currentUserId, bizId, invoiceId)
        }
    }

    fun recordPaymentOrReceipt(
        isReceiptFromCustomer: Boolean,
        partyId: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String
    ) {
        val bizId = activeBusiness.value?.id ?: return
        runAction(if (isReceiptFromCustomer) "Receipt recorded" else "Payment recorded") {
            repository.recordPaymentOrReceipt(
                uid = currentUserId,
                bizId = bizId,
                isReceiptFromCustomer = isReceiptFromCustomer,
                partyId = partyId,
                amount = amount,
                paymentMode = paymentMode,
                bankAccountId = bankAccountId,
                note = note
            )
        }
    }

    fun recordExpense(
        category: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String
    ) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Expense recorded") {
            repository.recordExpense(currentUserId, bizId, category, amount, paymentMode, bankAccountId, note)
        }
    }

    fun recordCashBankTransfer(txType: TransactionType, amount: Double, bankAccountId: String, note: String) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Balance updated") {
            repository.recordCashBankTransfer(currentUserId, bizId, txType, amount, bankAccountId, note)
        }
    }

    fun addBankAccount(bankName: String, last4: String, ifsc: String, openingBalance: Double) {
        val bizId = activeBusiness.value?.id ?: return
        runAction("Bank account added") {
            repository.addBankAccount(currentUserId, bizId, bankName, last4, ifsc, openingBalance)
        }
    }

    // --- AI Bill Scanner ---
    fun extractInvoice(context: Context, pages: List<ScanMediaPage>, invoiceType: InvoiceType) {
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Extracting
            try {
                val draft = scannerRepository.extractInvoiceFromPages(
                    context = context,
                    pages = pages,
                    invoiceType = invoiceType,
                    existingParties = parties.value,
                    existingProducts = products.value,
                    existingInvoices = invoices.value
                )
                _scannerState.value = ScannerUiState.Review(draft)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI extraction error", e)
                _scannerState.value = ScannerUiState.Error(e.localizedMessage ?: "Failed to read bill")
            }
        }
    }

    fun updateScannedDraft(transform: (ScannedInvoiceDraft) -> ScannedInvoiceDraft) {
        val current = (_scannerState.value as? ScannerUiState.Review)?.draft ?: return
        _scannerState.value = ScannerUiState.Review(transform(current))
    }

    fun resetScanner() {
        _scannerState.value = ScannerUiState.Idle
    }

    /**
     * Confirms a human-reviewed ScannedInvoiceDraft: creates missing party/products if requested,
     * then commits the atomic invoice transaction. Never saves unverified drafts automatically.
     */
    fun confirmScannedDraft(
        draft: ScannedInvoiceDraft,
        paymentMode: PaymentMode,
        bankAccountId: String,
        onSaved: (String) -> Unit
    ) {
        val bizId = activeBusiness.value?.id ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val partyType = if (draft.invoiceType == InvoiceType.SALE) PartyType.CUSTOMER else PartyType.SUPPLIER
                val resolvedPartyId = draft.matchedPartyId?.takeIf { it.isNotBlank() } ?: repository.saveParty(
                    uid = currentUserId,
                    bizId = bizId,
                    party = Party(
                        partyType = partyType.value,
                        name = draft.partyName.ifBlank { "Walk-in ${partyType.name.lowercase()}" },
                        mobile = draft.partyMobile,
                        gstin = draft.partyGstin
                    )
                )

                val resolvedLineItems = mutableListOf<InvoiceLineItem>()
                for (item in draft.items) {
                    val prodId = item.matchedProductId?.takeIf { it.isNotBlank() } ?: repository.saveProduct(
                        uid = currentUserId,
                        bizId = bizId,
                        product = Product(
                            code = item.productCode,
                            name = item.productName.ifBlank { "Scanned Product" },
                            category = "General",
                            unit = item.unit.ifBlank { "Pcs" },
                            purchasePrice = item.rate,
                            salePrice = item.rate * 1.2,
                            gstPercent = item.gstPercent,
                            openingStock = 0.0,
                            lowStockThreshold = 5.0
                        )
                    )
                    resolvedLineItems.add(
                        AccountingCalculator.computeLineItem(
                            productId = prodId,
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
                    )
                }

                val invNumber = draft.invoiceNumber.ifBlank {
                    val biz = activeBusiness.value
                    val prefix = if (draft.invoiceType == InvoiceType.SALE) {
                        biz?.saleInvoicePrefix?.ifBlank { "INV-" } ?: "INV-"
                    } else {
                        biz?.purchaseInvoicePrefix?.ifBlank { "PUR-" } ?: "PUR-"
                    }
                    "$prefix${System.currentTimeMillis() % 100000}"
                }

                val invId = repository.saveInvoiceAtomic(
                    uid = currentUserId,
                    bizId = bizId,
                    invoiceType = draft.invoiceType,
                    invoiceNumber = invNumber,
                    invoiceDateEpoch = draft.invoiceDateEpoch,
                    partyId = resolvedPartyId,
                    isGstBill = draft.isGstBill,
                    isInterState = activeBusiness.value?.defaultInterState ?: false,
                    items = resolvedLineItems,
                    paidAmount = draft.paidAmount,
                    paymentMode = paymentMode,
                    bankAccountId = bankAccountId,
                    source = "AI_SCAN",
                    notes = activeBusiness.value?.defaultInvoiceTerms?.takeIf { it.isNotBlank() } ?: "Scanned via AI Bill Scanner"
                )
                _scannerState.value = ScannerUiState.Idle
                _events.emit(UiEvent.InvoiceSaved(invId, draft.invoiceType))
                onSaved(invId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Could not save scanned invoice"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun generateBackupJson(): String? {
        val biz = activeBusiness.value ?: return null
        return repository.exportBusinessBackupJson(
            business = biz,
            parties = parties.value,
            products = products.value,
            invoices = invoices.value,
            expenses = expenses.value,
            bankAccounts = bankAccounts.value
        )
    }

    fun restoreBackupJson(json: String) {
        runAction("Business backup restored") {
            repository.restoreBusinessFromBackupJson(currentUserId, json)
        }
    }

    private val _isRecoveringCloud = MutableStateFlow(false)
    val isRecoveringCloud: StateFlow<Boolean> = _isRecoveringCloud.asStateFlow()

    fun recoverOldCloudData(
        context: Context,
        forceAccountPicker: Boolean = false,
        onComplete: () -> Unit = {}
    ) {
        val localRepo = repository as? LocalEncryptedVaultRepository ?: return
        viewModelScope.launch {
            _isRecoveringCloud.value = true
            try {
                when (
                    val result = CloudRecoveryHelper.recoverIntoLocalVault(
                        context = context,
                        vaultRepository = localRepo,
                        targetOwnerUid = currentUserId,
                        forceAccountPicker = forceAccountPicker
                    )
                ) {
                    is CloudRecoveryResult.Success -> {
                        val s = result.summary
                        val msg = if (s.businessesImported == 0) {
                            if (_localLanguage.value == AppLanguage.HI) {
                                "${s.accountEmail.ifBlank { "इस Google अकाउंट" }} पर कोई पुराना डेटा नहीं मिला।"
                            } else {
                                "No old cloud businesses found for ${s.accountEmail.ifBlank { "this Google account" }}."
                            }
                        } else {
                            if (_localLanguage.value == AppLanguage.HI) {
                                "${s.businessesImported} बिजनेस, ${s.partiesImported} पार्टी, ${s.productsImported} प्रोडक्ट व ${s.invoicesImported} बिल मोबाइल फ़ोल्डर में वापस आ गए!"
                            } else {
                                "Restored ${s.businessesImported} business(es), ${s.partiesImported} parties, ${s.productsImported} items & ${s.invoicesImported} invoices to your mobile folder!"
                            }
                        }
                        _events.emit(UiEvent.ShowMessage(msg))
                        if (s.businessesImported > 0) {
                            onComplete()
                        }
                    }
                    is CloudRecoveryResult.Cancelled -> Unit
                    is CloudRecoveryResult.Error -> {
                        _events.emit(UiEvent.ShowMessage(result.message))
                    }
                }
            } finally {
                _isRecoveringCloud.value = false
            }
        }
    }

    private fun runAction(successMsg: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block()
                _events.emit(UiEvent.ShowMessage(successMsg))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Operation failed"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun unwrapAndLog(tag: String, error: Throwable): String {
        if (error is CancellationException) throw error
        Log.w(TAG, "Error in $tag", error)
        return error.localizedMessage ?: "Local vault error"
    }

    private companion object {
        const val TAG = "BusinessVM"
    }
}
