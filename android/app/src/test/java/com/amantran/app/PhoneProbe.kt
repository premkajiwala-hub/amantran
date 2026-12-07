package com.amantran.app

import com.amantran.app.logic.Phone
import com.amantran.app.logic.Import
import com.amantran.app.platform.SendLog
import org.junit.Test
import java.io.File

/** Investigation only: how each real-world way of writing a number comes out, and the jid sent to WhatsApp. */
class PhoneProbe {
    @Test
    fun probe() {
        val cases = listOf(
            "IN mobile +91 spaced" to "+91 98250 12345",
            "IN 91 no plus" to "919825012345",
            "IN 0 trunk" to "09825012345",
            "IN bare 10" to "9825012345",
            "IN 0091" to "0091 98250 12345",
            "IN dashes" to "+91-98250-12345",
            "IN brackets (+91)" to "(+91) 98250 12345",
            "IN brackets area" to "+91 (982) 501-2345",
            "IN +91 0 trunk" to "+91 0 98250 12345",
            "IN +91 (0)" to "+91 (0) 98250 12345",
            "IN NBSP" to "98250 12345",
            "IN +91 NBSP" to "+91 98250 12345",
            "IN bidi U+202A..202C" to "‪+91 98250 12345‬",
            "IN LRM U+200E" to "‎+91 98250 12345",
            "IN zero-width U+200B" to "98250​12345",
            "IN narrow NBSP U+202F" to "+91 98250 12345",
            "IN figure dash U+2012" to "98250‒12345",
            "IN en dash U+2013" to "98250–12345",
            "IN slash" to "98250/12345",
            "IN dup CC +91 91" to "+91 91 98250 12345",
            "IN dup CC 9191" to "91919825012345",
            "IN dup CC +91 +91" to "+91 +91 98250 12345",
            "IN 11 digits typo" to "982501234567",
            "IN 9 digits typo" to "982501234",
            "IN Devanagari digits" to "९८२५० १२३४५",
            "IN Gujarati digits" to "૯૮૨૫૦ ૧૨૩૪૫",
            "IN ext" to "+91 98250 12345 ext 12",
            "IN x ext" to "9825012345 x12",
            "IN two numbers" to "98250 12345 / 98790 54321",
            "IN landline 0261" to "0261 222 3344",
            "IN landline +91 261" to "+91 261 222 3344",
            "IN landline 022 Mumbai" to "022 2345 6789",
            "IN toll-free 1800" to "1800 123 4567",
            "US no +1 (617)" to "(617) 555-1234",
            "US no +1 (646) real" to "(646) 555-0123",
            "US 1 prefix" to "1 617 555 1234",
            "US +1" to "+1 617 555 1234",
            "UK mobile 07" to "07911 123456",
            "UK +44" to "+44 7911 123456",
            "UK +44 (0)" to "+44 (0)7911 123456",
            "UAE 050" to "050 123 4567",
            "UAE +971" to "+971 50 123 4567",
            "Canada no +1" to "(604) 555-0199",
            "Australia 04" to "0412 345 678",
            "Singapore 8 digits" to "9123 4567",
            "Nepal 98" to "9841234567",
        )
        val out = StringBuilder()
        out.append(String.format("%-24s | %-34s | %-11s | %-15s | %s%n", "case", "raw", "status", "e164", "jid"))
        for ((label, raw) in cases) {
            val c = Phone.check(raw)
            val jid = Phone.digits(c.e164).takeIf { it.isNotEmpty() }?.let { "$it@s.whatsapp.net" } ?: "-"
            out.append(String.format("%-24s | %-34s | %-11s | %-15s | %s%n", label, SendLog.visible(raw), c.status, c.e164 ?: "-", jid))
        }
        // How numbers arrive from a .csv or pasted list.
        out.append("\nImport.csv / pastedList:\n")
        val csv = "Name,Phone\nRaj,\"+91 98250 12345\"\nPriya,9825012346\nUS Uncle,(617) 555-1234\nExcel sci,9.82501E+09\nExcel num,919825012347\n"
        Import.csv(csv).forEach { out.append("  csv ${it.name} -> ${SendLog.visible(it.phone)} -> ${Phone.check(it.phone).let { c -> "${c.status} ${c.e164}" }}\n") }
        val pasted = "Raj 98250 12345\nPriya - +91 98250 12346\nAmit: 098250 12347\n"
        Import.pastedList(pasted).forEach { out.append("  paste ${it.name} -> ${SendLog.visible(it.phone)} -> ${Phone.check(it.phone).let { c -> "${c.status} ${c.e164}" }}\n") }
        File("build/phone-probe.txt").writeText(out.toString())
        println(out)
    }
}
