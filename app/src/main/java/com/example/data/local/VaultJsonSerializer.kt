package com.example.data.local

import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.Party
import com.example.data.model.Product
import com.example.data.model.StockMovement
import com.example.data.model.TransactionRecord
import com.example.data.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

data class VaultDatabase(
    val userProfiles: List<UserProfile> = emptyList(),
    val businesses: List<Business> = emptyList(),
    val bankAccounts: List<BankAccount> = emptyList(),
    val parties: List<Party> = emptyList(),
    val products: List<Product> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val transactions: List<TransactionRecord> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val expenses: List<Expense> = emptyList()
) {
    fun totalRecordCount(): Int =
        businesses.size + bankAccounts.size + parties.size + products.size +
            invoices.size + transactions.size + stockMovements.size + expenses.size
}

object VaultJsonSerializer {

    fun toJsonBytes(db: VaultDatabase): ByteArray {
        val root = JSONObject().apply {
            put("version", 1)
            put("userProfiles", JSONArray().apply { db.userProfiles.forEach { put(encodeUserProfile(it)) } })
            put("businesses", JSONArray().apply { db.businesses.forEach { put(encodeBusiness(it)) } })
            put("bankAccounts", JSONArray().apply { db.bankAccounts.forEach { put(encodeBankAccount(it)) } })
            put("parties", JSONArray().apply { db.parties.forEach { put(encodeParty(it)) } })
            put("products", JSONArray().apply { db.products.forEach { put(encodeProduct(it)) } })
            put("invoices", JSONArray().apply { db.invoices.forEach { put(encodeInvoice(it)) } })
            put("transactions", JSONArray().apply { db.transactions.forEach { put(encodeTransaction(it)) } })
            put("stockMovements", JSONArray().apply { db.stockMovements.forEach { put(encodeStockMovement(it)) } })
            put("expenses", JSONArray().apply { db.expenses.forEach { put(encodeExpense(it)) } })
        }
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun fromJsonBytes(bytes: ByteArray): VaultDatabase {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        return VaultDatabase(
            userProfiles = root.optJSONArray("userProfiles").mapObjects(::decodeUserProfile),
            businesses = root.optJSONArray("businesses").mapObjects(::decodeBusiness),
            bankAccounts = root.optJSONArray("bankAccounts").mapObjects(::decodeBankAccount),
            parties = root.optJSONArray("parties").mapObjects(::decodeParty),
            products = root.optJSONArray("products").mapObjects(::decodeProduct),
            invoices = root.optJSONArray("invoices").mapObjects(::decodeInvoice),
            transactions = root.optJSONArray("transactions").mapObjects(::decodeTransaction),
            stockMovements = root.optJSONArray("stockMovements").mapObjects(::decodeStockMovement),
            expenses = root.optJSONArray("expenses").mapObjects(::decodeExpense)
        )
    }

    private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val list = ArrayList<T>(length())
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            list.add(transform(obj))
        }
        return list
    }

    private fun encodeUserProfile(u: UserProfile) = JSONObject().apply {
        put("id", u.id)
        put("userId", u.userId)
        put("displayName", u.displayName)
        put("email", u.email)
        put("activeBusinessId", u.activeBusinessId)
        put("preferredLanguage", u.preferredLanguage)
    }

    private fun decodeUserProfile(o: JSONObject) = UserProfile(
        id = o.optString("id"),
        userId = o.optString("userId"),
        displayName = o.optString("displayName"),
        email = o.optString("email"),
        activeBusinessId = o.optString("activeBusinessId"),
        preferredLanguage = o.optString("preferredLanguage", "en")
    )

    private fun encodeBusiness(b: Business) = JSONObject().apply {
        put("id", b.id)
        put("userId", b.userId)
        put("name", b.name)
        put("businessType", b.businessType)
        put("gstin", b.gstin)
        put("phone", b.phone)
        put("address", b.address)
        put("email", b.email)
        put("panNumber", b.panNumber)
        put("tdsTcs", b.tdsTcs)
        put("industryType", b.industryType)
        put("msmeNumber", b.msmeNumber)
        put("website", b.website)
        put("extraDetails", b.extraDetails)
        put("financialYearClosed", b.financialYearClosed)
        put("logoBase64", b.logoBase64)
        put("cashBalance", b.cashBalance)
        put("totalBankBalance", b.totalBankBalance)
        put("saleInvoiceCounter", b.saleInvoiceCounter)
        put("purchaseInvoiceCounter", b.purchaseInvoiceCounter)
        put("saleInvoicePrefix", b.saleInvoicePrefix)
        put("purchaseInvoicePrefix", b.purchaseInvoicePrefix)
        put("defaultGstBill", b.defaultGstBill)
        put("defaultInterState", b.defaultInterState)
        put("defaultPaperFormat", b.defaultPaperFormat)
        put("defaultInvoiceTerms", b.defaultInvoiceTerms)
        put("showBankOnInvoice", b.showBankOnInvoice)
        put("showSignatureOnInvoice", b.showSignatureOnInvoice)
        put("invoiceThemeStyle", b.invoiceThemeStyle)
        put("invoiceThemeColor", b.invoiceThemeColor)
        put("ewayBillEnabled", b.ewayBillEnabled)
        put("gspUsername", b.gspUsername)
        put("showPhoneOnInvoice", b.showPhoneOnInvoice)
        put("invoicePhone", b.invoicePhone)
        put("showEmailOnInvoice", b.showEmailOnInvoice)
        put("invoiceEmail", b.invoiceEmail)
        put("signatureText", b.signatureText)
        put("signatureBase64", b.signatureBase64)
        put("invoiceBankAccountId", b.invoiceBankAccountId)
        put("paymentUpiId", b.paymentUpiId)
        put("discountType", b.discountType)
        put("invoiceCustomFields", b.invoiceCustomFields)
        put("invoiceColumns", b.invoiceColumns)
        put("partyCustomFields", b.partyCustomFields)
        put("showPartyBalanceOnInvoice", b.showPartyBalanceOnInvoice)
        put("showItemDescriptionOnInvoice", b.showItemDescriptionOnInvoice)
        put("enableFreeQuantity", b.enableFreeQuantity)
        put("invoiceCurrency", b.invoiceCurrency)
        put("autoPrintOnSave", b.autoPrintOnSave)
        put("shareIncludePdf", b.shareIncludePdf)
        put("shareIncludePaymentNote", b.shareIncludePaymentNote)
    }

    private fun decodeBusiness(o: JSONObject) = Business(
        id = o.optString("id"),
        userId = o.optString("userId"),
        name = o.optString("name"),
        businessType = o.optString("businessType", "Retail & Wholesale"),
        gstin = o.optString("gstin"),
        phone = o.optString("phone"),
        address = o.optString("address"),
        email = o.optString("email"),
        panNumber = o.optString("panNumber"),
        tdsTcs = o.optString("tdsTcs"),
        industryType = o.optString("industryType"),
        msmeNumber = o.optString("msmeNumber"),
        website = o.optString("website"),
        extraDetails = o.optString("extraDetails"),
        financialYearClosed = o.optString("financialYearClosed"),
        logoBase64 = o.optString("logoBase64"),
        cashBalance = o.optDouble("cashBalance", 0.0),
        totalBankBalance = o.optDouble("totalBankBalance", 0.0),
        saleInvoiceCounter = o.optLong("saleInvoiceCounter", 1L),
        purchaseInvoiceCounter = o.optLong("purchaseInvoiceCounter", 1L),
        saleInvoicePrefix = o.optString("saleInvoicePrefix", "INV-"),
        purchaseInvoicePrefix = o.optString("purchaseInvoicePrefix", "PUR-"),
        defaultGstBill = o.optBoolean("defaultGstBill", true),
        defaultInterState = o.optBoolean("defaultInterState", false),
        defaultPaperFormat = o.optString("defaultPaperFormat", "A4"),
        defaultInvoiceTerms = o.optString("defaultInvoiceTerms"),
        showBankOnInvoice = o.optBoolean("showBankOnInvoice", true),
        showSignatureOnInvoice = o.optBoolean("showSignatureOnInvoice", true),
        invoiceThemeStyle = o.optString("invoiceThemeStyle", "Classic"),
        invoiceThemeColor = o.optString("invoiceThemeColor", "#C9A227"),
        ewayBillEnabled = o.optBoolean("ewayBillEnabled", false),
        gspUsername = o.optString("gspUsername"),
        showPhoneOnInvoice = o.optBoolean("showPhoneOnInvoice", true),
        invoicePhone = o.optString("invoicePhone"),
        showEmailOnInvoice = o.optBoolean("showEmailOnInvoice", true),
        invoiceEmail = o.optString("invoiceEmail"),
        signatureText = o.optString("signatureText"),
        signatureBase64 = o.optString("signatureBase64"),
        invoiceBankAccountId = o.optString("invoiceBankAccountId"),
        paymentUpiId = o.optString("paymentUpiId"),
        discountType = o.optString("discountType", "AFTER_TAX"),
        invoiceCustomFields = o.optString("invoiceCustomFields"),
        invoiceColumns = o.optString("invoiceColumns", "HSN,QTY,RATE,DISC,TAX"),
        partyCustomFields = o.optString("partyCustomFields"),
        showPartyBalanceOnInvoice = o.optBoolean("showPartyBalanceOnInvoice", true),
        showItemDescriptionOnInvoice = o.optBoolean("showItemDescriptionOnInvoice", false),
        enableFreeQuantity = o.optBoolean("enableFreeQuantity", false),
        invoiceCurrency = o.optString("invoiceCurrency", "INR"),
        autoPrintOnSave = o.optBoolean("autoPrintOnSave", false),
        shareIncludePdf = o.optBoolean("shareIncludePdf", true),
        shareIncludePaymentNote = o.optBoolean("shareIncludePaymentNote", true)
    )

    private fun encodeBankAccount(b: BankAccount) = JSONObject().apply {
        put("id", b.id)
        put("userId", b.userId)
        put("businessId", b.businessId)
        put("bankName", b.bankName)
        put("accountLast4", b.accountLast4)
        put("ifsc", b.ifsc)
        put("openingBalance", b.openingBalance)
        put("currentBalance", b.currentBalance)
        put("isDefault", b.isDefault)
    }

    private fun decodeBankAccount(o: JSONObject) = BankAccount(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        bankName = o.optString("bankName"),
        accountLast4 = o.optString("accountLast4"),
        ifsc = o.optString("ifsc"),
        openingBalance = o.optDouble("openingBalance", 0.0),
        currentBalance = o.optDouble("currentBalance", 0.0),
        isDefault = o.optBoolean("isDefault", false)
    )

    private fun encodeParty(p: Party) = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("businessId", p.businessId)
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
        put("totalVolume", p.totalVolume)
        put("totalSettled", p.totalSettled)
        put("notes", p.notes)
    }

    private fun decodeParty(o: JSONObject) = Party(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        partyType = o.optString("partyType", "CUSTOMER"),
        partyCode = o.optString("partyCode"),
        name = o.optString("name"),
        contactPerson = o.optString("contactPerson"),
        businessName = o.optString("businessName"),
        mobile = o.optString("mobile"),
        whatsapp = o.optString("whatsapp"),
        address = o.optString("address"),
        gstin = o.optString("gstin"),
        openingBalance = o.optDouble("openingBalance", 0.0),
        currentBalance = o.optDouble("currentBalance", 0.0),
        totalVolume = o.optDouble("totalVolume", 0.0),
        totalSettled = o.optDouble("totalSettled", 0.0),
        notes = o.optString("notes")
    )

    private fun encodeProduct(p: Product) = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("businessId", p.businessId)
        put("code", p.code)
        put("name", p.name)
        put("category", p.category)
        put("unit", p.unit)
        put("purchasePrice", p.purchasePrice)
        put("avgCostPrice", p.avgCostPrice)
        put("salePrice", p.salePrice)
        put("gstPercent", p.gstPercent)
        put("openingStock", p.openingStock)
        put("currentStock", p.currentStock)
        put("lowStockThreshold", p.lowStockThreshold)
        put("stockValue", p.stockValue)
    }

    private fun decodeProduct(o: JSONObject) = Product(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        code = o.optString("code"),
        name = o.optString("name"),
        category = o.optString("category", "General"),
        unit = o.optString("unit", "Pcs"),
        purchasePrice = o.optDouble("purchasePrice", 0.0),
        avgCostPrice = o.optDouble("avgCostPrice", 0.0),
        salePrice = o.optDouble("salePrice", 0.0),
        gstPercent = o.optDouble("gstPercent", 0.0),
        openingStock = o.optDouble("openingStock", 0.0),
        currentStock = o.optDouble("currentStock", 0.0),
        lowStockThreshold = o.optDouble("lowStockThreshold", 5.0),
        stockValue = o.optDouble("stockValue", 0.0)
    )

    private fun encodeLineItem(i: InvoiceLineItem) = JSONObject().apply {
        put("productId", i.productId)
        put("productCode", i.productCode)
        put("productName", i.productName)
        put("unit", i.unit)
        put("quantity", i.quantity)
        put("rate", i.rate)
        put("discountAmount", i.discountAmount)
        put("gstPercent", i.gstPercent)
        put("gstAmount", i.gstAmount)
        put("costAtSale", i.costAtSale)
        put("lineTotal", i.lineTotal)
    }

    private fun decodeLineItem(o: JSONObject) = InvoiceLineItem(
        productId = o.optString("productId"),
        productCode = o.optString("productCode"),
        productName = o.optString("productName"),
        unit = o.optString("unit", "Pcs"),
        quantity = o.optDouble("quantity", 0.0),
        rate = o.optDouble("rate", 0.0),
        discountAmount = o.optDouble("discountAmount", 0.0),
        gstPercent = o.optDouble("gstPercent", 0.0),
        gstAmount = o.optDouble("gstAmount", 0.0),
        costAtSale = o.optDouble("costAtSale", 0.0),
        lineTotal = o.optDouble("lineTotal", 0.0)
    )

    private fun encodeInvoice(inv: Invoice) = JSONObject().apply {
        put("id", inv.id)
        put("userId", inv.userId)
        put("businessId", inv.businessId)
        put("invoiceType", inv.invoiceType)
        put("invoiceNumber", inv.invoiceNumber)
        put("invoiceDateEpoch", inv.invoiceDateEpoch)
        put("partyId", inv.partyId)
        put("partyName", inv.partyName)
        put("partyMobile", inv.partyMobile)
        put("isGstBill", inv.isGstBill)
        put("isInterState", inv.isInterState)
        put("items", JSONArray().apply { inv.items.forEach { put(encodeLineItem(it)) } })
        put("subtotal", inv.subtotal)
        put("totalDiscount", inv.totalDiscount)
        put("totalGst", inv.totalGst)
        put("grandTotal", inv.grandTotal)
        put("paidAmount", inv.paidAmount)
        put("remainingAmount", inv.remainingAmount)
        put("cogsTotal", inv.cogsTotal)
        put("paymentMode", inv.paymentMode)
        put("bankAccountId", inv.bankAccountId)
        put("source", inv.source)
        put("status", inv.status)
        put("notes", inv.notes)
    }

    private fun decodeInvoice(o: JSONObject) = Invoice(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        invoiceType = o.optString("invoiceType", "SALE"),
        invoiceNumber = o.optString("invoiceNumber"),
        invoiceDateEpoch = o.optLong("invoiceDateEpoch", 0L),
        partyId = o.optString("partyId"),
        partyName = o.optString("partyName"),
        partyMobile = o.optString("partyMobile"),
        isGstBill = o.optBoolean("isGstBill", true),
        isInterState = o.optBoolean("isInterState", false),
        items = o.optJSONArray("items").mapObjects(::decodeLineItem),
        subtotal = o.optDouble("subtotal", 0.0),
        totalDiscount = o.optDouble("totalDiscount", 0.0),
        totalGst = o.optDouble("totalGst", 0.0),
        grandTotal = o.optDouble("grandTotal", 0.0),
        paidAmount = o.optDouble("paidAmount", 0.0),
        remainingAmount = o.optDouble("remainingAmount", 0.0),
        cogsTotal = o.optDouble("cogsTotal", 0.0),
        paymentMode = o.optString("paymentMode", "CASH"),
        bankAccountId = o.optString("bankAccountId"),
        source = o.optString("source", "MANUAL"),
        status = o.optString("status", "ACTIVE"),
        notes = o.optString("notes")
    )

    private fun encodeTransaction(t: TransactionRecord) = JSONObject().apply {
        put("id", t.id)
        put("userId", t.userId)
        put("businessId", t.businessId)
        put("txType", t.txType)
        put("referenceId", t.referenceId)
        put("partyId", t.partyId)
        put("partyName", t.partyName)
        put("bankAccountId", t.bankAccountId)
        put("category", t.category)
        put("amount", t.amount)
        put("paymentMode", t.paymentMode)
        put("note", t.note)
        put("txDateEpoch", t.txDateEpoch)
    }

    private fun decodeTransaction(o: JSONObject) = TransactionRecord(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        txType = o.optString("txType", "SALE"),
        referenceId = o.optString("referenceId"),
        partyId = o.optString("partyId"),
        partyName = o.optString("partyName"),
        bankAccountId = o.optString("bankAccountId"),
        category = o.optString("category"),
        amount = o.optDouble("amount", 0.0),
        paymentMode = o.optString("paymentMode", "CASH"),
        note = o.optString("note"),
        txDateEpoch = o.optLong("txDateEpoch", 0L)
    )

    private fun encodeStockMovement(m: StockMovement) = JSONObject().apply {
        put("id", m.id)
        put("userId", m.userId)
        put("businessId", m.businessId)
        put("productId", m.productId)
        put("productName", m.productName)
        put("movementType", m.movementType)
        put("quantityDelta", m.quantityDelta)
        put("unitCost", m.unitCost)
        put("balanceAfter", m.balanceAfter)
        put("referenceId", m.referenceId)
        put("note", m.note)
        put("movementDateEpoch", m.movementDateEpoch)
    }

    private fun decodeStockMovement(o: JSONObject) = StockMovement(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        productId = o.optString("productId"),
        productName = o.optString("productName"),
        movementType = o.optString("movementType", "OPENING"),
        quantityDelta = o.optDouble("quantityDelta", 0.0),
        unitCost = o.optDouble("unitCost", 0.0),
        balanceAfter = o.optDouble("balanceAfter", 0.0),
        referenceId = o.optString("referenceId"),
        note = o.optString("note"),
        movementDateEpoch = o.optLong("movementDateEpoch", 0L)
    )

    private fun encodeExpense(e: Expense) = JSONObject().apply {
        put("id", e.id)
        put("userId", e.userId)
        put("businessId", e.businessId)
        put("category", e.category)
        put("amount", e.amount)
        put("paymentMode", e.paymentMode)
        put("bankAccountId", e.bankAccountId)
        put("note", e.note)
        put("expenseDateEpoch", e.expenseDateEpoch)
    }

    private fun decodeExpense(o: JSONObject) = Expense(
        id = o.optString("id"),
        userId = o.optString("userId"),
        businessId = o.optString("businessId"),
        category = o.optString("category", "General"),
        amount = o.optDouble("amount", 0.0),
        paymentMode = o.optString("paymentMode", "CASH"),
        bankAccountId = o.optString("bankAccountId"),
        note = o.optString("note"),
        expenseDateEpoch = o.optLong("expenseDateEpoch", 0L)
    )
}
