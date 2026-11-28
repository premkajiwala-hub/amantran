package com.amantran.app.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The language of the app's own screens, chosen by the host (separate from the message's
 * language). Every label is written in English, Hindi and Gujarati right where it's used, with
 * [t]; changing [lang] redraws the screens straight away.
 */
object L10n {
    var lang: Lang by mutableStateOf(Lang.EN)
}

/** Picks the text for the app's current language. */
fun t(en: String, hi: String, gu: String): String = when (L10n.lang) {
    Lang.EN -> en
    Lang.HI -> hi
    Lang.GU -> gu
}

/** The step's name in the app's language. */
val Step.label: String
    get() = when (this) {
        Step.CARD -> t("Your card", "आपका कार्ड", "તમારું કાર્ડ")
        Step.GUESTS -> t("Guests", "मेहमान", "મહેમાનો")
        Step.NAMES -> t("Check names", "नाम जाँचें", "નામ તપાસો")
        Step.FUNCTIONS -> t("Functions & groups", "समारोह और समूह", "પ્રસંગો અને જૂથો")
        Step.MESSAGE -> t("Message", "संदेश", "સંદેશ")
        Step.SEND -> t("Send", "भेजें", "મોકલો")
    }

/** Short name for buttons such as "Continue to guests". */
val Step.shortLabel: String
    get() = when (this) {
        Step.CARD -> t("card", "कार्ड", "કાર્ડ")
        Step.GUESTS -> t("guests", "मेहमान", "મહેમાનો")
        Step.NAMES -> t("names", "नाम", "નામ")
        Step.FUNCTIONS -> t("functions", "समारोह", "પ્રસંગો")
        Step.MESSAGE -> t("message", "संदेश", "સંદેશ")
        Step.SEND -> t("send", "भेजना", "મોકલવું")
    }

/** "Continue to guests" in the app's language. */
fun continueTo(step: Step): String = t("Continue to ${step.shortLabel}", "आगे: ${step.shortLabel}", "આગળ: ${step.shortLabel}")

/** "Step 2 of 6" in the app's language. */
fun stepOf(n: Int, total: Int): String = t("Step $n of $total", "चरण $n / $total", "પગલું $n / $total")

/** "1 guest" / "5 guests". */
fun guestsCount(n: Int): String = t(if (n == 1) "1 guest" else "$n guests", "$n मेहमान", "$n મહેમાન")
