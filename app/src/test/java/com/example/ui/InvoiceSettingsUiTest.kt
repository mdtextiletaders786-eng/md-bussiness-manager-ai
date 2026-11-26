package com.example.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.AppLanguage
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceType
import com.example.data.model.Party
import com.example.ui.billing.InvoiceBuilderScreen
import com.example.ui.billing.InvoiceSettingsScreen
import com.example.ui.billing.ThemedInvoiceBillView
import com.example.ui.theme.MDBusinessManagerTheme
import com.example.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class InvoiceSettingsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun invoiceSettingsScreen_displaysBannerPreviewAndAll15PhotoRows() {
        val initial = Business(
            id = "biz-1",
            name = "MD TEXTILE TRADER",
            phone = "8849329108",
            address = "3230, Saddam Mistri, Nishant Colony",
            saleInvoicePrefix = "INV-",
            saleInvoiceCounter = 1L,
            discountType = "AFTER_TAX"
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                InvoiceSettingsScreen(
                    language = AppLanguage.EN,
                    business = initial,
                    onBack = {},
                    onSaveSettings = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("banner_create_invoice_theme").assertIsDisplayed()
        composeRule.onNodeWithText("Create your own Invoice Theme").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_live_preview_card").assertIsDisplayed()

        val rowTags = listOf(
            "row_eway_bills",
            "row_theme_color",
            "row_invoice_prefix",
            "row_phone_on_invoice",
            "row_email_on_invoice",
            "row_terms_conditions",
            "row_signature",
            "row_bank_payment_qr",
            "row_discount_type",
            "row_add_invoice_fields",
            "row_add_remove_columns",
            "row_add_party_fields",
            "row_additional_settings",
            "row_printer_settings",
            "row_sharing_settings"
        )
        rowTags.forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithTag("row_discount_type").performScrollTo()
        composeRule.onNodeWithText("Discount After Tax").assertIsDisplayed()
    }

    @Test
    fun invoiceSettingsScreen_dialogsUpdatePrefixDiscountTermsAdditionalAndPrinter() {
        var latestSaved: Business? = null
        val initial = Business(
            id = "biz-1",
            name = "MD TEXTILE TRADER",
            saleInvoicePrefix = "INV-",
            purchaseInvoicePrefix = "PUR-",
            saleInvoiceCounter = 1L,
            purchaseInvoiceCounter = 1L,
            defaultGstBill = true,
            defaultPaperFormat = "A4",
            discountType = "AFTER_TAX"
        )

        composeRule.setContent {
            var currentBusiness by remember { mutableStateOf(initial) }
            MDBusinessManagerTheme {
                InvoiceSettingsScreen(
                    language = AppLanguage.EN,
                    business = currentBusiness,
                    onBack = {},
                    onSaveSettings = { updated ->
                        currentBusiness = updated
                        latestSaved = updated
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Update Invoice Number Prefix & Counter
        composeRule.onNodeWithTag("row_invoice_prefix").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sale_prefix_input").performTextReplacement("MD-")
        composeRule.onNodeWithTag("sale_counter_input").performTextReplacement("25")
        composeRule.onNodeWithTag("dialog_save_prefix_button").performClick()
        composeRule.waitForIdle()

        assertNotNull(latestSaved)
        assertEquals("MD-", latestSaved!!.saleInvoicePrefix)
        assertEquals(25L, latestSaved!!.saleInvoiceCounter)

        // 2. Update Discount Type
        composeRule.onNodeWithTag("row_discount_type").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discount_before_tax_chip").performClick()
        composeRule.onNodeWithTag("dialog_save_discount_button").performClick()
        composeRule.waitForIdle()
        assertEquals("BEFORE_TAX", latestSaved!!.discountType)

        // 3. Update Terms and Conditions
        composeRule.onNodeWithTag("row_terms_conditions").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("invoice_terms_input").performTextReplacement("Subject to local jurisdiction.")
        composeRule.onNodeWithTag("dialog_save_terms_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Subject to local jurisdiction.", latestSaved!!.defaultInvoiceTerms)

        // 4. Update Additional Settings (GST Toggle)
        composeRule.onNodeWithTag("row_additional_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("default_gst_switch").performClick()
        composeRule.onNodeWithTag("dialog_save_additional_button").performClick()
        composeRule.waitForIdle()
        assertFalse(latestSaved!!.defaultGstBill)

        // 5. Update Printer Settings (80mm Thermal)
        composeRule.onNodeWithTag("row_printer_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paper_format_thermal").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals("THERMAL_80MM", latestSaved!!.defaultPaperFormat)
    }

    @Test
    fun invoiceSettingsScreen_hindiLabelsRenderProperly() {
        composeRule.setContent {
            MDBusinessManagerTheme {
                InvoiceSettingsScreen(
                    language = AppLanguage.HI,
                    business = Business(
                        id = "biz-2",
                        name = "MD Traders",
                        discountType = "BEFORE_TAX"
                    ),
                    onBack = {},
                    onSaveSettings = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("इनवॉइस सेटिंग्स").assertIsDisplayed()
        composeRule.onNodeWithText("अपनी खुद की इनवॉइस थीम बनाएं").assertIsDisplayed()
        composeRule.onNodeWithTag("row_discount_type").performScrollTo()
        composeRule.onNodeWithText("टैक्स से पहले छूट").assertIsDisplayed()
    }

    @Test
    fun invoiceBuilder_appliesConfiguredPrefixCounterAndDefaults() {
        val configuredBusiness = Business(
            id = "biz-3",
            name = "MD Textile Traders",
            saleInvoicePrefix = "TAX-",
            purchaseInvoicePrefix = "BUY-",
            saleInvoiceCounter = 12L,
            purchaseInvoiceCounter = 4L,
            defaultGstBill = false,
            defaultInterState = false,
            defaultInvoiceTerms = "Pay within 15 days"
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                InvoiceBuilderScreen(
                    language = AppLanguage.EN,
                    invoiceType = InvoiceType.SALE,
                    activeBusiness = configuredBusiness,
                    parties = emptyList(),
                    products = emptyList(),
                    bankAccounts = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onOpenScanner = {},
                    onQuickAddParty = { _, _ -> },
                    onQuickAddProduct = { _, _ -> },
                    onSaveInvoice = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("TAX-1012").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Non-GST").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pay within 15 days").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun themedInvoiceBillView_rendersProfileDetails_andRespectsGstVsWithoutGst() {
        val profile = Business(
            id = "biz-p1",
            name = "Shree Ganesh Textiles",
            phone = "9988776655",
            email = "billing@ganeshtextiles.in",
            gstin = "09AABCU9603R1ZM",
            address = "Plot 12, Textile Market, Meerut",
            signatureText = "Rajesh Gupta",
            defaultInvoiceTerms = "Payment due within 7 days."
        )
        val party = Party(
            id = "cust-1",
            name = "Rakesh Enterprises",
            mobile = "9876543210",
            address = "Mysore, Karnataka",
            gstin = "29ABDCS1234F1Z2"
        )
        val lineItem = InvoiceLineItem(
            productCode = "5208",
            productName = "Cotton Shirting",
            unit = "MTR",
            quantity = 10.0,
            rate = 200.0,
            gstPercent = 12.0,
            gstAmount = 240.0,
            lineTotal = 2240.0
        )

        var useGst by mutableStateOf(true)
        composeRule.setContent {
            MDBusinessManagerTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemedInvoiceBillView(
                        business = profile,
                        invoice = Invoice(
                            invoiceType = InvoiceType.SALE.value,
                            invoiceNumber = "INV-1001",
                            invoiceDateEpoch = 1795200000000L,
                            partyId = party.id,
                            partyName = party.name,
                            partyMobile = party.mobile,
                            isGstBill = useGst,
                            items = listOf(lineItem),
                            subtotal = 2000.0,
                            totalGst = if (useGst) 240.0 else 0.0,
                            grandTotal = if (useGst) 2240.0 else 2000.0,
                            paidAmount = 2000.0,
                            remainingAmount = if (useGst) 240.0 else 0.0
                        ),
                        party = party
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("invoice_business_logo").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("SHREE GANESH TEXTILES").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("9988776655").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("TAX INVOICE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("GSTIN: 09AABCU9603R1ZM").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SUBTOTAL").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Payment due within 7 days.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rajesh Gupta").performScrollTo().assertIsDisplayed()

        // Switch to Without GST bill
        useGst = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SALE BILL").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WITHOUT GST").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("GSTIN: 09AABCU9603R1ZM").assertDoesNotExist()
    }

    @Test
    fun invoiceBuilder_switchesGstVsWithoutGst_andOpensThemedPreview() {
        val biz = Business(
            id = "biz-p2",
            name = "MD Textile Trader",
            phone = "8849329108",
            gstin = "09AAACMD1234F1Z1",
            defaultGstBill = true,
            defaultInvoiceTerms = "Goods once sold cannot be returned."
        )
        composeRule.setContent {
            MDBusinessManagerTheme {
                InvoiceBuilderScreen(
                    language = AppLanguage.EN,
                    invoiceType = InvoiceType.SALE,
                    activeBusiness = biz,
                    parties = emptyList(),
                    products = emptyList(),
                    bankAccounts = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onOpenScanner = {},
                    onQuickAddParty = { _, _ -> },
                    onQuickAddProduct = { _, _ -> },
                    onSaveInvoice = { _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bill_mode_gst").assertIsSelected()
        composeRule.onNodeWithTag("bill_mode_without_gst").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_mode_without_gst").assertIsSelected()

        composeRule.onNodeWithTag("preview_bill_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("builder_bill_preview_sheet").assertIsDisplayed()
        composeRule.onAllNodesWithText("MD TEXTILE TRADER").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("WITHOUT GST").assertIsDisplayed()
    }

    @Test
    fun formatUtils_numberToIndianWords_convertsAccurately() {
        assertEquals("Zero Rupees", FormatUtils.numberToIndianWords(0.0))
        assertEquals(
            "Two Lakh Twenty Six Thousand Eight Hundred Rupees Only",
            FormatUtils.numberToIndianWords(226800.0)
        )
    }
}
