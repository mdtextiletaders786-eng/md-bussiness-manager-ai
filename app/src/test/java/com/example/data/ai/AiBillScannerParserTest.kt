package com.example.data.ai

import com.example.data.model.Invoice
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiBillScannerParserTest {

    private val repo = AiBillScannerRepository()

    @Test
    fun `parseAndMatch matches supplier strictly for purchase and resolves product by code`() {
        val parties = listOf(
            Party(
                id = "cust-1",
                partyType = PartyType.CUSTOMER.value,
                name = "Sharma Traders",
                mobile = "9876543210"
            ),
            Party(
                id = "sup-1",
                partyType = PartyType.SUPPLIER.value,
                name = "Bharat Wholesale Depot",
                mobile = "9123456780"
            )
        )
        val products = listOf(
            Product(
                id = "prod-1",
                code = "RICE25",
                name = "Royal Basmati 25Kg",
                unit = "Bag",
                avgCostPrice = 1400.0
            )
        )
        val existingInvoices = listOf(
            Invoice(
                id = "inv-old",
                invoiceType = InvoiceType.PURCHASE.value,
                invoiceNumber = "PUR-889",
                status = "ACTIVE"
            )
        )

        // Note: Mobile matches cust-1 ONLY if customer were allowed, so it must NOT match cust-1 for PURCHASE.
        val json = """
            {
              "invoiceNumber": "PUR-889",
              "invoiceDate": "14/11/2026",
              "partyName": "Bharat Wholesale Depot",
              "partyMobile": "9876543210",
              "partyGstin": "27abcde1234f1z5",
              "isGstBill": true,
              "items": [
                {
                  "productName": "Basmati Rice",
                  "productCode": "RICE25",
                  "quantity": 5,
                  "unit": "Bag",
                  "rate": 1500,
                  "discountAmount": 100,
                  "gstPercent": 5
                }
              ],
              "grandTotal": 7770,
              "paidAmount": 3000,
              "confidenceNote": "Clear print"
            }
        """.trimIndent()

        val draft = repo.parseAndMatch(
            jsonText = json,
            invoiceType = InvoiceType.PURCHASE,
            existingParties = parties,
            existingProducts = products,
            existingInvoices = existingInvoices
        )

        // Strict supplier match (must never bind to Customer cust-1 despite matching phone)
        assertEquals("sup-1", draft.matchedPartyId)
        assertEquals("Bharat Wholesale Depot", draft.partyName)
        assertTrue(draft.isDuplicateInvoice)
        assertEquals("27ABCDE1234F1Z5", draft.partyGstin)
        assertEquals(1, draft.items.size)
        assertEquals("prod-1", draft.items.first().matchedProductId)
        assertEquals("Royal Basmati 25Kg", draft.items.first().productName)

        // 5 * 1500 = 7500; disc = 100 -> taxable 7400; GST 5% = 370; total = 7770; paid = 3000 -> rem = 4770
        assertEquals(7500.0, draft.subtotal, 0.01)
        assertEquals(100.0, draft.totalDiscount, 0.01)
        assertEquals(370.0, draft.totalGst, 0.01)
        assertEquals(7770.0, draft.grandTotal, 0.01)
        assertEquals(3000.0, draft.paidAmount, 0.01)
        assertEquals(4770.0, draft.remainingAmount, 0.01)
    }

    @Test
    fun `parseAndMatch does not match supplier when scanning sale invoice`() {
        val parties = listOf(
            Party(
                id = "sup-only",
                partyType = PartyType.SUPPLIER.value,
                name = "Metro Distributors",
                mobile = "9988776655"
            )
        )

        val json = """
            {
              "invoiceNumber": "INV-102",
              "invoiceDate": "14/11/2026",
              "partyName": "Metro Distributors",
              "partyMobile": "9988776655",
              "isGstBill": false,
              "items": [
                {
                  "productName": "Cooking Oil 1L",
                  "productCode": "",
                  "quantity": 10,
                  "unit": "Bottle",
                  "rate": 160,
                  "discountAmount": 0,
                  "gstPercent": 18
                }
              ],
              "paidAmount": 1600
            }
        """.trimIndent()

        val draft = repo.parseAndMatch(
            jsonText = json,
            invoiceType = InvoiceType.SALE,
            existingParties = parties,
            existingProducts = emptyList(),
            existingInvoices = emptyList()
        )

        assertNull(draft.matchedPartyId)
        assertFalse(draft.isDuplicateInvoice)
        assertFalse(draft.isGstBill)
        // Non-GST bill forces gstPercent and totalGst to 0
        assertEquals(0.0, draft.totalGst, 0.01)
        assertEquals(1600.0, draft.grandTotal, 0.01)
        assertEquals(0.0, draft.remainingAmount, 0.01)
    }
}
