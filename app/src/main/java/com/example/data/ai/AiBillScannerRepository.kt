package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.graphics.scale
import com.example.data.model.Invoice
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.Product
import com.example.data.model.ScannedInvoiceDraft
import com.example.data.model.ScannedLineItem
import com.example.domain.AccountingCalculator
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

sealed interface ScanMediaPage {
    data class ImageUri(val uri: Uri, val label: String) : ScanMediaPage
    data class PdfUri(val uri: Uri, val label: String) : ScanMediaPage
}

class AiBillScannerRepository {

    private val invoiceSchema = Schema.obj(
        properties = mapOf(
            "invoiceNumber" to Schema.string(description = "Bill or invoice number, empty string if missing"),
            "invoiceDate" to Schema.string(description = "Invoice date in dd/MM/yyyy format"),
            "partyName" to Schema.string(description = "Customer name (if sale) or Supplier/Seller name (if purchase)"),
            "partyMobile" to Schema.string(description = "10-digit phone number if visible, else empty"),
            "partyGstin" to Schema.string(description = "15-char GSTIN if visible, else empty"),
            "isGstBill" to Schema.boolean(description = "True if GST/CGST/SGST/IGST is present on the bill"),
            "items" to Schema.array(
                description = "Extracted product line items from the invoice",
                items = Schema.obj(
                    properties = mapOf(
                        "productName" to Schema.string(description = "Item or product name"),
                        "productCode" to Schema.string(description = "HSN or SKU code if printed, else empty"),
                        "quantity" to Schema.double(description = "Numeric quantity"),
                        "unit" to Schema.string(description = "Unit like Pcs, Kg, Meter, Box"),
                        "rate" to Schema.double(description = "Unit price/rate before GST"),
                        "discountAmount" to Schema.double(description = "Discount amount on this line, 0 if none"),
                        "gstPercent" to Schema.double(description = "Total GST percentage e.g. 5, 12, 18, 28, or 0")
                    )
                )
            ),
            "subtotal" to Schema.double(description = "Subtotal before taxes"),
            "totalDiscount" to Schema.double(description = "Total discount amount"),
            "totalGst" to Schema.double(description = "Total GST/tax amount"),
            "grandTotal" to Schema.double(description = "Final grand total payable/receivable"),
            "paidAmount" to Schema.double(description = "Amount marked as paid/received, 0 if unpaid/credit"),
            "confidenceNote" to Schema.string(description = "Brief note on any unclear handwritten or faded numbers")
        )
    )

    // Fast, low-latency Gemini 3.x Flash-Lite model with deterministic JSON schema output
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = invoiceSchema
                temperature = 0.0f
            }
        )
    }

    suspend fun extractInvoiceFromPages(
        context: Context,
        pages: List<ScanMediaPage>,
        invoiceType: InvoiceType,
        existingParties: List<Party>,
        existingProducts: List<Product>,
        existingInvoices: List<Invoice>
    ): ScannedInvoiceDraft {
        require(pages.isNotEmpty()) { "Please capture or select at least one invoice image or PDF." }

        val startMs = System.currentTimeMillis()
        val preparedContent = withContext(Dispatchers.IO) {
            val encodedParts = coroutineScope {
                pages.map { page ->
                    async(Dispatchers.IO) {
                        when (page) {
                            is ScanMediaPage.ImageUri -> {
                                encodeFastJpegBytes(context, page.uri)?.let { it to "image/jpeg" }
                            }
                            is ScanMediaPage.PdfUri -> {
                                val bytes = context.contentResolver.openInputStream(page.uri)?.use { it.readBytes() }
                                if (bytes != null && bytes.size <= 15 * 1024 * 1024) {
                                    bytes to "application/pdf"
                                } else null
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (encodedParts.isEmpty()) {
                throw IllegalArgumentException("Could not read selected invoice files (must be valid images or PDF under 15 MB).")
            }

            val roleInstruction = if (invoiceType == InvoiceType.SALE) {
                "SALES bill to CUSTOMER: extract Customer name/mobile/GSTIN."
            } else {
                "PURCHASE bill from SUPPLIER: extract Supplier/Seller name/mobile/GSTIN."
            }

            content {
                text(
                    "Indian GST bill OCR. $roleInstruction Extract all items, qty, unit, rate, discount, combined GST% (CGST+SGST), totals, paidAmount, and dd/MM/yyyy date. Never invent items."
                )
                encodedParts.forEach { (bytes, mimeType) ->
                    inlineData(bytes, mimeType)
                }
            }
        }

        val response = try {
            withTimeout(45_000L) {
                model.generateContent(preparedContent)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI bill scan timed out", e)
            throw IllegalStateException("AI bill scanning timed out after 45 seconds. Please retry with clearer lighting.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI bill scan failed", e)
            throw IllegalStateException(e.localizedMessage ?: "AI bill scanning failed.")
        }

        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val jsonText = response.text ?: throw IllegalStateException("AI returned empty response.")
        return parseAndMatch(
            jsonText = jsonText,
            invoiceType = invoiceType,
            existingParties = existingParties,
            existingProducts = existingProducts,
            existingInvoices = existingInvoices
        ).copy(scanDurationMs = elapsedMs)
    }

    internal fun parseAndMatch(
        jsonText: String,
        invoiceType: InvoiceType,
        existingParties: List<Party>,
        existingProducts: List<Product>,
        existingInvoices: List<Invoice>
    ): ScannedInvoiceDraft {
        val json = JSONObject(jsonText)
        val invNumber = json.optString("invoiceNumber", "").trim()
        val dateText = json.optString("invoiceDate", "").trim()
        val parsedEpoch = parseDateEpoch(dateText) ?: System.currentTimeMillis()
        val partyName = json.optString("partyName", "").trim()
        val partyMobile = normalizePhone(json.optString("partyMobile", ""))
        val partyGstin = json.optString("partyGstin", "").trim().uppercase()
        val isGstBill = json.optBoolean("isGstBill", true)

        // Match strictly against Customer list for SALE or Supplier list for PURCHASE
        val expectedPartyType = if (invoiceType == InvoiceType.SALE) PartyType.CUSTOMER.value else PartyType.SUPPLIER.value
        val candidateParties = existingParties.filter { it.partyType == expectedPartyType }
        val matchedParty = findBestPartyMatch(partyName, partyMobile, candidateParties)

        // Check duplicate invoice number
        val isDup = invNumber.isNotBlank() && existingInvoices.any {
            it.status == "ACTIVE" &&
                it.invoiceType == invoiceType.value &&
                it.invoiceNumber.equals(invNumber, ignoreCase = true)
        }

        val itemsArray = json.optJSONArray("items")
        val lineItems = mutableListOf<ScannedLineItem>()
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.getJSONObject(i)
                val rawName = obj.optString("productName", "").trim()
                val rawCode = obj.optString("productCode", "").trim()
                val qty = max(0.01, obj.optDouble("quantity", 1.0))
                val unit = obj.optString("unit", "Pcs").ifBlank { "Pcs" }
                val rate = max(0.0, obj.optDouble("rate", 0.0))
                val disc = max(0.0, obj.optDouble("discountAmount", 0.0))
                val gstPct = if (isGstBill) obj.optDouble("gstPercent", 0.0).coerceIn(0.0, 100.0) else 0.0

                val matchedProd = findBestProductMatch(rawName, rawCode, existingProducts)
                val computed = AccountingCalculator.computeLineItem(
                    productId = matchedProd?.id ?: "",
                    productCode = rawCode.ifBlank { matchedProd?.code ?: "" },
                    productName = matchedProd?.name ?: rawName.ifBlank { "Item ${i + 1}" },
                    unit = matchedProd?.unit ?: unit,
                    quantity = qty,
                    rate = rate,
                    discountAmount = disc,
                    gstPercent = gstPct,
                    isGstBill = isGstBill,
                    costAtSale = matchedProd?.avgCostPrice ?: rate
                )
                lineItems.add(
                    ScannedLineItem(
                        localId = UUID.randomUUID().toString(),
                        matchedProductId = matchedProd?.id,
                        productName = computed.productName,
                        productCode = computed.productCode,
                        quantity = computed.quantity,
                        unit = computed.unit,
                        rate = computed.rate,
                        discountAmount = computed.discountAmount,
                        gstPercent = computed.gstPercent,
                        gstAmount = computed.gstAmount,
                        lineTotal = computed.lineTotal
                    )
                )
            }
        }

        val subtotal = AccountingCalculator.round2(lineItems.sumOf { it.quantity * it.rate })
        val totalDisc = AccountingCalculator.round2(lineItems.sumOf { it.discountAmount })
        val totalGst = AccountingCalculator.round2(lineItems.sumOf { it.gstAmount })
        val computedGrand = AccountingCalculator.round2(lineItems.sumOf { it.lineTotal })
        val aiGrand = json.optDouble("grandTotal", computedGrand)
        val finalGrand = if (computedGrand > 0.0) computedGrand else max(0.0, aiGrand)
        val paid = json.optDouble("paidAmount", 0.0).coerceIn(0.0, finalGrand)
        val remaining = AccountingCalculator.round2(max(0.0, finalGrand - paid))

        return ScannedInvoiceDraft(
            invoiceType = invoiceType,
            invoiceNumber = invNumber,
            invoiceDateText = dateText,
            invoiceDateEpoch = parsedEpoch,
            partyName = matchedParty?.name ?: partyName,
            partyMobile = matchedParty?.mobile?.ifBlank { partyMobile } ?: partyMobile,
            partyGstin = matchedParty?.gstin?.ifBlank { partyGstin } ?: partyGstin,
            matchedPartyId = matchedParty?.id,
            isDuplicateInvoice = isDup,
            isGstBill = isGstBill,
            items = lineItems,
            subtotal = subtotal,
            totalDiscount = totalDisc,
            totalGst = totalGst,
            grandTotal = finalGrand,
            paidAmount = paid,
            remainingAmount = remaining,
            confidenceNote = json.optString("confidenceNote", "")
        )
    }

    private fun findBestPartyMatch(name: String, mobile: String, candidates: List<Party>): Party? {
        if (mobile.length >= 10) {
            val tail = mobile.takeLast(10)
            candidates.firstOrNull { normalizePhone(it.mobile).endsWith(tail) }?.let { return it }
        }
        val cleanName = name.trim().lowercase()
        if (cleanName.isBlank()) return null
        candidates.firstOrNull {
            it.name.trim().lowercase() == cleanName || it.businessName.trim().lowercase() == cleanName
        }?.let { return it }
        return candidates.firstOrNull {
            val n = it.name.trim().lowercase()
            n.length >= 3 && (cleanName.contains(n) || n.contains(cleanName))
        }
    }

    private fun findBestProductMatch(name: String, code: String, products: List<Product>): Product? {
        if (code.isNotBlank()) {
            products.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }?.let { return it }
        }
        val cleanName = name.trim().lowercase()
        if (cleanName.isBlank()) return null
        products.firstOrNull { it.name.trim().lowercase() == cleanName }?.let { return it }
        return products.firstOrNull {
            val n = it.name.trim().lowercase()
            n.length >= 3 && (cleanName.contains(n) || n.contains(cleanName))
        }
    }

    private fun normalizePhone(raw: String): String = raw.filter { it.isDigit() }

    private fun parseDateEpoch(dateStr: String): Long? {
        val formats = listOf("dd/MM/yyyy", "dd-MM-yyyy", "yyyy-MM-dd", "dd MMM yyyy")
        for (fmt in formats) {
            try {
                val parsed = SimpleDateFormat(fmt, Locale.ENGLISH).parse(dateStr)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun encodeFastJpegBytes(context: Context, uri: Uri): ByteArray? {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val maxDim = 1280
        var sample = 1
        while (boundsOpts.outWidth / sample > maxDim * 2 || boundsOpts.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return null

        val scale = min(1.0f, maxDim.toFloat() / max(decoded.width, decoded.height))
        val target = if (scale < 1f) {
            decoded.scale((decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1))
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 78, out)
        if (target !== decoded) target.recycle()
        decoded.recycle()
        return out.toByteArray()
    }

    private companion object {
        const val TAG = "AiBillScanner"
    }
}
