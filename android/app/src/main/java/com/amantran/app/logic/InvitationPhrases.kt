package com.amantran.app.logic

import com.amantran.app.model.Lang

/**
 * The fixed language of Indian invitations, in English, Hindi and Gujarati: how people greet,
 * address and sign off, and the honorifics around names. These have set equivalents that a
 * general translator gets wrong word by word ("सप्रेम" left as it is, "{name} जी" as "{name}g",
 * "समस्त परिवार" as "All family", "લિ." as "Ltd."), so the message translator writes them from
 * here instead. Every entry is a whole category of usage, not a fix for one message.
 */
object InvitationPhrases {
    /** One expression in the three languages; [aliases] are other ways of writing it. */
    class Phrase(val en: String, val hi: String, val gu: String, vararg aliases: String) {
        val forms: List<String> = listOf(en, hi, gu) + aliases
        fun of(lang: Lang) = when (lang) {
            Lang.EN -> en
            Lang.HI -> hi
            Lang.GU -> gu
        }
    }

    /** Respectful words written after a name: "{name} ji", "Rameshbhai", "{name} Masi". */
    val SUFFIXES = listOf(
        Phrase("ji", "जी", "જી"),
        Phrase("bhai", "भाई", "ભાઈ", "bhaiya"),
        Phrase("ben", "बेन", "બેન", "behen", "बहन", "બહેન"),
        Phrase("Saheb", "साहब", "સાહેબ", "sahab", "साहेब"),
        Phrase("Kaka", "काका", "કાકા"),
        Phrase("Kaki", "काकी", "કાકી"),
        Phrase("Masi", "मासी", "માસી", "mausi", "मौसी"),
        Phrase("Mama", "मामा", "મામા"),
        Phrase("Mami", "मामी", "મામી"),
        Phrase("Foi", "बुआ", "ફોઈ", "fai", "ફઈ"),
        Phrase("Dada", "दादा", "દાદા"),
        Phrase("Uncle", "अंकल", "અંકલ"),
        Phrase("Aunty", "आंटी", "આંટી", "auntie"),
        Phrase("Sir", "सर", "સર"),
        Phrase("Madam", "मैडम", "મેડમ"),
    )

    /** Titles written before a name. */
    val PREFIXES = listOf(
        Phrase("Shri", "श्री", "શ્રી", "shree", "sri", "श्रीमान"),
        Phrase("Mr.", "श्री", "શ્રી", "mr"),
        Phrase("Smt.", "श्रीमती", "શ્રીમતી", "smt", "shrimati"),
        Phrase("Mrs.", "श्रीमती", "શ્રીમતી", "mrs"),
        Phrase("Kum.", "कुमारी", "કુમારી", "kum", "कु.", "કુ."),
        Phrase("Dr.", "डॉ.", "ડૉ.", "dr", "डॉ", "ડૉ"),
        Phrase("Chi.", "चि.", "ચિ.", "chi"),
        Phrase("Ayu.", "आयु.", "આયુ.", "ayu"),
        Phrase("Late", "स्व.", "સ્વ.", "स्वर्गीय", "સ્વર્ગસ્થ"),
    )

    /** Ways to open a message, before the guest's name. */
    val GREETINGS = listOf(
        Phrase("Dear", "प्रिय", "પ્રિય"),
        Phrase("Respected", "आदरणीय", "આદરણીય", "esteemed", "सम्माननीय", "पूज्य", "પૂજ્ય"),
        Phrase("Honourable", "माननीय", "માનનીય", "honorable"),
        Phrase("Namaste", "नमस्ते", "નમસ્તે"),
        Phrase("Namaskar", "नमस्कार", "નમસ્કાર"),
        Phrase("Jai Shri Krishna", "जय श्री कृष्ण", "જય શ્રી કૃષ્ણ", "jai shree krishna", "जय श्रीकृष्ण"),
        Phrase("Jai Shri Ganesh", "जय श्री गणेश", "જય શ્રી ગણેશ", "jai shree ganesh"),
        Phrase("Jai Jinendra", "जय जिनेन्द्र", "જય જિનેન્દ્ર", "जय जिनेंद्र"),
        Phrase("Jai Swaminarayan", "जय स्वामिनारायण", "જય સ્વામિનારાયણ", "जय स्वामीनारायण"),
        Phrase("Ram Ram", "राम राम", "રામ રામ"),
        Phrase("Radhe Radhe", "राधे राधे", "રાધે રાધે"),
    )

    /** Ways to sign off, each on a line of its own. */
    val CLOSINGS = listOf(
        Phrase("With love", "सप्रेम", "સપ્રેમ", "with lots of love", "lots of love", "love", "प्रेम सहित"),
        Phrase("Warm regards", "सादर", "સાદર", "with regards", "regards", "kind regards", "best regards", "warmest regards"),
        Phrase("Thank you", "धन्यवाद", "આભાર", "thanks", "thank you so much", "शुक्रिया", "आभार", "ધન્યવાદ"),
        Phrase("With best wishes", "शुभाकांक्षी", "શુભેચ્છક", "best wishes", "well-wishers", "well wishers", "शुभेच्छु", "શુભાકાંક્ષી"),
        Phrase("Yours sincerely", "विनीत", "વિનીત", "sincerely", "yours truly", "yours faithfully", "भवदीय"),
        Phrase("Looking forward to seeing you", "दर्शनाभिलाषी", "દર્શનાભિલાષી", "awaiting your presence", "eagerly awaiting your presence", "दर्शनाभिलाषी"),
        Phrase("From", "निवेदक", "લિ.", "लि.", "લિ", "લિખિતંગ"),
        Phrase("With best compliments from", "शुभकामनाओं सहित", "શુભકામનાઓ સહિત", "with best compliments", "with compliments from"),
    )

    /**
     * Set expressions of invitations, wherever they are in a sentence. The phone's translator
     * takes them word by word: "आपकी प्रतीक्षा रहेगी" as "You will wait", "जरूर आवजो" as
     * "Need to come", "Mr. & Mrs." as "श्री एंड मिसेज".
     */
    val FORMULAS = listOf(
        Phrase("you and your family are cordially invited", "आप सपरिवार सादर आमंत्रित हैं", "આપ સહપરિવાર સાદર આમંત્રિત છો",
            "you are cordially invited with your family", "आप सपरिवार आमंत्रित हैं", "आप सपरिवार सादर आमंत्रित है", "આપને સહપરિવાર સાદર આમંત્રણ છે"),
        Phrase("we look forward to welcoming you", "आपकी प्रतीक्षा रहेगी", "આપની રાહ જોઈશું",
            "we will be waiting for you", "आपका इंतज़ार रहेगा", "आपका इंतजार रहेगा", "આપની પ્રતીક્ષા રહેશે"),
        Phrase("this is our humble request", "यही हमारी विनती है", "એ જ અમારી વિનંતી છે", "यही हमारा निवेदन है", "એ જ અમારી નમ્ર વિનંતી છે"),
        Phrase("your presence is requested", "आपकी उपस्थिति प्रार्थनीय है", "આપની હાજરી પ્રાર્થનીય છે"),
        Phrase("please bless the couple", "वर-वधू को आशीर्वाद प्रदान करें", "નવદંપતિને આશીર્વાદ આપશો",
            "नवदंपति को आशीर्वाद दें", "वर-वधू को आशीर्वाद दें", "નવદંપતિને આશીર્વાદ આપો"),
        Phrase("do come", "ज़रूर आइए", "જરૂર આવજો", "please do come", "जरूर आइए", "ज़रूर आना", "जरूर आना", "ज़रूर पधारें", "जरूर पधारें", "જરૂર પધારજો", "અવશ્ય પધારજો", "અવશ્ય આવજો"),
        Phrase("Mr. & Mrs.", "श्री एवं श्रीमती", "શ્રી અને શ્રીમતી", "mr and mrs", "mr. and mrs.", "mr & mrs"),
    )

    /** Titles that open an invitation on a line of their own. */
    val TITLES = listOf(
        Phrase("Shubh Vivah", "शुभ विवाह", "શુભ લગ્ન", "શુભ વિવાહ", "शुभ लग्न"),
        Phrase("Wedding Invitation", "विवाह निमंत्रण", "લગ્ન આમંત્રણ"),
        Phrase("Shubh Lagna", "शुभ लग्न", "શુભ લગ્ન"),
    )

    /**
     * Respectful verbs the phone's translator doesn't know ("પધારશો" came back as "congested",
     * "पधारकर" as "go") and "with family" written as one word, said plainly with the same meaning
     * before translating.
     */
    val PLAIN_WORDS: Map<Lang, List<Pair<Regex, String>>> = mapOf(
        // "newly-wed" came back as "नए बुध" (new Wednesday); "the passing of" as "passing an exam".
        Lang.EN to listOf(
            "newly-wed" to "newly married", "newlywed" to "newly married", "passing of" to "demise of", "passed away" to "died",
        ).map { (a, b) -> Regex("(?i)(?<![A-Za-z])$a(?![A-Za-z])") to b },
        Lang.GU to listOf(
            "પધારશોજી" to "આવશો", "પધારશો" to "આવશો", "પધારજો" to "આવજો", "પધારવા" to "આવવા", "પધારીને" to "આવીને",
            "પધારી" to "આવીને", "પધારો" to "આવો", "પધારે" to "આવે", "સહપરિવાર" to "પરિવાર સાથે", "સપરિવાર" to "પરિવાર સાથે",
            "નિર્ધાર્યા" to "નક્કી કર્યા", "નિર્ધારેલ" to "નક્કી કરેલ", "સુપુત્રી" to "પુત્રી", "સુપુત્ર" to "પુત્ર",
            "મંગળ પ્રસંગ" to "શુભ પ્રસંગ",
        ).map { (a, b) -> Regex("(?<![\\u0A80-\\u0AFF])$a(?![\\u0A80-\\u0AFF])") to b },
        Lang.HI to listOf(
            "पधारकर" to "आकर", "पधारें" to "आएं", "पधारिए" to "आइए", "पधारना" to "आना", "पधारे" to "आए", "पधारो" to "आओ",
            "सपरिवार" to "परिवार सहित", "सुपुत्री" to "पुत्री", "सुपुत्र" to "पुत्र", "मंगल अवसर" to "शुभ अवसर",
            "परमपिता परमेश्वर" to "ईश्वर",
        ).map { (a, b) -> Regex("(?<![\\u0900-\\u097F])$a(?![\\u0900-\\u097F])") to b },
    )

    fun plain(text: String, lang: Lang): String =
        PLAIN_WORDS[lang].orEmpty().fold(text) { t, (re, to) -> re.replace(t, to) }

    // ---------- Finding them ----------

    private fun norm(s: String) = s.trim().lowercase().trimEnd('.', ',', ':', '!', '।')

    /** The phrase in [list] that [text] is, in any of the three languages. */
    fun find(list: List<Phrase>, text: String): Phrase? {
        val t = norm(text)
        if (t.isEmpty()) return null
        return list.firstOrNull { p -> p.forms.any { norm(it) == t } }
    }

    /** All spellings in [list], longest first, as a regex alternation. */
    fun alternation(list: List<Phrase>): String =
        list.flatMap { it.forms }.distinct().sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) + if (it.endsWith(".")) "" else "\\.?" }

    // ---------- Family signatures ----------

    private val FAMILY_EN = Regex("^(?:the\\s+)?(?:(entire|whole)\\s+)?(?:([A-Z][\\p{L}]+(?:\\s+[A-Z][\\p{L}]+)?)\\s+)?family$", RegexOption.IGNORE_CASE)
    private val FAMILY_HI = Regex("^(?:(समस्त|सम्पूर्ण|संपूर्ण)\\s+)?(?:([\\u0900-\\u097F]+(?:\\s+[\\u0900-\\u097F]+)?)\\s+)?परिवार$")
    private val FAMILY_GU = Regex("^(?:(સમસ્ત|સંપૂર્ણ)\\s+)?(?:([\\u0A80-\\u0AFF]+(?:\\s+[\\u0A80-\\u0AFF]+)?)\\s+)?(?:પરિવાર|કુટુંબ)$")

    /** "The Shah Family", "समस्त शर्मा परिवार", "સમસ્ત પરિવાર" as a sign-off, in [to]; null if [line] isn't one. */
    fun family(line: String, to: Lang): String? {
        val t = line.trim()
        val m = FAMILY_EN.find(t) ?: FAMILY_HI.find(t) ?: FAMILY_GU.find(t) ?: return null
        val whole = m.groupValues[1].isNotEmpty()
        val name = m.groupValues[2]
        // Only a family name: not "our family" or "my whole family".
        if (name.isNotEmpty() && (name.lowercase() in setOf("our", "my", "your", "all", "the", "and") || name in setOf("हमारा", "आपका", "હમારો", "અમારો", "આપનો"))) return null
        if (name.isEmpty() && !whole) return null
        val written = if (name.isEmpty()) "" else Translit.write(name, to)
        return when (to) {
            Lang.EN -> when {
                name.isEmpty() -> "The whole family"
                whole -> "The entire $written family"
                else -> "The $written Family"
            }
            Lang.HI -> listOf(if (whole) "समस्त" else "", written, "परिवार").filter { it.isNotEmpty() }.joinToString(" ")
            Lang.GU -> listOf(if (whole) "સમસ્ત" else "", written, "પરિવાર").filter { it.isNotEmpty() }.joinToString(" ")
        }
    }

    // ---------- Times ----------

    private val TIME_EN = Regex("(?i)(?<![\\d:])(\\d{1,2})(?:[:.](\\d{2}))?\\s*([ap])\\.?\\s?m\\.?(?![a-z])")
    private val TIME_HI = Regex("(सुबह|सवेरे|प्रातः|दोपहर|शाम|सायं|रात|रात्रि)\\s*(?:के\\s+)?([0-9०-९]{1,2})(?:[:.]([0-9०-९]{2}))?\\s*(?:बजे)?")
    private val TIME_GU = Regex("(સવારે|બપોરે|સાંજે|રાત્રે)\\s*([0-9૦-૯]{1,2})(?:[:.]([0-9૦-૯]{2}))?\\s*(?:વાગ્યે|વાગે|કલાકે)?")

    /** A clock time with its part of the day, found in a message; [from] for a range like "4 to 6 PM". */
    class Time(val range: IntRange, val hour: Int, val minute: String?, val from: String? = null) {
        fun write(lang: Lang): String {
            val clock = hour12() + (minute?.let { ":$it" } ?: "")
            val part = part()
            return when (lang) {
                Lang.EN -> (from?.let { "$it to " } ?: "") + "$clock ${if (hour < 12) "AM" else "PM"}"
                Lang.HI -> "${listOf("सुबह", "दोपहर", "शाम", "रात")[part]} " + (from?.let { "$it से " } ?: "") + "$clock बजे" + (if (from != null) " तक" else "")
                Lang.GU -> "${listOf("સવારે", "બપોરે", "સાંજે", "રાત્રે")[part]} " + (from?.let { "$it થી " } ?: "") + "$clock " + (if (from != null) "વાગ્યા સુધી" else "વાગ્યે")
            }
        }

        private fun hour12() = (if (hour % 12 == 0) 12 else hour % 12).toString()

        /** 0 morning, 1 afternoon, 2 evening, 3 night. */
        private fun part() = when (hour) {
            in 4..11 -> 0
            in 12..15 -> 1
            in 16..19 -> 2
            else -> 3
        }
    }

    private fun digits(s: String) = s.map { c ->
        when (c) {
            in '०'..'९' -> '0' + (c - '०')
            in '૦'..'૯' -> '0' + (c - '૦')
            else -> c
        }
    }.joinToString("")

    /** The clock times in [text]: "7:30 PM", "शाम 6 बजे", "સવારે 9:30". */
    fun times(text: String): List<Time> {
        val out = mutableListOf<Time>()
        TIME_EN.findAll(text).forEach { m ->
            val h = m.groupValues[1].toInt()
            if (h !in 1..12) return@forEach
            // "from 4 to 6 PM", "4-6 PM": the first hour belongs to the same time.
            val before = Regex("(?i)(?:from\\s+)?(\\d{1,2}(?::\\d{2})?)\\s*(?:to|-|–)\\s*$").find(text.substring(0, m.range.first))
            val start = before?.range?.first ?: m.range.first
            out += Time(start..m.range.last, (h % 12) + if (m.groupValues[3].lowercase() == "p") 12 else 0, m.groupValues[2].ifEmpty { null }, before?.groupValues?.get(1))
        }
        for ((re, parts) in listOf(
            TIME_HI to mapOf("सुबह" to 0, "सवेरे" to 0, "प्रातः" to 0, "दोपहर" to 1, "शाम" to 2, "सायं" to 2, "रात" to 3, "रात्रि" to 3),
            TIME_GU to mapOf("સવારે" to 0, "બપોરે" to 1, "સાંજે" to 2, "રાત્રે" to 3),
        )) {
            re.findAll(text).forEach { m ->
                val h = digits(m.groupValues[2]).toInt()
                if (h !in 1..12) return@forEach
                val h24 = when (parts.getValue(m.groupValues[1])) {
                    0 -> if (h == 12) 0 else h
                    1 -> if (h == 12) 12 else if (h <= 5) h + 12 else h
                    2 -> if (h == 12) 12 else h + 12
                    else -> if (h == 12) 0 else if (h <= 3) h else h + 12
                }
                out += Time(m.range, h24, m.groupValues[3].ifEmpty { null }?.let(::digits))
            }
        }
        return out.sortedBy { it.range.first }
    }

    // ---------- Hinglish ----------

    /** Common Hindi words as people type them in English letters, and how they're written. */
    val HINGLISH = mapOf(
        "hai" to "है", "hain" to "हैं", "ho" to "हो", "ka" to "का", "ki" to "की", "ke" to "के", "ko" to "को", "se" to "से",
        "mein" to "में", "me" to "में", "main" to "में", "aur" to "और", "bhi" to "भी", "nahi" to "नहीं", "nahin" to "नहीं",
        "aap" to "आप", "aapko" to "आपको", "aapka" to "आपका", "aapki" to "आपकी", "aapke" to "आपके", "sab" to "सब",
        "sabko" to "सबको", "sabhi" to "सभी", "hum" to "हम", "hamari" to "हमारी", "humari" to "हमारी", "hamare" to "हमारे",
        "humare" to "हमारे", "hamara" to "हमारा", "humara" to "हमारा", "mera" to "मेरा", "meri" to "मेरी", "mere" to "मेरे",
        "beti" to "बेटी", "beta" to "बेटा", "bete" to "बेटे", "shaadi" to "शादी", "shadi" to "शादी", "zaroor" to "ज़रूर",
        "zarur" to "ज़रूर", "jarur" to "ज़रूर", "jaroor" to "ज़रूर", "aana" to "आना", "aaiye" to "आइए", "aaiyega" to "आइएगा",
        "aayiye" to "आइए", "padharein" to "पधारें", "dhanyavaad" to "धन्यवाद", "dhanyavad" to "धन्यवाद", "dhanyawad" to "धन्यवाद",
        "parivar" to "परिवार", "ghar" to "घर", "par" to "पर", "ji" to "जी", "saath" to "साथ", "sath" to "साथ", "liye" to "लिए",
        "kripya" to "कृपया", "din" to "दिन", "shaam" to "शाम", "sham" to "शाम", "subah" to "सुबह", "raat" to "रात",
        "baje" to "बजे", "khushi" to "खुशी", "badhai" to "बधाई", "nimantran" to "निमंत्रण", "samaroh" to "समारोह",
        "hoga" to "होगा", "hogi" to "होगी", "rahe" to "रहे", "raha" to "रहा", "rahi" to "रही", "karein" to "करें",
        "kare" to "करे", "karna" to "करना", "jaroor" to "ज़रूर", "aashirwad" to "आशीर्वाद", "ashirwad" to "आशीर्वाद",
        "vivah" to "विवाह", "sagai" to "सगाई", "janamdin" to "जन्मदिन", "yahan" to "यहाँ", "wahan" to "वहाँ", "aaj" to "आज",
        "kal" to "कल", "tak" to "तक", "abhi" to "अभी", "bahut" to "बहुत", "sabse" to "सबसे", "pyaar" to "प्यार", "pyar" to "प्यार",
    )

    /** Words that only Hindi written in English letters uses (not "me", "main", "par" or "ji"). */
    private val HINGLISH_ONLY = setOf("hai", "hain", "ka", "ki", "ke", "ko", "se", "mein", "aur", "nahi", "nahin", "aap", "aapko",
        "hamari", "humari", "hamare", "humare", "sabko", "zaroor", "zarur", "jarur", "aana", "shaadi", "dhanyavaad", "dhanyavad", "hoga", "hogi")

    /** True when a message in English letters is really Hindi (Hinglish): "aap sabko zaroor aana hai". */
    fun isHinglish(text: String): Boolean {
        val words = Regex("[A-Za-z]+").findAll(text.replace(Regex("\\{[a-z_][a-z0-9_]*\\}"), " ")).map { it.value.lowercase() }.toList()
        if (words.size < 4) return false
        val hindi = words.count { it in HINGLISH_ONLY }
        return hindi >= 3 && hindi * 4 >= words.size
    }

    /** The Hindi words of a Hinglish message written in Hindi letters; English words stay as they are. */
    fun hinglishToHindi(text: String): String =
        Regex("[A-Za-z]+").replace(text) { m -> HINGLISH[m.value.lowercase()] ?: m.value }
}
