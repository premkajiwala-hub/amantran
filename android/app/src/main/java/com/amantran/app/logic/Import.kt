package com.amantran.app.logic

/** One guest row from a pasted list or a contacts file, before validation. */
data class ImportRow(val name: String, val phone: String)

object Import {
    /** A run of digits in any script, with spaces (no-break ones too), dashes, brackets, dots or invisible marks between. */
    // Spelled out with \p{...} classes: Android's regex engine has no (?U) flag.
    private val PHONE_RUN = Regex("\\(?(\\+|00)?\\(?\\p{Nd}[\\p{Nd}\\s\\p{Z}\\p{Pd}\\p{Cf}().]{5,}\\p{Nd}")

    /**
     * Parses a pasted list: one guest per line, name and number in either order, separated by a
     * comma, tab, dash, colon or spaces.
     */
    fun pastedList(text: String): List<ImportRow> {
        val rows = mutableListOf<ImportRow>()
        for (rawLine in text.split(Regex("\\r?\\n"))) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val match = PHONE_RUN.find(line)
            if (match == null) {
                rows += ImportRow(line, "")
                continue
            }
            val phone = match.value.trim()
            val name = (line.substring(0, match.range.first) + " " + line.substring(match.range.last + 1))
                .replace(Regex("\\p{Cf}"), "")
                .replace(Regex("[,\\t:;|]+"), " ")
                .replace(Regex("\\s[-–]\\s"), " ")
                .replace(Regex("^[-–\\s]+|[-–\\s]+$"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            rows += ImportRow(name, phone)
        }
        return rows
    }

    private fun decodeQuotedPrintable(value: String): String {
        val text = value.replace(Regex("=\\r?\\n"), "")
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val hex = if (i + 3 <= text.length) text.substring(i + 1, i + 3) else ""
            if (c == '=' && hex.length == 2 && hex.all { it.isDigit() || it.uppercaseChar() in 'A'..'F' }) {
                out.write(hex.toInt(16))
                i += 3
            } else {
                out.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun unescape(value: String): String =
        value.replace(Regex("\\\\n", RegexOption.IGNORE_CASE), " ").replace(Regex("\\\\([,;\\\\])"), "$1")

    /** Parses a .vcf export (Android, iPhone, Google Contacts). Takes the first mobile number. */
    fun vcard(text: String): List<ImportRow> {
        // Unfold continuation lines (RFC 6350) and quoted-printable soft line breaks.
        val unfolded = text.replace(Regex("\\r?\\n[ \\t]"), "").replace(Regex("=\\r?\\n"), "")
        val rows = mutableListOf<ImportRow>()
        var fn = ""
        var n = ""
        val phones = mutableListOf<Pair<String, Boolean>>()

        for (line in unfolded.split(Regex("\\r?\\n"))) {
            val upper = line.uppercase()
            if (upper.startsWith("BEGIN:VCARD")) {
                fn = ""; n = ""; phones.clear()
                continue
            }
            if (upper.startsWith("END:VCARD")) {
                val name = fn.ifEmpty { n }
                val mobile = phones.firstOrNull { it.second } ?: phones.firstOrNull()
                if (name.isNotEmpty() || mobile != null) rows += ImportRow(name.trim(), mobile?.first?.trim() ?: "")
                continue
            }
            val colon = line.indexOf(':')
            if (colon < 0) continue
            val head = line.substring(0, colon)
            var value = line.substring(colon + 1)
            val parts = head.split(";")
            val key = parts[0].replace(Regex("^item\\d+\\.", RegexOption.IGNORE_CASE), "").uppercase()
            val params = parts.drop(1).joinToString(";").uppercase()
            if ("QUOTED-PRINTABLE" in params) value = decodeQuotedPrintable(value)
            value = unescape(value)

            when {
                key == "FN" -> fn = value
                key == "N" && fn.isEmpty() -> {
                    val p = value.split(";")
                    n = listOf(p.getOrNull(3), p.getOrNull(1), p.getOrNull(2), p.getOrNull(0))
                        .filter { !it.isNullOrBlank() }.joinToString(" ")
                }
                key == "TEL" -> phones += value.replace(Regex("^tel:", RegexOption.IGNORE_CASE), "") to
                    Regex("CELL|MOBILE|IPHONE|WHATSAPP").containsMatchIn(params)
            }
        }
        return rows
    }

    /** Splits one CSV line, honouring quotes. */
    fun csvLine(line: String, separator: Char): List<String> {
        val out = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == separator -> { out += cell.toString().trim(); cell.clear() }
                else -> cell.append(c)
            }
            i++
        }
        out += cell.toString().trim()
        return out
    }

    private fun norm(h: String) = h.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Parses a CSV export (Google Contacts, Excel "Save as CSV"), finding the name and number columns. */
    fun csv(text: String): List<ImportRow> {
        val lines = text.removePrefix("﻿").split(Regex("\\r?\\n")).filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sep = listOf(',', ';', '\t').maxBy { s -> lines[0].count { it == s } }
        val headers = csvLine(lines[0], sep).map(::norm)
        fun find(test: (String) -> Boolean) = headers.indexOfFirst(test).takeIf { it >= 0 }

        var nameCol = find { it in setOf("name", "full name", "guest", "guest name", "display name", "contact name") }
        val firstCol = find { it in setOf("first name", "given name", "firstname") }
        val middleCol = find { it in setOf("middle name", "additional name") }
        val lastCol = find { it in setOf("last name", "family name", "surname", "lastname") }
        val phoneCol = find { Regex("^phone 1 value$|^mobile phone$").matches(it) }
            ?: find { Regex("(whatsapp|mobile|phone|number|contact no|cell)").containsMatchIn(it) && !Regex("label|type").containsMatchIn(it) }
        if (nameCol == null && firstCol == null) nameCol = find { "name" in it }

        // No header row we recognise: treat each line as "name, number".
        if (phoneCol == null || (nameCol == null && firstCol == null)) {
            return pastedList(lines.joinToString("\n") { it.replace(sep, ' ') })
        }
        return lines.drop(1).map { line ->
            val row = csvLine(line, sep)
            fun cell(i: Int?) = i?.let { row.getOrNull(it) }?.trim() ?: ""
            val name = cell(nameCol).ifEmpty {
                listOf(cell(firstCol), cell(middleCol), cell(lastCol)).filter { it.isNotEmpty() }.joinToString(" ")
            }
            // Google Contacts joins several numbers with " ::: ".
            ImportRow(name, cell(phoneCol).split(":::")[0].trim())
        }.filter { it.name.isNotEmpty() || it.phone.isNotEmpty() }
    }
}
