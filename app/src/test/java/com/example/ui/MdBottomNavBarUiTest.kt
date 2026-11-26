package com.example.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.ROUTE_DASHBOARD
import com.example.ROUTE_MORE
import com.example.ROUTE_PARTIES_CUSTOMERS
import com.example.ROUTE_STOCK
import com.example.ROUTE_TRANSACTIONS
import com.example.data.model.AppLanguage
import com.example.data.model.Business
import com.example.ui.dashboard.MoreMenuScreen
import com.example.ui.i18n.stringsFor
import com.example.ui.navigation.MdBottomNavigationBar
import com.example.ui.navigation.MdNavItem
import com.example.ui.theme.MDBusinessManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class MdBottomNavBarUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomNavBar_displays5TabsWithoutReportsAndSelectsOnClick() {
        val strings = stringsFor(AppLanguage.EN)
        val items = listOf(
            MdNavItem(ROUTE_DASHBOARD, strings.navDashboard, "nav_dashboard"),
            MdNavItem(ROUTE_TRANSACTIONS, strings.navTransactions, "nav_transactions"),
            MdNavItem(ROUTE_STOCK, strings.navStock, "nav_stock"),
            MdNavItem(ROUTE_PARTIES_CUSTOMERS, strings.navParties, "nav_parties"),
            MdNavItem(ROUTE_MORE, strings.navMore, "nav_more")
        )
        val selectedRoute = mutableStateOf(ROUTE_DASHBOARD)

        composeRule.setContent {
            MDBusinessManagerTheme {
                MdBottomNavigationBar(
                    items = items,
                    currentRoute = selectedRoute.value,
                    onSelect = { selectedRoute.value = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Transactions").assertIsDisplayed()
        composeRule.onNodeWithText("Stock").assertIsDisplayed()
        composeRule.onNodeWithText("Parties").assertIsDisplayed()
        composeRule.onNodeWithText("More").assertIsDisplayed()
        composeRule.onNodeWithText("Reports").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_stock").performClick()
        assertEquals(ROUTE_STOCK, selectedRoute.value)

        composeRule.onNodeWithTag("nav_parties").performClick()
        assertEquals(ROUTE_PARTIES_CUSTOMERS, selectedRoute.value)

        composeRule.onNodeWithTag("nav_more").performClick()
        assertEquals(ROUTE_MORE, selectedRoute.value)
    }

    @Test
    fun moreMenu_includesReportsAndInvoiceSettingsAndTriggersCallbacks() {
        var openedReports = false
        var openedInvoiceSettings = false
        composeRule.setContent {
            MDBusinessManagerTheme {
                MoreMenuScreen(
                    language = AppLanguage.EN,
                    activeBusiness = Business(id = "b1", name = "Sharma Traders"),
                    allBusinesses = listOf(Business(id = "b1", name = "Sharma Traders")),
                    onToggleLanguage = {},
                    onSwitchBusiness = {},
                    onAddNewBusiness = {},
                    onOpenStock = {},
                    onOpenAiScanner = {},
                    onOpenCashBank = {},
                    onOpenExpenses = {},
                    onOpenSalesList = {},
                    onOpenPurchaseList = {},
                    onOpenReports = { openedReports = true },
                    onOpenInvoiceSettings = { openedInvoiceSettings = true },
                    onBackupExport = {},
                    onBackupRestore = {},
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Reports (Profit & Loss)")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedReports)

        composeRule.onNodeWithTag("more_invoice_settings")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedInvoiceSettings)
    }
}
