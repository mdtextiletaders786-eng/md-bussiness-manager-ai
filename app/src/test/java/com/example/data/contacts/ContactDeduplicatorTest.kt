package com.example.data.contacts

import com.example.data.model.Party
import com.example.data.model.PartyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactDeduplicatorTest {

    @Test
    fun normalizePhoneDigits_stripsCountryCodeLeadingZeroAndSeparators() {
        assertEquals("9876543210", ContactDeduplicator.normalizePhoneDigits("+91 98765-43210"))
        assertEquals("9876543210", ContactDeduplicator.normalizePhoneDigits("09876543210"))
        assertEquals("9876543210", ContactDeduplicator.normalizePhoneDigits("(987) 654 3210"))
    }

    @Test
    fun findExistingDuplicate_preventsDuplicateWithinSameCategory_butAllowsAcrossCategories() {
        val existing = listOf(
            Party(
                id = "cus-1",
                partyType = PartyType.CUSTOMER.value,
                name = "Ramesh Enterprises",
                mobile = "9876543210"
            )
        )

        val sameCategoryDup = ContactDeduplicator.findExistingDuplicate(
            existingParties = existing,
            targetType = PartyType.CUSTOMER,
            contactName = "Ramesh Mobile",
            selectedNumber = "+91 98765 43210"
        )
        assertNotNull(sameCategoryDup)
        assertEquals("cus-1", sameCategoryDup?.id)

        val otherCategoryResult = ContactDeduplicator.findExistingDuplicate(
            existingParties = existing,
            targetType = PartyType.SUPPLIER,
            contactName = "Ramesh Enterprises",
            selectedNumber = "+91 98765 43210"
        )
        assertNull(otherCategoryResult)
    }

    @Test
    fun isContactSavedInCategory_checksAllNumbersOnlyInTargetCategory() {
        val multiContact = PhoneContactItem(
            contactId = "c1",
            displayName = "Kiran Traders",
            numbers = listOf(
                PhoneNumberOption("+91 90000 11111", "9000011111", "Mobile"),
                PhoneNumberOption("9888877777", "9888877777", "Work")
            )
        )
        val parties = listOf(
            Party(
                id = "sup-1",
                partyType = PartyType.SUPPLIER.value,
                name = "Kiran Traders",
                mobile = "9888877777"
            )
        )

        assertTrue(ContactDeduplicator.isContactSavedInCategory(parties, PartyType.SUPPLIER, multiContact))
        assertFalse(ContactDeduplicator.isContactSavedInCategory(parties, PartyType.CUSTOMER, multiContact))
    }
}
