package com.amantran.app.logic

import com.amantran.app.model.NameFlag
import java.text.Normalizer

enum class NameStyle { FORMAL, FRIENDLY, CUSTOM }

data class ParsedName(
    val salutation: String = "",
    val firstName: String = "",
    val honorific: String = "",
    val lastName: String = "",
    val familySuffix: String = "",
    val flags: List<NameFlag> = emptyList(),
)

/** Cleans names from a phone's contact list into names fit for an invitation. */
object Names {
    private val SALUTATIONS = mapOf(
        "mr" to "Mr.", "mrs" to "Mrs.", "ms" to "Ms.", "miss" to "Ms.", "dr" to "Dr.", "doctor" to "Dr.",
        "prof" to "Prof.", "shri" to "Shri", "shree" to "Shri", "sri" to "Shri", "smt" to "Smt.",
        "shrimati" to "Smt.", "kum" to "Kum.", "adv" to "Adv.", "ca" to "CA", "er" to "Er.",
    )

    /** Words people add to contact names that don't belong on an invitation. */
    val DEFAULT_QUALIFIERS = listOf(
        "college", "office", "sir", "madam", "maam", "mam", "scet", "gym", "bank", "client",
        "new", "old", "school", "work", "colleague", "friend", "frnd", "neighbour", "neighbor",
        "jio", "airtel", "vi", "home", "personal", "business", "wp", "whatsapp", "mobile", "cell",
    )

    private val RELATIONSHIPS = setOf(
        "mummy", "mumma", "mom", "maa", "papa", "pappa", "dad", "daddy", "masi", "maasi", "mausi",
        "masa", "kaka", "kaki", "kaku", "mama", "mami", "fua", "foi", "phoi", "fai", "nana", "nani",
        "dada", "dadi", "bhabhi", "didi", "bhaiya", "bhaiyya", "jiju", "jijaji", "uncle",
        "aunty", "auntie", "bhai", "ben", "bhatrija", "sasu", "sasuma", "sasra",
    )

    private val BUSINESS = setOf(
        "plumber", "electrician", "kirana", "store", "stores", "repair", "ac", "service", "services",
        "salon", "pharmacy", "medical", "hospital", "clinic", "travels", "courier", "tailor",
        "mechanic", "delivery", "agency", "traders", "enterprises", "pvt", "ltd", "caterers",
        "decorators", "photographer", "studio", "driver", "maid", "dhobi", "milk", "doodh",
    )

    private val FAMILY_WORDS = setOf("family", "parivar", "pariwar")
    private val HONORIFIC_SUFFIXES = listOf("bhai", "ben", "behen", "ji")

    private val NATIVE = Regex("[\\u0900-\\u097F\\u0A80-\\u0AFF]")
    private val LATIN_LETTER = Regex("[A-Za-z]")
    private val BRACKETED = Regex("[(\\[{][^)\\]}]*[)\\]}]")
    private val TOKEN_SPLIT = Regex("[\\s,_/|]+|(?<=\\.)(?=\\S)")
    private val EDGE_PUNCT = Regex("^[-.]+|-+$")
    private val INITIAL = Regex("^[A-Z]{1,3}\\.?$")

    fun hasNativeScript(text: String): Boolean = NATIVE.containsMatchIn(text)

    /** Emoji, flags, keycaps and the joiners between them. */
    fun isEmoji(cp: Int): Boolean =
        cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2300..0x23FF ||
            cp in 0x2B00..0x2BFF || cp in 0xE0020..0xE007F || cp in 0xFE00..0xFE0F ||
            cp == 0x200D || cp == 0x20E3 || cp == 0x00A9 || cp == 0x00AE || cp == 0x2122 ||
            cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299

    private fun titleCase(word: String): String {
        if (!LATIN_LETTER.containsMatchIn(word)) return word
        if (word == word.uppercase() || word == word.lowercase()) {
            return word.substring(0, 1).uppercase() + word.substring(1).lowercase()
        }
        return word
    }

    /**
     * Splits a contact name into invitation-ready parts and flags anything that needs the host's
     * eye. Never guesses silently: removed words always raise a flag.
     */
    fun parse(raw: String?, qualifiers: List<String> = DEFAULT_QUALIFIERS): ParsedName {
        val flags = linkedSetOf<NameFlag>()
        val original = Normalizer.normalize(raw ?: "", Normalizer.Form.NFC)
        if (NATIVE.containsMatchIn(original)) flags += NameFlag.NATIVE_SCRIPT

        // Emoji and digits become spaces.
        val cleaned = StringBuilder()
        var sawEmojiOrDigit = false
        var i = 0
        while (i < original.length) {
            val cp = original.codePointAt(i)
            if (isEmoji(cp) || Character.isDigit(cp)) {
                sawEmojiOrDigit = true
                cleaned.append(' ')
            } else {
                cleaned.appendCodePoint(cp)
            }
            i += Character.charCount(cp)
        }
        if (sawEmojiOrDigit) flags += NameFlag.EMOJI_DIGITS

        // Text in brackets is almost always a qualifier: "Raj (Office)".
        val text = BRACKETED.replace(cleaned.toString()) {
            flags += NameFlag.QUALIFIER
            " "
        }

        val qualifierSet = qualifiers.map { it.lowercase() }.toSet()
        val tokens = text.split(TOKEN_SPLIT).map { EDGE_PUNCT.replace(it, "") }.filter { it.isNotEmpty() }

        var salutation = ""
        var honorific = ""
        var familySuffix = ""
        val kept = mutableListOf<String>()

        var t = 0
        while (t < tokens.size) {
            val token = tokens[t]
            val key = token.lowercase().replace(".", "")
            t++
            if (key.isEmpty()) continue

            if (kept.isEmpty() && salutation.isEmpty() && SALUTATIONS.containsKey(key)) {
                salutation = SALUTATIONS.getValue(key)
                continue
            }
            if (key == "&" || key == "and") {
                val next = tokens.getOrNull(t)?.lowercase()
                if (next != null && next in FAMILY_WORDS) {
                    familySuffix = "& Family"
                    t++
                    continue
                }
            }
            if (key in FAMILY_WORDS) {
                familySuffix = if (key == "family") "& Family" else "Parivar"
                continue
            }
            if (key in qualifierSet) {
                flags += NameFlag.QUALIFIER
                continue
            }
            if (key in BUSINESS) {
                flags += NameFlag.BUSINESS
                continue
            }
            if (key in RELATIONSHIPS) {
                // A standalone "bhai"/"ben"/"ji" right after the first name is an honorific.
                if (kept.size == 1 && honorific.isEmpty() && key in HONORIFIC_SUFFIXES) {
                    honorific = if (key == "behen") "ben" else key
                    continue
                }
                // "Ben Shah": a leading honorific-like word followed by more words is a first name.
                if (kept.isEmpty() && key in HONORIFIC_SUFFIXES && t < tokens.size) {
                    kept += token
                    continue
                }
                flags += NameFlag.RELATIONSHIP
                continue
            }
            kept += token
        }

        if (kept.isEmpty()) {
            if (NameFlag.RELATIONSHIP !in flags && NameFlag.BUSINESS !in flags && NameFlag.QUALIFIER !in flags) {
                flags += NameFlag.EMPTY
            }
            return ParsedName(salutation, "", honorific, "", familySuffix, flags.toList())
        }

        // Attached honorific: "Rajeshbhai" -> Rajesh + bhai.
        var first = kept[0]
        if (honorific.isEmpty() && !NATIVE.containsMatchIn(first)) {
            val lower = first.lowercase()
            for (suffix in HONORIFIC_SUFFIXES) {
                if (lower.endsWith(suffix) && lower.length - suffix.length >= 3) {
                    honorific = if (suffix == "behen") "ben" else suffix
                    first = first.substring(0, first.length - suffix.length)
                    break
                }
            }
        }

        val allLatin = kept.all { LATIN_LETTER.containsMatchIn(it) }
        if (allLatin && kept.all { INITIAL.matches(it) } && kept.joinToString("").replace(".", "").length <= 4) {
            flags += NameFlag.INITIALS
        }

        val fix: (String) -> String = if (NameFlag.INITIALS in flags) { w -> w } else ::titleCase
        val firstName = fix(first)
        var lastName = ""
        if (kept.size > 1) {
            // Indian names often carry the father's name in the middle; invitations use first + surname.
            lastName = fix(kept.last())
        } else {
            flags += NameFlag.SINGLE_WORD
        }
        return ParsedName(salutation, firstName, honorific, lastName, familySuffix, flags.toList())
    }

    private fun squash(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    /** "Shri Rajeshbhai Patel & Family" (formal) or "Rajesh" (friendly). */
    fun formalLine(parts: ParsedName, style: NameStyle = NameStyle.FORMAL, customPattern: String? = null): String {
        if (style == NameStyle.FRIENDLY) return squash(parts.firstName)
        if (style == NameStyle.CUSTOM && !customPattern.isNullOrBlank()) {
            return squash(
                customPattern
                    .replace("{salutation}", parts.salutation)
                    .replace("{first}", parts.firstName)
                    .replace("{honorific}", parts.honorific)
                    .replace("{last}", parts.lastName)
                    .replace("{family}", parts.familySuffix),
            )
        }
        return squash(listOf(parts.salutation, parts.firstName + parts.honorific, parts.lastName, parts.familySuffix).joinToString(" "))
    }

    /** The name an imported contact gets on the card: cleaned, without words like "College". */
    fun cleanName(contactName: String): Pair<String, List<NameFlag>> {
        val parsed = parse(contactName)
        val name = formalLine(parsed).ifEmpty { contactName.trim() }
        return name to parsed.flags
    }
}
