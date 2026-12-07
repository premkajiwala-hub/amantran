package com.amantran.app.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.amantran.app.logic.Fit
import com.amantran.app.model.Lang
import com.amantran.app.model.TextAlign
import com.amantran.app.model.TextSlot
import java.util.concurrent.ConcurrentHashMap

data class CardFont(val key: String, val label: String, val file: String, val script: Lang, val variable: Boolean)

/** Fonts bundled with the app (Google Fonts, Open Font License), so cards look the same offline. */
object CardFonts {
    val ALL = listOf(
        CardFont("playfair", "Playfair", "fonts/playfair.ttf", Lang.EN, true),
        CardFont("cormorant", "Cormorant", "fonts/cormorant.ttf", Lang.EN, true),
        CardFont("greatvibes", "Great Vibes", "fonts/greatvibes.ttf", Lang.EN, false),
        CardFont("sans", "Plain", "", Lang.EN, false),
        CardFont("noto-serif-gu", "Noto Serif", "fonts/noto_serif_gujarati.ttf", Lang.GU, true),
        CardFont("rasa", "Rasa", "fonts/rasa.ttf", Lang.GU, true),
        CardFont("mukta-vaani", "Mukta Vaani", "fonts/mukta_vaani.ttf", Lang.GU, false),
        CardFont("tiro-deva", "Tiro", "fonts/tiro_devanagari.ttf", Lang.HI, false),
        CardFont("noto-serif-deva", "Noto Serif", "fonts/noto_serif_devanagari.ttf", Lang.HI, true),
        CardFont("mukta", "Mukta", "fonts/mukta.ttf", Lang.HI, false),
    )

    fun forScript(script: Lang) = ALL.filter { it.script == script }

    private val GUJARATI = Regex("[\\u0A80-\\u0AFF]")
    private val DEVANAGARI = Regex("[\\u0900-\\u097F]")

    /** The script a piece of text is written in, which decides the font used to draw it. */
    fun scriptOf(text: String): Lang = when {
        GUJARATI.containsMatchIn(text) -> Lang.GU
        DEVANAGARI.containsMatchIn(text) -> Lang.HI
        else -> Lang.EN
    }

    private val cache = ConcurrentHashMap<String, Typeface>()

    fun typeface(context: Context, key: String?, script: Lang): Typeface {
        val font = ALL.firstOrNull { it.key == key && it.script == script }
            ?: ALL.first { it.key == TextSlot.DEFAULT_FONTS.getValue(script) }
        if (font.file.isEmpty()) return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        return cache.getOrPut(font.key) {
            try {
                Typeface.Builder(context.assets, font.file).apply {
                    // Semi-bold reads well on printed cards.
                    if (font.variable) setFontVariationSettings("'wght' 600")
                }.build() ?: Typeface.SERIF
            } catch (_: Exception) {
                Typeface.SERIF
            }
        }
    }
}

/**
 * Draws guests' names on the card. The same code draws the live preview while the host places
 * the name and the final picture sent on WhatsApp, so what the host sees is what guests get.
 */
object CardPainter {
    data class Drawn(val lines: List<String>, val size: Float, val overflow: Boolean, val top: Float, val bottom: Float)

    private fun paintFor(context: Context, slot: TextSlot, text: String): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = slot.color
        typeface = CardFonts.typeface(context, slot.fonts[CardFonts.scriptOf(text)], CardFonts.scriptOf(text))
        textAlign = when (slot.align) {
            TextAlign.LEFT -> Paint.Align.LEFT
            TextAlign.CENTER -> Paint.Align.CENTER
            TextAlign.RIGHT -> Paint.Align.RIGHT
        }
    }

    /**
     * The distance between two lines' centres. Hindi and Gujarati letters reach well above and
     * below Latin ones (vowel signs such as ि and ુ), so the font's own height is used when it's
     * taller, and two-line names never touch.
     */
    private fun lineHeight(paint: Paint): Float {
        val fm = paint.fontMetrics
        return maxOf(paint.textSize * Fit.LINE_HEIGHT, fm.descent - fm.ascent)
    }

    /** Works out the lines and size for [text] without drawing; sizes are in card pixels. */
    fun layout(context: Context, slot: TextSlot, text: String, cardWidth: Int, cardHeight: Int): Pair<Paint, Drawn> {
        val paint = paintFor(context, slot, text)
        val width = slot.width * cardWidth
        val maxSize = slot.size * cardWidth
        val fit = Fit.fit(text, width, maxSize, slot.maxLines) { line, size ->
            paint.textSize = size
            paint.measureText(line)
        }
        paint.textSize = fit.size
        val lineHeight = lineHeight(paint)
        val blockHeight = lineHeight * fit.lines.size
        val cy = slot.y * cardHeight
        return paint to Drawn(fit.lines, fit.size, fit.overflow, cy - blockHeight / 2, cy + blockHeight / 2)
    }

    /** Draws one slot's text onto a canvas whose units are card pixels. */
    fun draw(canvas: Canvas, context: Context, slot: TextSlot, text: String, cardWidth: Int, cardHeight: Int): Drawn? {
        if (text.isBlank()) return null
        val (paint, drawn) = layout(context, slot, text, cardWidth, cardHeight)
        val cx = slot.x * cardWidth
        val half = slot.width * cardWidth / 2
        val x = when (slot.align) {
            TextAlign.LEFT -> cx - half
            TextAlign.CENTER -> cx
            TextAlign.RIGHT -> cx + half
        }
        val lineHeight = lineHeight(paint)
        val fm = paint.fontMetrics
        drawn.lines.forEachIndexed { i, line ->
            val lineCentre = drawn.top + lineHeight * (i + 0.5f)
            val baseline = lineCentre - (fm.ascent + fm.descent) / 2
            canvas.drawText(line, x, baseline, paint)
        }
        return drawn
    }

    /** A copy of the card with each slot's text written in. */
    fun render(context: Context, card: Bitmap, slots: List<TextSlot>, texts: Map<String, String>): Bitmap {
        val out = card.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        for (slot in slots) {
            draw(canvas, context, slot, texts[slot.id] ?: "", out.width, out.height)
        }
        return out
    }
}
