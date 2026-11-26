package com.example.domain

import com.example.data.model.DashboardSummary
import com.example.data.model.Expense
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.Product
import com.example.data.model.ProfitLossReport
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToLong

object AccountingCalculator {

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun computeLineItem(
        productId: String,
        productCode: String,
        productName: String,
        unit: String,
        quantity: Double,
        rate: Double,
        discountAmount: Double,
        gstPercent: Double,
        isGstBill: Boolean,
        costAtSale: Double
    ): InvoiceLineItem {
        val gross = max(0.0, quantity * rate)
        val safeDiscount = discountAmount.coerceIn(0.0, gross)
        val taxable = max(0.0, gross - safeDiscount)
        val effectiveGstPct = if (isGstBill) gstPercent.coerceIn(0.0, 100.0) else 0.0
        val gstAmount = round2(taxable * (effectiveGstPct / 100.0))
        val lineTotal = round2(taxable + gstAmount)
        return InvoiceLineItem(
            productId = productId,
            productCode = productCode,
            productName = productName,
            unit = unit,
            quantity = quantity,
            rate = rate,
            discountAmount = round2(safeDiscount),
            gstPercent = effectiveGstPct,
            gstAmount = gstAmount,
            costAtSale = costAtSale,
            lineTotal = lineTotal
        )
    }

    fun computeNewWeightedAverageCost(
        existingQty: Double,
        existingAvgCost: Double,
        incomingQty: Double,
        incomingUnitCost: Double
    ): Double {
        if (incomingQty <= 0.0) return existingAvgCost
        val safeExistingQty = max(0.0, existingQty)
        val totalQty = safeExistingQty + incomingQty
        if (totalQty <= 0.0) return incomingUnitCost
        val totalValue = (safeExistingQty * existingAvgCost) + (incomingQty * incomingUnitCost)
        return round2(totalValue / totalQty)
    }

    fun computeDashboardSummary(
        cashBalance: Double,
        totalBankBalance: Double,
        invoices: List<Invoice>,
        parties: List<Party>,
        products: List<Product>,
        expenses: List<Expense>,
        nowMillis: Long = System.currentTimeMillis()
    ): DashboardSummary {
        val activeInvoices = invoices.filter { it.status == "ACTIVE" }
        val sales = activeInvoices.filter { it.invoiceType == InvoiceType.SALE.value }
        val purchases = activeInvoices.filter { it.invoiceType == InvoiceType.PURCHASE.value }

        val totalSale = round2(sales.sumOf { it.grandTotal })
        val totalPurchase = round2(purchases.sumOf { it.grandTotal })
        val cogsTotal = round2(sales.sumOf { it.cogsTotal })
        val salesNetOfTax = round2(sales.sumOf { max(0.0, it.subtotal - it.totalDiscount) })
        val totalExpense = round2(expenses.sumOf { it.amount })

        val grossProfit = round2(salesNetOfTax - cogsTotal)
        val netProfit = round2(grossProfit - totalExpense)

        val weekStart = startOfWeekMillis(nowMillis)
        val thisWeekSale = round2(
            sales.filter { it.invoiceDateEpoch >= weekStart }.sumOf { it.grandTotal }
        )

        val totalDebitor = round2(
            parties.filter { it.partyType == PartyType.CUSTOMER.value && it.currentBalance > 0 }
                .sumOf { it.currentBalance }
        )
        val totalCreditor = round2(
            parties.filter { it.partyType == PartyType.SUPPLIER.value && it.currentBalance > 0 }
                .sumOf { it.currentBalance }
        )

        val totalStockCount = round2(products.sumOf { max(0.0, it.currentStock) })
        val stockValue = round2(products.sumOf { max(0.0, it.currentStock * it.avgCostPrice) })
        val outOfStockCount = products.count { it.currentStock <= 0.0 }
        val lowStockCount = products.count { it.currentStock > 0.0 && it.currentStock <= it.lowStockThreshold }

        return DashboardSummary(
            totalSale = totalSale,
            totalPurchase = totalPurchase,
            totalDebitor = totalDebitor,
            totalCreditor = totalCreditor,
            totalExpense = totalExpense,
            totalStockCount = totalStockCount,
            totalProductsCount = products.size,
            lowStockCount = lowStockCount,
            outOfStockCount = outOfStockCount,
            stockValue = stockValue,
            thisWeekSale = thisWeekSale,
            cashBalance = round2(cashBalance),
            bankBalance = round2(totalBankBalance),
            totalBalance = round2(cashBalance + totalBankBalance),
            netProfit = netProfit,
            grossProfit = grossProfit,
            cogsTotal = cogsTotal
        )
    }

    fun computeProfitLossReport(
        invoices: List<Invoice>,
        products: List<Product>,
        expenses: List<Expense>,
        nowMillis: Long = System.currentTimeMillis()
    ): ProfitLossReport {
        val activeInvoices = invoices.filter { it.status == "ACTIVE" }
        val sales = activeInvoices.filter { it.invoiceType == InvoiceType.SALE.value }
        val purchases = activeInvoices.filter { it.invoiceType == InvoiceType.PURCHASE.value }

        val totalSales = round2(sales.sumOf { max(0.0, it.subtotal - it.totalDiscount) })
        val totalPurchases = round2(purchases.sumOf { max(0.0, it.subtotal - it.totalDiscount) })
        val cogs = round2(sales.sumOf { it.cogsTotal })
        val grossProfit = round2(totalSales - cogs)
        val totalExpenses = round2(expenses.sumOf { it.amount })
        val netProfit = round2(grossProfit - totalExpenses)

        val dayStart = startOfDayMillis(nowMillis)
        val monthStart = startOfMonthMillis(nowMillis)
        val yearStart = startOfYearMillis(nowMillis)

        fun profitSince(startEpoch: Long): Double {
            val s = sales.filter { it.invoiceDateEpoch >= startEpoch }
            val e = expenses.filter { it.expenseDateEpoch >= startEpoch }
            val rev = s.sumOf { max(0.0, it.subtotal - it.totalDiscount) }
            val c = s.sumOf { it.cogsTotal }
            val exp = e.sumOf { it.amount }
            return round2(rev - c - exp)
        }

        val closingStockValue = round2(products.sumOf { max(0.0, it.currentStock * it.avgCostPrice) })

        return ProfitLossReport(
            totalSales = totalSales,
            totalPurchases = totalPurchases,
            costOfGoodsSold = cogs,
            grossProfit = grossProfit,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            dailyProfit = profitSince(dayStart),
            monthlyProfit = profitSince(monthStart),
            yearlyProfit = profitSince(yearStart),
            closingStockValue = closingStockValue
        )
    }

    fun startOfDayMillis(epoch: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epoch
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun startOfWeekMillis(epoch: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(epoch)
            set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
        }
        return cal.timeInMillis
    }

    fun startOfMonthMillis(epoch: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(epoch)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun startOfYearMillis(epoch: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(epoch)
            set(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
