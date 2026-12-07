package com.amantran.app.logic

import com.amantran.app.model.NumberStatus
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType

data class PhoneCheck(
    val status: NumberStatus,
    /** International form, e.g. +919876543210. Null when the number can't be used. */
    val e164: String? = null,
    val country: String? = null,
    /** Display form, e.g. +91 98765 43210. */
    val display: String? = null,
)

object Phone {
    private val util: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }

    private fun classify(candidate: String, defaultRegion: String?, assumed: Boolean): PhoneCheck? {
        val parsed = try {
            util.parse(candidate, defaultRegion ?: "ZZ")
        } catch (_: Exception) {
            return null
        }
        if (!util.isValidNumber(parsed)) return null
        val region = util.getRegionCodeForNumber(parsed)
        val type = util.getNumberType(parsed)
        val status = when {
            region == "US" -> NumberStatus.US
            type == PhoneNumberType.FIXED_LINE -> NumberStatus.LANDLINE
            assumed -> NumberStatus.ASSUMED_CC
            else -> NumberStatus.VALID
        }
        return PhoneCheck(
            status = status,
            e164 = util.format(parsed, PhoneNumberFormat.E164),
            country = region,
            display = util.format(parsed, PhoneNumberFormat.INTERNATIONAL),
        )
    }

    private val INDIAN_MOBILE = Regex("^[6-9]\\d{9}$")
    private val INDIAN_MOBILE_TRUNK = Regex("^0[6-9]\\d{9}$")
    private val INDIAN_MOBILE_CC = Regex("^91[6-9]\\d{9}$")

    /** An extension at the end, e.g. "ext 12", "x12" or "#12"; WhatsApp has no use for it. */
    private val EXTENSION = Regex("(?i)\\s*(?:ext\\.?|extn\\.?|extension|x|#)\\s*\\d{1,6}\\s*$")

    /** Written the American way, "(617) 555-1234": a US or Canadian number missing its +1. */
    private val NORTH_AMERICAN = Regex("^\\(\\s*[2-9]\\d{2}\\s*\\)\\s*\\d{3}\\s*[-.\\u2010-\\u2013\\s]\\s*\\d{4}$")

    /**
     * Only the digits (in any script: ९८२५० becomes 98250) and a leading +. Spaces of every kind,
     * invisible marks, dashes, brackets, dots and slashes are dropped.
     */
    private fun compact(raw: String): String {
        val out = StringBuilder()
        for (c in raw) {
            val d = Character.digit(c, 10)
            when {
                d >= 0 -> out.append('0' + d)
                c == '+' || c == '＋' -> if (out.isEmpty()) out.append('+')
            }
        }
        return out.toString()
    }

    /**
     * Normalises a phone number as typed in a contact list. Numbers without a country code are
     * only accepted when they look like Indian mobiles (10 digits starting with 6-9), and are
     * marked "+91 added" for the host to confirm. Numbers written the American way, "(617) 555-1234",
     * are never given +91: they need their country code.
     */
    fun check(raw: String?, defaultRegion: String = "IN"): PhoneCheck {
        val trimmed = (raw ?: "").trim().replace(EXTENSION, "")
        val compact = compact(trimmed)
        if (compact.none { it.isDigit() }) return PhoneCheck(NumberStatus.INVALID)
        val invalid = PhoneCheck(NumberStatus.INVALID)

        val international = when {
            compact.startsWith("+") -> compact
            compact.startsWith("00") -> "+" + compact.substring(2)
            else -> null
        }
        if (international != null) return classify(international, null, false) ?: invalid

        val digits = compact
        if (NORTH_AMERICAN.matches(trimmed)) return PhoneCheck(NumberStatus.NEEDS_CC)
        if (defaultRegion == "IN") {
            if (INDIAN_MOBILE.matches(digits)) return classify(digits, "IN", true) ?: invalid
            if (INDIAN_MOBILE_TRUNK.matches(digits)) return classify(digits.substring(1), "IN", true) ?: invalid
            if (INDIAN_MOBILE_CC.matches(digits)) return classify("+$digits", null, false) ?: invalid
        }

        // A national landline written with its trunk 0, e.g. 0261 222 3344.
        if (digits.startsWith("0")) {
            val national = classify(digits, defaultRegion, false)
            if (national?.status == NumberStatus.LANDLINE) return national
        }
        if (digits.length in 8..15) return PhoneCheck(NumberStatus.NEEDS_CC)
        return invalid
    }

    /** Digits only, as WhatsApp uses in chat ids: "+91 98765 43210" -> "919876543210". */
    fun digits(value: String?): String = value?.let { compact(it).removePrefix("+") } ?: ""

    /** The last ten digits, which identify a number whichever way its country code was written. */
    fun last10(value: String?): String = digits(value).let { if (it.length > 10) it.takeLast(10) else it }
}
