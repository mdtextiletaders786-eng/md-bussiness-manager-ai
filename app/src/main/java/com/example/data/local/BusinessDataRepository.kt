package com.example.data.local

import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface BusinessDataRepository {
    fun observeUserProfile(uid: String): Flow<UserProfile?>
    fun observeBusinesses(uid: String): Flow<List<Business>>
    fun observeBankAccounts(uid: String, bizId: String): Flow<List<BankAccount>>
    fun observeParties(uid: String, bizId: String): Flow<List<Party>>
    fun observeProducts(uid: String, bizId: String): Flow<List<Product>>
    fun observeInvoices(uid: String, bizId: String): Flow<List<Invoice>>
    fun observeTransactions(uid: String, bizId: String): Flow<List<TransactionRecord>>
    fun observeStockMovements(uid: String, bizId: String): Flow<List<StockMovement>>
    fun observeExpenses(uid: String, bizId: String): Flow<List<Expense>>

    suspend fun ensureUserProfile(uid: String, displayName: String, email: String): UserProfile
    suspend fun updateLanguagePreference(uid: String, languageCode: String)
    suspend fun switchActiveBusiness(uid: String, businessId: String)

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
    ): String

    suspend fun updateBusinessProfile(uid: String, business: Business)
    suspend fun updateInvoiceSettings(uid: String, business: Business)

    suspend fun saveParty(uid: String, bizId: String, party: Party): String
    suspend fun deletePartyWithSafeguard(uid: String, bizId: String, party: Party)

    suspend fun saveProduct(uid: String, bizId: String, product: Product): String
    suspend fun adjustStock(
        uid: String,
        bizId: String,
        productId: String,
        deltaQty: Double,
        note: String,
        unitPurchaseRate: Double? = null,
        totalPurchaseAmount: Double? = null
    )
    suspend fun deleteProduct(uid: String, bizId: String, product: Product)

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
    ): String

    suspend fun cancelInvoiceAtomic(uid: String, bizId: String, invoiceId: String, reason: String)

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
    )

    suspend fun deleteInvoiceAtomic(uid: String, bizId: String, invoiceId: String)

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
    )

    suspend fun recordExpense(
        uid: String,
        bizId: String,
        category: String,
        amount: Double,
        paymentMode: PaymentMode,
        bankAccountId: String,
        note: String,
        dateEpoch: Long = System.currentTimeMillis()
    )

    suspend fun recordCashBankTransfer(
        uid: String,
        bizId: String,
        txType: TransactionType,
        amount: Double,
        bankAccountId: String,
        note: String
    )

    suspend fun addBankAccount(
        uid: String,
        bizId: String,
        bankName: String,
        accountLast4: String,
        ifsc: String,
        openingBalance: Double
    )

    suspend fun exportBusinessBackupJson(
        business: Business,
        parties: List<Party>,
        products: List<Product>,
        invoices: List<Invoice>,
        expenses: List<Expense>,
        bankAccounts: List<BankAccount>
    ): String

    suspend fun restoreBusinessFromBackupJson(uid: String, jsonString: String): String
}
