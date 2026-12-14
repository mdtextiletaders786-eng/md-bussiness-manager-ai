package com.example.data.local

import android.content.Context
import com.example.data.contacts.ContactDeduplicator
import com.example.data.firebase.DuplicateInvoiceException
import com.example.data.firebase.InsufficientStockException
import com.example.data.firebase.PartyHasTransactionsException
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.data.model.StockMovementType
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.domain.AccountingCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max

data class VaultStorageStats(
    val folderName: String = VaultCrypto.VAULT_FOLDER_NAME,
    val vaultFileName: String = LocalEncryptedVaultRepository.VAULT_DATA_FILENAME,
    val encryptionAlgorithm: String = "AES-256-GCM (Android Keystore)",
    val isSandboxedFromExternalApps: Boolean = true,
    val isOfflineOnly: Boolean = true,
    val lastSavedEpoch: Long = 0L,
    val vaultSizeBytes: Long = 0L,
    val totalRecordsCount: Int = 0
)

class LocalEncryptedVaultRepository internal constructor(
    private val baseFilesDir: File,
    private val crypto: VaultCrypto = VaultCrypto()
) : BusinessDataRepository {

    constructor(
        context: Context,
        crypto: VaultCrypto = VaultCrypto()
    ) : this(context.applicationContext.filesDir, crypto)

    private val writeMutex = Mutex()

    private val vaultFile: File
        get() = File(VaultCrypto.vaultFolder(baseFilesDir), VAULT_DATA_FILENAME)

    private val _dbState = MutableStateFlow(loadVaultFromDisk())
    private val _vaultStats = MutableStateFlow(buildStats(_dbState.value))
    val vaultStats: StateFlow<VaultStorageStats> = _vaultStats.asStateFlow()

    private fun loadVaultFromDisk(): VaultDatabase {
        VaultCrypto.vaultFolder(baseFilesDir) // Ensures "MD Business Manager" + .nomedia exist immediately
        val plain = crypto.readEncryptedFile(vaultFile) ?: return VaultDatabase()
        return VaultJsonSerializer.fromJsonBytes(plain)
    }

    private fun buildStats(db: VaultDatabase, savedEpoch: Long = vaultFile.lastModified()): VaultStorageStats {
        val file = vaultFile
        return VaultStorageStats(
            folderName = VaultCrypto.VAULT_FOLDER_NAME,
            vaultFileName = VAULT_DATA_FILENAME,
            encryptionAlgorithm = "AES-256-GCM (Android Keystore)",
            isSandboxedFromExternalApps = true,
            isOfflineOnly = true,
            lastSavedEpoch = if (file.exists()) savedEpoch else 0L,
            vaultSizeBytes = if (file.exists()) file.length() else 0L,
            totalRecordsCount = db.totalRecordCount()
        )
    }

    private suspend fun <T> mutateAtomic(transform: (VaultDatabase) -> Pair<VaultDatabase, T>): T =
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                val current = _dbState.value
                val (updated, result) = transform(current)
                val bytes = VaultJsonSerializer.toJsonBytes(updated)
                crypto.writeEncryptedFileAtomic(vaultFile, bytes)
                _dbState.value = updated
                _vaultStats.value = buildStats(updated, System.currentTimeMillis())
                result
            }
        }

    override fun observeUserProfile(uid: String): Flow<UserProfile?> =
        _dbState.map { db -> db.userProfiles.firstOrNull { it.userId == uid || it.id == uid } }

    override fun observeBusinesses(uid: String): Flow<List<Business>> =
        _dbState.map { db -> db.businesses.filter { it.userId == uid } }

    override fun observeBankAccounts(uid: String, bizId: String): Flow<List<BankAccount>> =
        _dbState.map { db -> db.bankAccounts.filter { it.userId == uid && it.businessId == bizId } }

    override fun observeParties(uid: String, bizId: String): Flow<List<Party>> =
        _dbState.map { db ->
            db.parties.filter { it.userId == uid && it.businessId == bizId }
                .sortedBy { it.name.lowercase() }
        }

    override fun observeProducts(uid: String, bizId: String): Flow<List<Product>> =
        _dbState.map { db ->
            db.products.filter { it.userId == uid && it.businessId == bizId }
                .sortedBy { it.name.lowercase() }
        }

    override fun observeInvoices(uid: String, bizId: String): Flow<List<Invoice>> =
        _dbState.map { db ->
            db.invoices.filter { it.userId == uid && it.businessId == bizId }
                .sortedByDescending { it.invoiceDateEpoch }
        }

    override fun observeTransactions(uid: String, bizId: String): Flow<List<TransactionRecord>> =
        _dbState.map { db ->
            db.transactions.filter { it.userId == uid && it.businessId == bizId }
                .sortedByDescending { it.txDateEpoch }
        }

    override fun observeStockMovements(uid: String, bizId: String): Flow<List<StockMovement>> =
        _dbState.map { db ->
            db.stockMovements.filter { it.userId == uid && it.businessId == bizId }
                .sortedByDescending { it.movementDateEpoch }
        }

    override fun observeExpenses(uid: String, bizId: String): Flow<List<Expense>> =
        _dbState.map { db ->
            db.expenses.filter { it.userId == uid && it.businessId == bizId }
                .sortedByDescending { it.expenseDateEpoch }
        }

    override suspend fun ensureUserProfile(uid: String, displayName: String, email: String): UserProfile =
        mutateAtomic { db ->
            val existing = db.userProfiles.firstOrNull { it.userId == uid || it.id == uid }
            if (existing != null) {
                return@mutateAtomic db to existing
            }
            val created = UserProfile(
                id = uid,
                userId = uid,
                displayName = displayName.ifBlank { "Business Owner" }.take(100),
                email = email.take(160),
                activeBusinessId = db.businesses.firstOrNull { it.userId == uid }?.id.orEmpty(),
                preferredLanguage = "en"
            )
            db.copy(userProfiles = db.userProfiles + created) to created
        }

    override suspend fun updateLanguagePreference(uid: String, languageCode: String) {
        mutateAtomic { db ->
            val existing = db.userProfiles.firstOrNull { it.userId == uid || it.id == uid }
            val nextProfiles = if (existing != null) {
                db.userProfiles.map {
                    if (it.userId == uid || it.id == uid) it.copy(preferredLanguage = languageCode) else it
                }
            } else {
                db.userProfiles + UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = "Business Owner",
                    preferredLanguage = languageCode
                )
            }
            db.copy(userProfiles = nextProfiles) to Unit
        }
    }

    override suspend fun switchActiveBusiness(uid: String, businessId: String) {
        mutateAtomic { db ->
            val nextProfiles = db.userProfiles.map {
                if (it.userId == uid || it.id == uid) it.copy(activeBusinessId = businessId) else it
            }
            db.copy(userProfiles = nextProfiles) to Unit
        }
    }

    override suspend fun createBusiness(
        uid: String,
        name: String,
        businessType: String,
        gstin: String,
        phone: String,
        address: String,
        openingCash: Double,
        openingBankName: String,
        openingBankBalance: Double
    ): String = mutateAtomic { db ->
        val bizId = "biz_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val bankId = "bank_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val safeOpeningCash = AccountingCalculator.round2(max(0.0, openingCash))
        val safeOpeningBank = AccountingCalculator.round2(max(0.0, openingBankBalance))

        val biz = Business(
            id = bizId,
            userId = uid,
            name = name.trim().ifBlank { "MD Enterprises" }.take(120),
            businessType = businessType.trim().take(80),
            gstin = gstin.trim().uppercase().take(32),
            phone = phone.trim().take(32),
            address = address.trim().take(300),
            cashBalance = safeOpeningCash,
            totalBankBalance = safeOpeningBank
        )
        val bank = BankAccount(
            id = bankId,
            userId = uid,
            businessId = bizId,
            bankName = openingBankName.ifBlank { "Primary Bank Account" }.take(100),
            openingBalance = safeOpeningBank,
            currentBalance = safeOpeningBank,
            isDefault = true
        )
        val nextProfiles = if (db.userProfiles.any { it.userId == uid || it.id == uid }) {
            db.userProfiles.map {
                if (it.userId == uid || it.id == uid) it.copy(activeBusinessId = bizId) else it
            }
        } else {
            db.userProfiles + UserProfile(
                id = uid,
                userId = uid,
                displayName = "Business Owner",
                activeBusinessId = bizId
            )
        }
        db.copy(
            userProfiles = nextProfiles,
            businesses = db.businesses + biz,
            bankAccounts = db.bankAccounts + bank
        ) to bizId
    }

    override suspend fun updateBusinessProfile(uid: String, business: Business) {
        require(business.id.isNotBlank()) { "Business ID required" }
        mutateAtomic { db ->
            val next = db.businesses.map { existing ->
                if (existing.id == business.id && existing.userId == uid) {
                    existing.copy(
                        name = business.name.trim().ifBlank { "MD Enterprises" }.take(120),
                        businessType = business.businessType.trim().take(80),
                        gstin = business.gstin.trim().uppercase().take(32),
                        phone = business.phone.trim().take(32),
                        address = business.address.trim().take(300),
                        email = business.email.trim().take(160),
                        panNumber = business.panNumber.trim().uppercase().take(20),
                        tdsTcs = business.tdsTcs.trim().take(120),
                        industryType = business.industryType.trim().take(80),
                        msmeNumber = business.msmeNumber.trim().take(60),
                        website = business.website.trim().take(160),
                        extraDetails = business.extraDetails.trim().take(300),
                        financialYearClosed = business.financialYearClosed.trim().take(40),
                        logoBase64 = business.logoBase64.take(150_000)
                    )
                } else existing
            }
            db.copy(businesses = next) to Unit
        }
    }

    override suspend fun updateInvoiceSettings(uid: String, business: Business) {
        require(business.id.isNotBlank()) { "Business ID required" }
        mutateAtomic { db ->
            val safeSalePrefix = business.saleInvoicePrefix.trim().ifBlank { "INV-" }.take(16)
            val safePurchasePrefix = business.purchaseInvoicePrefix.trim().ifBlank { "PUR-" }.take(16)
            val safePaperFormat = if (business.defaultPaperFormat == "THERMAL_80MM") "THERMAL_80MM" else "A4"
            val safeDiscountType = if (business.discountType == "BEFORE_TAX") "BEFORE_TAX" else "AFTER_TAX"
            val safeCurrency = when (business.invoiceCurrency) {
                "USD", "EUR", "AED" -> business.invoiceCurrency
                else -> "INR"
            }
            val next = db.businesses.map { existing ->
                if (existing.id == business.id && existing.userId == uid) {
                    existing.copy(
                        saleInvoicePrefix = safeSalePrefix,
                        purchaseInvoicePrefix = safePurchasePrefix,
                        saleInvoiceCounter = business.saleInvoiceCounter.coerceAtLeast(1L),
                        purchaseInvoiceCounter = business.purchaseInvoiceCounter.coerceAtLeast(1L),
                        defaultGstBill = business.defaultGstBill,
                        defaultInterState = business.defaultInterState,
                        defaultPaperFormat = safePaperFormat,
                        defaultInvoiceTerms = business.defaultInvoiceTerms.trim().take(500),
                        showBankOnInvoice = business.showBankOnInvoice,
                        showSignatureOnInvoice = business.showSignatureOnInvoice,
                        invoiceThemeStyle = business.invoiceThemeStyle.trim().ifBlank { "Classic" }.take(32),
                        invoiceThemeColor = business.invoiceThemeColor.trim().ifBlank { "#C9A227" }.take(16),
                        ewayBillEnabled = business.ewayBillEnabled,
                        gspUsername = business.gspUsername.trim().take(120),
                        showPhoneOnInvoice = business.showPhoneOnInvoice,
                        invoicePhone = business.invoicePhone.trim().take(32),
                        showEmailOnInvoice = business.showEmailOnInvoice,
                        invoiceEmail = business.invoiceEmail.trim().take(160),
                        signatureText = business.signatureText.trim().take(80),
                        signatureBase64 = business.signatureBase64.take(150_000),
                        invoiceBankAccountId = business.invoiceBankAccountId.trim().take(128),
                        paymentUpiId = business.paymentUpiId.trim().take(120),
                        discountType = safeDiscountType,
                        invoiceCustomFields = business.invoiceCustomFields.trim().take(240),
                        invoiceColumns = business.invoiceColumns.trim().take(160),
                        partyCustomFields = business.partyCustomFields.trim().take(240),
                        showPartyBalanceOnInvoice = business.showPartyBalanceOnInvoice,
                        showItemDescriptionOnInvoice = business.showItemDescriptionOnInvoice,
                        enableFreeQuantity = business.enableFreeQuantity,
                        invoiceCurrency = safeCurrency,
                        autoPrintOnSave = business.autoPrintOnSave,
                        shareIncludePdf = business.shareIncludePdf,
                        shareIncludePaymentNote = business.shareIncludePaymentNote
                    )
                } else existing
            }
            db.copy(businesses = next) to Unit
        }
    }

    override suspend fun saveParty(uid: String, bizId: String, party: Party): String =
        mutateAtomic { db ->
            val isCreate = party.id.isBlank()
            if (isCreate) {
                val existingInCategory = db.parties.filter {
                    it.userId == uid && it.businessId == bizId && it.partyType == party.partyType
                }
                val dup = ContactDeduplicator.findExistingDuplicate(
                    existingParties = existingInCategory,
                    targetType = PartyType.fromValue(party.partyType),
                    contactName = party.name,
                    selectedNumber = party.mobile
                )
                if (dup != null) {
                    return@mutateAtomic db to dup.id
                }
                val partyId = "pty_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val codePrefix = if (party.partyType == PartyType.SUPPLIER.value) "SUP" else "CUS"
                val partyCode = party.partyCode.ifBlank { "$codePrefix-${(1000..9999).random()}" }.take(40)
                val openBal = AccountingCalculator.round2(party.openingBalance)
                val created = Party(
                    id = partyId,
                    userId = uid,
                    businessId = bizId,
                    partyType = party.partyType,
                    partyCode = partyCode,
                    name = party.name.trim().take(120),
                    contactPerson = party.contactPerson.trim().take(120),
                    businessName = party.businessName.trim().take(120),
                    mobile = party.mobile.trim().take(32),
                    whatsapp = party.whatsapp.trim().take(32),
                    address = party.address.trim().take(300),
                    gstin = party.gstin.trim().uppercase().take(32),
                    openingBalance = openBal,
                    currentBalance = openBal,
                    notes = party.notes.trim().take(500)
                )
                db.copy(parties = db.parties + created) to partyId
            } else {
                val nextParties = db.parties.map { existing ->
                    if (existing.id == party.id && existing.userId == uid && existing.businessId == bizId) {
                        existing.copy(
                            name = party.name.trim().take(120),
                            contactPerson = party.contactPerson.trim().take(120),
                            businessName = party.businessName.trim().take(120),
                            mobile = party.mobile.trim().take(32),
                            whatsapp = party.whatsapp.trim().take(32),
                            address = party.address.trim().take(300),
                            gstin = party.gstin.trim().uppercase().take(32),
                            notes = party.notes.trim().take(500)
                        )
                    } else existing
                }
                db.copy(parties = nextParties) to party.id
            }
        }

    override suspend fun deletePartyWithSafeguard(uid: String, bizId: String, party: Party) {
        mutateAtomic { db ->
            val hasLinkedInv = db.invoices.any { it.userId == uid && it.businessId == bizId && it.partyId == party.id }
            val hasLinkedTx = db.transactions.any { it.userId == uid && it.businessId == bizId && it.partyId == party.id }
            if (hasLinkedInv || hasLinkedTx) {
                throw PartyHasTransactionsException(party.name)
            }
            db.copy(
                parties = db.parties.filterNot { it.id == party.id && it.userId == uid && it.businessId == bizId }
            ) to Unit
        }
    }

    override suspend fun saveProduct(uid: String, bizId: String, product: Product): String =
        mutateAtomic { db ->
            val isCreate = product.id.isBlank()
            val safeCode = product.code.ifBlank { "SKU-${(1000..9999).random()}" }.take(60)
            val safeOpen = max(0.0, product.openingStock)
            val safePurchase = AccountingCalculator.round2(max(0.0, product.purchasePrice))
            val safeSale = AccountingCalculator.round2(max(0.0, product.salePrice))

            if (isCreate) {
                val prodId = "prd_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val stockVal = AccountingCalculator.round2(safeOpen * safePurchase)
                val created = Product(
                    id = prodId,
                    userId = uid,
                    businessId = bizId,
                    code = safeCode,
                    name = product.name.trim().take(140),
                    category = product.category.trim().ifBlank { "General" }.take(80),
                    unit = product.unit.trim().ifBlank { "Pcs" }.take(30),
                    purchasePrice = safePurchase,
                    avgCostPrice = safePurchase,
                    salePrice = safeSale,
                    gstPercent = product.gstPercent.coerceIn(0.0, 100.0),
                    openingStock = safeOpen,
                    currentStock = safeOpen,
                    lowStockThreshold = max(0.0, product.lowStockThreshold),
                    stockValue = stockVal
                )
                val newMovs = if (safeOpen > 0.0) {
                    listOf(
                        StockMovement(
                            id = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            userId = uid,
                            businessId = bizId,
                            productId = prodId,
                            productName = created.name,
                            movementType = StockMovementType.OPENING.value,
                            quantityDelta = safeOpen,
                            unitCost = safePurchase,
                            balanceAfter = safeOpen,
                            referenceId = prodId,
                            note = "Opening stock",
                            movementDateEpoch = System.currentTimeMillis()
                        )
                    )
                } else emptyList()

                db.copy(
                    products = db.products + created,
                    stockMovements = db.stockMovements + newMovs
                ) to prodId
            } else {
                val nextProducts = db.products.map { existing ->
                    if (existing.id == product.id && existing.userId == uid && existing.businessId == bizId) {
                        val shouldSyncAvg = existing.avgCostPrice <= 0.0 ||
                            abs(existing.avgCostPrice - existing.purchasePrice) < 0.01
                        val nextAvg = if (shouldSyncAvg) safePurchase else existing.avgCostPrice
                        val nextVal = AccountingCalculator.round2(existing.currentStock * nextAvg)
                        existing.copy(
                            code = safeCode,
                            name = product.name.trim().take(140),
                            category = product.category.trim().ifBlank { "General" }.take(80),
                            unit = product.unit.trim().ifBlank { "Pcs" }.take(30),
                            purchasePrice = safePurchase,
                            avgCostPrice = nextAvg,
                            stockValue = nextVal,
                            salePrice = safeSale,
                            gstPercent = product.gstPercent.coerceIn(0.0, 100.0),
                            lowStockThreshold = max(0.0, product.lowStockThreshold)
                        )
                    } else existing
                }
                db.copy(products = nextProducts) to product.id
            }
        }

    override suspend fun adjustStock(
        uid: String,
        bizId: String,
        productId: String,
        deltaQty: Double,
        note: String,
        unitPurchaseRate: Double?,
        totalPurchaseAmount: Double?
    ) {
        mutateAtomic { db ->
            val prod = db.products.firstOrNull { it.id == productId && it.userId == uid && it.businessId == bizId }
                ?: throw IllegalStateException("Product not found")
            val nextStock = AccountingCalculator.round2(prod.currentStock + deltaQty)
            if (nextStock < 0.0) {
                throw InsufficientStockException(prod.name, prod.currentStock, -deltaQty)
            }

            val isAddition = deltaQty > 0.0
            val hasExplicitPurchaseCost = isAddition && (totalPurchaseAmount != null || unitPurchaseRate != null)
            val effectiveUnitCost = when {
                !isAddition -> prod.avgCostPrice
                totalPurchaseAmount != null && deltaQty > 0.0 ->
                    AccountingCalculator.round2(max(0.0, totalPurchaseAmount) / deltaQty)
                unitPurchaseRate != null ->
                    AccountingCalculator.round2(max(0.0, unitPurchaseRate))
                else -> prod.avgCostPrice
            }
            val effectiveTotalPurchase = if (isAddition) {
                when {
                    totalPurchaseAmount != null -> AccountingCalculator.round2(max(0.0, totalPurchaseAmount))
                    else -> AccountingCalculator.round2(deltaQty * effectiveUnitCost)
                }
            } else 0.0

            val nextAvgCost = if (isAddition) {
                if (prod.currentStock <= 0.0) {
                    effectiveUnitCost
                } else if (hasExplicitPurchaseCost) {
                    AccountingCalculator.computeNewWeightedAverageCost(
                        existingQty = prod.currentStock,
                        existingAvgCost = prod.avgCostPrice,
                        incomingQty = deltaQty,
                        incomingUnitCost = effectiveUnitCost
                    )
                } else {
                    prod.avgCostPrice
                }
            } else {
                prod.avgCostPrice
            }

            val nextPurchasePrice = if (hasExplicitPurchaseCost && effectiveUnitCost > 0.0) {
                effectiveUnitCost
            } else {
                prod.purchasePrice
            }
            val nextVal = AccountingCalculator.round2(nextStock * nextAvgCost)

            val resolvedNote = note.trim().ifBlank {
                if (isAddition && hasExplicitPurchaseCost) {
                    "Stock added • Purchase ₹${"%.2f".format(effectiveTotalPurchase)}"
                } else {
                    "Manual stock adjustment"
                }
            }.take(300)

            val mov = StockMovement(
                id = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = uid,
                businessId = bizId,
                productId = prod.id,
                productName = prod.name,
                movementType = if (isAddition && hasExplicitPurchaseCost) StockMovementType.STOCK_IN.value else StockMovementType.ADJUSTMENT.value,
                quantityDelta = AccountingCalculator.round2(deltaQty),
                unitCost = effectiveUnitCost,
                balanceAfter = nextStock,
                referenceId = productId,
                note = resolvedNote,
                movementDateEpoch = System.currentTimeMillis()
            )
            val nextProducts = db.products.map {
                if (it.id == productId && it.userId == uid && it.businessId == bizId) {
                    it.copy(
                        purchasePrice = nextPurchasePrice,
                        avgCostPrice = nextAvgCost,
                        currentStock = nextStock,
                        stockValue = nextVal
                    )
                } else it
            }
            db.copy(
                products = nextProducts,
                stockMovements = db.stockMovements + mov
            ) to Unit
        }
    }

    override suspend fun deleteProduct(uid: String, bizId: String, product: Product) {
        require(product.id.isNotBlank()) { "Product ID required" }
        mutateAtomic { db ->
            db.copy(
                products = db.products.filterNot { it.id == product.id && it.userId == uid && it.businessId == bizId },
                stockMovements = db.stockMovements.filterNot { it.productId == product.id && it.userId == uid && it.businessId == bizId }
            ) to Unit
        }
    }

    override suspend fun saveInvoiceAtomic(
        uid: String,
        bizId: String,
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
        source: String,
        notes: String
    ): String = mutateAtomic { db ->
        require(items.isNotEmpty()) { "Invoice must contain at least one item." }
        val cleanNumber = invoiceNumber.trim().take(60)
        require(cleanNumber.isNotBlank()) { "Invoice number is required." }

        val hasDup = db.invoices.any {
            it.userId == uid && it.businessId == bizId &&
                it.status == "ACTIVE" &&
                it.invoiceType == invoiceType.value &&
                it.invoiceNumber.equals(cleanNumber, ignoreCase = false)
        }
        if (hasDup) throw DuplicateInvoiceException(cleanNumber)

        val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
            ?: throw IllegalStateException("Business not found")
        val party = db.parties.firstOrNull { it.id == partyId && it.userId == uid && it.businessId == bizId }
            ?: throw IllegalStateException("Party not found")
        val expectedPartyType = if (invoiceType == InvoiceType.SALE) PartyType.CUSTOMER.value else PartyType.SUPPLIER.value
        require(party.partyType == expectedPartyType) { "Party type mismatch: expected $expectedPartyType" }

        val useBank = paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank() && paidAmount > 0.0
        val bankAccount = if (useBank) {
            db.bankAccounts.firstOrNull { it.id == bankAccountId && it.userId == uid && it.businessId == bizId }
        } else null

        val invId = "inv_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val distinctProductIds = items.map { it.productId }.distinct()
        val updatedProductsMap = db.products.associateBy { it.id }.toMutableMap()
        val finalizedItems = mutableListOf<InvoiceLineItem>()
        val newMovements = mutableListOf<StockMovement>()
        var totalCogs = 0.0

        val qtyByProduct = items.groupBy { it.productId }.mapValues { entry -> entry.value.sumOf { it.quantity } }

        for (pid in distinctProductIds) {
            val prod = updatedProductsMap[pid]?.takeIf { it.userId == uid && it.businessId == bizId }
                ?: throw IllegalStateException("Product $pid not found")
            val lineGroup = items.filter { it.productId == pid }
            val totalQty = qtyByProduct[pid] ?: 0.0

            if (invoiceType == InvoiceType.SALE) {
                if (prod.currentStock < totalQty) {
                    throw InsufficientStockException(prod.name, prod.currentStock, totalQty)
                }
                val nextStock = AccountingCalculator.round2(prod.currentStock - totalQty)
                val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)
                updatedProductsMap[pid] = prod.copy(currentStock = nextStock, stockValue = nextVal)

                for (rawItem in lineGroup) {
                    val computed = AccountingCalculator.computeLineItem(
                        productId = prod.id,
                        productCode = prod.code,
                        productName = prod.name,
                        unit = rawItem.unit.ifBlank { prod.unit },
                        quantity = rawItem.quantity,
                        rate = rawItem.rate,
                        discountAmount = rawItem.discountAmount,
                        gstPercent = rawItem.gstPercent,
                        isGstBill = isGstBill,
                        costAtSale = prod.avgCostPrice
                    )
                    totalCogs += AccountingCalculator.round2(prod.avgCostPrice * rawItem.quantity)
                    finalizedItems.add(computed)
                }
                newMovements.add(
                    StockMovement(
                        id = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        userId = uid,
                        businessId = bizId,
                        productId = prod.id,
                        productName = prod.name,
                        movementType = StockMovementType.STOCK_OUT.value,
                        quantityDelta = AccountingCalculator.round2(-totalQty),
                        unitCost = prod.avgCostPrice,
                        balanceAfter = nextStock,
                        referenceId = invId,
                        note = "Sale $cleanNumber to ${party.name}",
                        movementDateEpoch = invoiceDateEpoch
                    )
                )
            } else {
                var runningQty = prod.currentStock
                var runningAvg = prod.avgCostPrice
                var latestPurchaseRate = prod.purchasePrice

                for (rawItem in lineGroup) {
                    val computed = AccountingCalculator.computeLineItem(
                        productId = prod.id,
                        productCode = prod.code,
                        productName = prod.name,
                        unit = rawItem.unit.ifBlank { prod.unit },
                        quantity = rawItem.quantity,
                        rate = rawItem.rate,
                        discountAmount = rawItem.discountAmount,
                        gstPercent = rawItem.gstPercent,
                        isGstBill = isGstBill,
                        costAtSale = rawItem.rate
                    )
                    val netUnitCost = if (rawItem.quantity > 0.0) {
                        max(0.0, (rawItem.quantity * rawItem.rate - rawItem.discountAmount) / rawItem.quantity)
                    } else rawItem.rate
                    runningAvg = AccountingCalculator.computeNewWeightedAverageCost(
                        existingQty = runningQty,
                        existingAvgCost = runningAvg,
                        incomingQty = rawItem.quantity,
                        incomingUnitCost = netUnitCost
                    )
                    runningQty = AccountingCalculator.round2(runningQty + rawItem.quantity)
                    latestPurchaseRate = AccountingCalculator.round2(netUnitCost)
                    finalizedItems.add(computed)
                }
                val nextVal = AccountingCalculator.round2(runningQty * runningAvg)
                updatedProductsMap[pid] = prod.copy(
                    purchasePrice = latestPurchaseRate,
                    avgCostPrice = runningAvg,
                    currentStock = runningQty,
                    stockValue = nextVal
                )
                newMovements.add(
                    StockMovement(
                        id = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        userId = uid,
                        businessId = bizId,
                        productId = prod.id,
                        productName = prod.name,
                        movementType = StockMovementType.STOCK_IN.value,
                        quantityDelta = AccountingCalculator.round2(totalQty),
                        unitCost = latestPurchaseRate,
                        balanceAfter = runningQty,
                        referenceId = invId,
                        note = "Purchase $cleanNumber from ${party.name}",
                        movementDateEpoch = invoiceDateEpoch
                    )
                )
            }
        }

        val subtotal = AccountingCalculator.round2(finalizedItems.sumOf { it.quantity * it.rate })
        val totalDiscount = AccountingCalculator.round2(finalizedItems.sumOf { it.discountAmount })
        val totalGst = AccountingCalculator.round2(finalizedItems.sumOf { it.gstAmount })
        val grandTotal = AccountingCalculator.round2(finalizedItems.sumOf { it.lineTotal })
        val effectivePaid = if (paymentMode == PaymentMode.CREDIT) 0.0 else paidAmount.coerceIn(0.0, grandTotal)
        val remaining = AccountingCalculator.round2(max(0.0, grandTotal - effectivePaid))
        val effectiveMode = if (effectivePaid <= 0.0) PaymentMode.CREDIT else paymentMode

        var nextCash = biz.cashBalance
        var nextTotalBank = biz.totalBankBalance
        var nextBankAccounts = db.bankAccounts
        if (effectivePaid > 0.0) {
            val sign = if (invoiceType == InvoiceType.SALE) 1.0 else -1.0
            if (effectiveMode == PaymentMode.CASH) {
                nextCash = AccountingCalculator.round2(nextCash + sign * effectivePaid)
            } else if (effectiveMode == PaymentMode.BANK && bankAccount != null) {
                val nextBankBal = AccountingCalculator.round2(bankAccount.currentBalance + sign * effectivePaid)
                nextTotalBank = AccountingCalculator.round2(nextTotalBank + sign * effectivePaid)
                nextBankAccounts = db.bankAccounts.map {
                    if (it.id == bankAccount.id) it.copy(currentBalance = nextBankBal) else it
                }
            }
        }

        val nextBusinesses = db.businesses.map {
            if (it.id == bizId) {
                it.copy(
                    cashBalance = nextCash,
                    totalBankBalance = nextTotalBank,
                    saleInvoiceCounter = if (invoiceType == InvoiceType.SALE) it.saleInvoiceCounter + 1L else it.saleInvoiceCounter,
                    purchaseInvoiceCounter = if (invoiceType == InvoiceType.PURCHASE) it.purchaseInvoiceCounter + 1L else it.purchaseInvoiceCounter
                )
            } else it
        }

        val nextParties = db.parties.map {
            if (it.id == party.id) {
                it.copy(
                    currentBalance = AccountingCalculator.round2(it.currentBalance + remaining),
                    totalVolume = AccountingCalculator.round2(it.totalVolume + grandTotal),
                    totalSettled = AccountingCalculator.round2(it.totalSettled + effectivePaid)
                )
            } else it
        }

        val createdInvoice = Invoice(
            id = invId,
            userId = uid,
            businessId = bizId,
            invoiceType = invoiceType.value,
            invoiceNumber = cleanNumber,
            invoiceDateEpoch = invoiceDateEpoch,
            partyId = party.id,
            partyName = party.name,
            partyMobile = party.mobile,
            isGstBill = isGstBill,
            isInterState = isInterState,
            items = finalizedItems,
            subtotal = subtotal,
            totalDiscount = totalDiscount,
            totalGst = totalGst,
            grandTotal = grandTotal,
            paidAmount = effectivePaid,
            remainingAmount = remaining,
            cogsTotal = AccountingCalculator.round2(totalCogs),
            paymentMode = effectiveMode.value,
            bankAccountId = bankAccount?.id ?: "",
            source = source,
            status = "ACTIVE",
            notes = notes.trim().take(500)
        )

        val createdTx = TransactionRecord(
            id = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userId = uid,
            businessId = bizId,
            txType = if (invoiceType == InvoiceType.SALE) TransactionType.SALE.value else TransactionType.PURCHASE.value,
            referenceId = invId,
            partyId = party.id,
            partyName = party.name,
            bankAccountId = bankAccount?.id ?: "",
            category = if (invoiceType == InvoiceType.SALE) "Sales Bill" else "Purchase Bill",
            amount = grandTotal,
            paymentMode = effectiveMode.value,
            note = "$cleanNumber • Paid ₹${effectivePaid.toLong()} / Bal ₹${remaining.toLong()}",
            txDateEpoch = invoiceDateEpoch
        )

        db.copy(
            businesses = nextBusinesses,
            bankAccounts = nextBankAccounts,
            parties = nextParties,
            products = db.products.map { updatedProductsMap[it.id] ?: it },
            invoices = db.invoices + createdInvoice,
            stockMovements = db.stockMovements + newMovements,
            transactions = db.transactions + createdTx
        ) to invId
    }

    override suspend fun cancelInvoiceAtomic(uid: String, bizId: String, invoiceId: String, reason: String) {
        mutateAtomic { db ->
            val inv = db.invoices.firstOrNull { it.id == invoiceId && it.userId == uid && it.businessId == bizId }
                ?: throw IllegalStateException("Invoice not found")
            require(inv.status == "ACTIVE") { "Invoice is already cancelled." }

            val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
                ?: throw IllegalStateException("Business not found")
            val party = db.parties.firstOrNull { it.id == inv.partyId && it.userId == uid && it.businessId == bizId }
            val useBank = inv.paymentMode == PaymentMode.BANK.value && inv.bankAccountId.isNotBlank() && inv.paidAmount > 0.0
            val bankAccount = if (useBank) db.bankAccounts.firstOrNull { it.id == inv.bankAccountId } else null

            val now = System.currentTimeMillis()
            val isSale = inv.invoiceType == InvoiceType.SALE.value
            val distinctPids = inv.items.map { it.productId }.distinct()
            val qtyByProduct = inv.items.groupBy { it.productId }.mapValues { e -> e.value.sumOf { it.quantity } }
            val prodMap = db.products.associateBy { it.id }.toMutableMap()
            val revMovs = mutableListOf<StockMovement>()

            for (pid in distinctPids) {
                val prod = prodMap[pid] ?: continue
                val qty = qtyByProduct[pid] ?: 0.0
                val delta = if (isSale) qty else -qty
                val nextStock = AccountingCalculator.round2(prod.currentStock + delta)
                if (nextStock < 0.0) throw InsufficientStockException(prod.name, prod.currentStock, qty)
                val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)
                prodMap[pid] = prod.copy(currentStock = nextStock, stockValue = nextVal)
                revMovs.add(
                    StockMovement(
                        id = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        userId = uid,
                        businessId = bizId,
                        productId = prod.id,
                        productName = prod.name,
                        movementType = StockMovementType.REVERSAL.value,
                        quantityDelta = delta,
                        unitCost = prod.avgCostPrice,
                        balanceAfter = nextStock,
                        referenceId = inv.id,
                        note = "Reversal for cancelled ${inv.invoiceNumber}",
                        movementDateEpoch = now
                    )
                )
            }

            var nextCash = biz.cashBalance
            var nextTotalBank = biz.totalBankBalance
            var nextBanks = db.bankAccounts
            if (inv.paidAmount > 0.0) {
                val reverseSign = if (isSale) -1.0 else 1.0
                if (inv.paymentMode == PaymentMode.CASH.value) {
                    nextCash = AccountingCalculator.round2(nextCash + reverseSign * inv.paidAmount)
                } else if (bankAccount != null) {
                    val nextBankBal = AccountingCalculator.round2(bankAccount.currentBalance + reverseSign * inv.paidAmount)
                    nextTotalBank = AccountingCalculator.round2(nextTotalBank + reverseSign * inv.paidAmount)
                    nextBanks = db.bankAccounts.map {
                        if (it.id == bankAccount.id) it.copy(currentBalance = nextBankBal) else it
                    }
                }
            }

            val nextBusinesses = db.businesses.map {
                if (it.id == bizId) it.copy(cashBalance = nextCash, totalBankBalance = nextTotalBank) else it
            }
            val nextParties = if (party != null) {
                db.parties.map {
                    if (it.id == party.id) {
                        it.copy(
                            currentBalance = AccountingCalculator.round2(it.currentBalance - inv.remainingAmount),
                            totalVolume = AccountingCalculator.round2(max(0.0, it.totalVolume - inv.grandTotal)),
                            totalSettled = AccountingCalculator.round2(max(0.0, it.totalSettled - inv.paidAmount))
                        )
                    } else it
                }
            } else db.parties

            val nextInvoices = db.invoices.map {
                if (it.id == invoiceId) {
                    it.copy(status = "CANCELLED", notes = reason.ifBlank { "Cancelled with reversal entry" }.take(500))
                } else it
            }
            val revTx = TransactionRecord(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = uid,
                businessId = bizId,
                txType = TransactionType.REVERSAL.value,
                referenceId = inv.id,
                partyId = inv.partyId,
                partyName = inv.partyName,
                bankAccountId = inv.bankAccountId,
                category = "Invoice Reversal",
                amount = inv.grandTotal,
                paymentMode = inv.paymentMode,
                note = "Cancelled ${inv.invoiceNumber}: ${reason.ifBlank { "Reversed" }}",
                txDateEpoch = now
            )

            db.copy(
                businesses = nextBusinesses,
                bankAccounts = nextBanks,
                parties = nextParties,
                products = db.products.map { prodMap[it.id] ?: it },
                invoices = nextInvoices,
                stockMovements = db.stockMovements + revMovs,
                transactions = db.transactions + revTx
            ) to Unit
        }
    }

    override suspend fun updateInvoiceAtomic(
        uid: String,
        bizId: String,
        invoiceId: String,
        invoiceNumber: String,
        invoiceDateEpoch: Long,
        partyId: String,
        isGstBill: Boolean,
        isInterState: Boolean,
        items: List<InvoiceLineItem>,
        paidAmount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        notes: String
    ) {
        require(invoiceId.isNotBlank()) { "Invoice ID is required." }
        require(items.isNotEmpty()) { "Invoice must contain at least one item." }
        val cleanNumber = invoiceNumber.trim().take(60)
        require(cleanNumber.isNotBlank()) { "Invoice number is required." }

        mutateAtomic { db ->
            val inv = db.invoices.firstOrNull { it.id == invoiceId && it.userId == uid && it.businessId == bizId }
                ?: throw IllegalStateException("Invoice not found")
            require(inv.status == "ACTIVE") { "Cancelled invoices cannot be edited." }
            val isSale = inv.invoiceType == InvoiceType.SALE.value

            val dup = db.invoices.any {
                it.id != invoiceId && it.userId == uid && it.businessId == bizId &&
                    it.status == "ACTIVE" && it.invoiceType == inv.invoiceType &&
                    it.invoiceNumber == cleanNumber
            }
            if (dup) throw DuplicateInvoiceException(cleanNumber)

            val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
                ?: throw IllegalStateException("Business not found")
            val newParty = db.parties.firstOrNull { it.id == partyId && it.userId == uid && it.businessId == bizId }
                ?: throw IllegalStateException("Selected party not found")
            val expectedPartyType = if (isSale) PartyType.CUSTOMER.value else PartyType.SUPPLIER.value
            require(newParty.partyType == expectedPartyType) { "Party type mismatch: expected $expectedPartyType" }

            val allPids = (inv.items.map { it.productId } + items.map { it.productId }).filter { it.isNotBlank() }.distinct()
            val prodMap = db.products.associateBy { it.id }.toMutableMap()
            var totalCogs = 0.0
            val finalizedItems = mutableListOf<InvoiceLineItem>()
            val newMovs = mutableListOf<StockMovement>()

            for (pid in allPids) {
                val prod = prodMap[pid]?.takeIf { it.userId == uid && it.businessId == bizId }
                val newLinesForPid = items.filter { it.productId == pid }
                if (prod == null) {
                    if (newLinesForPid.isNotEmpty()) throw IllegalStateException("Product $pid not found")
                    continue
                }

                val oldLinesForPid = inv.items.filter { it.productId == pid }
                val oldQty = oldLinesForPid.sumOf { it.quantity }
                val newQty = newLinesForPid.sumOf { it.quantity }

                val finalStock: Double
                val finalAvgCost: Double
                val finalPurchasePrice: Double

                if (isSale) {
                    val restoredStock = prod.currentStock + oldQty
                    if (restoredStock + 1e-6 < newQty) {
                        throw InsufficientStockException(prod.name, restoredStock, newQty)
                    }
                    finalStock = AccountingCalculator.round2(max(0.0, restoredStock - newQty))
                    finalAvgCost = prod.avgCostPrice
                    finalPurchasePrice = prod.purchasePrice
                    for (rawItem in newLinesForPid) {
                        val computed = AccountingCalculator.computeLineItem(
                            productId = prod.id,
                            productCode = prod.code,
                            productName = prod.name,
                            unit = rawItem.unit.ifBlank { prod.unit },
                            quantity = rawItem.quantity,
                            rate = rawItem.rate,
                            discountAmount = rawItem.discountAmount,
                            gstPercent = rawItem.gstPercent,
                            isGstBill = isGstBill,
                            costAtSale = prod.avgCostPrice
                        )
                        totalCogs += AccountingCalculator.round2(prod.avgCostPrice * rawItem.quantity)
                        finalizedItems.add(computed)
                    }
                } else {
                    val oldNetCostTotal = oldLinesForPid.sumOf { max(0.0, it.quantity * it.rate - it.discountAmount) }
                    val baseStock = prod.currentStock - oldQty
                    if (baseStock + newQty < -1e-6) {
                        throw InsufficientStockException(prod.name, prod.currentStock, max(0.0, oldQty - newQty))
                    }
                    val prevTotalVal = prod.currentStock * prod.avgCostPrice - oldNetCostTotal
                    var runningAvg = if (baseStock > 0.0 && prevTotalVal > 0.0) {
                        AccountingCalculator.round2(prevTotalVal / baseStock)
                    } else prod.purchasePrice
                    var wacQty = max(0.0, baseStock)
                    var latestPurchaseRate = if (newLinesForPid.isEmpty()) runningAvg else prod.purchasePrice

                    for (rawItem in newLinesForPid) {
                        val computed = AccountingCalculator.computeLineItem(
                            productId = prod.id,
                            productCode = prod.code,
                            productName = prod.name,
                            unit = rawItem.unit.ifBlank { prod.unit },
                            quantity = rawItem.quantity,
                            rate = rawItem.rate,
                            discountAmount = rawItem.discountAmount,
                            gstPercent = rawItem.gstPercent,
                            isGstBill = isGstBill,
                            costAtSale = rawItem.rate
                        )
                        val netUnitCost = if (rawItem.quantity > 0.0) {
                            max(0.0, (rawItem.quantity * rawItem.rate - rawItem.discountAmount) / rawItem.quantity)
                        } else rawItem.rate
                        runningAvg = AccountingCalculator.computeNewWeightedAverageCost(
                            existingQty = wacQty,
                            existingAvgCost = runningAvg,
                            incomingQty = rawItem.quantity,
                            incomingUnitCost = netUnitCost
                        )
                        wacQty = AccountingCalculator.round2(wacQty + rawItem.quantity)
                        latestPurchaseRate = AccountingCalculator.round2(netUnitCost)
                        finalizedItems.add(computed)
                    }

                    finalStock = AccountingCalculator.round2(max(0.0, baseStock + newQty))
                    finalAvgCost = runningAvg
                    finalPurchasePrice = latestPurchaseRate
                }

                val finalStockVal = AccountingCalculator.round2(finalStock * finalAvgCost)
                prodMap[pid] = prod.copy(
                    purchasePrice = finalPurchasePrice,
                    avgCostPrice = finalAvgCost,
                    currentStock = finalStock,
                    stockValue = finalStockVal
                )

                val netDelta = AccountingCalculator.round2(finalStock - prod.currentStock)
                if (abs(netDelta) > 0.0001) {
                    newMovs.add(
                        StockMovement(
                            id = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            userId = uid,
                            businessId = bizId,
                            productId = prod.id,
                            productName = prod.name,
                            movementType = StockMovementType.ADJUSTMENT.value,
                            quantityDelta = netDelta,
                            unitCost = finalAvgCost,
                            balanceAfter = finalStock,
                            referenceId = inv.id,
                            note = "Edited $cleanNumber",
                            movementDateEpoch = invoiceDateEpoch
                        )
                    )
                }
            }

            val subtotal = AccountingCalculator.round2(finalizedItems.sumOf { it.quantity * it.rate })
            val totalDiscount = AccountingCalculator.round2(finalizedItems.sumOf { it.discountAmount })
            val totalGst = AccountingCalculator.round2(finalizedItems.sumOf { it.gstAmount })
            val grandTotal = AccountingCalculator.round2(finalizedItems.sumOf { it.lineTotal })
            val effectivePaid = if (paymentMode == PaymentMode.CREDIT) 0.0 else paidAmount.coerceIn(0.0, grandTotal)
            val remaining = AccountingCalculator.round2(max(0.0, grandTotal - effectivePaid))
            val effectiveMode = if (effectivePaid <= 0.0) PaymentMode.CREDIT else paymentMode

            val bankMap = db.bankAccounts.associateBy { it.id }.toMutableMap()
            var nextCash = biz.cashBalance
            var nextTotalBank = biz.totalBankBalance

            if (inv.paidAmount > 0.0) {
                val revSign = if (isSale) -1.0 else 1.0
                if (inv.paymentMode == PaymentMode.CASH.value) {
                    nextCash = AccountingCalculator.round2(nextCash + revSign * inv.paidAmount)
                } else if (inv.bankAccountId.isNotBlank()) {
                    bankMap[inv.bankAccountId]?.let { oldB ->
                        bankMap[inv.bankAccountId] = oldB.copy(
                            currentBalance = AccountingCalculator.round2(oldB.currentBalance + revSign * inv.paidAmount)
                        )
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + revSign * inv.paidAmount)
                    }
                }
            }

            val resolvedBankId = if (effectiveMode == PaymentMode.BANK && bankAccountId.isNotBlank() && bankMap[bankAccountId] != null) {
                bankAccountId
            } else ""

            if (effectivePaid > 0.0) {
                val newSign = if (isSale) 1.0 else -1.0
                if (effectiveMode == PaymentMode.CASH) {
                    nextCash = AccountingCalculator.round2(nextCash + newSign * effectivePaid)
                } else if (resolvedBankId.isNotBlank()) {
                    bankMap[resolvedBankId]?.let { newB ->
                        bankMap[resolvedBankId] = newB.copy(
                            currentBalance = AccountingCalculator.round2(newB.currentBalance + newSign * effectivePaid)
                        )
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + newSign * effectivePaid)
                    }
                }
            }

            val partyMap = db.parties.associateBy { it.id }.toMutableMap()
            partyMap[inv.partyId]?.let { op ->
                partyMap[inv.partyId] = op.copy(
                    currentBalance = AccountingCalculator.round2(op.currentBalance - inv.remainingAmount),
                    totalVolume = AccountingCalculator.round2(max(0.0, op.totalVolume - inv.grandTotal)),
                    totalSettled = AccountingCalculator.round2(max(0.0, op.totalSettled - inv.paidAmount))
                )
            }
            partyMap[newParty.id]?.let { np ->
                partyMap[newParty.id] = np.copy(
                    currentBalance = AccountingCalculator.round2(np.currentBalance + remaining),
                    totalVolume = AccountingCalculator.round2(np.totalVolume + grandTotal),
                    totalSettled = AccountingCalculator.round2(np.totalSettled + effectivePaid)
                )
            }

            val updatedInv = inv.copy(
                invoiceNumber = cleanNumber,
                invoiceDateEpoch = invoiceDateEpoch,
                partyId = newParty.id,
                partyName = newParty.name,
                partyMobile = newParty.mobile,
                isGstBill = isGstBill,
                isInterState = isInterState,
                items = finalizedItems,
                subtotal = subtotal,
                totalDiscount = totalDiscount,
                totalGst = totalGst,
                grandTotal = grandTotal,
                paidAmount = effectivePaid,
                remainingAmount = remaining,
                cogsTotal = AccountingCalculator.round2(totalCogs),
                paymentMode = effectiveMode.value,
                bankAccountId = resolvedBankId,
                notes = notes.trim().take(500)
            )

            val newTx = TransactionRecord(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = uid,
                businessId = bizId,
                txType = if (isSale) TransactionType.SALE.value else TransactionType.PURCHASE.value,
                referenceId = inv.id,
                partyId = newParty.id,
                partyName = newParty.name,
                bankAccountId = resolvedBankId,
                category = if (isSale) "Sales Bill" else "Purchase Bill",
                amount = grandTotal,
                paymentMode = effectiveMode.value,
                note = "$cleanNumber • Paid ₹${effectivePaid.toLong()} / Bal ₹${remaining.toLong()}",
                txDateEpoch = invoiceDateEpoch
            )

            db.copy(
                businesses = db.businesses.map { if (it.id == bizId) it.copy(cashBalance = nextCash, totalBankBalance = nextTotalBank) else it },
                bankAccounts = db.bankAccounts.map { bankMap[it.id] ?: it },
                parties = db.parties.map { partyMap[it.id] ?: it },
                products = db.products.map { prodMap[it.id] ?: it },
                invoices = db.invoices.map { if (it.id == inv.id) updatedInv else it },
                stockMovements = db.stockMovements + newMovs,
                transactions = db.transactions.filterNot { it.referenceId == inv.id && it.userId == uid && it.businessId == bizId } + newTx
            ) to Unit
        }
    }

    override suspend fun deleteInvoiceAtomic(uid: String, bizId: String, invoiceId: String) {
        mutateAtomic { db ->
            val inv = db.invoices.firstOrNull { it.id == invoiceId && it.userId == uid && it.businessId == bizId }
                ?: return@mutateAtomic db to Unit

            var nextBusinesses = db.businesses
            var nextBanks = db.bankAccounts
            var nextParties = db.parties
            var nextProducts = db.products

            if (inv.status == "ACTIVE") {
                val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
                    ?: throw IllegalStateException("Business not found")
                val isSale = inv.invoiceType == InvoiceType.SALE.value
                val distinctPids = inv.items.map { it.productId }.filter { it.isNotBlank() }.distinct()
                val qtyByProduct = inv.items.groupBy { it.productId }.mapValues { e -> e.value.sumOf { it.quantity } }
                val prodMap = db.products.associateBy { it.id }.toMutableMap()

                for (pid in distinctPids) {
                    val prod = prodMap[pid] ?: continue
                    val qty = qtyByProduct[pid] ?: 0.0
                    val delta = if (isSale) qty else -qty
                    val nextStock = AccountingCalculator.round2(prod.currentStock + delta)
                    if (nextStock < 0.0) throw InsufficientStockException(prod.name, prod.currentStock, qty)
                    val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)
                    prodMap[pid] = prod.copy(currentStock = nextStock, stockValue = nextVal)
                }
                nextProducts = db.products.map { prodMap[it.id] ?: it }

                if (inv.paidAmount > 0.0) {
                    var nextCash = biz.cashBalance
                    var nextTotalBank = biz.totalBankBalance
                    val reverseSign = if (isSale) -1.0 else 1.0
                    if (inv.paymentMode == PaymentMode.CASH.value) {
                        nextCash = AccountingCalculator.round2(nextCash + reverseSign * inv.paidAmount)
                    } else if (inv.bankAccountId.isNotBlank()) {
                        val bank = db.bankAccounts.firstOrNull { it.id == inv.bankAccountId }
                        if (bank != null) {
                            val nextBankBal = AccountingCalculator.round2(bank.currentBalance + reverseSign * inv.paidAmount)
                            nextTotalBank = AccountingCalculator.round2(nextTotalBank + reverseSign * inv.paidAmount)
                            nextBanks = db.bankAccounts.map { if (it.id == bank.id) it.copy(currentBalance = nextBankBal) else it }
                        }
                    }
                    nextBusinesses = db.businesses.map {
                        if (it.id == bizId) it.copy(cashBalance = nextCash, totalBankBalance = nextTotalBank) else it
                    }
                }

                nextParties = db.parties.map { p ->
                    if (p.id == inv.partyId) {
                        p.copy(
                            currentBalance = AccountingCalculator.round2(p.currentBalance - inv.remainingAmount),
                            totalVolume = AccountingCalculator.round2(max(0.0, p.totalVolume - inv.grandTotal)),
                            totalSettled = AccountingCalculator.round2(max(0.0, p.totalSettled - inv.paidAmount))
                        )
                    } else p
                }
            }

            db.copy(
                businesses = nextBusinesses,
                bankAccounts = nextBanks,
                parties = nextParties,
                products = nextProducts,
                invoices = db.invoices.filterNot { it.id == invoiceId && it.userId == uid && it.businessId == bizId },
                transactions = db.transactions.filterNot { it.referenceId == invoiceId && it.userId == uid && it.businessId == bizId },
                stockMovements = db.stockMovements.filterNot { it.referenceId == invoiceId && it.userId == uid && it.businessId == bizId }
            ) to Unit
        }
    }

    override suspend fun recordPaymentOrReceipt(
        uid: String,
        bizId: String,
        isReceiptFromCustomer: Boolean,
        partyId: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String,
        dateEpoch: Long
    ) {
        require(amount > 0.0) { "Amount must be greater than zero." }
        mutateAtomic { db ->
            val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
                ?: throw IllegalStateException("Business not found")
            val party = db.parties.firstOrNull { it.id == partyId && it.userId == uid && it.businessId == bizId }
                ?: throw IllegalStateException("Party not found")
            val useBank = paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank()
            val bank = if (useBank) db.bankAccounts.firstOrNull { it.id == bankAccountId } else null

            val sign = if (isReceiptFromCustomer) 1.0 else -1.0
            var nextCash = biz.cashBalance
            var nextTotalBank = biz.totalBankBalance
            var nextBanks = db.bankAccounts

            if (paymentMode == PaymentMode.CASH || bank == null) {
                nextCash = AccountingCalculator.round2(nextCash + sign * amount)
            } else {
                nextTotalBank = AccountingCalculator.round2(nextTotalBank + sign * amount)
                nextBanks = db.bankAccounts.map {
                    if (it.id == bank.id) it.copy(currentBalance = AccountingCalculator.round2(it.currentBalance + sign * amount))
                    else it
                }
            }

            val tx = TransactionRecord(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = uid,
                businessId = bizId,
                txType = if (isReceiptFromCustomer) TransactionType.RECEIPT.value else TransactionType.PAYMENT.value,
                referenceId = party.id,
                partyId = party.id,
                partyName = party.name,
                bankAccountId = bank?.id ?: "",
                category = if (isReceiptFromCustomer) "Customer Receipt" else "Supplier Payment",
                amount = AccountingCalculator.round2(amount),
                paymentMode = if (useBank && bank != null) PaymentMode.BANK.value else PaymentMode.CASH.value,
                note = note.trim().take(500),
                txDateEpoch = dateEpoch
            )

            db.copy(
                businesses = db.businesses.map { if (it.id == bizId) it.copy(cashBalance = nextCash, totalBankBalance = nextTotalBank) else it },
                bankAccounts = nextBanks,
                parties = db.parties.map {
                    if (it.id == party.id) {
                        it.copy(
                            currentBalance = AccountingCalculator.round2(it.currentBalance - amount),
                            totalSettled = AccountingCalculator.round2(it.totalSettled + amount)
                        )
                    } else it
                },
                transactions = db.transactions + tx
            ) to Unit
        }
    }

    override suspend fun recordExpense(
        uid: String,
        bizId: String,
        category: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String,
        dateEpoch: Long
    ) {
        require(amount > 0.0) { "Expense amount must be positive." }
        mutateAtomic { db ->
            val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
                ?: throw IllegalStateException("Business not found")
            val useBank = paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank()
            val bank = if (useBank) db.bankAccounts.firstOrNull { it.id == bankAccountId } else null

            var nextCash = biz.cashBalance
            var nextTotalBank = biz.totalBankBalance
            var nextBanks = db.bankAccounts
            if (useBank && bank != null) {
                nextTotalBank = AccountingCalculator.round2(nextTotalBank - amount)
                nextBanks = db.bankAccounts.map {
                    if (it.id == bank.id) it.copy(currentBalance = AccountingCalculator.round2(it.currentBalance - amount)) else it
                }
            } else {
                nextCash = AccountingCalculator.round2(nextCash - amount)
            }

            val safeCategory = category.trim().ifBlank { "General" }.take(80)
            val safeMode = if (useBank && bank != null) PaymentMode.BANK.value else PaymentMode.CASH.value
            val expId = "exp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val exp = Expense(
                id = expId,
                userId = uid,
                businessId = bizId,
                category = safeCategory,
                amount = AccountingCalculator.round2(amount),
                paymentMode = safeMode,
                bankAccountId = bank?.id ?: "",
                note = note.trim().take(500),
                expenseDateEpoch = dateEpoch
            )
            val tx = TransactionRecord(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = uid,
                businessId = bizId,
                txType = TransactionType.EXPENSE.value,
                referenceId = expId,
                partyId = "",
                partyName = safeCategory,
                bankAccountId = bank?.id ?: "",
                category = safeCategory,
                amount = AccountingCalculator.round2(amount),
                paymentMode = safeMode,
                note = note.trim().take(500),
                txDateEpoch = dateEpoch
            )

            db.copy(
                businesses = db.businesses.map { if (it.id == bizId) it.copy(cashBalance = nextCash, totalBankBalance = nextTotalBank) else it },
                bankAccounts = nextBanks,
                expenses = db.expenses + exp,
                transactions = db.transactions + tx
            ) to Unit
        }
    }

    override suspend fun recordCashBankTransfer(
        uid: String,
        bizId: String,
        txType: TransactionType,
        amount: Double,
        bankAccountId: String,
        note: String
    ) {
        require(amount > 0.0) { "Amount must be greater than zero." }
        mutateAtomic { db ->
            val biz = db.businesses.firstOrNull { it.id == bizId && it.userId == uid }
                ?: throw IllegalStateException("Business not found")
            val bank = if (bankAccountId.isNotBlank()) db.bankAccounts.firstOrNull { it.id == bankAccountId } else null

            var nextCash = biz.cashBalance
            var nextTotalBank = biz.totalBankBalance
            var nextBankBal = bank?.currentBalance ?: 0.0
            val mode: PaymentMode

            when (txType) {
                TransactionType.CASH_IN -> {
                    nextCash = AccountingCalculator.round2(nextCash + amount)
                    mode = PaymentMode.CASH
                }
                TransactionType.CASH_OUT -> {
                    nextCash = AccountingCalculator.round2(nextCash - amount)
                    mode = PaymentMode.CASH
                }
                TransactionType.BANK_DEPOSIT -> {
                    requireNotNull(bank) { "Select a bank account for deposit." }
                    nextCash = AccountingCalculator.round2(nextCash - amount)
                    nextBankBal = AccountingCalculator.round2(nextBankBal + amount)
                    nextTotalBank = AccountingCalculator.round2(nextTotalBank + amount)
                    mode = PaymentMode.BANK
                }
                TransactionType.BANK_WITHDRAWAL -> {
                    requireNotNull(bank) { "Select a bank account for withdrawal." }
                    nextCash = AccountingCalculator.round2(nextCash + amount)
                    nextBankBal = AccountingCalculator.round2(nextBankBal - amount)
                    nextTotalBank = AccountingCalculator.round2(nextTotalBank - amount)
                    mode = PaymentMode.BANK
                }
                else -> throw IllegalArgumentException("Unsupported cash/bank operation: $txType")
            }

            val tx = TransactionRecord(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = uid,
                businessId = bizId,
                txType = txType.value,
                referenceId = bank?.id ?: "",
                partyId = "",
                partyName = bank?.bankName ?: "Cash Register",
                bankAccountId = bank?.id ?: "",
                category = txType.value.replace('_', ' '),
                amount = AccountingCalculator.round2(amount),
                paymentMode = mode.value,
                note = note.trim().take(500),
                txDateEpoch = System.currentTimeMillis()
            )

            db.copy(
                businesses = db.businesses.map { if (it.id == bizId) it.copy(cashBalance = nextCash, totalBankBalance = nextTotalBank) else it },
                bankAccounts = if (bank != null) {
                    db.bankAccounts.map { if (it.id == bank.id) it.copy(currentBalance = nextBankBal) else it }
                } else db.bankAccounts,
                transactions = db.transactions + tx
            ) to Unit
        }
    }

    override suspend fun addBankAccount(
        uid: String,
        bizId: String,
        bankName: String,
        accountLast4: String,
        ifsc: String,
        openingBalance: Double
    ) {
        val safeBal = AccountingCalculator.round2(openingBalance)
        mutateAtomic { db ->
            val accId = "bank_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val created = BankAccount(
                id = accId,
                userId = uid,
                businessId = bizId,
                bankName = bankName.trim().take(100),
                accountLast4 = accountLast4.trim().take(10),
                ifsc = ifsc.trim().uppercase().take(20),
                openingBalance = safeBal,
                currentBalance = safeBal,
                isDefault = false
            )
            db.copy(
                bankAccounts = db.bankAccounts + created,
                businesses = db.businesses.map {
                    if (it.id == bizId) it.copy(totalBankBalance = AccountingCalculator.round2(it.totalBankBalance + safeBal)) else it
                }
            ) to Unit
        }
    }

    override suspend fun exportBusinessBackupJson(
        business: Business,
        parties: List<Party>,
        products: List<Product>,
        invoices: List<Invoice>,
        expenses: List<Expense>,
        bankAccounts: List<BankAccount>
    ): String {
        val root = JSONObject().apply {
            put("app", "MD Business Manager")
            put("exportedAt", System.currentTimeMillis())
            put("business", JSONObject().apply {
                put("name", business.name)
                put("businessType", business.businessType)
                put("gstin", business.gstin)
                put("phone", business.phone)
                put("address", business.address)
                put("cashBalance", business.cashBalance)
                put("totalBankBalance", business.totalBankBalance)
            })
            put("bankAccounts", JSONArray().apply {
                bankAccounts.forEach { b ->
                    put(JSONObject().apply {
                        put("bankName", b.bankName)
                        put("accountLast4", b.accountLast4)
                        put("ifsc", b.ifsc)
                        put("currentBalance", b.currentBalance)
                    })
                }
            })
            put("parties", JSONArray().apply {
                parties.forEach { p ->
                    put(JSONObject().apply {
                        put("partyType", p.partyType)
                        put("partyCode", p.partyCode)
                        put("name", p.name)
                        put("contactPerson", p.contactPerson)
                        put("businessName", p.businessName)
                        put("mobile", p.mobile)
                        put("whatsapp", p.whatsapp)
                        put("address", p.address)
                        put("gstin", p.gstin)
                        put("openingBalance", p.openingBalance)
                        put("currentBalance", p.currentBalance)
                        put("notes", p.notes)
                    })
                }
            })
            put("products", JSONArray().apply {
                products.forEach { pr ->
                    put(JSONObject().apply {
                        put("code", pr.code)
                        put("name", pr.name)
                        put("category", pr.category)
                        put("unit", pr.unit)
                        put("purchasePrice", pr.purchasePrice)
                        put("avgCostPrice", pr.avgCostPrice)
                        put("salePrice", pr.salePrice)
                        put("gstPercent", pr.gstPercent)
                        put("openingStock", pr.openingStock)
                        put("currentStock", pr.currentStock)
                        put("lowStockThreshold", pr.lowStockThreshold)
                    })
                }
            })
            put("invoicesCount", invoices.size)
            put("expensesCount", expenses.size)
        }
        return root.toString(2)
    }

    override suspend fun restoreBusinessFromBackupJson(uid: String, jsonString: String): String {
        val root = JSONObject(jsonString)
        val bizJson = root.getJSONObject("business")
        val bizId = createBusiness(
            uid = uid,
            name = "${bizJson.optString("name", "Restored Business")} (Restored)",
            businessType = bizJson.optString("businessType", "Retail & Wholesale"),
            gstin = bizJson.optString("gstin", ""),
            phone = bizJson.optString("phone", ""),
            address = bizJson.optString("address", ""),
            openingCash = bizJson.optDouble("cashBalance", 0.0),
            openingBankName = "Primary Restored Bank",
            openingBankBalance = bizJson.optDouble("totalBankBalance", 0.0)
        )
        val partiesArr = root.optJSONArray("parties") ?: JSONArray()
        for (i in 0 until partiesArr.length()) {
            val p = partiesArr.getJSONObject(i)
            saveParty(
                uid,
                bizId,
                Party(
                    partyType = p.optString("partyType", PartyType.CUSTOMER.value),
                    partyCode = p.optString("partyCode", ""),
                    name = p.optString("name", "Party"),
                    contactPerson = p.optString("contactPerson", ""),
                    businessName = p.optString("businessName", ""),
                    mobile = p.optString("mobile", ""),
                    whatsapp = p.optString("whatsapp", ""),
                    address = p.optString("address", ""),
                    gstin = p.optString("gstin", ""),
                    openingBalance = p.optDouble("currentBalance", 0.0),
                    notes = p.optString("notes", "")
                )
            )
        }
        val productsArr = root.optJSONArray("products") ?: JSONArray()
        for (i in 0 until productsArr.length()) {
            val pr = productsArr.getJSONObject(i)
            saveProduct(
                uid,
                bizId,
                Product(
                    code = pr.optString("code", ""),
                    name = pr.optString("name", "Item"),
                    category = pr.optString("category", "General"),
                    unit = pr.optString("unit", "Pcs"),
                    purchasePrice = pr.optDouble("avgCostPrice", pr.optDouble("purchasePrice", 0.0)),
                    salePrice = pr.optDouble("salePrice", 0.0),
                    gstPercent = pr.optDouble("gstPercent", 0.0),
                    openingStock = pr.optDouble("currentStock", 0.0),
                    lowStockThreshold = pr.optDouble("lowStockThreshold", 5.0)
                )
            )
        }
        return bizId
    }

    suspend fun importCloudSnapshot(
        targetOwnerUid: String,
        sourceEmail: String,
        importedProfile: UserProfile?,
        businesses: List<Business>,
        bankAccounts: List<BankAccount>,
        parties: List<Party>,
        products: List<Product>,
        invoices: List<Invoice>,
        transactions: List<TransactionRecord>,
        stockMovements: List<StockMovement>,
        expenses: List<Expense>
    ): CloudImportSummary = mutateAtomic { db ->
        if (businesses.isEmpty()) {
            return@mutateAtomic db to CloudImportSummary(
                accountEmail = sourceEmail,
                businessesImported = 0,
                partiesImported = 0,
                productsImported = 0,
                invoicesImported = 0,
                transactionsImported = 0,
                expensesImported = 0
            )
        }

        val normalizedBusinesses = businesses.map { it.copy(userId = targetOwnerUid) }
        val normalizedBanks = bankAccounts.map { it.copy(userId = targetOwnerUid) }
        val normalizedParties = parties.map { it.copy(userId = targetOwnerUid) }
        val normalizedProducts = products.map { it.copy(userId = targetOwnerUid) }
        val normalizedInvoices = invoices.map { it.copy(userId = targetOwnerUid) }
        val normalizedTransactions = transactions.map { it.copy(userId = targetOwnerUid) }
        val normalizedMovements = stockMovements.map { it.copy(userId = targetOwnerUid) }
        val normalizedExpenses = expenses.map { it.copy(userId = targetOwnerUid) }

        val mergedBusinesses = mergeById(db.businesses, normalizedBusinesses) { it.id }
        val mergedBanks = mergeById(db.bankAccounts, normalizedBanks) { it.id }
        val mergedParties = mergeById(db.parties, normalizedParties) { it.id }
        val mergedProducts = mergeById(db.products, normalizedProducts) { it.id }
        val mergedInvoices = mergeById(db.invoices, normalizedInvoices) { it.id }
        val mergedTransactions = mergeById(db.transactions, normalizedTransactions) { it.id }
        val mergedMovements = mergeById(db.stockMovements, normalizedMovements) { it.id }
        val mergedExpenses = mergeById(db.expenses, normalizedExpenses) { it.id }

        val existingProfile = db.userProfiles.firstOrNull { it.userId == targetOwnerUid || it.id == targetOwnerUid }
        val chosenBizId = existingProfile?.activeBusinessId?.takeIf { cur -> mergedBusinesses.any { it.id == cur } }
            ?: importedProfile?.activeBusinessId?.takeIf { imp -> mergedBusinesses.any { it.id == imp } }
            ?: mergedBusinesses.firstOrNull()?.id.orEmpty()

        val updatedProfile = (existingProfile ?: UserProfile(
            id = targetOwnerUid,
            userId = targetOwnerUid,
            displayName = importedProfile?.displayName?.ifBlank { "Business Owner" } ?: "Business Owner",
            email = sourceEmail.ifBlank { importedProfile?.email.orEmpty() },
            preferredLanguage = importedProfile?.preferredLanguage?.ifBlank { "en" } ?: "en"
        )).copy(
            activeBusinessId = chosenBizId,
            email = existingProfile?.email?.ifBlank { sourceEmail } ?: sourceEmail
        )

        val nextProfiles = if (existingProfile != null) {
            db.userProfiles.map {
                if (it.userId == targetOwnerUid || it.id == targetOwnerUid) updatedProfile else it
            }
        } else {
            db.userProfiles + updatedProfile
        }

        val updatedDb = db.copy(
            userProfiles = nextProfiles,
            businesses = mergedBusinesses,
            bankAccounts = mergedBanks,
            parties = mergedParties,
            products = mergedProducts,
            invoices = mergedInvoices,
            transactions = mergedTransactions,
            stockMovements = mergedMovements,
            expenses = mergedExpenses
        )

        val summary = CloudImportSummary(
            accountEmail = sourceEmail,
            businessesImported = normalizedBusinesses.size,
            partiesImported = normalizedParties.size,
            productsImported = normalizedProducts.size,
            invoicesImported = normalizedInvoices.size,
            transactionsImported = normalizedTransactions.size,
            expensesImported = normalizedExpenses.size
        )
        updatedDb to summary
    }

    private inline fun <T> mergeById(
        existing: List<T>,
        incoming: List<T>,
        idSelector: (T) -> String
    ): List<T> {
        val seen = existing.map(idSelector).toHashSet()
        return existing + incoming.filter { idSelector(it).isNotBlank() && seen.add(idSelector(it)) }
    }

    companion object {
        const val VAULT_DATA_FILENAME = "vault_data.enc"
        const val LOCAL_OWNER_UID = "local_device_owner"
    }
}

data class CloudImportSummary(
    val accountEmail: String,
    val businessesImported: Int,
    val partiesImported: Int,
    val productsImported: Int,
    val invoicesImported: Int,
    val transactionsImported: Int,
    val expensesImported: Int
) {
    val totalItemsImported: Int
        get() = businessesImported + partiesImported + productsImported + invoicesImported + transactionsImported + expensesImported
}
