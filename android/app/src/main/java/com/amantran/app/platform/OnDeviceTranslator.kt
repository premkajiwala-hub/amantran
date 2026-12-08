package com.amantran.app.platform

import com.amantran.app.model.Lang
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google's free on-phone translator (ML Kit). Each language is downloaded once (about 30 MB,
 * needs internet); after that it works offline. Translates the invitation message and the host's
 * details. Guests' names are never sent to it: IndicXlit spells those (see NameSpeller).
 */
object OnDeviceTranslator {
    private fun code(lang: Lang): String = when (lang) {
        Lang.EN -> TranslateLanguage.ENGLISH
        Lang.HI -> TranslateLanguage.HINDI
        Lang.GU -> TranslateLanguage.GUJARATI
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }

    /** Translates each text; blank texts come back unchanged. */
    suspend fun translate(texts: List<String>, from: Lang, to: Lang): List<String> {
        if (from == to) return texts
        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(code(from)).setTargetLanguage(code(to)).build(),
        )
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            return texts.map { if (it.isBlank()) it else translator.translate(it).await() }
        } finally {
            translator.close()
        }
    }
}
