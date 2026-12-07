package com.amantran.app.platform

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A record of every time Amantran asks WhatsApp to open a chat: the guest, the number used, the
 * exact request and what happened. It stays on this phone (and in the phone's system log under
 * [TAG]) until the host copies or shares it from Settings, so a chat that doesn't open can be traced.
 */
object SendLog {
    const val TAG = "AmantranSend"
    private const val MAX_BYTES = 1_000_000L
    private const val KEEP_LINES = 4000

    private val lock = Any()
    private var file: File? = null
    private val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        file = File(context.filesDir, "send-log.txt")
    }

    /** One line: the time, what happened, then name=value pairs. */
    fun add(event: String, vararg details: Pair<String, Any?>) {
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

    fun text(): String = synchronized(lock) {
        try {
            file?.takeIf { it.exists() }?.readText().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun clear() = synchronized(lock) {
        try {
            file?.delete()
        } catch (_: Exception) {
        }
        Unit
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
