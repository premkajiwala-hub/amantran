package com.amantran.app.debug

import com.amantran.app.logic.MessageTranslator
import com.amantran.app.model.Lang
import com.amantran.app.platform.OnDeviceTranslator

/** Runs a message through Amantran's message translation, as the Message step does. */
object MessageCheck {
    suspend fun translate(text: String, from: Lang, to: Lang): String = try {
        MessageTranslator.translate(text, from, to, emptySet(), other = { t, a, b -> OnDeviceTranslator.translate(t, a, b) }) { OnDeviceTranslator.translate(it, from, to) }
    } catch (e: Exception) {
        "REFUSED: ${e.message}"
    }
}
