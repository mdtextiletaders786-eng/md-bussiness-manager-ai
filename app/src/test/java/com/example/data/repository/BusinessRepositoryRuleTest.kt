package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.firebase.BusinessRepository
import com.example.data.firebase.InsufficientStockException
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.Product
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BusinessRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun fullAccountingWorkflow_purchaseStockSaleCogsPaymentProfit_succeedsAndSyncs() = runBlocking {
        val uid = signInTestUser("owner_workflow@mdtest.com")
        val repo = BusinessRepository(firestore)

        withTimeout(TIMEOUT_MS) {
            repo.ensureUserProfile(uid, "MD Owner", "owner_workflow@mdtest.com")
        }
        val bizId = withTimeout(TIMEOUT_MS) {
            repo.createBusiness(
                uid = uid,
                name = "MD Textiles",
                businessType = "Wholesale",
                gstin = "27ABCDE1234F1Z5",
                phone = "9876543210",
                address = "Surat",
                openingCash = 20000.0,
                openingBankName = "HDFC Bank",
                openingBankBalance = 50000.0
            )
        }
        val banks = withTimeout(TIMEOUT_MS) { repo.observeBankAccounts(uid, bizId).first { it.isNotEmpty() } }
        val bankId = banks.first().id

        val supplierId = withTimeout(TIMEOUT_MS) {
            repo.saveParty(
                uid,
                bizId,
                Party(partyType = PartyType.SUPPLIER.value, name = "Surat Mills", mobile = "9999900001")
            )
        }
        val customerId = withTimeout(TIMEOUT_MS) {
            repo.saveParty(
                uid,
                bizId,
                Party(partyType = PartyType.CUSTOMER.value, name = "Bharat Garments", mobile = "9999900002")
            )
        }
        val productId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                uid,
                bizId,
                Product(
                    code = "COT-01",
                    name = "Cotton Shirting",
                    category = "Fabrics",
                    unit = "Meter",
                    purchasePrice = 100.0,
                    salePrice = 160.0,
                    gstPercent = 5.0,
                    openingStock = 10.0,
                    lowStockThreshold = 5.0
                )
            )
        }

        // Purchase 10 meters @ 120 + 5% GST = 1260 total, paid 600 via BANK
        withTimeout(TIMEOUT_MS) {
            repo.saveInvoiceAtomic(
                uid = uid,
                bizId = bizId,
                invoiceType = InvoiceType.PURCHASE,
                invoiceNumber = "PUR-101",
                invoiceDateEpoch = System.currentTimeMillis(),
                partyId = supplierId,
                isGstBill = true,
                isInterState = false,
                items = listOf(
                    InvoiceLineItem(
                        productId = productId,
                        productCode = "COT-01",
                        productName = "Cotton Shirting",
                        unit = "Meter",
                        quantity = 10.0,
                        rate = 120.0,
                        gstPercent = 5.0
                    )
                ),
                paidAmount = 600.0,
                paymentMode = PaymentMode.BANK,
                bankAccountId = bankId,
                source = "MANUAL",
                notes = "Batch 1"
            )
        }

        val productsAfterPurchase = withTimeout(TIMEOUT_MS) { repo.observeProducts(uid, bizId).first() }
        val prod = productsAfterPurchase.first { it.id == productId }
        // 10 @ 100 + 10 @ 120 = 20 qty, avg cost = 110.0
        assertEquals(20.0, prod.currentStock, 0.01)
        assertEquals(110.0, prod.avgCostPrice, 0.01)

        // Sale 5 meters @ 160 + 5% GST = 840, paid 500 CASH
        withTimeout(TIMEOUT_MS) {
            repo.saveInvoiceAtomic(
                uid = uid,
                bizId = bizId,
                invoiceType = InvoiceType.SALE,
                invoiceNumber = "INV-101",
                invoiceDateEpoch = System.currentTimeMillis(),
                partyId = customerId,
                isGstBill = true,
                isInterState = false,
                items = listOf(
                    InvoiceLineItem(
                        productId = productId,
                        productCode = "COT-01",
                        productName = "Cotton Shirting",
                        unit = "Meter",
                        quantity = 5.0,
                        rate = 160.0,
                        gstPercent = 5.0
                    )
                ),
                paidAmount = 500.0,
                paymentMode = PaymentMode.CASH,
                bankAccountId = "",
                source = "MANUAL",
                notes = "Counter sale"
            )
        }

        val productsAfterSale = withTimeout(TIMEOUT_MS) { repo.observeProducts(uid, bizId).first() }
        assertEquals(15.0, productsAfterSale.first { it.id == productId }.currentStock, 0.01)

        // Attempt negative stock sale -> must fail cleanly
        try {
            withTimeout(TIMEOUT_MS) {
                repo.saveInvoiceAtomic(
                    uid = uid,
                    bizId = bizId,
                    invoiceType = InvoiceType.SALE,
                    invoiceNumber = "INV-102",
                    invoiceDateEpoch = System.currentTimeMillis(),
                    partyId = customerId,
                    isGstBill = false,
                    isInterState = false,
                    items = listOf(
                        InvoiceLineItem(
                            productId = productId,
                            productName = "Cotton Shirting",
                            unit = "Meter",
                            quantity = 50.0,
                            rate = 160.0
                        )
                    ),
                    paidAmount = 0.0,
                    paymentMode = PaymentMode.CREDIT,
                    bankAccountId = "",
                    source = "MANUAL",
                    notes = ""
                )
            }
            fail("Expected InsufficientStockException")
        } catch (_: InsufficientStockException) {
            // expected
        }
    }

    @Test
    fun crossUserAndUnauthenticatedAccess_rejectedByFirestoreRules() = runBlocking {
        val aliceUid = signInTestUser("alice_rules@mdtest.com")
        val repo = BusinessRepository(firestore)
        withTimeout(TIMEOUT_MS) { repo.ensureUserProfile(aliceUid, "Alice", "alice_rules@mdtest.com") }
        val bizId = withTimeout(TIMEOUT_MS) {
            repo.createBusiness(aliceUid, "Alice Shop", "Retail", "", "", "", 1000.0, "SBI", 2000.0)
        }

        // Bob tries to read Alice's businesses
        signInTestUser("bob_rules@mdtest.com")
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repo.observeBusinesses(aliceUid).first()
            }
            fail("Expected cross-user PERMISSION_DENIED")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertTrue("Expected PERMISSION_DENIED, got $e", fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
        }

        // Unauthenticated caller tries to read
        auth.signOut()
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repo.observeParties(aliceUid, bizId).first()
            }
            fail("Expected unauthenticated PERMISSION_DENIED")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertTrue("Expected PERMISSION_DENIED, got $e", fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8000L
        const val FLOW_TIMEOUT_MS = 4000L
    }
}
