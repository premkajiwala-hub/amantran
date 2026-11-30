package com.amantran.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.amantran.app.model.Lang
import com.amantran.app.platform.OnDeviceTranslator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Debug builds only. Translates the cases in /data/local/tmp/tr_in.json with the phone's own
 * translator and writes the results to the app's files/tr_out.json, so translation quality can be
 * checked on an emulator without tapping through the app.
 *
 *   adb shell am broadcast -n com.amantran.app/.debug.TranslateCheck
 *
 * Each case: {"id", "text", "from", "to", "mode": "raw" | "message"}. "raw" sends the text to the
 * translator as it is; "message" runs it through Amantran's message translation.
 */
class TranslateCheck : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            val out = JSONArray()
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
                            else -> OnDeviceTranslator.translate(listOf(text), from, to).single()
                        }
                    } catch (e: Exception) {
                        "ERROR: ${e.javaClass.simpleName}: ${e.message}"
                    }
                    out.put(JSONObject().put("id", c.optString("id")).put("from", from.code).put("to", to.code).put("in", text).put("out", result))
                }
            } catch (e: Exception) {
                out.put(JSONObject().put("error", e.toString()))
            }
            File(context.filesDir, "tr_out.json").writeText(out.toString(2))
            Log.i("TRCHECK", "done ${out.length()}")
            pending.finish()
        }
    }
}
