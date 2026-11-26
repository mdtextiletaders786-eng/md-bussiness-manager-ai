package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.contacts.PhoneContactItem
import com.example.data.contacts.PhoneNumberOption
import com.example.data.model.AppLanguage
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.ui.parties.PartiesScreen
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
class PartiesContactPickerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleContacts = listOf(
        PhoneContactItem(
            contactId = "1",
            displayName = "Aarav Textiles",
            numbers = listOf(PhoneNumberOption("+91 98765 43210", "9876543210", "Mobile"))
        ),
        PhoneContactItem(
            contactId = "2",
            displayName = "Meera Hardware",
            numbers = listOf(
                PhoneNumberOption("9123456789", "9123456789", "Mobile"),
                PhoneNumberOption("9988776655", "9988776655", "Work")
            )
        ),
        PhoneContactItem(
            contactId = "3",
            displayName = "Suresh Agencies",
            numbers = listOf(PhoneNumberOption("9011223344", "9011223344", "Mobile"))
        )
    )

    @Test
    fun customerAndSupplierButtons_openFullContactListSearchAndAutoSaveWithoutManualEntry() {
        val imported = mutableListOf<Triple<PartyType, String, String>>()
        val customersState = androidx.compose.runtime.mutableStateOf<List<Party>>(emptyList())
        val suppliersState = androidx.compose.runtime.mutableStateOf<List<Party>>(emptyList())
        val messages = mutableListOf<String>()

        composeRule.setContent {
            MDBusinessManagerTheme {
                PartiesScreen(
                    language = AppLanguage.EN,
                    customers = customersState.value,
                    suppliers = suppliersState.value,
                    invoices = emptyList(),
                    transactions = emptyList(),
                    bankAccounts = emptyList(),
                    onSaveParty = {},
                    onDeleteParty = {},
                    onRecordSettlement = { _, _, _, _, _, _ -> },
                    onImportPhoneContact = { type, name, mobile ->
                        imported.add(Triple(type, name, mobile))
                        val newParty = Party(
                            id = "p_${imported.size}",
                            partyType = type.value,
                            name = name,
                            mobile = mobile
                        )
                        if (type == PartyType.CUSTOMER) {
                            customersState.value = customersState.value + newParty
                        } else {
                            suppliersState.value = suppliersState.value + newParty
                        }
                    },
                    onShowMessage = { messages.add(it) },
                    hasContactsPermission = { true },
                    contactLoader = { sampleContacts }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Parties").assertIsDisplayed()

        // 1. Click Contacts icon -> opens phone contact list directly
        composeRule.onNodeWithTag("add_party_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Select Customer Contact").assertIsDisplayed()
        composeRule.onNodeWithText("Aarav Textiles").assertIsDisplayed()
        composeRule.onNodeWithText("Meera Hardware").assertIsDisplayed()
        composeRule.onNodeWithText("Suresh Agencies").assertIsDisplayed()

        // 2. Search by partial number & verify filtering
        composeRule.onNodeWithTag("contact_picker_search").performTextInput("9011")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Suresh Agencies").assertIsDisplayed()
        composeRule.onNodeWithText("Aarav Textiles").assertDoesNotExist()

        // 3. Single tap on single-number contact auto-saves immediately as Customer
        composeRule.onNodeWithTag("phone_contact_item_3").performClick()
        composeRule.waitForIdle()

        assertEquals(1, imported.size)
        assertEquals(Triple(PartyType.CUSTOMER, "Suresh Agencies", "9011223344"), imported[0])
        composeRule.onNodeWithText("Suresh Agencies").assertIsDisplayed()

        // 4. Switch to Suppliers via Category dropdown & select SAME contact independently + test multi-number choice
        composeRule.onNodeWithTag("chip_category").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_suppliers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_party_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Select Supplier Contact").assertIsDisplayed()
        composeRule.onNodeWithTag("phone_contact_item_3").performClick()
        composeRule.waitForIdle()

        assertEquals(2, imported.size)
        assertEquals(Triple(PartyType.SUPPLIER, "Suresh Agencies", "9011223344"), imported[1])

        // 5. Open Supplier contact list again and pick multi-number contact Meera Hardware
        composeRule.onNodeWithTag("add_party_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phone_contact_item_2").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Select mobile number to save as Supplier").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_number_option_1").performClick()
        composeRule.waitForIdle()

        assertEquals(3, imported.size)
        assertEquals(Triple(PartyType.SUPPLIER, "Meera Hardware", "9988776655"), imported[2])

        // 6. Tapping already saved contact in Customer does NOT create duplicate
        composeRule.onNodeWithTag("chip_category").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_customers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_party_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phone_contact_item_3").performClick()
        composeRule.waitForIdle()

        assertEquals(3, imported.size)
        assertTrue(messages.any { it.contains("already saved") })
    }

    @Test
    fun partiesScreen_displaysPhotoHeaderChipsBannerAndFiltersAccurately() {
        val customers = listOf(
            Party(
                id = "c1",
                partyType = PartyType.CUSTOMER.value,
                name = "Rakesh Enterprises",
                mobile = "9876543210",
                currentBalance = 4500.0
            ),
            Party(
                id = "c2",
                partyType = PartyType.CUSTOMER.value,
                name = "Kamal Stores",
                currentBalance = 0.0
            )
        )
        val suppliers = listOf(
            Party(
                id = "s1",
                partyType = PartyType.SUPPLIER.value,
                name = "Bharat Mills",
                mobile = "9988776655",
                currentBalance = 2200.0
            )
        )

        composeRule.setContent {
            MDBusinessManagerTheme {
                PartiesScreen(
                    language = AppLanguage.EN,
                    customers = customers,
                    suppliers = suppliers,
                    invoices = emptyList(),
                    transactions = emptyList(),
                    bankAccounts = emptyList(),
                    onSaveParty = {},
                    onDeleteParty = {},
                    onRecordSettlement = { _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Header + 4 filter pills + SharedLedgers banner + all parties rendered
        composeRule.onNodeWithText("Parties").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_to_pay").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_to_collect").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_category").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_filter_by").assertIsDisplayed()
        composeRule.onNodeWithTag("shared_ledgers_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Tired of asking Party’s Ledger").assertIsDisplayed()
        composeRule.onNodeWithText("Rakesh Enterprises").assertIsDisplayed()
        composeRule.onNodeWithText("Bharat Mills").assertIsDisplayed()

        // Filter To Collect shows only receivables (> 0 customers)
        composeRule.onNodeWithTag("chip_to_collect").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rakesh Enterprises").assertIsDisplayed()
        composeRule.onNodeWithText("Bharat Mills").assertDoesNotExist()
        composeRule.onNodeWithText("Kamal Stores").assertDoesNotExist()

        // Switch to To Pay shows only payables (> 0 suppliers)
        composeRule.onNodeWithTag("chip_to_pay").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bharat Mills").assertIsDisplayed()
        composeRule.onNodeWithText("Rakesh Enterprises").assertDoesNotExist()

        // Reset To Pay chip -> shows all parties again
        composeRule.onNodeWithTag("chip_to_pay").performClick()
        composeRule.waitForIdle()

        // Expand search & filter
        composeRule.onNodeWithTag("parties_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("parties_search_input").performTextInput("Kamal")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kamal Stores").assertIsDisplayed()
        composeRule.onNodeWithText("Bharat Mills").assertDoesNotExist()

        // Clear search by closing search bar
        composeRule.onNodeWithTag("parties_search_button").performClick()
        composeRule.waitForIdle()

        // Open SharedLedgers sheet & close it
        composeRule.onNodeWithTag("view_shared_ledgers_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Shared Party Ledgers").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()

        // Dismiss banner via '×' button
        composeRule.onNodeWithTag("dismiss_shared_ledgers_banner").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shared_ledgers_banner").assertDoesNotExist()

        // Open FAB speed-dial & verify From Phone Contacts + Add Customer + Add Supplier options
        composeRule.onNodeWithTag("manual_add_party_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_pick_phone_contact_option").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_add_customer_option").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_add_supplier_option").assertIsDisplayed()

        // Tap Add Customer -> opens Add Customer dialog
        composeRule.onNodeWithTag("fab_add_customer_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add Customer").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_type_customer").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_type_supplier").assertIsDisplayed()
        composeRule.onNodeWithTag("form_pick_contact_button").assertIsDisplayed()
        composeRule.onNodeWithTag("form_mobile_contact_icon").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // Re-open FAB speed-dial & tap Add Supplier -> opens Add Seller / Supplier dialog
        composeRule.onNodeWithTag("manual_add_party_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_add_supplier_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add Seller / Supplier").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun fabPhoneContactOption_and_formMobileContactIcon_selectNumberFromPhoneContacts() {
        val savedParties = mutableListOf<Party>()

        composeRule.setContent {
            MDBusinessManagerTheme {
                PartiesScreen(
                    language = AppLanguage.EN,
                    customers = emptyList(),
                    suppliers = emptyList(),
                    invoices = emptyList(),
                    transactions = emptyList(),
                    bankAccounts = emptyList(),
                    onSaveParty = { savedParties.add(it) },
                    onDeleteParty = {},
                    onRecordSettlement = { _, _, _, _, _, _ -> },
                    hasContactsPermission = { true },
                    contactLoader = { sampleContacts }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Open '+' FAB -> From Phone Contacts -> switch to Save as Supplier -> verify title updates
        composeRule.onNodeWithTag("manual_add_party_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_pick_phone_contact_option").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("picker_type_customer").assertIsDisplayed()
        composeRule.onNodeWithTag("picker_type_supplier").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Select Supplier Contact").assertIsDisplayed()
        composeRule.onNodeWithTag("contact_picker_back").performClick()
        composeRule.waitForIdle()

        // 2. Open '+' FAB -> Add Supplier -> click Phone Contact icon on Mobile field -> pick number
        composeRule.onNodeWithTag("manual_add_party_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_add_supplier_option").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("form_mobile_contact_icon").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("phone_contact_item_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("multi_number_option_1").performClick()
        composeRule.waitForIdle()

        // Save supplier form & verify name + chosen number persisted
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(1, savedParties.size)
        assertEquals(PartyType.SUPPLIER.value, savedParties[0].partyType)
        assertEquals("Meera Hardware", savedParties[0].name)
        assertEquals("9988776655", savedParties[0].mobile)
    }

    @Test
    fun permissionDeniedState_showsAllowAccessAndSettingsActions() {
        composeRule.setContent {
            MDBusinessManagerTheme {
                PartiesScreen(
                    language = AppLanguage.EN,
                    customers = emptyList(),
                    suppliers = emptyList(),
                    invoices = emptyList(),
                    transactions = emptyList(),
                    bankAccounts = emptyList(),
                    onSaveParty = {},
                    onDeleteParty = {},
                    onRecordSettlement = { _, _, _, _, _, _ -> },
                    hasContactsPermission = { false },
                    contactLoader = { emptyList() }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_party_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("grant_contacts_permission_button").assertIsDisplayed()
        composeRule.onNodeWithTag("open_contact_settings_button").assertIsDisplayed()
    }
}
