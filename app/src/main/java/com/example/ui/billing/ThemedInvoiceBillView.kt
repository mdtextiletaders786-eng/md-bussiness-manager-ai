package com.example.ui.billing

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BankAccount
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.ui.profile.BusinessLogoImage
import com.example.utils.FormatUtils
import kotlin.math.roundToInt

private val BillNavyText = Color(0xFF131D47)
private val BillDarkText = Color(0xFF1F2937)
private val BillMutedText = Color(0xFF334155)

/**
 * Renders the invoice using a fixed A4-proportioned virtual canvas (700dp x 990dp)
 * uniformly scaled to the available width so layout, typography, column widths,
 * borders, and proportions stay identical to the reference A4 invoice template
 * without cropping or stretching at any screen size.
 */
@Composable
fun ThemedInvoiceBillView(
    business: Business,
    invoice: Invoice,
    party: Party? = null,
    bankAccount: BankAccount? = null,
    @Suppress("UNUSED_PARAMETER") compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val baseWidthPx = with(density) { 700.dp.roundToPx() }
    val minHeightPx = with(density) { 990.dp.roundToPx() }

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            ThemedInvoiceA4Sheet(
                business = business,
                invoice = invoice,
                party = party,
                bankAccount = bankAccount
            )
        }
    ) { measurables, constraints ->
        val availWidth = if (constraints.hasBoundedWidth && constraints.maxWidth > 0) {
            constraints.maxWidth
        } else {
            baseWidthPx
        }
        val scale = availWidth.toFloat() / baseWidthPx.toFloat()
        val placeable = measurables.first().measure(
            Constraints(
                minWidth = baseWidthPx,
                maxWidth = baseWidthPx,
                minHeight = minHeightPx,
                maxHeight = Constraints.Infinity
            )
        )
        val scaledHeight = (placeable.height * scale).roundToInt()
        layout(availWidth, scaledHeight) {
            placeable.placeRelativeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

@Composable
private fun ThemedInvoiceA4Sheet(
    business: Business,
    invoice: Invoice,
    party: Party?,
    bankAccount: BankAccount?
) {
    val goldAccent = remember(business.invoiceThemeColor) {
        runCatching { Color(android.graphics.Color.parseColor(business.invoiceThemeColor.ifBlank { "#C9A227" })) }
            .getOrDefault(Color(0xFFC9A227))
    }
    val frameGold = lerp(goldAccent, Color(0xFFE0C068), 0.35f)
    val softGoldBorder = frameGold.copy(alpha = 0.72f)
    val tableGridBorder = frameGold.copy(alpha = 0.55f)
    val subtotalStripBg = lerp(Color.White, goldAccent, 0.13f)
    val ivoryFooterBg = Brush.verticalGradient(
        colors = listOf(
            lerp(Color.White, goldAccent, 0.06f),
            lerp(Color.White, goldAccent, 0.025f)
        )
    )
    val headerBrush = Brush.horizontalGradient(
        colors = listOf(
            lerp(Color(0xFFFFFBE8), goldAccent, 0.14f),
            lerp(Color(0xFFFFF1BA), goldAccent, 0.58f)
        )
    )

    val currency = business.invoiceCurrency
    val displayPhone = if (business.showPhoneOnInvoice) business.invoicePhone.ifBlank { business.phone } else ""
    val displayEmail = if (business.showEmailOnInvoice) business.invoiceEmail.ifBlank { business.email } else ""
    val displayName = business.name.ifBlank { "MD TEXTILE TRADER" }.uppercase()
    val cols = business.invoiceColumns.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    val isGst = invoice.isGstBill
    val showHsn = isGst && ("HSN" in cols || cols.isEmpty())
    val showTaxCol = isGst && ("TAX" in cols || cols.isEmpty())
    val showDiscCol = "DISC" in cols || invoice.totalDiscount > 0.0

    val sigBitmap = remember(business.signatureBase64) {
        if (business.signatureBase64.isBlank()) null
        else runCatching {
            val bytes = Base64.decode(business.signatureBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    // Crisp white outer page margin matching photo
    Surface(
        color = Color.White,
        modifier = Modifier
            .width(700.dp)
            .heightIn(min = 990.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .heightIn(min = 970.dp)
                .border(1.4.dp, frameGold)
                .background(Color.White)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 970.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Header Section: Logo (left) + Profile Details (center) + TAX INVOICE / Badge (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    BusinessLogoImage(
                        business = business,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(136.dp)
                            .height(82.dp)
                            .testTag("invoice_business_logo")
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = displayName,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif,
                            color = BillNavyText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (displayPhone.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Phone,
                                    contentDescription = null,
                                    tint = goldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = displayPhone,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BillNavyText
                                )
                            }
                        }
                        if (business.address.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = goldAccent,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = business.address,
                                    fontSize = 11.5.sp,
                                    color = BillMutedText,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                        if (displayEmail.isNotBlank()) {
                            Text(
                                text = displayEmail,
                                fontSize = 11.sp,
                                color = BillMutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isGst && business.gstin.isNotBlank()) {
                            Text(
                                text = "GSTIN: ${business.gstin}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BillDarkText
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        val billLabel = when {
                            invoice.invoiceType == InvoiceType.PURCHASE.value && isGst -> "PURCHASE INVOICE"
                            invoice.invoiceType == InvoiceType.PURCHASE.value -> "PURCHASE BILL"
                            isGst -> "TAX INVOICE"
                            else -> "SALE BILL"
                        }
                        Text(
                            text = billLabel,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillNavyText,
                            textAlign = TextAlign.End
                        )
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.dp, Color(0xFF9CA3AF)),
                            color = Color.White
                        ) {
                            Text(
                                text = if (isGst) "ORIGINAL FOR RECIPIENT" else "WITHOUT GST",
                                fontSize = 10.sp,
                                color = Color(0xFF4B5563),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Edge-to-edge divider
                HorizontalDivider(color = softGoldBorder, thickness = 1.dp)

                // 2. Invoice No. & Invoice Date strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.width(130.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Invoice No.", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                        Text(invoice.invoiceNumber, fontSize = 12.5.sp, color = BillDarkText)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Invoice Date", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                        Text(
                            text = FormatUtils.formatDateSlash(invoice.invoiceDateEpoch.takeIf { it > 0L } ?: System.currentTimeMillis()),
                            fontSize = 12.5.sp,
                            color = BillDarkText
                        )
                    }
                    if (business.invoiceCustomFields.isNotBlank()) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = business.invoiceCustomFields,
                            fontSize = 11.sp,
                            color = BillMutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Edge-to-edge divider
                HorizontalDivider(color = softGoldBorder, thickness = 1.dp)

                // 3. Bill To | Ship To 50/50 Split with center vertical divider meeting table header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (invoice.invoiceType == InvoiceType.SALE.value) "Bill To" else "Supplier",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillNavyText
                        )
                        Text(
                            text = invoice.partyName.ifBlank { "Walk-in Party" },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillNavyText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val pAddr = party?.address.orEmpty()
                        if (pAddr.isNotBlank()) {
                            Text(
                                text = pAddr,
                                fontSize = 11.5.sp,
                                color = BillMutedText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 15.sp
                            )
                        }
                        if (invoice.partyMobile.isNotBlank()) {
                            Text("Mobile ${invoice.partyMobile}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = BillNavyText)
                        }
                        if (isGst && !party?.gstin.isNullOrBlank()) {
                            Text("GSTIN ${party!!.gstin}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = BillNavyText)
                        }
                    }

                    VerticalDivider(color = softGoldBorder, thickness = 1.dp, modifier = Modifier.fillMaxHeight())

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val shipAddr = party?.address.orEmpty()
                        if (shipAddr.isNotBlank()) {
                            Text(
                                text = shipAddr,
                                fontSize = 11.5.sp,
                                color = BillMutedText,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 15.sp
                            )
                        }
                        if (business.showPartyBalanceOnInvoice && party != null) {
                            Text(
                                text = "Party Balance: ${FormatUtils.formatCurrency(party.currentBalance, currency)}",
                                fontSize = 11.sp,
                                color = BillMutedText
                            )
                        }
                        if (business.partyCustomFields.isNotBlank()) {
                            Text(
                                text = business.partyCustomFields,
                                fontSize = 11.sp,
                                color = BillMutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 4. Item Table (Golden gradient header + vertical grid cells)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .border(1.dp, softGoldBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .background(headerBrush),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableHeaderCell("No", 0.44f, TextAlign.Center)
                        TableColDivider(tableGridBorder)
                        TableHeaderCell("Items", 2.0f, TextAlign.Start)
                        if (showHsn) {
                            TableColDivider(tableGridBorder)
                            TableHeaderCell("HSN No.", 0.85f, TextAlign.Center)
                        }
                        TableColDivider(tableGridBorder)
                        TableHeaderCell("Qty.", 0.85f, TextAlign.Center)
                        TableColDivider(tableGridBorder)
                        TableHeaderCell("Rate", 0.85f, TextAlign.Center)
                        if (showDiscCol) {
                            TableColDivider(tableGridBorder)
                            TableHeaderCell("Disc.", 0.88f, TextAlign.Center)
                        }
                        if (showTaxCol) {
                            TableColDivider(tableGridBorder)
                            TableHeaderCell("Tax", 0.88f, TextAlign.Center)
                        }
                        TableColDivider(tableGridBorder)
                        TableHeaderCell("Total", 1.0f, TextAlign.Center)
                    }

                    invoice.items.forEachIndexed { idx, item ->
                        HorizontalDivider(color = tableGridBorder, thickness = 0.8.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableValueCell("${idx + 1}", 0.44f, BillDarkText, TextAlign.Center)
                            TableColDivider(tableGridBorder)
                            Column(
                                modifier = Modifier
                                    .weight(2.0f)
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = item.productName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BillNavyText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (business.showItemDescriptionOnInvoice && item.productCode.isNotBlank()) {
                                    Text(
                                        text = item.productCode,
                                        fontSize = 11.sp,
                                        color = BillMutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (showHsn) {
                                TableColDivider(tableGridBorder)
                                TableValueCell(item.productCode.ifBlank { "-" }.take(8), 0.85f, BillDarkText, TextAlign.Center)
                            }
                            TableColDivider(tableGridBorder)
                            TableValueCell("${FormatUtils.formatQty(item.quantity)} ${item.unit}", 0.85f, BillDarkText, TextAlign.Center)
                            TableColDivider(tableGridBorder)
                            TableValueCell(FormatUtils.formatCurrency(item.rate, currency), 0.85f, BillDarkText, TextAlign.Center)
                            if (showDiscCol) {
                                TableColDivider(tableGridBorder)
                                TableValueCell(
                                    text = if (item.discountAmount > 0.0) FormatUtils.formatCurrency(item.discountAmount, currency) else "-",
                                    weight = 0.88f,
                                    color = BillDarkText,
                                    align = TextAlign.Center
                                )
                            }
                            if (showTaxCol) {
                                TableColDivider(tableGridBorder)
                                Column(
                                    modifier = Modifier
                                        .weight(0.88f)
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = FormatUtils.formatCurrency(item.gstAmount, currency),
                                        fontSize = 11.5.sp,
                                        color = BillDarkText,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "(${item.gstPercent.toInt()}%)",
                                        fontSize = 10.5.sp,
                                        color = BillMutedText
                                    )
                                }
                            }
                            TableColDivider(tableGridBorder)
                            TableValueCell(FormatUtils.formatCurrency(item.lineTotal, currency), 1.0f, BillNavyText, TextAlign.End, bold = true)
                        }
                    }
                }

                // Minimum breathing gap below table before middle divider
                Spacer(modifier = Modifier.height(36.dp))
                } // end topColumn

                Column(modifier = Modifier.fillMaxWidth()) {
                // Middle edge-to-edge divider separating upper table section and lower summary half
                HorizontalDivider(color = softGoldBorder, thickness = 1.dp)
                Spacer(Modifier.height(14.dp))

                // 5. SUBTOTAL Strip aligned to numeric columns
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(subtotalStripBg)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.weight(0.44f))
                    Spacer(Modifier.weight(2.0f))
                    if (showHsn) {
                        Text(
                            text = "SUBTOTAL",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillDarkText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.85f)
                        )
                    } else {
                        Text(
                            text = "SUBTOTAL",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillDarkText,
                            textAlign = TextAlign.End,
                            modifier = Modifier.padding(end = 10.dp)
                        )
                    }
                    Text(
                        text = FormatUtils.formatQty(invoice.items.sumOf { it.quantity }),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = BillDarkText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(0.85f)
                    )
                    Spacer(Modifier.weight(0.85f))
                    if (showDiscCol) {
                        Text(
                            text = if (invoice.totalDiscount > 0.0) FormatUtils.formatCurrency(invoice.totalDiscount, currency) else "-",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillDarkText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.88f)
                        )
                    }
                    if (showTaxCol) {
                        Text(
                            text = FormatUtils.formatCurrency(invoice.totalGst, currency),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BillDarkText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.88f)
                        )
                    }
                    Text(
                        text = FormatUtils.formatCurrency(invoice.grandTotal, currency),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = BillNavyText,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.0f).padding(end = 6.dp)
                    )
                }

                // 6. Lower Two-Column Footer on pale warm ivory gradient matching Photo 6
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ivoryFooterBg)
                        .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (invoice.notes.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Notes", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                                Text(
                                    text = invoice.notes,
                                    fontSize = 11.5.sp,
                                    color = BillMutedText,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Terms & Conditions", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                            Text(
                                text = business.defaultInvoiceTerms.ifBlank {
                                    "1. Goods once sold will not be taken back or exchanged.\n2. All disputes are subject to local jurisdiction only"
                                },
                                fontSize = 11.5.sp,
                                color = BillMutedText,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                        }

                        if (business.showBankOnInvoice && (bankAccount != null || business.paymentUpiId.isNotBlank())) {
                            val bankLine = buildList {
                                if (bankAccount != null) {
                                    add(bankAccount.bankName)
                                    if (bankAccount.accountLast4.isNotBlank()) add("A/C ****${bankAccount.accountLast4}")
                                    if (bankAccount.ifsc.isNotBlank()) add(bankAccount.ifsc)
                                }
                                if (business.paymentUpiId.isNotBlank()) add("UPI: ${business.paymentUpiId}")
                            }.joinToString(" • ")
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Bank / Payment QR", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                                Text(bankLine, fontSize = 11.sp, color = BillNavyText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1.05f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val taxable = (invoice.subtotal - invoice.totalDiscount).coerceAtLeast(0.0)
                        BillSummaryLine(
                            label = if (isGst) "Taxable Amount" else "Subtotal",
                            value = FormatUtils.formatCurrency(taxable, currency)
                        )
                        if (invoice.totalDiscount > 0.0) {
                            BillSummaryLine("Discount", "-${FormatUtils.formatCurrency(invoice.totalDiscount, currency)}")
                        }
                        if (isGst) {
                            if (invoice.isInterState) {
                                BillSummaryLine("IGST", FormatUtils.formatCurrency(invoice.totalGst, currency))
                            } else {
                                val half = invoice.totalGst / 2.0
                                BillSummaryLine("CGST", FormatUtils.formatCurrency(half, currency))
                                BillSummaryLine("SGST", FormatUtils.formatCurrency(half, currency))
                            }
                        }

                        HorizontalDivider(color = softGoldBorder, thickness = 1.dp, modifier = Modifier.padding(vertical = 2.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Amount", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                            Text(
                                text = FormatUtils.formatCurrency(invoice.grandTotal, currency),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = BillNavyText
                            )
                        }
                        HorizontalDivider(color = softGoldBorder, thickness = 1.dp, modifier = Modifier.padding(vertical = 2.dp))

                        BillSummaryLine("Received Amount", FormatUtils.formatCurrency(invoice.paidAmount, currency))
                        HorizontalDivider(color = softGoldBorder.copy(alpha = 0.55f), thickness = 0.8.dp)
                        if (invoice.remainingAmount > 0.0) {
                            BillSummaryLine("Balance Due", FormatUtils.formatCurrency(invoice.remainingAmount, currency), bold = true)
                        }

                        Spacer(Modifier.height(6.dp))
                        Text("Total Amount (in words)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BillNavyText)
                        Text(
                            text = FormatUtils.numberToIndianWords(invoice.grandTotal, currency),
                            fontSize = 11.5.sp,
                            color = BillMutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 15.sp
                        )

                        if (business.showSignatureOnInvoice) {
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, frameGold.copy(alpha = 0.85f)),
                                color = Color.White,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (sigBitmap != null) {
                                        Image(
                                            bitmap = sigBitmap,
                                            contentDescription = "Signature",
                                            modifier = Modifier
                                                .height(42.dp)
                                                .fillMaxWidth(),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Text(
                                            text = business.signatureText.ifBlank { displayName.take(14) },
                                            fontSize = 22.sp,
                                            fontStyle = FontStyle.Italic,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            color = BillDarkText,
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Signature",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BillNavyText
                                    )
                                    Text(
                                        text = displayName,
                                        fontSize = 11.5.sp,
                                        color = BillMutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                } // end bottomColumn
            }

            // Ornamental 4-corner scrollwork drawn over the gold frame edges
            CornerOrnamentOverlay(
                accent = frameGold,
                sizeDp = 50f,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
private fun RowScope.TableHeaderCell(
    text: String,
    weight: Float,
    align: TextAlign
) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = BillNavyText,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier
            .weight(weight)
            .padding(horizontal = 6.dp)
    )
}

@Composable
private fun RowScope.TableValueCell(
    text: String,
    weight: Float,
    color: Color,
    align: TextAlign,
    bold: Boolean = false
) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        textAlign = align,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .weight(weight)
            .padding(horizontal = 6.dp, vertical = 10.dp)
    )
}

@Composable
private fun TableColDivider(color: Color) {
    VerticalDivider(color = color, thickness = 0.8.dp, modifier = Modifier.fillMaxHeight())
}

@Composable
private fun BillSummaryLine(
    label: String,
    value: String,
    bold: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (bold) BillNavyText else BillMutedText,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = BillDarkText,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun CornerOrnamentOverlay(
    accent: Color,
    sizeDp: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 2.1f)
        val fineStroke = Stroke(width = 1.4f)
        val arm = sizeDp.dp.toPx()

        fun drawCorner(x: Float, y: Float, dx: Float, dy: Float) {
            val primary = Path().apply {
                moveTo(x + dx * 4f, y + dy * arm)
                cubicTo(
                    x + dx * 4f, y + dy * (arm * 0.34f),
                    x + dx * (arm * 0.34f), y + dy * 4f,
                    x + dx * arm, y + dy * 4f
                )
                moveTo(x + dx * (arm * 0.16f), y + dy * (arm * 0.78f))
                quadraticTo(
                    x + dx * (arm * 0.16f), y + dy * (arm * 0.16f),
                    x + dx * (arm * 0.78f), y + dy * (arm * 0.16f)
                )
            }
            val innerScroll = Path().apply {
                moveTo(x + dx * (arm * 0.32f), y + dy * (arm * 0.56f))
                cubicTo(
                    x + dx * (arm * 0.24f), y + dy * (arm * 0.30f),
                    x + dx * (arm * 0.30f), y + dy * (arm * 0.24f),
                    x + dx * (arm * 0.56f), y + dy * (arm * 0.32f)
                )
            }
            drawPath(primary, color = accent.copy(alpha = 0.85f), style = stroke)
            drawPath(innerScroll, color = accent.copy(alpha = 0.75f), style = fineStroke)
            drawCircle(
                color = accent.copy(alpha = 0.88f),
                radius = 3.0f,
                center = Offset(x + dx * (arm * 0.33f), y + dy * (arm * 0.33f))
            )
            drawCircle(
                color = accent.copy(alpha = 0.78f),
                radius = 2.0f,
                center = Offset(x + dx * (arm * 0.54f), y + dy * (arm * 0.18f))
            )
            drawCircle(
                color = accent.copy(alpha = 0.78f),
                radius = 2.0f,
                center = Offset(x + dx * (arm * 0.18f), y + dy * (arm * 0.54f))
            )
        }

        drawCorner(0f, 0f, 1f, 1f)
        drawCorner(size.width, 0f, -1f, 1f)
        drawCorner(0f, size.height, 1f, -1f)
        drawCorner(size.width, size.height, -1f, -1f)
    }
}
