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
        "aakash" to "आकाश", "akash" to "आकाश", "prakash" to "प्रकाश", "vikas" to "विकास", "kailash" to "कैलाश", "vishal" to "विशाल",
        "kunal" to "कुणाल", "karan" to "करण", "harsh" to "हर्ष", "yash" to "यश", "aditi" to "अदिति", "bhavna" to "भावना",
        "bhavesh" to "भावेश", "krupa" to "कृपा", "rutvik" to "ऋत्विक", "nirav" to "नीरव", "lalit" to "ललित", "meena" to "मीना",
        "geeta" to "गीता", "sita" to "सीता", "sunita" to "सुनीता", "anita" to "अनीता", "kavita" to "कविता",
        "mahendra" to "महेंद्र", "narendra" to "नरेंद्र", "jayesh" to "जयेश", "hitesh" to "हितेश", "paresh" to "परेश",
    )

    /** Endings joined to a name ("Bharatbhai", "Rajeshkumar"), spelled apart from it. */
    val SUFFIXES = listOf("bhai", "ben", "kumar", "ji", "kaka", "masi")
    private val LATIN_WORD = Regex("[A-Za-z]+")
    private val NO_ANUSVARA = setOf("y", "r", "l", "v", "w", "h", "n", "m")

    /** True when [word] has a set spelling in the dictionary. */
    fun knows(word: String): Boolean {
        val w = word.lowercase()
        // "Bharatbhai" is known when "Bharat" is.
        return WORDS.containsKey(w) || SUFFIXES.any { w.endsWith(it) && w.length > it.length + 1 && knows(w.dropLast(it.length)) }
    }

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
    /**
     * A name or short phrase written in [lang]'s letters, whatever letters it's in now: spelled
     * from English letters, moved between Hindi and Gujarati letters, or written in English letters.
     */
    fun write(text: String, lang: Lang): String = when (lang) {
        Lang.EN -> toLatin(text)
        else -> shift(toScript(text, lang), lang)
    }

    /**
     * Hindi letters as Gujarati ones or the other way round; the two scripts sit 0x180 apart.
     * The danda "।" becomes a full stop in Gujarati; "॥" is used in both and stays.
     */
    fun shift(text: String, lang: Lang): String = buildString {
        for (c in text) {
            when {
                lang == Lang.GU && c == '।' -> append('.')
                lang == Lang.GU && c == '़' -> {}
                lang == Lang.GU && c in 'ँ'..'ॣ' -> append((c.code + 0x180).toChar())
                lang == Lang.GU && c in '०'..'९' -> append((c.code + 0x180).toChar())
                lang == Lang.HI && c in 'ઁ'..'ૣ' -> append((c.code - 0x180).toChar())
                lang == Lang.HI && c in '૦'..'૯' -> append((c.code - 0x180).toChar())
                else -> append(c)
            }
        }
    }

    private val LATIN_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh",
        'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d",
        'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r",
        'ल' to "l", 'ळ' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )
    private val LATIN_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai",
        'ओ' to "o", 'औ' to "au", 'ऑ' to "o",
    )
    private val LATIN_SIGNS = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o",
        'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e",
    )

    /**
     * Hindi or Gujarati words in English letters, the way names are usually spelled: "शर्मा" →
     * "Sharma", "પાર્થ" → "Parth", "गणेशाय नमः" → "Ganeshay Namah". Each word is capitalised.
     */
    fun toLatin(text: String): String {
        val deva = shift(text, Lang.HI)
        return Regex("[\\u0900-\\u0963\\u0970-\\u097F]+").replace(deva) { m ->
            // Names in the dictionary are spelled the usual way ("अग्रवाल" → "Agarwal").
            KNOWN_LATIN[m.value]?.replaceFirstChar { it.uppercase() } ?: latinWord(m.value)
        }
    }

    private val KNOWN_LATIN: Map<String, String> by lazy {
        // The first spelling listed is the usual one ("Shri", not "Shree").
        WORDS.entries.groupBy { it.value }.mapValues { (_, e) -> e.first().key }
    }

    private fun latinWord(w: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val next = w.getOrNull(i + 1)
            val nukta = next == '़'
            val cons = when {
                nukta && c == 'ज' -> "z"
                nukta && c == 'फ' -> "f"
                nukta && c == 'ड' -> "r"
                nukta && c == 'ढ' -> "rh"
                else -> LATIN_CONSONANTS[c]
            }
            when {
                cons != null -> {
                    sb.append(cons)
                    i += if (nukta) 2 else 1
                    val after = w.getOrNull(i)
                    when {
                        after == '्' -> i++
                        after != null && after in LATIN_SIGNS -> {
                            // A long vowel at the end of a word is written short: "Sharma", "Joshi".
                            val sign = LATIN_SIGNS.getValue(after)
                            sb.append(if (i == w.length - 1) sign.replace("ee", "i").replace("oo", "u") else sign)
                            i++
                        }
                        // The "a" every letter carries is silent at the end of a word ("Parth",
                        // "Amit") and between a vowel and a syllable with its own vowel ("Mehta").
                        i < w.length && w[i] !in "ंँः" -> {
                            val nextHasVowel = w.getOrNull(if (w.getOrNull(i + 1) == '़') i + 2 else i + 1) in LATIN_SIGNS
                            val afterVowel = sb.length > cons.length && sb[sb.length - cons.length - 1] in "aeiou"
                            if (!(afterVowel && nextHasVowel)) sb.append('a')
                        }
                        i < w.length -> sb.append('a')
                        sb.length == cons.length -> sb.append('a')
                    }
                }
                c in LATIN_VOWELS -> {
                    val v = LATIN_VOWELS.getValue(c)
                    sb.append(if (i == w.length - 1) v.replace("ee", "i").replace("oo", "u") else v)
                    i++
                }
                c == 'ं' || c == 'ँ' -> { sb.append(if (w.getOrNull(i + 1) in setOf('प', 'ब', 'भ', 'म')) "m" else "n"); i++ }
                c == 'ः' -> { sb.append('h'); i++ }
                else -> i++
            }
        }
        return sb.toString().replaceFirstChar { it.uppercase() }
    }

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
