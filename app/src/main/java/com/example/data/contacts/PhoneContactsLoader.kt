package com.example.data.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.model.Party
import com.example.data.model.PartyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PhoneNumberOption(
    val number: String,
    val normalizedDigits: String,
    val typeLabel: String
)

data class PhoneContactItem(
    val contactId: String,
    val displayName: String,
    val numbers: List<PhoneNumberOption>
)

object ContactDeduplicator {

    fun normalizePhoneDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun numbersMatch(a: String, b: String): Boolean {
        val da = normalizePhoneDigits(a)
        val db = normalizePhoneDigits(b)
        return da.length >= 7 && db.length >= 7 && da == db
    }

    fun findExistingDuplicate(
        existingParties: List<Party>,
        targetType: PartyType,
        contactName: String,
        selectedNumber: String
    ): Party? {
        val inSameCategory = existingParties.filter { it.partyType == targetType.value }
        val normalizedSelected = normalizePhoneDigits(selectedNumber)
        if (normalizedSelected.length >= 7) {
            return inSameCategory.firstOrNull { party ->
                numbersMatch(party.mobile, selectedNumber) ||
                    numbersMatch(party.whatsapp, selectedNumber)
            }
        }
        val cleanName = contactName.trim().lowercase()
        val cleanNumber = selectedNumber.trim()
        return inSameCategory.firstOrNull { party ->
            party.name.trim().lowercase() == cleanName &&
                party.mobile.trim() == cleanNumber
        }
    }

    fun isContactSavedInCategory(
        existingParties: List<Party>,
        targetType: PartyType,
        contact: PhoneContactItem
    ): Boolean {
        return contact.numbers.any { option ->
            findExistingDuplicate(
                existingParties = existingParties,
                targetType = targetType,
                contactName = contact.displayName,
                selectedNumber = option.number
            ) != null
        }
    }
}

object PhoneContactsLoader {

    fun hasReadContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadAllContacts(context: Context): List<PhoneContactItem> = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission(context)) {
            return@withContext emptyList()
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )

        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
        val grouped = LinkedHashMap<String, MutableContactBuilder>()

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val normIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

            while (cursor.moveToNext()) {
                val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                if (rawNumber.isBlank()) continue

                val contactId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty().ifBlank { rawNumber } else rawNumber
                val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                val displayName = rawName.ifBlank { rawNumber }

                val rawNorm = if (normIdx >= 0) cursor.getString(normIdx).orEmpty() else ""
                val normalized = ContactDeduplicator.normalizePhoneDigits(rawNorm.ifBlank { rawNumber })
                val dedupKey = normalized.ifBlank { rawNumber.filter { !it.isWhitespace() } }

                val typeInt = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
                val typeLabel = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, typeInt, customLabel)
                    .toString()
                    .ifBlank { "Mobile" }

                val builder = grouped.getOrPut(contactId) {
                    MutableContactBuilder(contactId = contactId, displayName = displayName)
                }
                if (builder.seenKeys.add(dedupKey)) {
                    builder.numbers.add(
                        PhoneNumberOption(
                            number = rawNumber,
                            normalizedDigits = normalized,
                            typeLabel = typeLabel
                        )
                    )
                }
            }
        }

        grouped.values
            .filter { it.numbers.isNotEmpty() }
            .map {
                PhoneContactItem(
                    contactId = it.contactId,
                    displayName = it.displayName,
                    numbers = it.numbers.toList()
                )
            }
    }

    private class MutableContactBuilder(
        val contactId: String,
        val displayName: String
    ) {
        val seenKeys = LinkedHashSet<String>()
        val numbers = mutableListOf<PhoneNumberOption>()
    }
}
