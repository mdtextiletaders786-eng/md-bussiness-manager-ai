package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "EN"),
    HI("hi", "हिं");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            if (code == "hi") HI else EN
    }
}

enum class PartyType(val value: String) {
    CUSTOMER("CUSTOMER"),
    SUPPLIER("SUPPLIER");

    companion object {
        fun fromValue(v: String?): PartyType =
            if (v == "SUPPLIER") SUPPLIER else CUSTOMER
    }
}

enum class InvoiceType(val value: String) {
    SALE("SALE"),
    PURCHASE("PURCHASE");

    companion object {
        fun fromValue(v: String?): InvoiceType =
            if (v == "PURCHASE") PURCHASE else SALE
    }
}

enum class PaymentMode(val value: String) {
    CASH("CASH"),
    BANK("BANK"),
    CREDIT("CREDIT");

    companion object {
        fun fromValue(v: String?): PaymentMode = when (v) {
            "BANK" -> BANK
            "CREDIT" -> CREDIT
            else -> CASH
        }
    }
}

enum class TransactionType(val value: String) {
    SALE("SALE"),
    PURCHASE("PURCHASE"),
    PAYMENT("PAYMENT"),
    RECEIPT("RECEIPT"),
    EXPENSE("EXPENSE"),
    CASH_IN("CASH_IN"),
    CASH_OUT("CASH_OUT"),
    BANK_DEPOSIT("BANK_DEPOSIT"),
    BANK_WITHDRAWAL("BANK_WITHDRAWAL"),
    REVERSAL("REVERSAL");

    companion object {
        fun fromValue(v: String?): TransactionType =
            entries.firstOrNull { it.value == v } ?: SALE
    }
}

enum class StockMovementType(val value: String) {
    OPENING("OPENING"),
    STOCK_IN("STOCK_IN"),
    STOCK_OUT("STOCK_OUT"),
    ADJUSTMENT("ADJUSTMENT"),
    REVERSAL("REVERSAL");

    companion object {
        fun fromValue(v: String?): StockMovementType =
            entries.firstOrNull { it.value == v } ?: ADJUSTMENT
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeBusinessId: String = "",
    val preferredLanguage: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val businessType: String = "Retail & Wholesale",
    val gstin: String = "",
    val phone: String = "",
    val address: String = "",
    val email: String = "",
    val panNumber: String = "",
    val tdsTcs: String = "",
    val industryType: String = "",
    val msmeNumber: String = "",
    val website: String = "",
    val extraDetails: String = "",
    val financialYearClosed: String = "",
    val logoBase64: String = "",
    val cashBalance: Double = 0.0,
    val totalBankBalance: Double = 0.0,
    val saleInvoiceCounter: Long = 1L,
    val purchaseInvoiceCounter: Long = 1L,
    val saleInvoicePrefix: String = "INV-",
    val purchaseInvoicePrefix: String = "PUR-",
    val defaultGstBill: Boolean = true,
    val defaultInterState: Boolean = false,
    val defaultPaperFormat: String = "A4",
    val defaultInvoiceTerms: String = "",
    val showBankOnInvoice: Boolean = true,
    val showSignatureOnInvoice: Boolean = true,
    val invoiceThemeStyle: String = "Classic",
    val invoiceThemeColor: String = "#C9A227",
    val ewayBillEnabled: Boolean = false,
    val gspUsername: String = "",
    val showPhoneOnInvoice: Boolean = true,
    val invoicePhone: String = "",
    val showEmailOnInvoice: Boolean = true,
    val invoiceEmail: String = "",
    val signatureText: String = "",
    val signatureBase64: String = "",
    val invoiceBankAccountId: String = "",
    val paymentUpiId: String = "",
    val discountType: String = "AFTER_TAX",
    val invoiceCustomFields: String = "",
    val invoiceColumns: String = "HSN,QTY,RATE,DISC,TAX",
    val partyCustomFields: String = "",
    val showPartyBalanceOnInvoice: Boolean = true,
    val showItemDescriptionOnInvoice: Boolean = false,
    val enableFreeQuantity: Boolean = false,
    val invoiceCurrency: String = "INR",
    val autoPrintOnSave: Boolean = false,
    val shareIncludePdf: Boolean = true,
    val shareIncludePaymentNote: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val bankName: String = "",
    val accountLast4: String = "",
    val ifsc: String = "",
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val isDefault: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Party(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val partyType: String = "CUSTOMER",
    val partyCode: String = "",
    val name: String = "",
    val contactPerson: String = "",
    val businessName: String = "",
    val mobile: String = "",
    val whatsapp: String = "",
    val address: String = "",
    val gstin: String = "",
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val totalVolume: Double = 0.0,
    val totalSettled: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val code: String = "",
    val name: String = "",
    val category: String = "General",
    val unit: String = "Pcs",
    val purchasePrice: Double = 0.0,
    val avgCostPrice: Double = 0.0,
    val salePrice: Double = 0.0,
    val gstPercent: Double = 0.0,
    val openingStock: Double = 0.0,
    val currentStock: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val stockValue: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class InvoiceLineItem(
    val productId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val unit: String = "Pcs",
    val quantity: Double = 0.0,
    val rate: Double = 0.0,
    val discountAmount: Double = 0.0,
    val gstPercent: Double = 0.0,
    val gstAmount: Double = 0.0,
    val costAtSale: Double = 0.0,
    val lineTotal: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productCode" to productCode,
        "productName" to productName,
        "unit" to unit,
        "quantity" to quantity,
        "rate" to rate,
        "discountAmount" to discountAmount,
        "gstPercent" to gstPercent,
        "gstAmount" to gstAmount,
        "costAtSale" to costAtSale,
        "lineTotal" to lineTotal
    )
}

@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val invoiceType: String = "SALE",
    val invoiceNumber: String = "",
    val invoiceDateEpoch: Long = 0L,
    val partyId: String = "",
    val partyName: String = "",
    val partyMobile: String = "",
    val isGstBill: Boolean = true,
    val isInterState: Boolean = false,
    val items: List<InvoiceLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val totalGst: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double = 0.0,
    val cogsTotal: Double = 0.0,
    val paymentMode: String = "CASH",
    val bankAccountId: String = "",
    val source: String = "MANUAL",
    val status: String = "ACTIVE",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val txType: String = "SALE",
    val referenceId: String = "",
    val partyId: String = "",
    val partyName: String = "",
    val bankAccountId: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    val paymentMode: String = "CASH",
    val note: String = "",
    val txDateEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val productId: String = "",
    val productName: String = "",
    val movementType: String = "OPENING",
    val quantityDelta: Double = 0.0,
    val unitCost: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val referenceId: String = "",
    val note: String = "",
    val movementDateEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val category: String = "General",
    val amount: Double = 0.0,
    val paymentMode: String = "CASH",
    val bankAccountId: String = "",
    val note: String = "",
    val expenseDateEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DashboardSummary(
    val totalSale: Double = 0.0,
    val totalPurchase: Double = 0.0,
    val totalDebitor: Double = 0.0,
    val totalCreditor: Double = 0.0,
    val totalExpense: Double = 0.0,
    val totalStockCount: Double = 0.0,
    val totalProductsCount: Int = 0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val stockValue: Double = 0.0,
    val thisWeekSale: Double = 0.0,
    val cashBalance: Double = 0.0,
    val bankBalance: Double = 0.0,
    val totalBalance: Double = 0.0,
    val netProfit: Double = 0.0,
    val grossProfit: Double = 0.0,
    val cogsTotal: Double = 0.0
)

data class ProfitLossReport(
    val totalSales: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val costOfGoodsSold: Double = 0.0,
    val grossProfit: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val dailyProfit: Double = 0.0,
    val monthlyProfit: Double = 0.0,
    val yearlyProfit: Double = 0.0,
    val closingStockValue: Double = 0.0
)

data class ScannedLineItem(
    val localId: String = "",
    val matchedProductId: String? = null,
    val productName: String = "",
    val productCode: String = "",
    val quantity: Double = 1.0,
    val unit: String = "Pcs",
    val rate: Double = 0.0,
    val discountAmount: Double = 0.0,
    val gstPercent: Double = 0.0,
    val gstAmount: Double = 0.0,
    val lineTotal: Double = 0.0
)

data class ScannedInvoiceDraft(
    val invoiceType: InvoiceType = InvoiceType.PURCHASE,
    val invoiceNumber: String = "",
    val invoiceDateText: String = "",
    val invoiceDateEpoch: Long = System.currentTimeMillis(),
    val partyName: String = "",
    val partyMobile: String = "",
    val partyGstin: String = "",
    val matchedPartyId: String? = null,
    val isDuplicateInvoice: Boolean = false,
    val isGstBill: Boolean = true,
    val items: List<ScannedLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val totalGst: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double = 0.0,
    val confidenceNote: String = "",
    val scanDurationMs: Long = 0L
)
