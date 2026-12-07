package com.amantran.app.platform

import android.content.Context
import android.util.Log
import com.amantran.app.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Test builds only: a record of every time Amantran asks WhatsApp to open a chat (the guest, the
 * number used, the exact request and what happened), in the system log under [TAG] and in
 * send-log.txt, so a chat that doesn't open can be traced on a test phone or emulator. Release
 * builds record nothing and remove any file an older build left behind.
 */
object SendLog {
    const val TAG = "AmantranSend"
    private const val MAX_BYTES = 1_000_000L
    private const val KEEP_LINES = 4000

    private val enabled = BuildConfig.DEBUG
    private val lock = Any()
    private var file: File? = null
    private val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        val f = File(context.filesDir, "send-log.txt")
        if (enabled) {
            file = f
        } else {
            try {
                f.delete()
            } catch (_: Exception) {
            }
        }
    }

    /** One line: the time, what happened, then name=value pairs. */
    fun add(event: String, vararg details: Pair<String, Any?>) {
        if (!enabled) return
        synchronized(lock) {
            val line = buildString {
                append(time.format(Date())).append(' ').append(event)
                details.forEach { (k, v) -> append(' ').append(k).append('=').append(show(v)) }
            }
            Log.i(TAG, line)
            val f = file ?: return
            try {
                f.appendText(line + "\n")
                if (f.length() > MAX_BYTES) f.writeText(f.readLines().takeLast(KEEP_LINES).joinToString("\n", postfix = "\n"))
            } catch (_: Exception) {
                // The log is only a help; sending never depends on it.
            }
        }
    }

    private fun show(v: Any?): String = when (v) {
        null -> "null"
        is String -> visible(v)
        else -> visible(v.toString())
    }

    /**
     * Quoted when it has spaces or anything unusual, with invisible characters spelled out
     * (a no-break space shows as  ), because those are exactly what breaks phone numbers.
     */
    fun visible(s: String): String {
        val plain = s.isNotEmpty() && s.all { it in '!'..'~' && it != '"' && it != '\\' }
        if (plain) return s
        val out = StringBuilder("\"")
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == ' ' || c in '!'..'~' -> out.append(c)
                Character.isLetterOrDigit(c) || Character.getType(c) == Character.NON_SPACING_MARK.toInt() ||
                    Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt() -> out.append(c)
                else -> out.append("\\u").append(String.format(Locale.US, "%04x", c.code))
            }
        }
        return out.append('"').toString()
    }
}
