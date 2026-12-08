package com.amantran.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.amantran.app.logic.NameMemory
import com.amantran.app.logic.NameSpeller
import com.amantran.app.model.Lang
import com.amantran.app.platform.IndicXlit
import com.amantran.app.platform.OnDeviceTranslator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Debug builds only. Translates the cases in /data/local/tmp/tr_in.json with the phone's own
 * translator and writes the results to the app's files/tr_out.json (then files/tr_done), so
 * translation quality can be checked on an emulator without tapping through the app. Used by
 * scripts/translation_check.py.
 *
 *   adb shell am broadcast -n com.amantran.app/.debug.TranslateCheck
 *
 * Each case: {"id", "text", "from", "to", "mode"}: "raw" sends the text to the translator as it
 * is, "message" runs it through Amantran's message translation, "name" spells a guest's name the
 * way the app does (word list, then IndicXlit), with an empty name memory so nothing of the
 * host's is used or changed.
 */
class TranslateCheck : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val files = context.filesDir
        File(files, "tr_done").delete()
        // Not tied to the broadcast's time limit: a long corpus takes minutes.
        scope.launch {
            val out = JSONArray()
            // The name model is opened once for all the cases.
            var xlit: IndicXlit? = null
            val speller = NameSpeller(NameMemory(null, IndicXlit.VERSION)) { words, lang ->
                val x = xlit ?: IndicXlit.fromAssets(context).also { xlit = it }
                words.mapNotNull { w -> x.spell(w, lang)?.let { w to it } }.toMap()
            }
            try {
                val cases = JSONObject(File("/data/local/tmp/tr_in.json").readText()).getJSONArray("cases")
                for (i in 0 until cases.length()) {
                    val c = cases.getJSONObject(i)
                    val from = Lang.of(c.getString("from"))
                    val to = Lang.of(c.getString("to"))
                    val text = c.getString("text")
                    val result = try {
                        when (c.optString("mode", "raw")) {
                            "message" -> MessageCheck.translate(text, from, to)
                            "name" -> if (to == Lang.EN) text else speller.spell(text, to) ?: "ERROR: not spelled"
                            else -> OnDeviceTranslator.translate(listOf(text), from, to).single()
                        }
                    } catch (e: Exception) {
                        "ERROR: ${e.javaClass.simpleName}: ${e.message}"
                    }
                    out.put(JSONObject().put("id", c.optString("id")).put("from", from.code).put("to", to.code).put("in", text).put("out", result))
                }
            } catch (e: Exception) {
                out.put(JSONObject().put("error", e.toString()))
            } finally {
                xlit?.close()
            }
            File(files, "tr_out.json").writeText(out.toString(2))
            File(files, "tr_done").writeText("${out.length()}")
            Log.i("TRCHECK", "done ${out.length()}")
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
