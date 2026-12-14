package com.example.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.Business
import com.example.data.model.DashboardSummary
import com.example.data.model.Invoice
import com.example.data.model.InvoiceType
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.domain.AccountingCalculator
import com.example.ui.i18n.stringsFor
import com.example.ui.profile.BusinessLogoImage
import com.example.ui.theme.MdAmber
import com.example.ui.theme.MdAmberBg
import com.example.ui.theme.MdCoolMistBg
import com.example.ui.theme.MdCrimson
import com.example.ui.theme.MdCrimsonBg
import com.example.ui.theme.MdCyan
import com.example.ui.theme.MdDeepHeroNavy
import com.example.ui.theme.MdEmerald
import com.example.ui.theme.MdEmeraldBg
import com.example.ui.theme.MdGold
import com.example.ui.theme.MdGoldSoft
import com.example.ui.theme.MdHeroBlueMid
import com.example.ui.theme.MdIndigo
import com.example.ui.theme.MdNavy
import com.example.ui.theme.MdNavyDark
import com.example.ui.theme.MdOrange
import com.example.ui.theme.MdRoyalBlue
import com.example.ui.theme.MdTileBg
import com.example.ui.theme.MdTileBorder
import com.example.ui.theme.MdViolet
import com.example.utils.FormatUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ShortcutTarget {
    TOTAL_SALE,
    TOTAL_PURCHASE,
    DEBITOR,
    CREDITOR,
    TOTAL_EXPENSE,
    STOCK,
    STOCK_VALUE,
    THIS_WEEK_SALE,
    TOTAL_BALANCE,
    CASH_BALANCE,
    BANK_BALANCE,
    PROFIT
}

enum class TxFilter { ALL, SALES, PURCHASE, PAYMENT, RECEIPT, EXPENSE, STOCK }
enum class DateRangeFilter { ALL, TODAY, WEEK, MONTH }

data class ShortcutTileData(
    val target: ShortcutTarget,
    val title: String,
    val valueText: String,
    val icon: ImageVector,
    val iconTint: Color,
    val accentTint: Color,
    val testTag: String,
    val badge: String? = null
)

private data class DailySaleBar(
    val label: String,
    val amount: Double,
    val isToday: Boolean
)

@Composable
fun DashboardScreen(
    language: AppLanguage,
    activeBusiness: Business?,
    allBusinesses: List<Business>,
    summary: DashboardSummary,
    transactions: List<TransactionRecord>,
    invoices: List<Invoice> = emptyList(),
    onToggleLanguage: () -> Unit,
    onSwitchBusiness: (String) -> Unit,
    onAddNewBusiness: () -> Unit,
    onBackupExport: () -> Unit,
    onBackupRestore: () -> Unit,
    onLogout: () -> Unit,
    onShortcutClick: (ShortcutTarget) -> Unit,
    onCreateSaleBill: () -> Unit,
    onCreatePurchaseBill: () -> Unit,
    onOpenAiScanner: () -> Unit,
    onAddPayment: () -> Unit,
    onAddReceipt: () -> Unit,
    onAddExpense: () -> Unit,
    onTransactionClick: (TransactionRecord) -> Unit,
    onOpenTransactions: () -> Unit = {},
    onOpenBusinessProfile: () -> Unit = {},
    onOpenVaultSecurity: () -> Unit = {}
) {
    val strings = stringsFor(language)
    var fabExpanded by remember { mutableStateOf(false) }
    var bizMenuExpanded by remember { mutableStateOf(false) }
    var settingsMenuExpanded by remember { mutableStateOf(false) }

    val formattedToday = remember(language) {
        val locale = if (language == AppLanguage.HI) Locale.forLanguageTag("hi-IN") else Locale.ENGLISH
        SimpleDateFormat("EEEE, dd MMMM", locale).format(Date())
    }

    val (todaySaleAmount, dailyBars) = remember(invoices) {
        val now = System.currentTimeMillis()
        val todayStart = AccountingCalculator.startOfDayMillis(now)
        val activeSales = invoices.filter {
            it.status == "ACTIVE" && it.invoiceType == InvoiceType.SALE.value
        }
        val todayTotal = AccountingCalculator.round2(
            activeSales.filter { it.invoiceDateEpoch >= todayStart }.sumOf { it.grandTotal }
        )

        val cal = Calendar.getInstance().apply { timeInMillis = todayStart }
        val dayFmt = SimpleDateFormat("EEE", Locale.ENGLISH)
        val bars = (4 downTo 0).map { daysAgo ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val dayStart = c.timeInMillis
            val dayEnd = dayStart + 86_400_000L
            val sum = activeSales
                .filter { it.invoiceDateEpoch in dayStart until dayEnd }
                .sumOf { it.grandTotal }
            DailySaleBar(
                label = dayFmt.format(Date(dayStart)),
                amount = sum,
                isToday = daysAgo == 0
            )
        }
        todayTotal to bars
    }

    val shortcuts = remember(summary, strings) {
        listOf(
            ShortcutTileData(
                ShortcutTarget.TOTAL_SALE, strings.kpiTotalSale, FormatUtils.formatInr(summary.totalSale),
                Icons.AutoMirrored.Filled.ShowChart, MdEmerald, MdEmerald, "shortcut_total_sale"
            ),
            ShortcutTileData(
                ShortcutTarget.TOTAL_PURCHASE, strings.kpiTotalPurchase, FormatUtils.formatInr(summary.totalPurchase),
                Icons.Outlined.ShoppingCart, MdRoyalBlue, MdRoyalBlue, "shortcut_total_purchase"
            ),
            ShortcutTileData(
                ShortcutTarget.DEBITOR, strings.kpiDebitor, FormatUtils.formatInr(summary.totalDebitor),
                Icons.Outlined.PersonOutline, MdIndigo, MdIndigo, "shortcut_debitor"
            ),
            ShortcutTileData(
                ShortcutTarget.CREDITOR, strings.kpiCreditor, FormatUtils.formatInr(summary.totalCreditor),
                Icons.Outlined.Groups, MdOrange, MdOrange, "shortcut_creditor"
            ),
            ShortcutTileData(
                ShortcutTarget.TOTAL_EXPENSE, strings.kpiTotalExpense, FormatUtils.formatInr(summary.totalExpense),
                Icons.Outlined.AccountBalanceWallet, MdCrimson, MdCrimson, "shortcut_total_expense"
            ),
            ShortcutTileData(
                ShortcutTarget.STOCK, strings.kpiStock,
                "${FormatUtils.formatQty(summary.totalStockCount)} ${if (language == AppLanguage.HI) "आइटम" else "Items"}",
                Icons.Outlined.Inventory2, MdCyan, MdCyan, "shortcut_stock",
                badge = if (summary.lowStockCount + summary.outOfStockCount > 0) "${summary.lowStockCount + summary.outOfStockCount}!" else null
            ),
            ShortcutTileData(
                ShortcutTarget.STOCK_VALUE, strings.kpiStockValue, FormatUtils.formatInr(summary.stockValue),
                Icons.Outlined.Widgets, MdViolet, MdViolet, "shortcut_stock_value"
            ),
            ShortcutTileData(
                ShortcutTarget.THIS_WEEK_SALE, strings.kpiThisWeekSale, FormatUtils.formatInr(summary.thisWeekSale),
                Icons.Outlined.EmojiEvents, MdAmber, MdAmber, "shortcut_week_sale"
            ),
            ShortcutTileData(
                ShortcutTarget.TOTAL_BALANCE, strings.kpiTotalBalance, FormatUtils.formatInr(summary.totalBalance),
                Icons.Outlined.Balance, MdHeroBlueMid, MdHeroBlueMid, "shortcut_total_balance"
            ),
            ShortcutTileData(
                ShortcutTarget.CASH_BALANCE, strings.kpiCashBalance, FormatUtils.formatInr(summary.cashBalance),
                Icons.Outlined.Payments, MdEmerald, MdEmerald, "shortcut_cash_balance"
            ),
            ShortcutTileData(
                ShortcutTarget.BANK_BALANCE, strings.kpiBankBalance, FormatUtils.formatInr(summary.bankBalance),
                Icons.Outlined.AccountBalance, MdCyan, MdCyan, "shortcut_bank_balance"
            ),
            ShortcutTileData(
                ShortcutTarget.PROFIT, strings.kpiProfit, FormatUtils.formatInr(summary.netProfit),
                Icons.AutoMirrored.Filled.TrendingUp,
                if (summary.netProfit >= 0) MdEmerald else MdCrimson,
                if (summary.netProfit >= 0) MdEmerald else MdCrimson,
                "shortcut_profit"
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MdCoolMistBg)
            .statusBarsPadding()
    ) {
        val shortcutColumns = if (maxWidth >= 700.dp) 3 else 2
        val shortcutRows = remember(shortcuts, shortcutColumns) { shortcuts.chunked(shortcutColumns) }

        // Vibrant bottom gold-and-royal-blue flowing wave accent
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .align(Alignment.BottomCenter)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val goldRibbon = Path().apply {
                        moveTo(0f, h * 0.72f)
                        cubicTo(w * 0.35f, h * 0.92f, w * 0.72f, h * 0.30f, w, h * 0.14f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    val navyWave = Path().apply {
                        moveTo(0f, h * 0.84f)
                        cubicTo(w * 0.38f, h * 0.98f, w * 0.75f, h * 0.42f, w, h * 0.24f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    onDrawBehind {
                        drawPath(goldRibbon, color = MdGold.copy(alpha = 0.82f))
                        drawPath(
                            navyWave,
                            brush = Brush.horizontalGradient(listOf(MdDeepHeroNavy, MdRoyalBlue))
                        )
                    }
                }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Clean Top Header (MD Logo | Namaste, Business Name + Date | Settings Gear)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenBusinessProfile() }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("dashboard_business_logo")
                        ) {
                            BusinessLogoImage(
                                business = activeBusiness,
                                contentDescription = "MD Business Manager Logo",
                                modifier = Modifier
                                    .width(52.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Text(
                                text = "Business Manager",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MdDeepHeroNavy,
                                maxLines = 1
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.5.dp)
                                .height(38.dp)
                                .background(MdGold.copy(alpha = 0.7f))
                        )

                        Spacer(Modifier.width(12.dp))

                        Box(modifier = Modifier.weight(1f)) {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { bizMenuExpanded = true }
                                    .padding(vertical = 2.dp, horizontal = 4.dp)
                            ) {
                                val greeting = if (language == AppLanguage.HI) "नमस्ते" else "Namaste"
                                Text(
                                    text = "$greeting, ${activeBusiness?.name ?: strings.appTitle}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MdDeepHeroNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MdNavy
                                    )
                                    Text(
                                        text = formattedToday,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MdNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            DropdownMenu(expanded = bizMenuExpanded, onDismissRequest = { bizMenuExpanded = false }) {
                                allBusinesses.forEach { biz ->
                                    DropdownMenuItem(
                                        text = { Text(biz.name) },
                                        leadingIcon = { Icon(Icons.Default.Business, contentDescription = null) },
                                        onClick = {
                                            bizMenuExpanded = false
                                            onSwitchBusiness(biz.id)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (language == AppLanguage.HI) "+ नया बिजनेस जोड़ें" else "+ Add New Business") },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    onClick = {
                                        bizMenuExpanded = false
                                        onAddNewBusiness()
                                    }
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { settingsMenuExpanded = true },
                                modifier = Modifier.testTag("top_settings_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = "Settings & Options",
                                    tint = MdDeepHeroNavy,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            DropdownMenu(expanded = settingsMenuExpanded, onDismissRequest = { settingsMenuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text(strings.aiScanBill) },
                                    leadingIcon = { Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = MdRoyalBlue) },
                                    onClick = {
                                        settingsMenuExpanded = false
                                        onOpenAiScanner()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (language == AppLanguage.HI) "Switch to English (EN)" else "हिंदी में बदलें (HI)") },
                                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                                    onClick = {
                                        settingsMenuExpanded = false
                                        onToggleLanguage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (language == AppLanguage.HI) "बैकअप एक्सपोर्ट (JSON)" else "Export Business Backup") },
                                    leadingIcon = { Icon(Icons.Default.Backup, contentDescription = null) },
                                    onClick = {
                                        settingsMenuExpanded = false
                                        onBackupExport()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (language == AppLanguage.HI) "बैकअप रिस्टोर" else "Restore Business Backup") },
                                    leadingIcon = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
                                    onClick = {
                                        settingsMenuExpanded = false
                                        onBackupRestore()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.vaultSecurity) },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = MdEmerald) },
                                    onClick = {
                                        settingsMenuExpanded = false
                                        onOpenVaultSecurity()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.logout, color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        settingsMenuExpanded = false
                                        onLogout()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Flowing Deep-Navy & Gold Wave Hero Card (Today's Sale + This Week + 5-Day Bar Chart)
            item {
                HeroSalesWaveCard(
                    todaySaleLabel = strings.todaySaleLabel,
                    thisWeekLabel = strings.thisWeekLabel,
                    todaySaleAmount = todaySaleAmount,
                    thisWeekAmount = summary.thisWeekSale,
                    bars = dailyBars,
                    onClick = { onShortcutClick(ShortcutTarget.THIS_WEEK_SALE) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            // 3. 12 Dashboard Shortcuts in 2-Column (or 3-Column on Tablets) Grid
            items(shortcutRows) { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { tile ->
                        ShortcutTileCard(
                            tile = tile,
                            modifier = Modifier.weight(1f),
                            onClick = { onShortcutClick(tile.target) }
                        )
                    }
                    repeat(shortcutColumns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            // 4. "Grow Your Business with MD Business Manager" Banner Card
            item {
                Surface(
                    onClick = onOpenAiScanner,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .testTag("grow_business_banner"),
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MdGold.copy(alpha = 0.35f)),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFFFFFBEB), Color.White, Color(0xFFEFF6FF))
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MdGoldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = MdAmber,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (language == AppLanguage.HI) "अपना बिजनेस बढ़ाएं" else "Grow Your Business",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                ),
                                color = MdDeepHeroNavy
                            )
                            Text(
                                text = if (language == AppLanguage.HI) "MD Business Manager & AI स्कैनर के साथ" else "with MD Business Manager",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = FontStyle.Italic
                                ),
                                color = MdRoyalBlue
                            )
                        }
                        Surface(
                            color = MdRoyalBlue,
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.DocumentScanner,
                                    contentDescription = strings.aiScanBill,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Quick Link to Full Transactions Ledger
            if (transactions.isNotEmpty()) {
                item {
                    Surface(
                        onClick = onOpenTransactions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MdTileBg,
                        border = BorderStroke(1.dp, MdTileBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = MdRoyalBlue
                                )
                                Column {
                                    Text(
                                        text = "${strings.transactionsTitle} (${transactions.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MdDeepHeroNavy
                                    )
                                    val latest = transactions.first()
                                    Text(
                                        text = "${latest.partyName.ifBlank { latest.category }} • ${FormatUtils.formatInr(latest.amount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = if (language == AppLanguage.HI) "सभी देखें →" else "View All →",
                                style = MaterialTheme.typography.labelLarge,
                                color = MdRoyalBlue
                            )
                        }
                    }
                }
            }
        }

        // Expandable "+ Create" Pill FAB
        CreateActionFab(
            expanded = fabExpanded,
            createLabel = strings.createLabel,
            strings = strings,
            onToggle = { fabExpanded = !fabExpanded },
            onCreateSaleBill = { fabExpanded = false; onCreateSaleBill() },
            onCreatePurchaseBill = { fabExpanded = false; onCreatePurchaseBill() },
            onAddReceipt = { fabExpanded = false; onAddReceipt() },
            onAddPayment = { fabExpanded = false; onAddPayment() },
            onAddExpense = { fabExpanded = false; onAddExpense() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp)
        )
    }
}

@Composable
private fun HeroSalesWaveCard(
    todaySaleLabel: String,
    thisWeekLabel: String,
    todaySaleAmount: Double,
    thisWeekAmount: Double,
    bars: List<DailySaleBar>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        shadowElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val goldArc = Path().apply {
                        moveTo(0f, h * 0.10f)
                        cubicTo(w * 0.25f, -h * 0.04f, w * 0.65f, h * 0.14f, w, 0f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    val navyBrush = Brush.linearGradient(
                        colors = listOf(Color(0xFF0A2463), Color(0xFF1D4ED8), Color(0xFF0284C7)),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )
                    onDrawBehind {
                        drawRoundRect(
                            color = MdGold,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx(), 22.dp.toPx())
                        )
                        drawPath(goldArc, brush = navyBrush)
                    }
                }
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.15f)) {
                    Text(
                        text = todaySaleLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = FormatUtils.formatInr(todaySaleAmount),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$thisWeekLabel ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = FormatUtils.formatInr(thisWeekAmount),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFFCD34D),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .width(1.dp)
                        .height(84.dp)
                        .background(Color.White.copy(alpha = 0.28f))
                )

                // Live 5-Day Sales Mini Bar Chart
                val maxVal = remember(bars) { bars.maxOfOrNull { it.amount }?.takeIf { it > 0.0 } ?: 1.0 }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.Bottom
                ) {
                    bars.forEachIndexed { idx, bar ->
                        val ratio = if (bars.all { it.amount == 0.0 }) {
                            // Clean balanced baseline silhouette when no sales recorded yet
                            0.35f + (idx * 0.12f)
                        } else {
                            (bar.amount / maxVal).toFloat().coerceIn(0.18f, 1f)
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height((64f * ratio).dp)
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                    .background(
                                        if (bar.isToday) {
                                            Brush.verticalGradient(listOf(Color(0xFFFBBF24), Color(0xFFF59E0B)))
                                        } else {
                                            Brush.verticalGradient(listOf(Color(0xFF7DD3FC), Color(0xFF38BDF8)))
                                        }
                                    )
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = bar.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (bar.isToday) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (bar.isToday) Color(0xFFFCD34D) else Color.White.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutTileCard(
    tile: ShortcutTileData,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(74.dp)
            .testTag(tile.testTag),
        shape = RoundedCornerShape(14.dp),
        color = MdTileBg,
        border = BorderStroke(1.dp, tile.accentTint.copy(alpha = 0.22f)),
        shadowElevation = 1.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tile.accentTint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = tile.title,
                    tint = tile.iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tile.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MdNavyDark.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (tile.badge != null) {
                        Surface(color = MdCrimsonBg, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = tile.badge,
                                color = MdCrimson,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tile.valueText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    color = if (tile.target == ShortcutTarget.PROFIT && tile.valueText.startsWith("-")) MdCrimson else MdDeepHeroNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TransactionsScreen(
    language: AppLanguage,
    transactions: List<TransactionRecord>,
    onCreateSaleBill: () -> Unit,
    onCreatePurchaseBill: () -> Unit,
    onOpenAiScanner: () -> Unit,
    onAddPayment: () -> Unit,
    onAddReceipt: () -> Unit,
    onAddExpense: () -> Unit,
    onTransactionClick: (TransactionRecord) -> Unit
) {
    val strings = stringsFor(language)
    var searchQuery by remember { mutableStateOf("") }
    var txFilter by remember { mutableStateOf(TxFilter.ALL) }
    var dateRange by remember { mutableStateOf(DateRangeFilter.ALL) }
    var fabExpanded by remember { mutableStateOf(false) }

    val filteredTransactions = remember(transactions, searchQuery, txFilter, dateRange) {
        val now = System.currentTimeMillis()
        val minEpoch = when (dateRange) {
            DateRangeFilter.ALL -> 0L
            DateRangeFilter.TODAY -> AccountingCalculator.startOfDayMillis(now)
            DateRangeFilter.WEEK -> AccountingCalculator.startOfWeekMillis(now)
            DateRangeFilter.MONTH -> AccountingCalculator.startOfMonthMillis(now)
        }
        transactions.filter { tx ->
            val matchesDate = tx.txDateEpoch >= minEpoch
            val matchesType = when (txFilter) {
                TxFilter.ALL -> true
                TxFilter.SALES -> tx.txType == TransactionType.SALE.value
                TxFilter.PURCHASE -> tx.txType == TransactionType.PURCHASE.value
                TxFilter.PAYMENT -> tx.txType == TransactionType.PAYMENT.value
                TxFilter.RECEIPT -> tx.txType == TransactionType.RECEIPT.value
                TxFilter.EXPENSE -> tx.txType == TransactionType.EXPENSE.value
                TxFilter.STOCK -> tx.txType == TransactionType.SALE.value || tx.txType == TransactionType.PURCHASE.value || tx.txType == TransactionType.REVERSAL.value
            }
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                tx.partyName.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.category.lowercase().contains(q) ||
                tx.txType.lowercase().contains(q)
            matchesDate && matchesType && matchesSearch
        }
    }

    val groupedByDate = remember(filteredTransactions) {
        filteredTransactions.groupBy { FormatUtils.formatDate(it.txDateEpoch) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.transactionsTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MdDeepHeroNavy
                    )
                    Surface(color = MdTileBg, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "${filteredTransactions.size} entries",
                            style = MaterialTheme.typography.labelMedium,
                            color = MdNavy,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchTransactions) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tx_search_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        TxFilter.ALL to strings.filterAll,
                        TxFilter.SALES to strings.filterSales,
                        TxFilter.PURCHASE to strings.filterPurchase,
                        TxFilter.PAYMENT to strings.filterPayment,
                        TxFilter.RECEIPT to strings.filterReceipt,
                        TxFilter.EXPENSE to strings.filterExpense,
                        TxFilter.STOCK to strings.filterStock
                    ).forEach { (filter, label) ->
                        FilterChip(
                            selected = txFilter == filter,
                            onClick = { txFilter = filter },
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        DateRangeFilter.ALL to (if (language == AppLanguage.HI) "सभी तिथियाँ" else "All Dates"),
                        DateRangeFilter.TODAY to (if (language == AppLanguage.HI) "आज" else "Today"),
                        DateRangeFilter.WEEK to (if (language == AppLanguage.HI) "यह सप्ताह" else "This Week"),
                        DateRangeFilter.MONTH to (if (language == AppLanguage.HI) "यह माह" else "This Month")
                    ).forEach { (range, label) ->
                        FilterChip(
                            selected = dateRange == range,
                            onClick = { dateRange = range },
                            label = { Text(label, style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }
            }

            if (groupedByDate.isEmpty()) {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (language == AppLanguage.HI) "अभी कोई लेन-देन नहीं है। नया बिल बनाने के लिए + दबाएं।" else "No transactions match this filter. Tap + Create below to add an entry.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                groupedByDate.forEach { (dateHeader, dayTxs) ->
                    item(key = "hdr_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                        )
                    }
                    items(dayTxs, key = { it.id }) { tx ->
                        TransactionCardItem(tx = tx, onClick = { onTransactionClick(tx) })
                    }
                }
            }
        }

        CreateActionFab(
            expanded = fabExpanded,
            createLabel = strings.createLabel,
            strings = strings,
            onToggle = { fabExpanded = !fabExpanded },
            onCreateSaleBill = { fabExpanded = false; onCreateSaleBill() },
            onCreatePurchaseBill = { fabExpanded = false; onCreatePurchaseBill() },
            onAddReceipt = { fabExpanded = false; onAddReceipt() },
            onAddPayment = { fabExpanded = false; onAddPayment() },
            onAddExpense = { fabExpanded = false; onAddExpense() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp)
        )
    }
}

@Composable
fun MoreMenuScreen(
    language: AppLanguage,
    activeBusiness: Business?,
    allBusinesses: List<Business>,
    onToggleLanguage: () -> Unit,
    onSwitchBusiness: (String) -> Unit,
    onAddNewBusiness: () -> Unit,
    onOpenStock: () -> Unit,
    onOpenAiScanner: () -> Unit,
    onOpenCashBank: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenSalesList: () -> Unit,
    onOpenPurchaseList: () -> Unit,
    onOpenReports: () -> Unit = {},
    onOpenBusinessProfile: () -> Unit = {},
    onOpenInvoiceSettings: () -> Unit = {},
    onOpenVaultSecurity: () -> Unit = {},
    onBackupExport: () -> Unit,
    onBackupRestore: () -> Unit,
    onLogout: () -> Unit
) {
    val strings = stringsFor(language)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BusinessLogoImage(
                        business = activeBusiness,
                        contentDescription = "Business Photo",
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenBusinessProfile() }
                            .testTag("more_business_logo")
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenBusinessProfile() }
                    ) {
                        Text(activeBusiness?.name ?: strings.appTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            activeBusiness?.businessType ?: "Business Management",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (language == AppLanguage.HI) "प्रोफाइल एडिट करने के लिए फोटो पर टैप करें" else "Tap photo to edit business profile",
                            style = MaterialTheme.typography.labelSmall,
                            color = MdRoyalBlue
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = if (language == AppLanguage.HI) "प्रबंधन टूल्स" else "Business Tools",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            MoreActionRow(strings.aiScanBill, Icons.Default.DocumentScanner, MdViolet, onOpenAiScanner)
        }
        item {
            MoreActionRow(strings.stockManagement, Icons.Default.Inventory2, MdCyan, onOpenStock)
        }
        item {
            MoreActionRow(strings.kpiTotalSale, Icons.Default.PointOfSale, MdEmerald, onOpenSalesList)
        }
        item {
            MoreActionRow(strings.kpiTotalPurchase, Icons.Default.ShoppingBag, MdRoyalBlue, onOpenPurchaseList)
        }
        item {
            MoreActionRow(strings.cashAndBank, Icons.Default.AccountBalance, MdIndigo, onOpenCashBank)
        }
        item {
            MoreActionRow(strings.kpiTotalExpense, Icons.Default.Payments, MdAmber, onOpenExpenses)
        }
        item {
            MoreActionRow("${strings.navReports} (${strings.profitAndLoss})", Icons.Default.Assessment, MdEmerald, onOpenReports)
        }
        item {
            MoreActionRow(
                title = strings.invoiceSettings,
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                tint = MdRoyalBlue,
                onClick = onOpenInvoiceSettings,
                testTag = "more_invoice_settings"
            )
        }
        item {
            MoreActionRow(
                title = strings.vaultSecurity,
                icon = Icons.Default.Security,
                tint = MdEmerald,
                onClick = onOpenVaultSecurity,
                testTag = "more_vault_security"
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (language == AppLanguage.HI) "बिजनेस और बैकअप" else "Business, Language & Backup",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (allBusinesses.size > 1) {
            items(allBusinesses, key = { it.id }) { biz ->
                val isCurrent = biz.id == activeBusiness?.id
                MoreActionRow(
                    title = "${biz.name}${if (isCurrent) " (Active)" else ""}",
                    icon = Icons.Default.Business,
                    tint = if (isCurrent) MdEmerald else MdRoyalBlue,
                    onClick = { onSwitchBusiness(biz.id) }
                )
            }
        }

        item {
            MoreActionRow(
                title = if (language == AppLanguage.HI) "+ नया बिजनेस जोड़ें" else "+ Add New Business",
                icon = Icons.Default.Add,
                tint = MdRoyalBlue,
                onClick = onAddNewBusiness
            )
        }
        item {
            MoreActionRow(
                title = if (language == AppLanguage.HI) "भाषा बदलें (EN / हिंदी)" else "Switch Language (EN / हिंदी)",
                icon = Icons.Default.Translate,
                tint = MdIndigo,
                onClick = onToggleLanguage
            )
        }
        item {
            MoreActionRow(
                title = if (language == AppLanguage.HI) "बैकअप एक्सपोर्ट (JSON)" else "Export Business Backup (JSON)",
                icon = Icons.Default.Backup,
                tint = MdEmerald,
                onClick = onBackupExport
            )
        }
        item {
            MoreActionRow(
                title = if (language == AppLanguage.HI) "बैकअप रिस्टोर (JSON)" else "Restore Business Backup (JSON)",
                icon = Icons.Default.CloudDownload,
                tint = MdCyan,
                onClick = onBackupRestore
            )
        }
        item {
            MoreActionRow(
                title = strings.logout,
                icon = Icons.Default.Lock,
                tint = MdCrimson,
                onClick = onLogout
            )
        }
    }
}

@Composable
private fun MoreActionRow(
    title: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MdTileBg,
        border = BorderStroke(1.dp, MdTileBorder),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MdDeepHeroNavy,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CreateActionFab(
    expanded: Boolean,
    createLabel: String,
    strings: com.example.ui.i18n.AppStrings,
    onToggle: () -> Unit,
    onCreateSaleBill: () -> Unit,
    onCreatePurchaseBill: () -> Unit,
    onAddReceipt: () -> Unit,
    onAddPayment: () -> Unit,
    onAddExpense: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FabMenuOption(strings.createSaleBill, Icons.Default.PointOfSale, MdEmerald, "fab_create_sale", onCreateSaleBill)
                FabMenuOption(strings.createPurchaseBill, Icons.Default.ShoppingBag, MdRoyalBlue, "fab_create_purchase", onCreatePurchaseBill)
                FabMenuOption(strings.addReceipt, Icons.Default.ArrowDownward, MdCyan, "fab_add_receipt", onAddReceipt)
                FabMenuOption(strings.addPayment, Icons.Default.ArrowUpward, MdCrimson, "fab_add_payment", onAddPayment)
                FabMenuOption(strings.addExpense, Icons.Default.Payments, MdAmber, "fab_add_expense", onAddExpense)
            }
        }

        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(28.dp),
            color = MdRoyalBlue,
            contentColor = Color.White,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MdGold.copy(alpha = 0.65f)),
            modifier = Modifier
                .height(48.dp)
                .testTag("dashboard_fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    if (expanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = "New Transaction",
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (expanded) "Close" else createLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun FabMenuOption(
    label: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 3.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = tint,
            contentColor = Color.White,
            modifier = Modifier.testTag(tag)
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

@Composable
fun TransactionCardItem(tx: TransactionRecord, onClick: () -> Unit) {
    val (color, bg, isCreditIn) = when (TransactionType.fromValue(tx.txType)) {
        TransactionType.SALE, TransactionType.RECEIPT, TransactionType.CASH_IN, TransactionType.BANK_DEPOSIT ->
            Triple(MdEmerald, MdEmeraldBg, true)
        TransactionType.PURCHASE, TransactionType.PAYMENT, TransactionType.EXPENSE, TransactionType.CASH_OUT, TransactionType.BANK_WITHDRAWAL ->
            Triple(MdCrimson, MdCrimsonBg, false)
        TransactionType.REVERSAL ->
            Triple(MdAmber, MdAmberBg, false)
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tx.txType.take(2),
                    style = MaterialTheme.typography.labelLarge,
                    color = color
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.partyName.ifBlank { tx.category },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tx.txType} • ${tx.paymentMode}" + if (tx.note.isNotBlank()) " • ${tx.note}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = (if (isCreditIn) "+" else "-") + FormatUtils.formatInr(tx.amount),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}
