package com.example.domain

import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Calendar

class AccountingCalculatorTest {

    @Test
    fun `computeLineItem handles discount and gst accurately`() {
        val item = AccountingCalculator.computeLineItem(
            productId = "p1",
            productCode = "SKU1",
            productName = "Basmati Rice 25kg",
            unit = "Bag",
            quantity = 4.0,
            rate = 1500.0,
            discountAmount = 200.0,
            gstPercent = 5.0,
            isGstBill = true,
            costAtSale = 1200.0
        )

        // Gross = 6000, Discount = 200, Taxable = 5800, GST 5% = 290, Total = 6090
        assertEquals(200.0, item.discountAmount, 0.01)
        assertEquals(5.0, item.gstPercent, 0.01)
        assertEquals(290.0, item.gstAmount, 0.01)
        assertEquals(6090.0, item.lineTotal, 0.01)
    }

    @Test
    fun `computeLineItem zeroes gst when non-gst bill`() {
        val item = AccountingCalculator.computeLineItem(
            productId = "p1",
            productCode = "SKU1",
            productName = "Basmati Rice 25kg",
            unit = "Bag",
            quantity = 2.0,
            rate = 1000.0,
            discountAmount = 0.0,
            gstPercent = 18.0,
            isGstBill = false,
            costAtSale = 800.0
        )

        assertEquals(0.0, item.gstPercent, 0.01)
        assertEquals(0.0, item.gstAmount, 0.01)
        assertEquals(2000.0, item.lineTotal, 0.01)
    }

    @Test
    fun `weighted average cost recalculates accurately on new purchase`() {
        // 10 units @ ₹100 + 10 units @ ₹140 -> 20 units @ ₹120
        val newAvg = AccountingCalculator.computeNewWeightedAverageCost(
            existingQty = 10.0,
            existingAvgCost = 100.0,
            incomingQty = 10.0,
            incomingUnitCost = 140.0
        )
        assertEquals(120.0, newAvg, 0.01)

        // Zero incoming qty keeps existing average
        val unchanged = AccountingCalculator.computeNewWeightedAverageCost(
            existingQty = 10.0,
            existingAvgCost = 100.0,
            incomingQty = 0.0,
            incomingUnitCost = 200.0
        )
        assertEquals(100.0, unchanged, 0.01)

        // Adding 5 units for ₹900 total (₹180/unit) to existing 10 units @ ₹100 -> 15 units @ ₹126.67
        val unitFromTotal = AccountingCalculator.round2(900.0 / 5.0)
        assertEquals(180.0, unitFromTotal, 0.01)
        val updatedAvg = AccountingCalculator.computeNewWeightedAverageCost(
            existingQty = 10.0,
            existingAvgCost = 100.0,
            incomingQty = 5.0,
            incomingUnitCost = unitFromTotal
        )
        assertEquals(126.67, updatedAvg, 0.01)
        assertEquals(1900.05, AccountingCalculator.round2(15.0 * updatedAvg), 0.01)
    }

    @Test
    fun `profit and loss uses COGS and closing stock value instead of naive sales minus purchases`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 14, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Purchased 10 units @ ₹1,000 = ₹10,000 purchase
        val purchaseInvoice = Invoice(
            id = "pur-1",
            invoiceType = InvoiceType.PURCHASE.value,
            invoiceNumber = "PUR-001",
            invoiceDateEpoch = now,
            subtotal = 10000.0,
            totalDiscount = 0.0,
            totalGst = 1800.0,
            grandTotal = 11800.0,
            status = "ACTIVE"
        )

        // Sold only 3 units @ ₹1,500 = ₹4,500 revenue, COGS = 3 * 1000 = ₹3,000
        val saleInvoice = Invoice(
            id = "inv-1",
            invoiceType = InvoiceType.SALE.value,
            invoiceNumber = "INV-001",
            invoiceDateEpoch = now,
            items = listOf(
                InvoiceLineItem(
                    productId = "p1",
                    productName = "Widget",
                    quantity = 3.0,
                    rate = 1500.0,
                    costAtSale = 1000.0,
                    lineTotal = 5310.0
                )
            ),
            subtotal = 4500.0,
            totalDiscount = 0.0,
            totalGst = 810.0,
            grandTotal = 5310.0,
            cogsTotal = 3000.0,
            status = "ACTIVE"
        )

        val cancelledSale = Invoice(
            id = "inv-cancelled",
            invoiceType = InvoiceType.SALE.value,
            invoiceNumber = "INV-002",
            invoiceDateEpoch = now,
            subtotal = 5000.0,
            grandTotal = 5000.0,
            cogsTotal = 2000.0,
            status = "CANCELLED"
        )

        // Remaining stock: 7 units @ ₹1,000 = ₹7,000
        val products = listOf(
            Product(
                id = "p1",
                name = "Widget",
                currentStock = 7.0,
                avgCostPrice = 1000.0,
                lowStockThreshold = 5.0
            ),
            Product(
                id = "p2",
                name = "Low Item",
                currentStock = 2.0,
                avgCostPrice = 500.0,
                lowStockThreshold = 5.0
            ),
            Product(
                id = "p3",
                name = "Out Item",
                currentStock = 0.0,
                avgCostPrice = 100.0,
                lowStockThreshold = 5.0
            )
        )

        val expenses = listOf(
            Expense(
                id = "exp-1",
                category = "Transport",
                amount = 400.0,
                expenseDateEpoch = now
            )
        )

        val report = AccountingCalculator.computeProfitLossReport(
            invoices = listOf(purchaseInvoice, saleInvoice, cancelledSale),
            products = products,
            expenses = expenses,
            nowMillis = now
        )

        // Gross profit = 4500 - 3000 = 1500 (NOT 4500 - 10000 = -5500!)
        assertEquals(4500.0, report.totalSales, 0.01)
        assertEquals(10000.0, report.totalPurchases, 0.01)
        assertEquals(3000.0, report.costOfGoodsSold, 0.01)
        assertEquals(1500.0, report.grossProfit, 0.01)
        assertNotEquals(report.totalSales - report.totalPurchases, report.grossProfit, 0.01)

        // Net profit = 1500 - 400 = 1100
        assertEquals(400.0, report.totalExpenses, 0.01)
        assertEquals(1100.0, report.netProfit, 0.01)
        assertEquals(1100.0, report.dailyProfit, 0.01)
        assertEquals(1100.0, report.monthlyProfit, 0.01)
        assertEquals(1100.0, report.yearlyProfit, 0.01)

        // Closing stock = 7*1000 + 2*500 + 0 = 8000
        assertEquals(8000.0, report.closingStockValue, 0.01)

        // Dashboard summary checks
        val parties = listOf(
            Party(id = "c1", partyType = PartyType.CUSTOMER.value, currentBalance = 2310.0),
            Party(id = "s1", partyType = PartyType.SUPPLIER.value, currentBalance = 4800.0)
        )
        val summary = AccountingCalculator.computeDashboardSummary(
            cashBalance = 15000.0,
            totalBankBalance = 35000.0,
            invoices = listOf(purchaseInvoice, saleInvoice, cancelledSale),
            parties = parties,
            products = products,
            expenses = expenses,
            nowMillis = now
        )
        assertEquals(5310.0, summary.totalSale, 0.01)
        assertEquals(11800.0, summary.totalPurchase, 0.01)
        assertEquals(2310.0, summary.totalDebitor, 0.01)
        assertEquals(4800.0, summary.totalCreditor, 0.01)
        assertEquals(50000.0, summary.totalBalance, 0.01)
        assertEquals(8000.0, summary.stockValue, 0.01)
        assertEquals(9.0, summary.totalStockCount, 0.01)
        assertEquals(1, summary.lowStockCount)
        assertEquals(1, summary.outOfStockCount)
        assertEquals(1100.0, summary.netProfit, 0.01)
    }
}
