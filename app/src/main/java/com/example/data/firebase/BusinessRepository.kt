package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.contacts.ContactDeduplicator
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max

class InsufficientStockException(val productName: String, val available: Double, val requested: Double) :
    IllegalStateException("Insufficient stock for $productName: available $available, requested $requested")

class DuplicateInvoiceException(val invoiceNumber: String) :
    IllegalStateException("Duplicate invoice number detected: $invoiceNumber")

class PartyHasTransactionsException(val partyName: String) :
    IllegalStateException("Cannot delete $partyName because linked invoices or transactions exist.")

class BusinessRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth get() = Firebase.auth

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun businessesCol(uid: String) = userDoc(uid).collection("businesses")
    private fun businessDoc(uid: String, bizId: String) = businessesCol(uid).document(bizId)
    private fun bankAccountsCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("bankAccounts")
    private fun partiesCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("parties")
    private fun productsCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("products")
    private fun invoicesCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("invoices")
    private fun transactionsCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("transactions")
    private fun stockMovementsCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("stockMovements")
    private fun expensesCol(uid: String, bizId: String) = businessDoc(uid, bizId).collection("expenses")

    private fun <T> safeQueryFlow(path: String, uid: String, block: () -> Flow<T>): Flow<T> = flow {
        emitAll(
            block().catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        safeQueryFlow("users/$uid", uid) {
            userDoc(uid).snapshots().map {
                it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeBusinesses(uid: String): Flow<List<Business>> =
        safeQueryFlow("users/$uid/businesses", uid) {
            businessesCol(uid).snapshots().map { snap ->
                snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeBankAccounts(uid: String, bizId: String): Flow<List<BankAccount>> =
        safeQueryFlow("users/$uid/businesses/$bizId/bankAccounts", uid) {
            bankAccountsCol(uid, bizId).snapshots().map { snap ->
                snap.toObjects(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeParties(uid: String, bizId: String): Flow<List<Party>> =
        safeQueryFlow("users/$uid/businesses/$bizId/parties", uid) {
            partiesCol(uid, bizId).snapshots().map { snap ->
                snap.toObjects(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
        }

    fun observeProducts(uid: String, bizId: String): Flow<List<Product>> =
        safeQueryFlow("users/$uid/businesses/$bizId/products", uid) {
            productsCol(uid, bizId).snapshots().map { snap ->
                snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
        }

    fun observeInvoices(uid: String, bizId: String): Flow<List<Invoice>> =
        safeQueryFlow("users/$uid/businesses/$bizId/invoices", uid) {
            invoicesCol(uid, bizId)
                .orderBy("invoiceDateEpoch", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }

    fun observeTransactions(uid: String, bizId: String): Flow<List<TransactionRecord>> =
        safeQueryFlow("users/$uid/businesses/$bizId/transactions", uid) {
            transactionsCol(uid, bizId)
                .orderBy("txDateEpoch", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }

    fun observeStockMovements(uid: String, bizId: String): Flow<List<StockMovement>> =
        safeQueryFlow("users/$uid/businesses/$bizId/stockMovements", uid) {
            stockMovementsCol(uid, bizId)
                .orderBy("movementDateEpoch", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StockMovement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }

    fun observeExpenses(uid: String, bizId: String): Flow<List<Expense>> =
        safeQueryFlow("users/$uid/businesses/$bizId/expenses", uid) {
            expensesCol(uid, bizId)
                .orderBy("expenseDateEpoch", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        }

    suspend fun ensureUserProfile(uid: String, displayName: String, email: String): UserProfile {
        val docRef = userDoc(uid)
        try {
            val snap = docRef.get().await()
            val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existing != null) return existing
            val safeName = displayName.ifBlank { "Business Owner" }.take(100)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "email" to email.take(160),
                "activeBusinessId" to "",
                "preferredLanguage" to "en",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            return docRef.get().await().toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(id = uid, userId = uid, displayName = safeName, email = email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun updateLanguagePreference(uid: String, languageCode: String) {
        val docRef = userDoc(uid)
        try {
            docRef.update(
                mapOf(
                    "preferredLanguage" to languageCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun switchActiveBusiness(uid: String, businessId: String) {
        val docRef = userDoc(uid)
        try {
            docRef.update(
                mapOf(
                    "activeBusinessId" to businessId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun createBusiness(
        uid: String,
        name: String,
        businessType: String,
        gstin: String,
        phone: String,
        address: String,
        openingCash: Double,
        openingBankName: String,
        openingBankBalance: Double
    ): String {
        val bizId = "biz_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val bizRef = businessDoc(uid, bizId)
        val bankId = "bank_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val bankRef = bankAccountsCol(uid, bizId).document(bankId)
        val profRef = userDoc(uid)

        val safeBankName = openingBankName.ifBlank { "Primary Bank Account" }.take(100)
        val safeOpeningBank = max(0.0, openingBankBalance)
        val safeOpeningCash = max(0.0, openingCash)

        try {
            db.runTransaction { tx ->
                val profSnap = tx.get(profRef)
                val bizPayload = mapOf(
                    "userId" to uid,
                    "name" to name.trim().ifBlank { "MD Enterprises" }.take(120),
                    "businessType" to businessType.trim().take(80),
                    "gstin" to gstin.trim().uppercase().take(32),
                    "phone" to phone.trim().take(32),
                    "address" to address.trim().take(300),
                    "cashBalance" to AccountingCalculator.round2(safeOpeningCash),
                    "totalBankBalance" to AccountingCalculator.round2(safeOpeningBank),
                    "saleInvoiceCounter" to 1L,
                    "purchaseInvoiceCounter" to 1L,
                    "saleInvoicePrefix" to "INV-",
                    "purchaseInvoicePrefix" to "PUR-",
                    "defaultGstBill" to true,
                    "defaultInterState" to false,
                    "defaultPaperFormat" to "A4",
                    "defaultInvoiceTerms" to "",
                    "showBankOnInvoice" to true,
                    "showSignatureOnInvoice" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(bizRef, bizPayload)

                val bankPayload = mapOf(
                    "userId" to uid,
                    "businessId" to bizId,
                    "bankName" to safeBankName,
                    "accountLast4" to "",
                    "ifsc" to "",
                    "openingBalance" to AccountingCalculator.round2(safeOpeningBank),
                    "currentBalance" to AccountingCalculator.round2(safeOpeningBank),
                    "isDefault" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(bankRef, bankPayload)

                if (profSnap.exists()) {
                    tx.update(
                        profRef,
                        mapOf(
                            "activeBusinessId" to bizId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            return bizId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, bizRef.path)
            throw e
        }
    }

    suspend fun updateBusinessProfile(uid: String, business: Business) {
        require(business.id.isNotBlank()) { "Business ID required" }
        val bizRef = businessDoc(uid, business.id)
        try {
            val payload = mapOf(
                "name" to business.name.trim().ifBlank { "MD Enterprises" }.take(120),
                "businessType" to business.businessType.trim().take(80),
                "gstin" to business.gstin.trim().uppercase().take(32),
                "phone" to business.phone.trim().take(32),
                "address" to business.address.trim().take(300),
                "email" to business.email.trim().take(160),
                "panNumber" to business.panNumber.trim().uppercase().take(20),
                "tdsTcs" to business.tdsTcs.trim().take(120),
                "industryType" to business.industryType.trim().take(80),
                "msmeNumber" to business.msmeNumber.trim().take(60),
                "website" to business.website.trim().take(160),
                "extraDetails" to business.extraDetails.trim().take(300),
                "financialYearClosed" to business.financialYearClosed.trim().take(40),
                "logoBase64" to business.logoBase64.take(150000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            bizRef.update(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, bizRef.path)
            throw e
        }
    }

    suspend fun updateInvoiceSettings(uid: String, business: Business) {
        require(business.id.isNotBlank()) { "Business ID required" }
        val bizRef = businessDoc(uid, business.id)
        try {
            val safeSalePrefix = business.saleInvoicePrefix.trim().ifBlank { "INV-" }.take(16)
            val safePurchasePrefix = business.purchaseInvoicePrefix.trim().ifBlank { "PUR-" }.take(16)
            val safePaperFormat = if (business.defaultPaperFormat == "THERMAL_80MM") "THERMAL_80MM" else "A4"
            val safeDiscountType = if (business.discountType == "BEFORE_TAX") "BEFORE_TAX" else "AFTER_TAX"
            val safeCurrency = when (business.invoiceCurrency) {
                "USD", "EUR", "AED" -> business.invoiceCurrency
                else -> "INR"
            }
            val payload = mapOf(
                "saleInvoicePrefix" to safeSalePrefix,
                "purchaseInvoicePrefix" to safePurchasePrefix,
                "saleInvoiceCounter" to business.saleInvoiceCounter.coerceAtLeast(1L),
                "purchaseInvoiceCounter" to business.purchaseInvoiceCounter.coerceAtLeast(1L),
                "defaultGstBill" to business.defaultGstBill,
                "defaultInterState" to business.defaultInterState,
                "defaultPaperFormat" to safePaperFormat,
                "defaultInvoiceTerms" to business.defaultInvoiceTerms.trim().take(500),
                "showBankOnInvoice" to business.showBankOnInvoice,
                "showSignatureOnInvoice" to business.showSignatureOnInvoice,
                "invoiceThemeStyle" to business.invoiceThemeStyle.trim().ifBlank { "Classic" }.take(32),
                "invoiceThemeColor" to business.invoiceThemeColor.trim().ifBlank { "#C9A227" }.take(16),
                "ewayBillEnabled" to business.ewayBillEnabled,
                "gspUsername" to business.gspUsername.trim().take(120),
                "showPhoneOnInvoice" to business.showPhoneOnInvoice,
                "invoicePhone" to business.invoicePhone.trim().take(32),
                "showEmailOnInvoice" to business.showEmailOnInvoice,
                "invoiceEmail" to business.invoiceEmail.trim().take(160),
                "signatureText" to business.signatureText.trim().take(80),
                "signatureBase64" to business.signatureBase64.take(150000),
                "invoiceBankAccountId" to business.invoiceBankAccountId.trim().take(128),
                "paymentUpiId" to business.paymentUpiId.trim().take(120),
                "discountType" to safeDiscountType,
                "invoiceCustomFields" to business.invoiceCustomFields.trim().take(240),
                "invoiceColumns" to business.invoiceColumns.trim().take(160),
                "partyCustomFields" to business.partyCustomFields.trim().take(240),
                "showPartyBalanceOnInvoice" to business.showPartyBalanceOnInvoice,
                "showItemDescriptionOnInvoice" to business.showItemDescriptionOnInvoice,
                "enableFreeQuantity" to business.enableFreeQuantity,
                "invoiceCurrency" to safeCurrency,
                "autoPrintOnSave" to business.autoPrintOnSave,
                "shareIncludePdf" to business.shareIncludePdf,
                "shareIncludePaymentNote" to business.shareIncludePaymentNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            bizRef.update(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, bizRef.path)
            throw e
        }
    }

    suspend fun saveParty(uid: String, bizId: String, party: Party): String {
        val isCreate = party.id.isBlank()
        val partyId = if (isCreate) "pty_${UUID.randomUUID().toString().replace("-", "").take(12)}" else party.id
        val docRef = partiesCol(uid, bizId).document(partyId)
        val codePrefix = if (party.partyType == PartyType.SUPPLIER.value) "SUP" else "CUS"
        val partyCode = party.partyCode.ifBlank { "$codePrefix-${(1000..9999).random()}" }.take(40)

        try {
            if (isCreate) {
                val existingInCategory = partiesCol(uid, bizId)
                    .whereEqualTo("partyType", party.partyType)
                    .get()
                    .await()
                    .toObjects(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val existingDuplicate = ContactDeduplicator.findExistingDuplicate(
                    existingParties = existingInCategory,
                    targetType = PartyType.fromValue(party.partyType),
                    contactName = party.name,
                    selectedNumber = party.mobile
                )
                if (existingDuplicate != null) {
                    return existingDuplicate.id
                }
                val payload = mapOf(
                    "userId" to uid,
                    "businessId" to bizId,
                    "partyType" to party.partyType,
                    "partyCode" to partyCode,
                    "name" to party.name.trim().take(120),
                    "contactPerson" to party.contactPerson.trim().take(120),
                    "businessName" to party.businessName.trim().take(120),
                    "mobile" to party.mobile.trim().take(32),
                    "whatsapp" to party.whatsapp.trim().take(32),
                    "address" to party.address.trim().take(300),
                    "gstin" to party.gstin.trim().uppercase().take(32),
                    "openingBalance" to AccountingCalculator.round2(party.openingBalance),
                    "currentBalance" to AccountingCalculator.round2(party.openingBalance),
                    "totalVolume" to 0.0,
                    "totalSettled" to 0.0,
                    "notes" to party.notes.trim().take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "name" to party.name.trim().take(120),
                    "contactPerson" to party.contactPerson.trim().take(120),
                    "businessName" to party.businessName.trim().take(120),
                    "mobile" to party.mobile.trim().take(32),
                    "whatsapp" to party.whatsapp.trim().take(32),
                    "address" to party.address.trim().take(300),
                    "gstin" to party.gstin.trim().uppercase().take(32),
                    "notes" to party.notes.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            return partyId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun deletePartyWithSafeguard(uid: String, bizId: String, party: Party) {
        val docRef = partiesCol(uid, bizId).document(party.id)
        try {
            val linkedInvoices = invoicesCol(uid, bizId)
                .whereEqualTo("partyId", party.id)
                .limit(1)
                .get()
                .await()
            val linkedTx = transactionsCol(uid, bizId)
                .whereEqualTo("partyId", party.id)
                .limit(1)
                .get()
                .await()
            if (!linkedInvoices.isEmpty || !linkedTx.isEmpty) {
                throw PartyHasTransactionsException(party.name)
            }
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: PartyHasTransactionsException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun saveProduct(uid: String, bizId: String, product: Product): String {
        val isCreate = product.id.isBlank()
        val prodId = if (isCreate) "prd_${UUID.randomUUID().toString().replace("-", "").take(12)}" else product.id
        val docRef = productsCol(uid, bizId).document(prodId)
        val safeCode = product.code.ifBlank { "SKU-${(1000..9999).random()}" }.take(60)
        val safeOpen = max(0.0, product.openingStock)
        val safePurchase = max(0.0, product.purchasePrice)

        try {
            if (isCreate) {
                val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val movRef = stockMovementsCol(uid, bizId).document(movId)
                val stockVal = AccountingCalculator.round2(safeOpen * safePurchase)
                db.runTransaction { tx ->
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "businessId" to bizId,
                            "code" to safeCode,
                            "name" to product.name.trim().take(140),
                            "category" to product.category.trim().ifBlank { "General" }.take(80),
                            "unit" to product.unit.trim().ifBlank { "Pcs" }.take(30),
                            "purchasePrice" to AccountingCalculator.round2(safePurchase),
                            "avgCostPrice" to AccountingCalculator.round2(safePurchase),
                            "salePrice" to AccountingCalculator.round2(max(0.0, product.salePrice)),
                            "gstPercent" to product.gstPercent.coerceIn(0.0, 100.0),
                            "openingStock" to safeOpen,
                            "currentStock" to safeOpen,
                            "lowStockThreshold" to max(0.0, product.lowStockThreshold),
                            "stockValue" to stockVal,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (safeOpen > 0.0) {
                        tx.set(
                            movRef,
                            mapOf(
                                "userId" to uid,
                                "businessId" to bizId,
                                "productId" to prodId,
                                "productName" to product.name.trim().take(140),
                                "movementType" to StockMovementType.OPENING.value,
                                "quantityDelta" to safeOpen,
                                "unitCost" to AccountingCalculator.round2(safePurchase),
                                "balanceAfter" to safeOpen,
                                "referenceId" to prodId,
                                "note" to "Opening stock",
                                "movementDateEpoch" to System.currentTimeMillis(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            } else {
                docRef.update(
                    mapOf(
                        "code" to safeCode,
                        "name" to product.name.trim().take(140),
                        "category" to product.category.trim().ifBlank { "General" }.take(80),
                        "unit" to product.unit.trim().ifBlank { "Pcs" }.take(30),
                        "purchasePrice" to AccountingCalculator.round2(safePurchase),
                        "salePrice" to AccountingCalculator.round2(max(0.0, product.salePrice)),
                        "gstPercent" to product.gstPercent.coerceIn(0.0, 100.0),
                        "lowStockThreshold" to max(0.0, product.lowStockThreshold),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            return prodId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun adjustStock(
        uid: String,
        bizId: String,
        productId: String,
        deltaQty: Double,
        note: String
    ) {
        val prodRef = productsCol(uid, bizId).document(productId)
        val movRef = stockMovementsCol(uid, bizId).document("mov_${UUID.randomUUID().toString().replace("-", "").take(12)}")
        try {
            db.runTransaction { tx ->
                val snap = tx.get(prodRef)
                val prod = snap.toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Product not found")
                val nextStock = prod.currentStock + deltaQty
                if (nextStock < 0.0) {
                    throw InsufficientStockException(prod.name, prod.currentStock, -deltaQty)
                }
                val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)
                tx.update(
                    prodRef,
                    mapOf(
                        "currentStock" to AccountingCalculator.round2(nextStock),
                        "stockValue" to nextVal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    movRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "productId" to prod.id,
                        "productName" to prod.name,
                        "movementType" to StockMovementType.ADJUSTMENT.value,
                        "quantityDelta" to AccountingCalculator.round2(deltaQty),
                        "unitCost" to prod.avgCostPrice,
                        "balanceAfter" to AccountingCalculator.round2(nextStock),
                        "referenceId" to productId,
                        "note" to note.ifBlank { "Manual stock adjustment" }.take(300),
                        "movementDateEpoch" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: InsufficientStockException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, prodRef.path)
            throw e
        }
    }

    suspend fun deleteProduct(uid: String, bizId: String, product: Product) {
        require(product.id.isNotBlank()) { "Product ID required" }
        val prodRef = productsCol(uid, bizId).document(product.id)
        try {
            val movSnaps = stockMovementsCol(uid, bizId)
                .whereEqualTo("productId", product.id)
                .get()
                .await()
            val refs = movSnaps.documents.map { it.reference } + prodRef
            for (chunk in refs.chunked(450)) {
                db.runBatch { batch ->
                    chunk.forEach { batch.delete(it) }
                }.await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, prodRef.path)
            throw e
        }
    }

    /**
     * Atomically saves a Sale or Purchase invoice, updates all affected Product stocks & WAC,
     * updates Party balance, updates Cash or Bank Account balance, writes StockMovement logs,
     * and writes TransactionRecord ledger entries. Prevents duplicates and unauthorized negative stock.
     */
    suspend fun saveInvoiceAtomic(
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
    ): String {
        require(items.isNotEmpty()) { "Invoice must contain at least one item." }
        val cleanNumber = invoiceNumber.trim().take(60)
        require(cleanNumber.isNotBlank()) { "Invoice number is required." }

        val existingDup = invoicesCol(uid, bizId)
            .whereEqualTo("invoiceNumber", cleanNumber)
            .whereEqualTo("invoiceType", invoiceType.value)
            .whereEqualTo("status", "ACTIVE")
            .limit(1)
            .get()
            .await()
        if (!existingDup.isEmpty) {
            throw DuplicateInvoiceException(cleanNumber)
        }

        val invId = "inv_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val invRef = invoicesCol(uid, bizId).document(invId)
        val bizRef = businessDoc(uid, bizId)
        val partyRef = partiesCol(uid, bizId).document(partyId)
        val useBank = paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank() && paidAmount > 0.0
        val bankRef = if (useBank) bankAccountsCol(uid, bizId).document(bankAccountId) else null

        try {
            db.runTransaction { tx ->
                val bizSnap = tx.get(bizRef)
                val biz = bizSnap.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")

                val partySnap = tx.get(partyRef)
                val party = partySnap.toObject(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Party not found")

                val expectedPartyType = if (invoiceType == InvoiceType.SALE) PartyType.CUSTOMER.value else PartyType.SUPPLIER.value
                require(party.partyType == expectedPartyType) {
                    "Party type mismatch: expected $expectedPartyType"
                }

                val bankSnap = bankRef?.let { tx.get(it) }
                val bankAccount = bankSnap?.toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

                // Read all distinct products first (Firestore requires all reads before writes)
                val distinctProductIds = items.map { it.productId }.distinct()
                val productMap = mutableMapOf<String, Product>()
                for (pid in distinctProductIds) {
                    val pSnap = tx.get(productsCol(uid, bizId).document(pid))
                    val prod = pSnap.toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: throw IllegalStateException("Product $pid not found")
                    productMap[pid] = prod
                }

                // Aggregate quantities per product so multiple lines of same product never cause negative stock
                val qtyByProduct = items.groupBy { it.productId }.mapValues { entry -> entry.value.sumOf { it.quantity } }

                var totalCogs = 0.0
                val finalizedItems = mutableListOf<InvoiceLineItem>()
                val stockMovementWrites = mutableListOf<Pair<String, Map<String, Any>>>()

                for (pid in distinctProductIds) {
                    val prod = productMap[pid]!!
                    val lineGroup = items.filter { it.productId == pid }
                    val totalQty = qtyByProduct[pid] ?: 0.0

                    if (invoiceType == InvoiceType.SALE) {
                        if (prod.currentStock < totalQty) {
                            throw InsufficientStockException(prod.name, prod.currentStock, totalQty)
                        }
                        val nextStock = AccountingCalculator.round2(prod.currentStock - totalQty)
                        val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)

                        tx.update(
                            productsCol(uid, bizId).document(pid),
                            mapOf(
                                "currentStock" to nextStock,
                                "stockValue" to nextVal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )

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

                        val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                        stockMovementWrites.add(
                            movId to mapOf(
                                "userId" to uid,
                                "businessId" to bizId,
                                "productId" to prod.id,
                                "productName" to prod.name,
                                "movementType" to StockMovementType.STOCK_OUT.value,
                                "quantityDelta" to AccountingCalculator.round2(-totalQty),
                                "unitCost" to prod.avgCostPrice,
                                "balanceAfter" to nextStock,
                                "referenceId" to invId,
                                "note" to "Sale $cleanNumber to ${party.name}",
                                "movementDateEpoch" to invoiceDateEpoch,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        // PURCHASE: increase stock and update Weighted Average Cost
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
                        tx.update(
                            productsCol(uid, bizId).document(pid),
                            mapOf(
                                "purchasePrice" to latestPurchaseRate,
                                "avgCostPrice" to runningAvg,
                                "currentStock" to runningQty,
                                "stockValue" to nextVal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )

                        val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                        stockMovementWrites.add(
                            movId to mapOf(
                                "userId" to uid,
                                "businessId" to bizId,
                                "productId" to prod.id,
                                "productName" to prod.name,
                                "movementType" to StockMovementType.STOCK_IN.value,
                                "quantityDelta" to AccountingCalculator.round2(totalQty),
                                "unitCost" to latestPurchaseRate,
                                "balanceAfter" to runningQty,
                                "referenceId" to invId,
                                "note" to "Purchase $cleanNumber from ${party.name}",
                                "movementDateEpoch" to invoiceDateEpoch,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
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

                // Update cash/bank balances
                var nextCash = biz.cashBalance
                var nextTotalBank = biz.totalBankBalance
                if (effectivePaid > 0.0) {
                    val sign = if (invoiceType == InvoiceType.SALE) 1.0 else -1.0
                    if (effectiveMode == PaymentMode.CASH) {
                        nextCash = AccountingCalculator.round2(nextCash + sign * effectivePaid)
                    } else if (effectiveMode == PaymentMode.BANK && bankRef != null && bankAccount != null) {
                        val nextBankBal = AccountingCalculator.round2(bankAccount.currentBalance + sign * effectivePaid)
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + sign * effectivePaid)
                        tx.update(
                            bankRef,
                            mapOf(
                                "currentBalance" to nextBankBal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                // Update Business counters & balances
                val nextSaleCounter = if (invoiceType == InvoiceType.SALE) biz.saleInvoiceCounter + 1L else biz.saleInvoiceCounter
                val nextPurchaseCounter = if (invoiceType == InvoiceType.PURCHASE) biz.purchaseInvoiceCounter + 1L else biz.purchaseInvoiceCounter
                tx.update(
                    bizRef,
                    mapOf(
                        "cashBalance" to nextCash,
                        "totalBankBalance" to nextTotalBank,
                        "saleInvoiceCounter" to nextSaleCounter,
                        "purchaseInvoiceCounter" to nextPurchaseCounter,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Update Party outstanding & totals
                tx.update(
                    partyRef,
                    mapOf(
                        "currentBalance" to AccountingCalculator.round2(party.currentBalance + remaining),
                        "totalVolume" to AccountingCalculator.round2(party.totalVolume + grandTotal),
                        "totalSettled" to AccountingCalculator.round2(party.totalSettled + effectivePaid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Write Invoice
                tx.set(
                    invRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "invoiceType" to invoiceType.value,
                        "invoiceNumber" to cleanNumber,
                        "invoiceDateEpoch" to invoiceDateEpoch,
                        "partyId" to party.id,
                        "partyName" to party.name,
                        "partyMobile" to party.mobile,
                        "isGstBill" to isGstBill,
                        "isInterState" to isInterState,
                        "items" to finalizedItems.map { it.toMap() },
                        "subtotal" to subtotal,
                        "totalDiscount" to totalDiscount,
                        "totalGst" to totalGst,
                        "grandTotal" to grandTotal,
                        "paidAmount" to effectivePaid,
                        "remainingAmount" to remaining,
                        "cogsTotal" to AccountingCalculator.round2(totalCogs),
                        "paymentMode" to effectiveMode.value,
                        "bankAccountId" to (bankAccount?.id ?: ""),
                        "source" to source,
                        "status" to "ACTIVE",
                        "notes" to notes.trim().take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Write Stock Movements
                for ((movId, payload) in stockMovementWrites) {
                    tx.set(stockMovementsCol(uid, bizId).document(movId), payload)
                }

                // Write TransactionRecord for Invoice
                val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                tx.set(
                    transactionsCol(uid, bizId).document(txId),
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "txType" to if (invoiceType == InvoiceType.SALE) TransactionType.SALE.value else TransactionType.PURCHASE.value,
                        "referenceId" to invId,
                        "partyId" to party.id,
                        "partyName" to party.name,
                        "bankAccountId" to (bankAccount?.id ?: ""),
                        "category" to if (invoiceType == InvoiceType.SALE) "Sales Bill" else "Purchase Bill",
                        "amount" to grandTotal,
                        "paymentMode" to effectiveMode.value,
                        "note" to "$cleanNumber • Paid ₹${effectivePaid.toLong()} / Bal ₹${remaining.toLong()}",
                        "txDateEpoch" to invoiceDateEpoch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            return invId
        } catch (e: CancellationException) {
            throw e
        } catch (e: InsufficientStockException) {
            throw e
        } catch (e: DuplicateInvoiceException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, invRef.path)
            throw e
        }
    }

    /**
     * Cancels an ACTIVE invoice by creating full reversal stock, party balance, and cash/bank entries.
     */
    suspend fun cancelInvoiceAtomic(uid: String, bizId: String, invoiceId: String, reason: String) {
        val invRef = invoicesCol(uid, bizId).document(invoiceId)
        val bizRef = businessDoc(uid, bizId)
        try {
            db.runTransaction { tx ->
                val invSnap = tx.get(invRef)
                val inv = invSnap.toObject(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Invoice not found")
                require(inv.status == "ACTIVE") { "Invoice is already cancelled." }

                val bizSnap = tx.get(bizRef)
                val biz = bizSnap.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")

                val partyRef = partiesCol(uid, bizId).document(inv.partyId)
                val party = tx.get(partyRef).toObject(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

                val useBank = inv.paymentMode == PaymentMode.BANK.value && inv.bankAccountId.isNotBlank() && inv.paidAmount > 0.0
                val bankRef = if (useBank) bankAccountsCol(uid, bizId).document(inv.bankAccountId) else null
                val bankAccount = bankRef?.let { tx.get(it).toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

                val distinctPids = inv.items.map { it.productId }.distinct()
                val productMap = distinctPids.associateWith { pid ->
                    tx.get(productsCol(uid, bizId).document(pid))
                        .toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }

                val now = System.currentTimeMillis()
                val isSale = inv.invoiceType == InvoiceType.SALE.value
                val qtyByProduct = inv.items.groupBy { it.productId }.mapValues { e -> e.value.sumOf { it.quantity } }

                for (pid in distinctPids) {
                    val prod = productMap[pid] ?: continue
                    val qty = qtyByProduct[pid] ?: 0.0
                    val delta = if (isSale) qty else -qty
                    val nextStock = AccountingCalculator.round2(prod.currentStock + delta)
                    if (nextStock < 0.0) {
                        throw InsufficientStockException(prod.name, prod.currentStock, qty)
                    }
                    val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)
                    tx.update(
                        productsCol(uid, bizId).document(pid),
                        mapOf(
                            "currentStock" to nextStock,
                            "stockValue" to nextVal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    tx.set(
                        stockMovementsCol(uid, bizId).document(movId),
                        mapOf(
                            "userId" to uid,
                            "businessId" to bizId,
                            "productId" to prod.id,
                            "productName" to prod.name,
                            "movementType" to StockMovementType.REVERSAL.value,
                            "quantityDelta" to delta,
                            "unitCost" to prod.avgCostPrice,
                            "balanceAfter" to nextStock,
                            "referenceId" to inv.id,
                            "note" to "Reversal for cancelled ${inv.invoiceNumber}",
                            "movementDateEpoch" to now,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Reverse cash/bank
                var nextCash = biz.cashBalance
                var nextTotalBank = biz.totalBankBalance
                if (inv.paidAmount > 0.0) {
                    val reverseSign = if (isSale) -1.0 else 1.0
                    if (inv.paymentMode == PaymentMode.CASH.value) {
                        nextCash = AccountingCalculator.round2(nextCash + reverseSign * inv.paidAmount)
                    } else if (bankRef != null && bankAccount != null) {
                        val nextBankBal = AccountingCalculator.round2(bankAccount.currentBalance + reverseSign * inv.paidAmount)
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + reverseSign * inv.paidAmount)
                        tx.update(
                            bankRef,
                            mapOf(
                                "currentBalance" to nextBankBal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    tx.update(
                        bizRef,
                        mapOf(
                            "cashBalance" to nextCash,
                            "totalBankBalance" to nextTotalBank,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Reverse party balance
                if (party != null) {
                    tx.update(
                        partyRef,
                        mapOf(
                            "currentBalance" to AccountingCalculator.round2(party.currentBalance - inv.remainingAmount),
                            "totalVolume" to AccountingCalculator.round2(max(0.0, party.totalVolume - inv.grandTotal)),
                            "totalSettled" to AccountingCalculator.round2(max(0.0, party.totalSettled - inv.paidAmount)),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    invRef,
                    mapOf(
                        "status" to "CANCELLED",
                        "notes" to reason.ifBlank { "Cancelled with reversal entry" }.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                tx.set(
                    transactionsCol(uid, bizId).document(txId),
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "txType" to TransactionType.REVERSAL.value,
                        "referenceId" to inv.id,
                        "partyId" to inv.partyId,
                        "partyName" to inv.partyName,
                        "bankAccountId" to inv.bankAccountId,
                        "category" to "Invoice Reversal",
                        "amount" to inv.grandTotal,
                        "paymentMode" to inv.paymentMode,
                        "note" to "Cancelled ${inv.invoiceNumber}: ${reason.ifBlank { "Reversed" }}",
                        "txDateEpoch" to now,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, invRef.path)
            throw e
        }
    }

    /**
     * Atomically updates an ACTIVE invoice: reverses prior stock/WAC/cash/bank/party impact,
     * applies the edited invoice values, and updates linked ledger transaction records.
     */
    suspend fun updateInvoiceAtomic(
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

        val invRef = invoicesCol(uid, bizId).document(invoiceId)
        val bizRef = businessDoc(uid, bizId)

        try {
            val preSnap = invRef.get().await()
            val preInv = preSnap.toObject(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Invoice not found")
            require(preInv.status == "ACTIVE") { "Cancelled invoices cannot be edited." }

            val existingDup = invoicesCol(uid, bizId)
                .whereEqualTo("invoiceNumber", cleanNumber)
                .whereEqualTo("invoiceType", preInv.invoiceType)
                .whereEqualTo("status", "ACTIVE")
                .get()
                .await()
            if (existingDup.documents.any { it.id != invoiceId }) {
                throw DuplicateInvoiceException(cleanNumber)
            }

            val oldTxSnaps = transactionsCol(uid, bizId)
                .whereEqualTo("referenceId", invoiceId)
                .get()
                .await()

            db.runTransaction { tx ->
                // --- READ PHASE (all reads before writes) ---
                val inv = tx.get(invRef)
                    .toObject(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Invoice not found")
                require(inv.status == "ACTIVE") { "Cancelled invoices cannot be edited." }
                val isSale = inv.invoiceType == InvoiceType.SALE.value

                val biz = tx.get(bizRef)
                    .toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")

                val oldPartyRef = partiesCol(uid, bizId).document(inv.partyId)
                val newPartyRef = partiesCol(uid, bizId).document(partyId)
                val oldParty = tx.get(oldPartyRef)
                    .toObject(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val newParty = if (partyId == inv.partyId) {
                    oldParty ?: throw IllegalStateException("Party not found")
                } else {
                    tx.get(newPartyRef)
                        .toObject(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: throw IllegalStateException("Selected party not found")
                }

                val expectedPartyType = if (isSale) PartyType.CUSTOMER.value else PartyType.SUPPLIER.value
                require(newParty.partyType == expectedPartyType) {
                    "Party type mismatch: expected $expectedPartyType"
                }

                val oldBankId = if (inv.paymentMode == PaymentMode.BANK.value && inv.bankAccountId.isNotBlank() && inv.paidAmount > 0.0) {
                    inv.bankAccountId
                } else ""
                val newBankId = if (paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank() && paidAmount > 0.0) {
                    bankAccountId
                } else ""
                val bankIds = listOf(oldBankId, newBankId).filter { it.isNotBlank() }.distinct()
                val bankMap = bankIds.associateWith { bid ->
                    tx.get(bankAccountsCol(uid, bizId).document(bid))
                        .toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }

                val allPids = (inv.items.map { it.productId } + items.map { it.productId })
                    .filter { it.isNotBlank() }
                    .distinct()
                val prodMap = allPids.associateWith { pid ->
                    tx.get(productsCol(uid, bizId).document(pid))
                        .toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }

                // --- COMPUTE PHASE ---
                var totalCogs = 0.0
                val finalizedItems = mutableListOf<InvoiceLineItem>()
                val stockMovementWrites = mutableListOf<Pair<String, Map<String, Any>>>()
                val prodUpdates = mutableListOf<Pair<String, Map<String, Any>>>()

                for (pid in allPids) {
                    val prod = prodMap[pid]
                    val newLinesForPid = items.filter { it.productId == pid }
                    if (prod == null) {
                        if (newLinesForPid.isNotEmpty()) {
                            throw IllegalStateException("Product $pid not found")
                        }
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
                        val oldNetCostTotal = oldLinesForPid.sumOf {
                            max(0.0, it.quantity * it.rate - it.discountAmount)
                        }
                        val baseStock = prod.currentStock - oldQty
                        if (baseStock + newQty < -1e-6) {
                            throw InsufficientStockException(prod.name, prod.currentStock, max(0.0, oldQty - newQty))
                        }
                        val prevTotalVal = prod.currentStock * prod.avgCostPrice - oldNetCostTotal
                        var runningAvg = if (baseStock > 0.0 && prevTotalVal > 0.0) {
                            AccountingCalculator.round2(prevTotalVal / baseStock)
                        } else {
                            prod.purchasePrice
                        }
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
                    prodUpdates.add(
                        pid to mapOf(
                            "purchasePrice" to finalPurchasePrice,
                            "avgCostPrice" to finalAvgCost,
                            "currentStock" to finalStock,
                            "stockValue" to finalStockVal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    val netDelta = AccountingCalculator.round2(finalStock - prod.currentStock)
                    if (abs(netDelta) > 0.0001) {
                        val movId = "mov_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                        stockMovementWrites.add(
                            movId to mapOf(
                                "userId" to uid,
                                "businessId" to bizId,
                                "productId" to prod.id,
                                "productName" to prod.name,
                                "movementType" to StockMovementType.ADJUSTMENT.value,
                                "quantityDelta" to netDelta,
                                "unitCost" to finalAvgCost,
                                "balanceAfter" to finalStock,
                                "referenceId" to inv.id,
                                "note" to "Edited $cleanNumber",
                                "movementDateEpoch" to invoiceDateEpoch,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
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

                // Cash & Bank reconciliation
                var nextCash = biz.cashBalance
                var nextTotalBank = biz.totalBankBalance
                val bankBalances = bankMap.mapValues { (_, b) -> b?.currentBalance ?: 0.0 }.toMutableMap()

                if (inv.paidAmount > 0.0) {
                    val revSign = if (isSale) -1.0 else 1.0
                    if (inv.paymentMode == PaymentMode.CASH.value) {
                        nextCash = AccountingCalculator.round2(nextCash + revSign * inv.paidAmount)
                    } else if (oldBankId.isNotBlank() && bankMap[oldBankId] != null) {
                        bankBalances[oldBankId] = AccountingCalculator.round2((bankBalances[oldBankId] ?: 0.0) + revSign * inv.paidAmount)
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + revSign * inv.paidAmount)
                    }
                }

                val resolvedBankId = if (effectiveMode == PaymentMode.BANK && newBankId.isNotBlank() && bankMap[newBankId] != null) {
                    newBankId
                } else ""

                if (effectivePaid > 0.0) {
                    val newSign = if (isSale) 1.0 else -1.0
                    if (effectiveMode == PaymentMode.CASH) {
                        nextCash = AccountingCalculator.round2(nextCash + newSign * effectivePaid)
                    } else if (resolvedBankId.isNotBlank()) {
                        bankBalances[resolvedBankId] = AccountingCalculator.round2((bankBalances[resolvedBankId] ?: 0.0) + newSign * effectivePaid)
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + newSign * effectivePaid)
                    }
                }

                // Party balance reconciliation (accumulate per partyId so same-party edits write once)
                data class PartyBal(var curr: Double, var vol: Double, var set: Double)
                val partyBals = mutableMapOf<String, PartyBal>()
                if (oldParty != null) {
                    partyBals[oldParty.id] = PartyBal(oldParty.currentBalance, oldParty.totalVolume, oldParty.totalSettled)
                }
                if (newParty.id !in partyBals) {
                    partyBals[newParty.id] = PartyBal(newParty.currentBalance, newParty.totalVolume, newParty.totalSettled)
                }
                partyBals[inv.partyId]?.let { b ->
                    b.curr = AccountingCalculator.round2(b.curr - inv.remainingAmount)
                    b.vol = AccountingCalculator.round2(max(0.0, b.vol - inv.grandTotal))
                    b.set = AccountingCalculator.round2(max(0.0, b.set - inv.paidAmount))
                }
                partyBals[newParty.id]?.let { b ->
                    b.curr = AccountingCalculator.round2(b.curr + remaining)
                    b.vol = AccountingCalculator.round2(b.vol + grandTotal)
                    b.set = AccountingCalculator.round2(b.set + effectivePaid)
                }

                // --- WRITE PHASE ---
                for ((pid, pUpdate) in prodUpdates) {
                    tx.update(productsCol(uid, bizId).document(pid), pUpdate)
                }

                for ((bid, bal) in bankBalances) {
                    if (bankMap[bid] != null) {
                        tx.update(
                            bankAccountsCol(uid, bizId).document(bid),
                            mapOf(
                                "currentBalance" to bal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.update(
                    bizRef,
                    mapOf(
                        "cashBalance" to nextCash,
                        "totalBankBalance" to nextTotalBank,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((pidKey, pBal) in partyBals) {
                    tx.update(
                        partiesCol(uid, bizId).document(pidKey),
                        mapOf(
                            "currentBalance" to pBal.curr,
                            "totalVolume" to pBal.vol,
                            "totalSettled" to pBal.set,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    invRef,
                    mapOf(
                        "invoiceNumber" to cleanNumber,
                        "invoiceDateEpoch" to invoiceDateEpoch,
                        "partyId" to newParty.id,
                        "partyName" to newParty.name,
                        "partyMobile" to newParty.mobile,
                        "isGstBill" to isGstBill,
                        "isInterState" to isInterState,
                        "items" to finalizedItems.map { it.toMap() },
                        "subtotal" to subtotal,
                        "totalDiscount" to totalDiscount,
                        "totalGst" to totalGst,
                        "grandTotal" to grandTotal,
                        "paidAmount" to effectivePaid,
                        "remainingAmount" to remaining,
                        "cogsTotal" to AccountingCalculator.round2(totalCogs),
                        "paymentMode" to effectiveMode.value,
                        "bankAccountId" to resolvedBankId,
                        "notes" to notes.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((movId, payload) in stockMovementWrites) {
                    tx.set(stockMovementsCol(uid, bizId).document(movId), payload)
                }

                oldTxSnaps.documents.take(50).forEach { tx.delete(it.reference) }
                val newTxId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                tx.set(
                    transactionsCol(uid, bizId).document(newTxId),
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "txType" to if (isSale) TransactionType.SALE.value else TransactionType.PURCHASE.value,
                        "referenceId" to inv.id,
                        "partyId" to newParty.id,
                        "partyName" to newParty.name,
                        "bankAccountId" to resolvedBankId,
                        "category" to if (isSale) "Sales Bill" else "Purchase Bill",
                        "amount" to grandTotal,
                        "paymentMode" to effectiveMode.value,
                        "note" to "$cleanNumber • Paid ₹${effectivePaid.toLong()} / Bal ₹${remaining.toLong()}",
                        "txDateEpoch" to invoiceDateEpoch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: InsufficientStockException) {
            throw e
        } catch (e: DuplicateInvoiceException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, invRef.path)
            throw e
        }
    }

    /**
     * Permanently deletes an invoice. If ACTIVE, atomically reverses stock, party balance,
     * and cash/bank balances first; also cleans up linked transactions and stock movements.
     */
    suspend fun deleteInvoiceAtomic(uid: String, bizId: String, invoiceId: String) {
        val invRef = invoicesCol(uid, bizId).document(invoiceId)
        val bizRef = businessDoc(uid, bizId)
        try {
            val linkedTxSnaps = transactionsCol(uid, bizId)
                .whereEqualTo("referenceId", invoiceId)
                .get()
                .await()
            val linkedMovSnaps = stockMovementsCol(uid, bizId)
                .whereEqualTo("referenceId", invoiceId)
                .get()
                .await()

            val txRefs = linkedTxSnaps.documents.map { it.reference }
            val movRefs = linkedMovSnaps.documents.map { it.reference }

            db.runTransaction { tx ->
                val invSnap = tx.get(invRef)
                val inv = invSnap.toObject(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return@runTransaction

                if (inv.status == "ACTIVE") {
                    val biz = tx.get(bizRef)
                        .toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: throw IllegalStateException("Business not found")

                    val partyRef = partiesCol(uid, bizId).document(inv.partyId)
                    val party = tx.get(partyRef)
                        .toObject(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

                    val useBank = inv.paymentMode == PaymentMode.BANK.value &&
                        inv.bankAccountId.isNotBlank() && inv.paidAmount > 0.0
                    val bankRef = if (useBank) bankAccountsCol(uid, bizId).document(inv.bankAccountId) else null
                    val bankAccount = bankRef?.let {
                        tx.get(it).toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }

                    val distinctPids = inv.items.map { it.productId }.filter { it.isNotBlank() }.distinct()
                    val productMap = distinctPids.associateWith { pid ->
                        tx.get(productsCol(uid, bizId).document(pid))
                            .toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }

                    val isSale = inv.invoiceType == InvoiceType.SALE.value
                    val qtyByProduct = inv.items.groupBy { it.productId }.mapValues { e -> e.value.sumOf { it.quantity } }

                    for (pid in distinctPids) {
                        val prod = productMap[pid] ?: continue
                        val qty = qtyByProduct[pid] ?: 0.0
                        val delta = if (isSale) qty else -qty
                        val nextStock = AccountingCalculator.round2(prod.currentStock + delta)
                        if (nextStock < 0.0) {
                            throw InsufficientStockException(prod.name, prod.currentStock, qty)
                        }
                        val nextVal = AccountingCalculator.round2(nextStock * prod.avgCostPrice)
                        tx.update(
                            productsCol(uid, bizId).document(pid),
                            mapOf(
                                "currentStock" to nextStock,
                                "stockValue" to nextVal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    if (inv.paidAmount > 0.0) {
                        var nextCash = biz.cashBalance
                        var nextTotalBank = biz.totalBankBalance
                        val reverseSign = if (isSale) -1.0 else 1.0
                        if (inv.paymentMode == PaymentMode.CASH.value) {
                            nextCash = AccountingCalculator.round2(nextCash + reverseSign * inv.paidAmount)
                        } else if (bankRef != null && bankAccount != null) {
                            val nextBankBal = AccountingCalculator.round2(bankAccount.currentBalance + reverseSign * inv.paidAmount)
                            nextTotalBank = AccountingCalculator.round2(nextTotalBank + reverseSign * inv.paidAmount)
                            tx.update(
                                bankRef,
                                mapOf(
                                    "currentBalance" to nextBankBal,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        tx.update(
                            bizRef,
                            mapOf(
                                "cashBalance" to nextCash,
                                "totalBankBalance" to nextTotalBank,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    if (party != null) {
                        tx.update(
                            partyRef,
                            mapOf(
                                "currentBalance" to AccountingCalculator.round2(party.currentBalance - inv.remainingAmount),
                                "totalVolume" to AccountingCalculator.round2(max(0.0, party.totalVolume - inv.grandTotal)),
                                "totalSettled" to AccountingCalculator.round2(max(0.0, party.totalSettled - inv.paidAmount)),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.delete(invRef)
                txRefs.take(150).forEach { tx.delete(it) }
                movRefs.take(150).forEach { tx.delete(it) }
            }.await()

            val extraCleanup = txRefs.drop(150) + movRefs.drop(150)
            for (chunk in extraCleanup.chunked(450)) {
                db.runBatch { b -> chunk.forEach { b.delete(it) } }.await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: InsufficientStockException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, invRef.path)
            throw e
        }
    }

    suspend fun recordPaymentOrReceipt(
        uid: String,
        bizId: String,
        isReceiptFromCustomer: Boolean,
        partyId: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String,
        dateEpoch: Long = System.currentTimeMillis()
    ) {
        require(amount > 0.0) { "Amount must be greater than zero." }
        val bizRef = businessDoc(uid, bizId)
        val partyRef = partiesCol(uid, bizId).document(partyId)
        val useBank = paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank()
        val bankRef = if (useBank) bankAccountsCol(uid, bizId).document(bankAccountId) else null
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val txRef = transactionsCol(uid, bizId).document(txId)

        try {
            db.runTransaction { tx ->
                val biz = tx.get(bizRef).toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")
                val party = tx.get(partyRef).toObject(Party::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Party not found")
                val bank = bankRef?.let { tx.get(it).toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

                val sign = if (isReceiptFromCustomer) 1.0 else -1.0
                if (paymentMode == PaymentMode.CASH) {
                    tx.update(
                        bizRef,
                        mapOf(
                            "cashBalance" to AccountingCalculator.round2(biz.cashBalance + sign * amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else if (bankRef != null && bank != null) {
                    tx.update(
                        bankRef,
                        mapOf(
                            "currentBalance" to AccountingCalculator.round2(bank.currentBalance + sign * amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        bizRef,
                        mapOf(
                            "totalBankBalance" to AccountingCalculator.round2(biz.totalBankBalance + sign * amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    partyRef,
                    mapOf(
                        "currentBalance" to AccountingCalculator.round2(party.currentBalance - amount),
                        "totalSettled" to AccountingCalculator.round2(party.totalSettled + amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val txType = if (isReceiptFromCustomer) TransactionType.RECEIPT.value else TransactionType.PAYMENT.value
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "txType" to txType,
                        "referenceId" to party.id,
                        "partyId" to party.id,
                        "partyName" to party.name,
                        "bankAccountId" to (bank?.id ?: ""),
                        "category" to if (isReceiptFromCustomer) "Customer Receipt" else "Supplier Payment",
                        "amount" to AccountingCalculator.round2(amount),
                        "paymentMode" to if (useBank) PaymentMode.BANK.value else PaymentMode.CASH.value,
                        "note" to note.trim().take(500),
                        "txDateEpoch" to dateEpoch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, txRef.path)
            throw e
        }
    }

    suspend fun recordExpense(
        uid: String,
        bizId: String,
        category: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String,
        dateEpoch: Long = System.currentTimeMillis()
    ) {
        require(amount > 0.0) { "Expense amount must be positive." }
        val bizRef = businessDoc(uid, bizId)
        val expId = "exp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val expRef = expensesCol(uid, bizId).document(expId)
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val txRef = transactionsCol(uid, bizId).document(txId)
        val useBank = paymentMode == PaymentMode.BANK && bankAccountId.isNotBlank()
        val bankRef = if (useBank) bankAccountsCol(uid, bizId).document(bankAccountId) else null

        try {
            db.runTransaction { tx ->
                val biz = tx.get(bizRef).toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")
                val bank = bankRef?.let { tx.get(it).toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

                if (useBank && bankRef != null && bank != null) {
                    tx.update(
                        bankRef,
                        mapOf(
                            "currentBalance" to AccountingCalculator.round2(bank.currentBalance - amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        bizRef,
                        mapOf(
                            "totalBankBalance" to AccountingCalculator.round2(biz.totalBankBalance - amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.update(
                        bizRef,
                        mapOf(
                            "cashBalance" to AccountingCalculator.round2(biz.cashBalance - amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val safeCategory = category.trim().ifBlank { "General" }.take(80)
                val safeMode = if (useBank) PaymentMode.BANK.value else PaymentMode.CASH.value

                tx.set(
                    expRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "category" to safeCategory,
                        "amount" to AccountingCalculator.round2(amount),
                        "paymentMode" to safeMode,
                        "bankAccountId" to (bank?.id ?: ""),
                        "note" to note.trim().take(500),
                        "expenseDateEpoch" to dateEpoch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "txType" to TransactionType.EXPENSE.value,
                        "referenceId" to expId,
                        "partyId" to "",
                        "partyName" to safeCategory,
                        "bankAccountId" to (bank?.id ?: ""),
                        "category" to safeCategory,
                        "amount" to AccountingCalculator.round2(amount),
                        "paymentMode" to safeMode,
                        "note" to note.trim().take(500),
                        "txDateEpoch" to dateEpoch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, expRef.path)
            throw e
        }
    }

    suspend fun recordCashBankTransfer(
        uid: String,
        bizId: String,
        txType: TransactionType,
        amount: Double,
        bankAccountId: String,
        note: String
    ) {
        require(amount > 0.0) { "Amount must be greater than zero." }
        val bizRef = businessDoc(uid, bizId)
        val bankRef = if (bankAccountId.isNotBlank()) bankAccountsCol(uid, bizId).document(bankAccountId) else null
        val txRef = transactionsCol(uid, bizId).document("tx_${UUID.randomUUID().toString().replace("-", "").take(12)}")

        try {
            db.runTransaction { tx ->
                val biz = tx.get(bizRef).toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")
                val bank = bankRef?.let { tx.get(it).toObject(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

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
                        // Cash deposited into Bank
                        requireNotNull(bank) { "Select a bank account for deposit." }
                        nextCash = AccountingCalculator.round2(nextCash - amount)
                        nextBankBal = AccountingCalculator.round2(nextBankBal + amount)
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank + amount)
                        mode = PaymentMode.BANK
                    }
                    TransactionType.BANK_WITHDRAWAL -> {
                        // Withdrawn from Bank to Cash
                        requireNotNull(bank) { "Select a bank account for withdrawal." }
                        nextCash = AccountingCalculator.round2(nextCash + amount)
                        nextBankBal = AccountingCalculator.round2(nextBankBal - amount)
                        nextTotalBank = AccountingCalculator.round2(nextTotalBank - amount)
                        mode = PaymentMode.BANK
                    }
                    else -> throw IllegalArgumentException("Unsupported cash/bank operation: $txType")
                }

                tx.update(
                    bizRef,
                    mapOf(
                        "cashBalance" to nextCash,
                        "totalBankBalance" to nextTotalBank,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (bankRef != null && bank != null) {
                    tx.update(
                        bankRef,
                        mapOf(
                            "currentBalance" to nextBankBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "txType" to txType.value,
                        "referenceId" to (bank?.id ?: ""),
                        "partyId" to "",
                        "partyName" to (bank?.bankName ?: "Cash Register"),
                        "bankAccountId" to (bank?.id ?: ""),
                        "category" to txType.value.replace('_', ' '),
                        "amount" to AccountingCalculator.round2(amount),
                        "paymentMode" to mode.value,
                        "note" to note.trim().take(500),
                        "txDateEpoch" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, txRef.path)
            throw e
        }
    }

    suspend fun addBankAccount(
        uid: String,
        bizId: String,
        bankName: String,
        accountLast4: String,
        ifsc: String,
        openingBalance: Double
    ) {
        val accId = "bank_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val bankRef = bankAccountsCol(uid, bizId).document(accId)
        val bizRef = businessDoc(uid, bizId)
        val safeBal = AccountingCalculator.round2(openingBalance)
        try {
            db.runTransaction { tx ->
                val biz = tx.get(bizRef).toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Business not found")
                tx.set(
                    bankRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to bizId,
                        "bankName" to bankName.trim().take(100),
                        "accountLast4" to accountLast4.trim().take(10),
                        "ifsc" to ifsc.trim().uppercase().take(20),
                        "openingBalance" to safeBal,
                        "currentBalance" to safeBal,
                        "isDefault" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    bizRef,
                    mapOf(
                        "totalBankBalance" to AccountingCalculator.round2(biz.totalBankBalance + safeBal),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, bankRef.path)
            throw e
        }
    }

    suspend fun exportBusinessBackupJson(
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

    suspend fun restoreBusinessFromBackupJson(uid: String, jsonString: String): String {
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
}
