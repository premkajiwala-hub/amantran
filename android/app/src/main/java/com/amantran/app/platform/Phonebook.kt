package com.amantran.app.platform

import android.content.Context
import android.provider.ContactsContract
import com.amantran.app.logic.Phone

data class ContactPhone(val number: String, val whatsapp: Boolean)

data class PhoneContact(val id: Long, val name: String, val phones: List<ContactPhone>, val whatsapp: Boolean) {
    /** The number to invite on: the WhatsApp one if known, else the first. */
    val bestPhone: ContactPhone get() = phones.firstOrNull { it.whatsapp } ?: phones.first()
}

data class PhonebookResult(val contacts: List<PhoneContact>, val whatsappInfoAvailable: Boolean)

/**
 * Reads the phone's contacts and marks the ones on WhatsApp, using the entries WhatsApp itself
 * adds to the phone's contacts. No WhatsApp API is involved and nothing leaves the phone.
 */
object Phonebook {
    private val WHATSAPP_PROFILE_MIMETYPES = arrayOf(
        "vnd.android.cursor.item/vnd.com.whatsapp.profile",
        "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile",
    )

    private fun last10(digits: String) = if (digits.length > 10) digits.substring(digits.length - 10) else digits

    /**
     * WhatsApp's own chat ids for the people it found in the phone's contacts, e.g.
     * "919876543210@s.whatsapp.net": exactly the numbers WhatsApp can open a chat with.
     */
    fun whatsappJids(context: Context): List<String> {
        val jids = ArrayList<String>()
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.DATA1),
            "${ContactsContract.Data.MIMETYPE} IN (?,?)",
            WHATSAPP_PROFILE_MIMETYPES,
            null,
        )?.use { c -> while (c.moveToNext()) c.getString(0)?.let { jids += it } }
        return jids
    }

    fun read(context: Context): PhonebookResult {
        val resolver = context.contentResolver

        // Numbers WhatsApp has marked as WhatsApp users, e.g. "919876543210@s.whatsapp.net".
        val whatsappNumbers = HashSet<String>()
        for (jid in whatsappJids(context)) {
            val at = jid.indexOf('@')
            if (at > 0) whatsappNumbers += last10(Phone.digits(jid.substring(0, at)))
        }

        // Contacts WhatsApp has linked to its own account on this phone.
        val whatsappContactIds = HashSet<Long>()
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts.CONTACT_ID),
            "${ContactsContract.RawContacts.ACCOUNT_TYPE} IN (?,?)",
            arrayOf("com.whatsapp", "com.whatsapp.w4b"),
            null,
        )?.use { c -> while (c.moveToNext()) whatsappContactIds += c.getLong(0) }

        val names = LinkedHashMap<Long, String>()
        val phones = LinkedHashMap<Long, MutableList<ContactPhone>>()
        val seen = HashMap<Long, MutableSet<String>>()
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: ""
                val number = c.getString(2)?.trim().orEmpty()
                if (number.isEmpty()) continue
                val key = last10(Phone.digits(c.getString(3) ?: number))
                // The same number is often saved twice (with and without +91).
                if (!seen.getOrPut(id) { HashSet() }.add(key)) continue
                names.putIfAbsent(id, name)
                phones.getOrPut(id) { mutableListOf() } += ContactPhone(number, key.isNotEmpty() && key in whatsappNumbers)
            }
        }

        val contacts = names.map { (id, name) ->
            val list = phones[id].orEmpty()
            PhoneContact(id, name, list, id in whatsappContactIds || list.any { it.whatsapp })
        }.filter { it.phones.isNotEmpty() }
        return PhonebookResult(contacts, whatsappNumbers.isNotEmpty() || whatsappContactIds.isNotEmpty())
    }
}
