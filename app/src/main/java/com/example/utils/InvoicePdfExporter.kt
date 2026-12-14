package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class PdfPaperFormat { A4, THERMAL_80MM }

object FormatUtils {
    private val inrLocale = Locale.forLanguageTag("en-IN")

    fun formatInr(amount: Double): String {
        val nf = NumberFormat.getCurrencyInstance(inrLocale)
        nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        return nf.format(amount)
    }

    fun formatCurrency(amount: Double, currencyCode: String): String {
        if (currencyCode == "INR" || currencyCode.isBlank()) return formatInr(amount)
        val symbol = when (currencyCode) {
            "USD" -> "$"
            "EUR" -> "€"
            "AED" -> "AED "
            else -> "₹"
        }
        val dec = if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format(Locale.ENGLISH, "%.2f", amount)
        return "$symbol$dec"
    }

    fun formatQty(qty: Double): String =
        if (qty % 1.0 == 0.0) qty.toLong().toString() else String.format(Locale.ENGLISH, "%.2f", qty)

    fun formatDate(epochMillis: Long): String =
        SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(epochMillis))

    fun formatDateSlash(epochMillis: Long): String =
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(epochMillis))

    fun formatDateTime(epochMillis: Long): String =
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(epochMillis))

    fun localEpochToUtcDateMillis(localEpochMillis: Long): Long {
        val local = java.util.Calendar.getInstance()
        local.timeInMillis = if (localEpochMillis > 0L) localEpochMillis else System.currentTimeMillis()
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        utc.clear()
        utc.set(
            local.get(java.util.Calendar.YEAR),
            local.get(java.util.Calendar.MONTH),
            local.get(java.util.Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        return utc.timeInMillis
    }

    fun utcDateMillisToLocalMidday(utcMillis: Long): Long {
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        utc.timeInMillis = utcMillis
        val local = java.util.Calendar.getInstance()
        local.clear()
        local.set(
            utc.get(java.util.Calendar.YEAR),
            utc.get(java.util.Calendar.MONTH),
            utc.get(java.util.Calendar.DAY_OF_MONTH),
            12,
            0,
            0
        )
        return local.timeInMillis
    }

    fun numberToIndianWords(amount: Double, currencyCode: String = "INR"): String {
        val safe = if (amount < 0.0) 0.0 else amount
        val paise = ((safe - safe.toLong()) * 100.0).roundToLong().toInt()
        val rupees = safe.toLong()
        val unitName = when (currencyCode) {
            "USD" -> "Dollars"
            "EUR" -> "Euros"
            "AED" -> "Dirhams"
            else -> "Rupees"
        }
        val base = if (rupees == 0L) "Zero $unitName" else "${convertLongToIndianWords(rupees)} $unitName"
        return if (paise > 0 && currencyCode == "INR") {
            "$base and ${convertLongToIndianWords(paise.toLong())} Paise Only"
        } else if (rupees > 0L) {
            "$base Only"
        } else {
            base
        }
    }

    private val ones = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun twoDigits(n: Int): String = when {
        n == 0 -> ""
        n < 20 -> ones[n]
        else -> tens[n / 10] + if (n % 10 != 0) " ${ones[n % 10]}" else ""
    }

    private fun threeDigits(n: Int): String {
        val h = n / 100
        val rem = n % 100
        return buildString {
            if (h > 0) append("${ones[h]} Hundred")
            if (rem > 0) {
                if (isNotEmpty()) append(" ")
                append(twoDigits(rem))
            }
        }
    }

    private fun convertLongToIndianWords(n: Long): String {
        if (n == 0L) return "Zero"
        val crore = (n / 10_000_000L).toInt()
        val lakh = ((n / 100_000L) % 100L).toInt()
        val thousand = ((n / 1_000L) % 100L).toInt()
        val rest = (n % 1_000L).toInt()
        return buildList {
            if (crore > 0) add("${convertLongToIndianWords(crore.toLong())} Crore")
            if (lakh > 0) add("${twoDigits(lakh)} Lakh")
            if (thousand > 0) add("${twoDigits(thousand)} Thousand")
            if (rest > 0) add(threeDigits(rest))
        }.joinToString(" ")
    }
}

object InvoicePdfExporter {

    fun defaultPaperFormatFor(business: Business?): PdfPaperFormat =
        if (business?.defaultPaperFormat == PdfPaperFormat.THERMAL_80MM.name) {
            PdfPaperFormat.THERMAL_80MM
        } else {
            PdfPaperFormat.A4
        }

    fun generateInvoicePdf(
        context: Context,
        business: Business,
        invoice: Invoice,
        format: PdfPaperFormat,
        bankAccount: BankAccount? = null,
        party: Party? = null
    ): File {
        val doc = PdfDocument()
        val pageWidth = if (format == PdfPaperFormat.A4) 595 else 226
        val pageHeight = if (format == PdfPaperFormat.A4) 842 else maxOf(500, 320 + invoice.items.size * 28)

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        if (format == PdfPaperFormat.A4) {
            drawA4Invoice(context, canvas, pageWidth.toFloat(), pageHeight.toFloat(), business, invoice, bankAccount, party)
        } else {
            drawThermalReceipt(canvas, pageWidth, business, invoice)
        }

        doc.finishPage(page)

        val outFile = File(context.cacheDir, "${invoice.invoiceNumber.replace("/", "_")}_${format.name}.pdf")
        FileOutputStream(outFile).use { fos ->
            doc.writeTo(fos)
        }
        doc.close()
        return outFile
    }

    private fun drawA4Invoice(
        context: Context,
        canvas: Canvas,
        width: Float,
        height: Float,
        business: Business,
        invoice: Invoice,
        bankAccount: BankAccount?,
        party: Party?
    ) {
        val goldColor = runCatching {
            Color.parseColor(business.invoiceThemeColor.ifBlank { "#C9A227" })
        }.getOrDefault(Color.rgb(201, 162, 39))

        val navyColor = Color.rgb(22, 32, 68)
        val mutedColor = Color.rgb(88, 95, 118)
        val softGoldTint = Color.argb(42, Color.red(goldColor), Color.green(goldColor), Color.blue(goldColor))
        val lightHeaderGold = Color.argb(90, Color.red(goldColor), Color.green(goldColor), Color.blue(goldColor))
        val richHeaderGold = Color.argb(155, Color.red(goldColor), Color.green(goldColor), Color.blue(goldColor))

        // Page background + Outer framed border matching the template
        canvas.drawColor(Color.WHITE)
        val frameLeft = 24f
        val frameTop = 24f
        val frameRight = width - 24f
        val frameBottom = height - 24f

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        val thinBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, Color.red(goldColor), Color.green(goldColor), Color.blue(goldColor))
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        canvas.drawRect(frameLeft, frameTop, frameRight, frameBottom, borderPaint)
        drawCornerFlourish(canvas, frameLeft, frameTop, 1f, 1f, goldColor)
        drawCornerFlourish(canvas, frameRight, frameTop, -1f, 1f, goldColor)
        drawCornerFlourish(canvas, frameLeft, frameBottom, 1f, -1f, goldColor)
        drawCornerFlourish(canvas, frameRight, frameBottom, -1f, -1f, goldColor)

        val navyHeadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            textSize = 16.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val invoiceTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 30, 44)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 9f
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 7.8f
        }

        val innerLeft = frameLeft + 14f
        val innerRight = frameRight - 14f
        var y = frameTop + 20f

        // Logo (profile uploaded logo or MD fallback) preserving aspect ratio inside 82x50 box
        val profileLogo = decodeBase64Bitmap(business.logoBase64)
            ?: BitmapFactory.decodeResource(context.resources, R.drawable.md_logo)
        var logoRightEdge = innerLeft
        if (profileLogo != null && profileLogo.width > 0 && profileLogo.height > 0) {
            val maxW = 82f
            val maxH = 50f
            val ratio = minOf(maxW / profileLogo.width.toFloat(), maxH / profileLogo.height.toFloat())
            val drawW = profileLogo.width * ratio
            val drawH = profileLogo.height * ratio
            val topOffset = y - 2f + (maxH - drawH) / 2f
            val dest = RectF(innerLeft, topOffset, innerLeft + drawW, topOffset + drawH)
            canvas.drawBitmap(profileLogo, null, dest, null)
            logoRightEdge = innerLeft + maxW + 10f
        } else {
            logoRightEdge = innerLeft
        }

        val centerX = logoRightEdge
        val bizName = business.name.ifBlank { "MD Business Manager" }.uppercase()
        canvas.drawText(bizName.take(32), centerX, y + 10f, navyHeadingPaint)

        var infoY = y + 24f
        val displayPhone = if (business.showPhoneOnInvoice) business.invoicePhone.ifBlank { business.phone } else ""
        val displayEmail = if (business.showEmailOnInvoice) business.invoiceEmail.ifBlank { business.email } else ""
        val contactLine = listOfNotNull(
            displayPhone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            displayEmail.takeIf { it.isNotBlank() }
        ).joinToString("  •  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine.take(46), centerX, infoY, boldPaint.apply { textSize = 9.5f })
            infoY += 13f
        }
        if (business.address.isNotBlank()) {
            val addrChunks = wrapText(business.address, bodyPaint, (innerRight - 130f) - centerX)
            addrChunks.take(2).forEach { line ->
                canvas.drawText(line, centerX, infoY, bodyPaint)
                infoY += 11.5f
            }
        }
        if (invoice.isGstBill && business.gstin.isNotBlank()) {
            canvas.drawText("GSTIN: ${business.gstin}", centerX, infoY, boldPaint.apply { textSize = 8.5f })
            infoY += 11f
        }

        // Right header: TAX INVOICE / SALE BILL + ORIGINAL FOR RECIPIENT
        val billTitle = when {
            invoice.invoiceType == InvoiceType.PURCHASE.value && invoice.isGstBill -> "PURCHASE INVOICE"
            invoice.invoiceType == InvoiceType.PURCHASE.value -> "PURCHASE BILL"
            invoice.isGstBill -> "TAX INVOICE"
            else -> "SALE BILL (NON-GST)"
        }
        val titleWidth = invoiceTitlePaint.measureText(billTitle)
        canvas.drawText(billTitle, innerRight - titleWidth, y + 12f, invoiceTitlePaint)

        val badgeText = "ORIGINAL FOR RECIPIENT"
        val badgeW = smallPaint.measureText(badgeText) + 12f
        val badgeRect = RectF(innerRight - badgeW, y + 18f, innerRight, y + 32f)
        canvas.drawRoundRect(badgeRect, 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(156, 163, 175)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        })
        canvas.drawText(badgeText, badgeRect.left + 6f, badgeRect.top + 10f, smallPaint)

        y = maxOf(infoY + 10f, frameTop + 86f)
        canvas.drawLine(frameLeft, y, frameRight, y, thinBorderPaint)

        // Invoice No & Invoice Date strip
        y += 16f
        canvas.drawText("Invoice No.", innerLeft, y, boldPaint.apply { textSize = 8.8f })
        canvas.drawText(invoice.invoiceNumber, innerLeft, y + 13f, bodyPaint)
        canvas.drawText("Invoice Date", innerLeft + 130f, y, boldPaint)
        canvas.drawText(FormatUtils.formatDateSlash(invoice.invoiceDateEpoch), innerLeft + 130f, y + 13f, bodyPaint)
        if (business.invoiceCustomFields.isNotBlank()) {
            canvas.drawText(business.invoiceCustomFields.take(40), innerLeft + 270f, y + 6f, smallPaint)
        }
        y += 22f
        canvas.drawLine(frameLeft, y, frameRight, y, thinBorderPaint)

        // Two-column Bill To & Secondary Address block
        val partyTop = y
        val midX = width / 2f
        var pLeftY = partyTop + 16f
        val partyLabel = if (invoice.invoiceType == InvoiceType.SALE.value) "Bill To" else "Supplier"
        canvas.drawText(partyLabel, innerLeft, pLeftY, boldPaint.apply { textSize = 9.5f })
        pLeftY += 13f
        canvas.drawText(invoice.partyName.take(36), innerLeft, pLeftY, boldPaint)
        pLeftY += 12f
        val pAddress = party?.address.orEmpty()
        if (pAddress.isNotBlank()) {
            wrapText(pAddress, bodyPaint, midX - innerLeft - 12f).take(2).forEach { line ->
                canvas.drawText(line, innerLeft, pLeftY, bodyPaint)
                pLeftY += 11f
            }
        }
        if (invoice.partyMobile.isNotBlank()) {
            canvas.drawText("Mobile ${invoice.partyMobile}", innerLeft, pLeftY, bodyPaint)
            pLeftY += 11f
        }
        if (invoice.isGstBill && !party?.gstin.isNullOrBlank()) {
            canvas.drawText("GSTIN ${party!!.gstin}", innerLeft, pLeftY, boldPaint.apply { textSize = 8.5f })
            pLeftY += 11f
        }

        var pRightY = partyTop + 18f
        if (pAddress.isNotBlank()) {
            canvas.drawText("Ship To / Address", midX + 12f, pRightY, boldPaint.apply { textSize = 8.5f })
            pRightY += 12f
            wrapText(pAddress, bodyPaint, innerRight - midX - 18f).take(2).forEach { line ->
                canvas.drawText(line, midX + 12f, pRightY, bodyPaint)
                pRightY += 11f
            }
        }
        if (business.partyCustomFields.isNotBlank()) {
            canvas.drawText(business.partyCustomFields.take(38), midX + 12f, pRightY + 4f, smallPaint)
            pRightY += 12f
        }

        val partyBottom = maxOf(pLeftY + 8f, pRightY + 12f, partyTop + 68f)
        canvas.drawLine(midX, partyTop, midX, partyBottom, thinBorderPaint)
        y = partyBottom

        // Table Header Bar with Golden Gradient
        val tableHeaderH = 22f
        val headerRect = RectF(innerLeft, y, innerRight, y + tableHeaderH)
        val headerGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                headerRect.left, headerRect.top, headerRect.right, headerRect.top,
                lightHeaderGold, richHeaderGold, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(headerRect, headerGradientPaint)
        canvas.drawRect(headerRect, thinBorderPaint)

        val headerTextY = y + 14.5f
        val isGst = invoice.isGstBill
        val colNoX = innerLeft + 6f
        val colItemX = innerLeft + 30f
        val colHsnX = innerLeft + 205f
        val colQtyX = if (isGst) innerLeft + 265f else innerLeft + 255f
        val colRateX = if (isGst) innerLeft + 318f else innerLeft + 320f
        val colDiscX = if (isGst) innerLeft + 378f else innerLeft + 392f
        val colTaxX = innerLeft + 432f
        val colTotalEnd = innerRight - 8f

        canvas.drawText("No", colNoX, headerTextY, boldPaint.apply { textSize = 8.5f })
        canvas.drawText("Items", colItemX, headerTextY, boldPaint)
        if (isGst) canvas.drawText("Code/HSN", colHsnX, headerTextY, boldPaint)
        canvas.drawText("Qty.", colQtyX, headerTextY, boldPaint)
        canvas.drawText("Rate", colRateX, headerTextY, boldPaint)
        canvas.drawText("Disc.", colDiscX, headerTextY, boldPaint)
        if (isGst) canvas.drawText("Tax", colTaxX, headerTextY, boldPaint)
        val totalLblW = boldPaint.measureText("Total")
        canvas.drawText("Total", colTotalEnd - totalLblW, headerTextY, boldPaint)

        y += tableHeaderH
        val rowHeight = 20f
        val itemsTop = y
        val displayCurrency = business.invoiceCurrency

        invoice.items.take(16).forEachIndexed { index, item ->
            val rowTextY = y + 13.5f
            canvas.drawText("${index + 1}", colNoX, rowTextY, bodyPaint)
            canvas.drawText(item.productName.take(if (isGst) 28 else 36), colItemX, rowTextY, boldPaint.apply { textSize = 8.5f })
            if (isGst) canvas.drawText(item.productCode.ifBlank { "-" }.take(10), colHsnX, rowTextY, smallPaint)
            canvas.drawText("${FormatUtils.formatQty(item.quantity)} ${item.unit}", colQtyX, rowTextY, bodyPaint)
            canvas.drawText(FormatUtils.formatCurrency(item.rate, displayCurrency), colRateX, rowTextY, bodyPaint)
            canvas.drawText(
                if (item.discountAmount > 0.0) FormatUtils.formatCurrency(item.discountAmount, displayCurrency) else "-",
                colDiscX,
                rowTextY,
                bodyPaint
            )
            if (isGst) {
                canvas.drawText("${item.gstPercent.toInt()}%", colTaxX, rowTextY, bodyPaint)
            }
            val lineTotalStr = FormatUtils.formatCurrency(item.lineTotal, displayCurrency)
            val lineW = boldPaint.measureText(lineTotalStr)
            canvas.drawText(lineTotalStr, colTotalEnd - lineW, rowTextY, boldPaint)

            y += rowHeight
            canvas.drawLine(innerLeft, y, innerRight, y, Paint().apply {
                color = Color.argb(70, Color.red(goldColor), Color.green(goldColor), Color.blue(goldColor))
                strokeWidth = 0.6f
            })
        }

        // Fill table box nicely down cleanly
        val tableBottom = maxOf(y, 445f)
        canvas.drawRect(innerLeft, itemsTop, innerRight, tableBottom, thinBorderPaint)

        // Warm ivory footer fill inside frame below table + SUBTOTAL bar
        val subBarTop = tableBottom + 10f
        canvas.drawLine(frameLeft, subBarTop, frameRight, subBarTop, thinBorderPaint)
        val subBarRect = RectF(frameLeft + 1f, subBarTop, frameRight - 1f, subBarTop + 20f)
        canvas.drawRect(subBarRect, Paint().apply { color = softGoldTint })
        val footerTintPaint = Paint().apply {
            color = Color.argb(14, Color.red(goldColor), Color.green(goldColor), Color.blue(goldColor))
        }
        canvas.drawRect(RectF(frameLeft + 1f, subBarTop + 20f, frameRight - 1f, frameBottom - 1f), footerTintPaint)
        canvas.drawText("SUBTOTAL", midX - 20f, subBarTop + 13.5f, boldPaint.apply { textSize = 8.8f })
        val subQty = invoice.items.sumOf { it.quantity }
        canvas.drawText(FormatUtils.formatQty(subQty), colQtyX, subBarTop + 13.5f, boldPaint)
        val grandStr = FormatUtils.formatCurrency(invoice.grandTotal, displayCurrency)
        canvas.drawText(grandStr, colTotalEnd - boldPaint.measureText(grandStr), subBarTop + 13.5f, boldPaint)

        // Bottom two-column footer
        var leftY = subBarTop + 38f
        val notesValue = invoice.notes.trim()
        if (notesValue.isNotBlank()) {
            canvas.drawText("Notes", innerLeft, leftY, boldPaint.apply { textSize = 9.2f })
            leftY += 13f
            wrapText(notesValue, bodyPaint, midX - innerLeft - 14f).take(2).forEach { line ->
                canvas.drawText(line, innerLeft, leftY, bodyPaint)
                leftY += 11f
            }
            leftY += 8f
        }

        val termsText = business.defaultInvoiceTerms.ifBlank {
            "1. Goods once sold will not be taken back or exchanged.\n2. Subject to local jurisdiction."
        }
        canvas.drawText("Terms & Conditions", innerLeft, leftY, boldPaint.apply { textSize = 9.2f })
        leftY += 13f
        termsText.split("\n").take(3).forEach { tLine ->
            wrapText(tLine, smallPaint, midX - innerLeft - 14f).take(2).forEach { wrapped ->
                canvas.drawText(wrapped, innerLeft, leftY, smallPaint)
                leftY += 10.5f
            }
        }

        if (business.showBankOnInvoice && (bankAccount != null || business.paymentUpiId.isNotBlank())) {
            leftY += 8f
            canvas.drawText("Bank & Payment Details", innerLeft, leftY, boldPaint.apply { textSize = 9f })
            leftY += 12f
            val bankSummary = buildList {
                if (bankAccount != null) {
                    add(bankAccount.bankName)
                    if (bankAccount.accountLast4.isNotBlank()) add("A/C ****${bankAccount.accountLast4}")
                    if (bankAccount.ifsc.isNotBlank()) add("IFSC: ${bankAccount.ifsc}")
                }
                if (business.paymentUpiId.isNotBlank()) add("UPI: ${business.paymentUpiId}")
            }.joinToString(" • ")
            wrapText(bankSummary, smallPaint, midX - innerLeft - 14f).take(2).forEach { line ->
                canvas.drawText(line, innerLeft, leftY, smallPaint)
                leftY += 10.5f
            }
        }

        // Right Totals & Signature Column
        var rightY = subBarTop + 38f
        val labelX = midX + 12f
        val taxable = (invoice.subtotal - invoice.totalDiscount).coerceAtLeast(0.0)
        drawKeyValueRight(canvas, labelX, innerRight, rightY, if (isGst) "Taxable Amount" else "Subtotal", FormatUtils.formatCurrency(taxable, displayCurrency), bodyPaint, bodyPaint)
        rightY += 14f

        if (invoice.totalDiscount > 0.0) {
            drawKeyValueRight(canvas, labelX, innerRight, rightY, "Discount", "-${FormatUtils.formatCurrency(invoice.totalDiscount, displayCurrency)}", bodyPaint, bodyPaint)
            rightY += 14f
        }

        if (isGst) {
            if (invoice.isInterState) {
                drawKeyValueRight(canvas, labelX, innerRight, rightY, "IGST", FormatUtils.formatCurrency(invoice.totalGst, displayCurrency), bodyPaint, bodyPaint)
                rightY += 14f
            } else {
                val half = invoice.totalGst / 2.0
                drawKeyValueRight(canvas, labelX, innerRight, rightY, "CGST", FormatUtils.formatCurrency(half, displayCurrency), bodyPaint, bodyPaint)
                rightY += 13f
                drawKeyValueRight(canvas, labelX, innerRight, rightY, "SGST", FormatUtils.formatCurrency(half, displayCurrency), bodyPaint, bodyPaint)
                rightY += 14f
            }
        }

        canvas.drawLine(labelX, rightY - 4f, innerRight, rightY - 4f, thinBorderPaint)
        rightY += 9f
        val totalBoldPaint = Paint(boldPaint).apply { textSize = 11f; color = navyColor }
        drawKeyValueRight(canvas, labelX, innerRight, rightY, "Total Amount", FormatUtils.formatCurrency(invoice.grandTotal, displayCurrency), totalBoldPaint, totalBoldPaint)
        rightY += 5f
        canvas.drawLine(labelX, rightY, innerRight, rightY, thinBorderPaint)
        rightY += 14f

        drawKeyValueRight(canvas, labelX, innerRight, rightY, "Received Amount", FormatUtils.formatCurrency(invoice.paidAmount, displayCurrency), bodyPaint, bodyPaint)
        rightY += 13f
        drawKeyValueRight(canvas, labelX, innerRight, rightY, "Balance Due", FormatUtils.formatCurrency(invoice.remainingAmount, displayCurrency), boldPaint, boldPaint)
        rightY += 18f

        canvas.drawText("Total Amount (in words)", labelX, rightY, boldPaint.apply { textSize = 8.5f })
        rightY += 11f
        val words = FormatUtils.numberToIndianWords(invoice.grandTotal, displayCurrency)
        wrapText(words, smallPaint, innerRight - labelX).take(2).forEach { line ->
            canvas.drawText(line, labelX, rightY, smallPaint)
            rightY += 10f
        }

        // Rounded Gold-Bordered Signature Box
        if (business.showSignatureOnInvoice) {
            val sigTop = maxOf(rightY + 8f, frameBottom - 102f).coerceAtMost(frameBottom - 84f)
            val sigBox = RectF(labelX, sigTop, innerRight, sigTop + 62f)
            canvas.drawRoundRect(sigBox, 6f, 6f, thinBorderPaint)

            val sigBitmap = decodeBase64Bitmap(business.signatureBase64)
            if (sigBitmap != null && sigBitmap.width > 0 && sigBitmap.height > 0) {
                val maxSigW = 96f
                val maxSigH = 26f
                val sigRatio = minOf(maxSigW / sigBitmap.width.toFloat(), maxSigH / sigBitmap.height.toFloat())
                val drawSigW = sigBitmap.width * sigRatio
                val drawSigH = sigBitmap.height * sigRatio
                val sigLeft = sigBox.centerX() - drawSigW / 2f
                val sigTopY = sigBox.top + 6f + (maxSigH - drawSigH) / 2f
                val sigDest = RectF(sigLeft, sigTopY, sigLeft + drawSigW, sigTopY + drawSigH)
                canvas.drawBitmap(sigBitmap, null, sigDest, null)
            } else {
                val sigLabel = business.signatureText.ifBlank { bizName.take(16) }
                val sigScriptPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 13f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                }
                val sw = sigScriptPaint.measureText(sigLabel)
                canvas.drawText(sigLabel, sigBox.centerX() - sw / 2f, sigBox.top + 26f, sigScriptPaint)
                canvas.drawLine(sigBox.centerX() - 44f, sigBox.top + 29f, sigBox.centerX() + 44f, sigBox.top + 29f, Paint().apply {
                    color = Color.DKGRAY
                    strokeWidth = 0.7f
                })
            }

            val sigTitleW = boldPaint.apply { textSize = 8f }.measureText("Signature")
            canvas.drawText("Signature", sigBox.centerX() - sigTitleW / 2f, sigBox.top + 43f, boldPaint)
            val ownerName = bizName.take(28)
            val ownerW = smallPaint.measureText(ownerName)
            canvas.drawText(ownerName, sigBox.centerX() - ownerW / 2f, sigBox.top + 54f, smallPaint)
        }

        val footerNote = "Generated by $bizName"
        val fw = smallPaint.measureText(footerNote)
        canvas.drawText(footerNote, (width - fw) / 2f, frameBottom - 8f, smallPaint)
    }

    private fun drawCornerFlourish(canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, colorInt: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val finePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }
        val path = Path().apply {
            moveTo(x + dx * 3f, y + dy * 32f)
            cubicTo(x + dx * 3f, y + dy * 11f, x + dx * 11f, y + dy * 3f, x + dx * 32f, y + dy * 3f)
            moveTo(x + dx * 6f, y + dy * 25f)
            quadTo(x + dx * 6f, y + dy * 6f, x + dx * 25f, y + dy * 6f)
            moveTo(x + dx * 11f, y + dy * 18f)
            cubicTo(x + dx * 8f, y + dy * 10f, x + dx * 10f, y + dy * 8f, x + dx * 18f, y + dy * 11f)
        }
        canvas.drawPath(path, paint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            style = Paint.Style.FILL
        }
        canvas.drawCircle(x + dx * 11.5f, y + dy * 11.5f, 2.0f, dotPaint)
        canvas.drawCircle(x + dx * 17f, y + dy * 6.5f, 1.4f, finePaint)
        canvas.drawCircle(x + dx * 6.5f, y + dy * 17f, 1.4f, finePaint)
    }

    private fun drawKeyValueRight(
        canvas: Canvas,
        xLeft: Float,
        xRight: Float,
        y: Float,
        label: String,
        value: String,
        labelPaint: Paint,
        valPaint: Paint
    ) {
        canvas.drawText(label, xLeft, y, labelPaint)
        val vw = valPaint.measureText(value)
        canvas.drawText(value, xRight - vw, y, valPaint)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.trim().split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun decodeBase64Bitmap(raw: String): Bitmap? {
        if (raw.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun drawThermalReceipt(
        canvas: Canvas,
        width: Int,
        business: Business,
        invoice: Invoice
    ) {
        val bold = Paint().apply { color = Color.BLACK; textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val text = Paint().apply { color = Color.BLACK; textSize = 8f; isAntiAlias = true }
        val dash = Paint().apply { color = Color.GRAY; strokeWidth = 0.8f }
        var y = 20f
        val left = 10f

        canvas.drawText(business.name.ifBlank { "MD Business Manager" }.take(28), left, y, bold)
        y += 12f
        val displayPhone = if (business.showPhoneOnInvoice) business.invoicePhone.ifBlank { business.phone } else ""
        if (displayPhone.isNotBlank()) {
            canvas.drawText("Ph: $displayPhone", left, y, text)
            y += 10f
        }
        if (invoice.isGstBill && business.gstin.isNotBlank()) {
            canvas.drawText("GSTIN: ${business.gstin}", left, y, text)
            y += 10f
        }
        canvas.drawLine(left, y, width - left, y, dash)
        y += 12f
        val modeTag = if (invoice.isGstBill) "TAX INVOICE" else "BILL (NON-GST)"
        canvas.drawText("$modeTag: ${invoice.invoiceNumber}", left, y, bold)
        y += 11f
        canvas.drawText("Date: ${FormatUtils.formatDateSlash(invoice.invoiceDateEpoch)}", left, y, text)
        y += 11f
        canvas.drawText("Party: ${invoice.partyName.take(26)}", left, y, text)
        y += 10f
        canvas.drawLine(left, y, width - left, y, dash)
        y += 12f

        for (item in invoice.items) {
            canvas.drawText(item.productName.take(26), left, y, bold.apply { textSize = 8f })
            y += 10f
            val itemMeta = if (invoice.isGstBill) {
                "${FormatUtils.formatQty(item.quantity)} x ${FormatUtils.formatInr(item.rate)} (GST ${item.gstPercent.toInt()}%)"
            } else {
                "${FormatUtils.formatQty(item.quantity)} x ${FormatUtils.formatInr(item.rate)}"
            }
            canvas.drawText(itemMeta, left, y, text)
            val totalStr = FormatUtils.formatInr(item.lineTotal)
            canvas.drawText(totalStr, width - left - text.measureText(totalStr), y, bold)
            y += 13f
        }

        canvas.drawLine(left, y, width - left, y, dash)
        y += 14f
        canvas.drawText("GRAND TOTAL: ${FormatUtils.formatInr(invoice.grandTotal)}", left, y, bold.apply { textSize = 10f })
        y += 13f
        canvas.drawText("Paid: ${FormatUtils.formatInr(invoice.paidAmount)} | Bal: ${FormatUtils.formatInr(invoice.remainingAmount)}", left, y, text)
        val termsText = invoice.notes.ifBlank { business.defaultInvoiceTerms }.trim()
        if (termsText.isNotBlank()) {
            y += 14f
            canvas.drawText(termsText.take(36), left, y, text)
        }
        y += 16f
        canvas.drawText("Thank you for your business!", left, y, text)
    }

    fun sharePdf(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun printPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}
