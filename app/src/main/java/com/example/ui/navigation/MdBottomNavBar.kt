package com.example.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ROUTE_DASHBOARD
import com.example.ROUTE_PARTIES_CUSTOMERS
import com.example.ROUTE_PARTIES_SUPPLIERS
import com.example.ROUTE_REPORTS_PL
import com.example.ROUTE_STOCK
import com.example.ROUTE_TRANSACTIONS

private val NavIndigoHome = Color(0xFF4F46E5)
private val NavBlueContacts = Color(0xFF1D63FF)
private val NavOrangeStock = Color(0xFFEA580C)
private val NavCyanTx = Color(0xFF0891B2)
private val NavEmeraldReports = Color(0xFF059669)
private val NavSlateMore = Color(0xFF475569)
private val NavDividerGray = Color(0xFFE2E8F0)
private val NavLabelInactive = Color(0xFF64748B)

data class MdNavItem(
    val route: String,
    val label: String,
    val testTag: String
)

fun navAccentColorForRoute(route: String): Color = when (route) {
    ROUTE_DASHBOARD -> NavIndigoHome
    ROUTE_TRANSACTIONS -> NavCyanTx
    ROUTE_STOCK -> NavOrangeStock
    ROUTE_PARTIES_CUSTOMERS, ROUTE_PARTIES_SUPPLIERS -> NavBlueContacts
    ROUTE_REPORTS_PL -> NavEmeraldReports
    else -> NavSlateMore
}

private fun navIconForRoute(route: String, selected: Boolean): ImageVector = when (route) {
    ROUTE_DASHBOARD -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    ROUTE_TRANSACTIONS -> if (selected) Icons.Rounded.Payments else Icons.Outlined.Payments
    ROUTE_STOCK -> if (selected) Icons.Rounded.Inventory2 else Icons.Outlined.Inventory2
    ROUTE_PARTIES_CUSTOMERS, ROUTE_PARTIES_SUPPLIERS -> if (selected) Icons.Rounded.People else Icons.Outlined.People
    ROUTE_REPORTS_PL -> if (selected) Icons.Rounded.Assessment else Icons.Outlined.Assessment
    else -> if (selected) Icons.Rounded.GridView else Icons.Outlined.GridView
}

@Composable
fun MdBottomNavigationBar(
    items: List<MdNavItem>,
    currentRoute: String,
    onSelect: (String) -> Unit
) {
    Surface(
        color = Color.White,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = NavDividerGray, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val selected = currentRoute == item.route ||
                        (item.route == ROUTE_PARTIES_CUSTOMERS && currentRoute == ROUTE_PARTIES_SUPPLIERS)
                    val accent = navAccentColorForRoute(item.route)
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.13f) else Color.Transparent,
                        label = "nav_pill_bg"
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) accent else NavLabelInactive,
                        label = "nav_label_color"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(item.route) }
                            .padding(vertical = 2.dp)
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(pillBg),
                            contentAlignment = Alignment.Center
                        ) {
                            MdNavTabIcon(
                                route = item.route,
                                selected = selected,
                                contentDescription = item.label
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                letterSpacing = (-0.2).sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = labelColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) accent else Color.Transparent)
                        )
                    }

                    if (index < items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(32.dp)
                                .background(NavDividerGray.copy(alpha = 0.7f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MdNavTabIcon(
    route: String,
    selected: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val accent = navAccentColorForRoute(route)
    Icon(
        imageVector = navIconForRoute(route, selected),
        contentDescription = contentDescription,
        tint = if (selected) accent else accent.copy(alpha = 0.85f),
        modifier = modifier.size(21.dp)
    )
}
