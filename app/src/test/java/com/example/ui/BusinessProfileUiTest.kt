package com.example.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.AppLanguage
import com.example.data.model.Business
import com.example.data.model.DashboardSummary
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.MoreMenuScreen
import com.example.ui.profile.BusinessProfileScreen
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
class BusinessProfileUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickingBusinessPhotoOnHome_opensBusinessProfile() {
        var homeOpened = false

        composeRule.setContent {
            MDBusinessManagerTheme {
                DashboardScreen(
                    language = AppLanguage.EN,
                    activeBusiness = Business(id = "b1", name = "MD TEXTILE TRADER"),
                    allBusinesses = listOf(Business(id = "b1", name = "MD TEXTILE TRADER")),
                    summary = DashboardSummary(),
                    transactions = emptyList(),
                    onToggleLanguage = {},
                    onSwitchBusiness = {},
                    onAddNewBusiness = {},
                    onBackupExport = {},
                    onBackupRestore = {},
                    onLogout = {},
                    onShortcutClick = {},
                    onCreateSaleBill = {},
                    onCreatePurchaseBill = {},
                    onOpenAiScanner = {},
                    onAddPayment = {},
                    onAddReceipt = {},
                    onAddExpense = {},
                    onTransactionClick = {},
                    onOpenBusinessProfile = { homeOpened = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_business_logo").performClick()
        assertTrue(homeOpened)
    }

    @Test
    fun clickingBusinessPhotoOnMore_opensBusinessProfile() {
        var moreOpened = false

        composeRule.setContent {
            MDBusinessManagerTheme {
                MoreMenuScreen(
                    language = AppLanguage.EN,
                    activeBusiness = Business(id = "b1", name = "MD TEXTILE TRADER"),
                    allBusinesses = listOf(Business(id = "b1", name = "MD TEXTILE TRADER")),
                    onToggleLanguage = {},
                    onSwitchBusiness = {},
                    onAddNewBusiness = {},
                    onOpenStock = {},
                    onOpenAiScanner = {},
                    onOpenCashBank = {},
                    onOpenExpenses = {},
                    onOpenSalesList = {},
                    onOpenPurchaseList = {},
                    onOpenBusinessProfile = { moreOpened = true },
                    onBackupExport = {},
                    onBackupRestore = {},
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_business_logo").performClick()
        assertTrue(moreOpened)
    }

    @Test
    fun businessProfileScreen_displaysAllPhotoFieldsAndUpdatesValues() {
        val bizState = mutableStateOf(
            Business(
                id = "b1",
                name = "MD TEXTILE TRADER",
                phone = "8849329108",
                address = "3230, Saddam Mistri, Nishant Colony",
                industryType = "Textiles",
                businessType = "Retailer, Wholesaler, Services"
            )
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                BusinessProfileScreen(
                    language = AppLanguage.EN,
                    business = bizState.value,
                    onBack = {},
                    onAddNewBusiness = {},
                    onUpdateBusiness = { updated, _ -> bizState.value = updated }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Business Name").assertIsDisplayed()
        composeRule.onNodeWithText("8849329108").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_email").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_gst").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_pan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_address").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_tds").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_industry").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_business_type").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_extra_details").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_row_close_fy").performScrollTo().assertIsDisplayed()

        // Edit Phone Number
        composeRule.onNodeWithTag("profile_row_phone").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_single_value_input").performTextReplacement("9876543210")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        assertEquals("9876543210", bizState.value.phone)

        // Edit Email
        composeRule.onNodeWithTag("profile_row_email").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_single_value_input").performTextReplacement("sales@mdtextile.in")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        assertEquals("sales@mdtextile.in", bizState.value.email)
    }
}
