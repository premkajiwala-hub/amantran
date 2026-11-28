package com.amantran.app.logic

/**
 * WhatsApp's own text formatting: *bold*, _italic_ and ~strikethrough~. Messages are stored with
 * these marks, so formatting arrives in WhatsApp exactly as the host set it. (WhatsApp has no
 * underline.)
 */
object WaFormat {
    enum class Style(val mark: Char, val label: String) {
        BOLD('*', "Bold"),
        ITALIC('_', "Italic"),
        STRIKE('~', "Strikethrough"),
    }

    /** A formatted run: [start]..[end] is the text inside the marks; the marks sit just outside. */
    data class Run(val style: Style, val start: Int, val end: Int)

    private val patterns = Style.entries.associateWith { s ->
        val m = Regex.escape(s.mark.toString())
        val c = if (s.mark == '\\') "\\\\" else s.mark.toString()
        Regex("(?<![\\p{L}\\p{N}])$m(?![\\s$c])([^\\n$c]*?[^\\s$c])$m(?![\\p{L}\\p{N}])")
    }

    fun runs(text: String): List<Run> = patterns.flatMap { (style, regex) ->
        regex.findAll(text).map { Run(style, it.groups[1]!!.range.first, it.groups[1]!!.range.last + 1) }
    }.sortedBy { it.start }

    data class Edit(val text: String, val selStart: Int, val selEnd: Int)

    /**
     * Adds or removes a style on the selected text. Spaces at the edges of the selection are
     * left outside the marks (WhatsApp ignores marks next to spaces), and each line is marked on
     * its own because WhatsApp's marks don't cross lines. Returns null when nothing is selected.
     */
    fun toggle(text: String, selStart: Int, selEnd: Int, style: Style): Edit? {
        var s = minOf(selStart, selEnd).coerceIn(0, text.length)
        var e = maxOf(selStart, selEnd).coerceIn(0, text.length)
        while (s < e && text[s].isWhitespace()) s++
        while (e > s && text[e - 1].isWhitespace()) e--
        if (s >= e) return null
        val m = style.mark

        // Already marked just outside the selection: remove the marks.
        if (s >= 1 && e < text.length && text[s - 1] == m && text[e] == m) {
            val out = text.substring(0, s - 1) + text.substring(s, e) + text.substring(e + 1)
            return Edit(out, s - 1, e - 1)
        }
        // The selection includes the marks: remove them.
        if (e - s >= 2 && text[s] == m && text[e - 1] == m) {
            val out = text.substring(0, s) + text.substring(s + 1, e - 1) + text.substring(e)
            return Edit(out, s, e - 2)
        }
        val marked = text.substring(s, e).split("\n").joinToString("\n") { line ->
            val lead = line.takeWhile { it.isWhitespace() }
            val trail = line.takeLastWhile { it.isWhitespace() }
            val core = line.trim()
            if (core.isEmpty()) line else "$lead$m$core$m$trail"
        }
        return Edit(text.substring(0, s) + marked + text.substring(e), s, s + marked.length)
    }

    /** The text without formatting marks, e.g. for counting or searching. */
    fun plain(text: String): String {
        val skip = HashSet<Int>()
        runs(text).forEach { skip += it.start - 1; skip += it.end }
        return text.filterIndexed { i, _ -> i !in skip }
    }
}
