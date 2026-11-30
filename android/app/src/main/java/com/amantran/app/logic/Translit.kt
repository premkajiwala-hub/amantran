package com.amantran.app.logic

import com.amantran.app.model.Lang

/**
 * Writes names in Hindi or Gujarati letters by how they sound, never by what the words mean:
 * "Dad" becomes "दाद", not "पिता". Works on the phone, with no download.
 *
 * Indian names spelled in English don't show long and short vowels ("Raj" is राज, "Ramesh" is
 * रमेश), so a few common names and words are spelled from a list and the rest follow simple rules.
 */
object Translit {
    private data class Vowel(val independent: String, val matra: String)

    private val VOWELS = mapOf(
        "aa" to Vowel("आ", "ा"), "ai" to Vowel("ऐ", "ै"), "au" to Vowel("औ", "ौ"),
        "ee" to Vowel("ई", "ी"), "ea" to Vowel("ई", "ी"), "ii" to Vowel("ई", "ी"), "oo" to Vowel("ऊ", "ू"), "ou" to Vowel("औ", "ौ"),
        "a" to Vowel("अ", ""), "i" to Vowel("इ", "ि"), "u" to Vowel("उ", "ु"), "e" to Vowel("ए", "े"), "o" to Vowel("ओ", "ो"),
    )

    private val CONSONANTS = mapOf(
        "chh" to "छ", "ksh" to "क्ष",
        "kh" to "ख", "gh" to "घ", "ch" to "च", "jh" to "झ", "th" to "थ", "dh" to "ध", "ph" to "फ", "bh" to "भ", "sh" to "श",
        "k" to "क", "g" to "ग", "c" to "क", "j" to "ज", "t" to "त", "d" to "द", "n" to "न", "p" to "प", "b" to "ब",
        "m" to "म", "y" to "य", "r" to "र", "l" to "ल", "v" to "व", "w" to "व", "s" to "स", "h" to "ह",
        "f" to "फ़", "z" to "ज़", "q" to "क", "x" to "क्स",
    )

    /** Common name words, honorifics and relations, spelled the usual way. */
    private val WORDS = mapOf(
        "shri" to "श्री", "shree" to "श्री", "sri" to "श्री", "smt" to "श्रीमती", "kum" to "कुमारी", "dr" to "डॉ", "mr" to "मि", "mrs" to "मिसेज़",
        "ji" to "जी", "bhai" to "भाई", "ben" to "बेन", "behen" to "बहन", "family" to "परिवार", "and" to "और",
        "kaka" to "काका", "kaki" to "काकी", "masi" to "मासी", "mama" to "मामा", "mami" to "मामी", "fai" to "फ़ई", "foi" to "फ़ोई",
        "uncle" to "अंकल", "aunty" to "आंटी", "auntie" to "आंटी", "sir" to "सर", "madam" to "मैडम", "mummy" to "मम्मी", "papa" to "पापा",
        "patel" to "पटेल", "shah" to "शाह", "mehta" to "मेहता", "desai" to "देसाई", "joshi" to "जोशी", "bhatt" to "भट्ट",
        "trivedi" to "त्रिवेदी", "pandya" to "पंड्या", "parikh" to "पारिख", "modi" to "मोदी", "gandhi" to "गांधी", "kumar" to "कुमार",
        "sharma" to "शर्मा", "verma" to "वर्मा", "gupta" to "गुप्ता", "singh" to "सिंह", "jain" to "जैन", "agarwal" to "अग्रवाल",
        "kajiwala" to "काजीवाला", "rahul" to "राहुल", "rakesh" to "राकेश", "ramesh" to "रमेश", "suresh" to "सुरेश", "mahesh" to "महेश",
        "dinesh" to "दिनेश", "rajesh" to "राजेश", "kajal" to "काजल", "krishna" to "कृष्णा", "amit" to "अमित", "anand" to "आनंद",
        "ajay" to "अजय", "vijay" to "विजय", "sanjay" to "संजय", "jay" to "जय", "bharat" to "भरत", "nayan" to "नयन", "parth" to "पार्थ",
        "rita" to "रीटा", "priya" to "प्रिया", "pooja" to "पूजा", "neha" to "नेहा", "kiran" to "किरण", "ravi" to "रवि", "hari" to "हरि",
        "dev" to "देव", "prem" to "प्रेम", "raj" to "राज", "amantran" to "आमंत्रण",
    )

    private val SUFFIXES = listOf("bhai", "ben", "kumar", "ji", "kaka", "masi")
    private val LATIN_WORD = Regex("[A-Za-z]+")
    private val NO_ANUSVARA = setOf("y", "r", "l", "v", "w", "h", "n", "m")

    /** [text] with every English-letter word written in [lang]'s letters; other text is kept. */
    fun toScript(text: String, lang: Lang): String {
        if (lang == Lang.EN) return text
        val deva = LATIN_WORD.replace(text) { m -> word(m.value.lowercase()) }
        return if (lang == Lang.GU) toGujarati(deva) else deva
    }

    private sealed interface Sound
    private data class C(val latin: String) : Sound
    private data class V(val latin: String) : Sound

    private fun parse(w: String): List<Sound> {
        val out = mutableListOf<Sound>()
        var i = 0
        while (i < w.length) {
            val rest = w.substring(i)
            // A final "y" after a consonant sounds like "ee": Sunny, Dolly.
            if (rest == "y" && out.lastOrNull() is C) {
                out += V("ee"); i++; continue
            }
            val c = (3 downTo 1).firstNotNullOfOrNull { n -> rest.take(n).takeIf { it.length == n && it in CONSONANTS } }
            if (c != null) { out += C(c); i += c.length; continue }
            val v = (2 downTo 1).firstNotNullOfOrNull { n -> rest.take(n).takeIf { it.length == n && it in VOWELS } }
            if (v != null) { out += V(v); i += v.length; continue }
            i++
        }
        return out
    }

    private fun word(w: String): String {
        WORDS[w]?.let { return it }
        // Joined endings like Bharatbhai or Rajeshkumar: spell the name and the ending apart.
        SUFFIXES.firstOrNull { w.endsWith(it) && w.length > it.length + 1 }?.let { return word(w.dropLast(it.length)) + WORDS.getValue(it) }
        val units = parse(w).toMutableList()
        if (units.isEmpty()) return w
        val vowels = units.indices.filter { units[it] is V }
        // A short name with one "a" between consonants is usually a long "aa": Raj, Ram, Shah, Dad.
        if (vowels.size == 1 && (units[vowels[0]] as V).latin == "a" && vowels[0] > 0 && units.last() is C && (units.last() as C).latin != "y") {
            units[vowels[0]] = V("aa")
        }
        // Names ending in a, i or u usually end long: Neha, Joshi, Raju.
        (units.last() as? V)?.let { last ->
            if (units.size > 1 && units[units.size - 2] is C) {
                units[units.size - 1] = when (last.latin) { "a" -> V("aa"); "i" -> V("ee"); "u" -> V("oo"); else -> last }
            }
        }
        val sb = StringBuilder()
        units.forEachIndexed { i, u ->
            val prev = units.getOrNull(i - 1)
            val next = units.getOrNull(i + 1)
            when (u) {
                is V -> {
                    val v = VOWELS.getValue(u.latin)
                    sb.append(if (prev is C) v.matra else v.independent)
                }
                is C -> {
                    // "n" or "m" before another consonant is a nasal dot: Sanjay, Pankaj, Hemant.
                    if ((u.latin == "n" || u.latin == "m") && prev is V && next is C && next.latin !in NO_ANUSVARA) {
                        sb.append("ं")
                    } else {
                        sb.append(CONSONANTS.getValue(u.latin))
                        if (next is C) sb.append("्")
                    }
                }
            }
        }
        return sb.toString()
    }

    /** Gujarati letters sit at the same places as Devanagari ones, 0x180 further on. */
    private fun toGujarati(deva: String): String = buildString {
        for (ch in deva) {
            when {
                ch == '़' -> {} // Gujarati has no nukta: फ़ is written ફ.
                ch in 'ँ'..'ॿ' -> append((ch.code + 0x180).toChar())
                else -> append(ch)
            }
        }
    }
}
