package com.amantran.app.ui.components

import com.amantran.app.model.t

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import com.amantran.app.logic.Templates
import com.amantran.app.logic.WaFormat

private fun styleFor(style: WaFormat.Style) = when (style) {
    WaFormat.Style.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
    WaFormat.Style.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
    WaFormat.Style.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
}

/** Shows the message as WhatsApp will: formatted text, with the marks faded and {tags} highlighted. */
private class WhatsAppLook(private val mark: Color, private val tag: Color, private val tagBg: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val b = AnnotatedString.Builder(text.text)
        WaFormat.runs(text.text).forEach { r ->
            b.addStyle(styleFor(r.style), r.start, r.end)
            b.addStyle(SpanStyle(color = mark), r.start - 1, r.start)
            b.addStyle(SpanStyle(color = mark), r.end, r.end + 1)
        }
        Templates.TOKEN.findAll(text.text).forEach { m ->
            b.addStyle(SpanStyle(color = tag, background = tagBg, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}

/**
 * The menu that pops up over selected words (Cut, Copy, Paste, Select all) with Bold, Italic and
 * Strikethrough first, as in WhatsApp. The menu opens right over the B / I / S buttons above the
 * box, so without these the host couldn't format words while they're selected.
 */
private class FormattingTextToolbar(private val view: View) : TextToolbar {
    /** Formats the selected words; set on every composition. */
    var onFormat: (WaFormat.Style) -> Unit = {}

    private var mode: ActionMode? = null
    private var rect = Rect.Zero
    private var copy: (() -> Unit)? = null
    private var paste: (() -> Unit)? = null
    private var cut: (() -> Unit)? = null
    private var selectAll: (() -> Unit)? = null

    override var status = TextToolbarStatus.Hidden
        private set

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        this.rect = rect
        copy = onCopyRequested
        paste = onPasteRequested
        cut = onCutRequested
        selectAll = onSelectAllRequested
        val open = mode
        if (open == null) {
            status = TextToolbarStatus.Shown
            mode = view.startActionMode(callback, ActionMode.TYPE_FLOATING)
        } else {
            open.invalidate()
            open.invalidateContentRect()
        }
    }

    override fun hide() {
        status = TextToolbarStatus.Hidden
        mode?.finish()
        mode = null
    }

    private fun fill(menu: Menu) {
        // Copy is offered only when words are selected: that's when they can be formatted too.
        if (copy != null) {
            STYLES.forEachIndexed { i, style -> menu.add(0, FIRST_STYLE_ID + i, i, styleTitle(style)) }
        }
        listOf(cut to android.R.id.cut, copy to android.R.id.copy, paste to android.R.id.paste, selectAll to android.R.id.selectAll)
            .forEachIndexed { i, (action, id) ->
                if (action != null) menu.add(0, id, STYLES.size + i, systemTitle(id))
            }
    }

    private val callback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            fill(menu)
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            menu.clear()
            fill(menu)
            return true
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            when (item.itemId) {
                android.R.id.cut -> cut?.invoke()
                android.R.id.copy -> copy?.invoke()
                android.R.id.paste -> paste?.invoke()
                android.R.id.selectAll -> selectAll?.invoke()
                else -> STYLES.getOrNull(item.itemId - FIRST_STYLE_ID)?.let(onFormat) ?: return false
            }
            mode.finish()
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            if (this@FormattingTextToolbar.mode == mode) {
                this@FormattingTextToolbar.mode = null
                status = TextToolbarStatus.Hidden
            }
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: android.graphics.Rect) {
            outRect.set(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt())
        }
    }

    private companion object {
        val STYLES = WaFormat.Style.entries
        const val FIRST_STYLE_ID = 0x4d5301

        /** The style's name, written in that style. */
        fun styleTitle(style: WaFormat.Style): CharSequence {
            val word = when (style) {
                WaFormat.Style.BOLD -> t("Bold", "बोल्ड", "બોલ્ડ")
                WaFormat.Style.ITALIC -> t("Italic", "तिरछा", "ત્રાંસું")
                WaFormat.Style.STRIKE -> t("Strikethrough", "कटा हुआ", "છેકેલું")
            }
            val span: Any = when (style) {
                WaFormat.Style.BOLD -> StyleSpan(Typeface.BOLD)
                WaFormat.Style.ITALIC -> StyleSpan(Typeface.ITALIC)
                WaFormat.Style.STRIKE -> StrikethroughSpan()
            }
            return SpannableString(word).apply { setSpan(span, 0, word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }

        fun systemTitle(id: Int): Int = when (id) {
            android.R.id.cut -> android.R.string.cut
            android.R.id.copy -> android.R.string.copy
            android.R.id.paste -> android.R.string.paste
            else -> android.R.string.selectAll
        }
    }
}

/**
 * A message box with Bold / Italic / Strikethrough buttons for the selected words, and a Clear
 * button when [onClear] is given. While [busy] says what's happening (translating), the box shows
 * it and can't be changed.
 */
@Composable
fun FormattedMessageField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    onClear: (() -> Unit)? = null,
    busy: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val look = remember(colors.primary) { WhatsAppLook(colors.outline, colors.primary, colors.primaryContainer.copy(alpha = 0.55f)) }
    var nothingSelected by remember { mutableStateOf(false) }

    fun format(style: WaFormat.Style) {
        val edit = WaFormat.toggle(value.text, value.selection.start, value.selection.end, style)
        nothingSelected = edit == null
        if (edit != null) onChange(TextFieldValue(edit.text, TextRange(edit.selStart, edit.selEnd)))
    }

    val view = LocalView.current
    val toolbar = remember(view) { FormattingTextToolbar(view) }
    toolbar.onFormat = { style -> if (busy == null) format(style) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            WaFormat.Style.entries.forEach { style ->
                FilledTonalButton(enabled = busy == null, onClick = { format(style) }) {
                    Text(
                        when (style) {
                            WaFormat.Style.BOLD -> "B"
                            WaFormat.Style.ITALIC -> "I"
                            WaFormat.Style.STRIKE -> "S"
                        },
                        style = styleFor(style).let { MaterialTheme.typography.labelLarge.merge(it) },
                    )
                }
            }
            if (onClear != null) {
                Spacer(Modifier.weight(1f))
                // Set apart from B / I / S: outlined, with its own icon and word.
                OutlinedButton(
                    onClick = onClear,
                    enabled = value.text.isNotEmpty() && busy == null,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Clear", "मिटाएँ", "સાફ કરો"))
                }
            }
        }
        Box {
            CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { nothingSelected = false; if (busy == null) onChange(it) },
                    label = label?.let { { Text(it) } },
                    visualTransformation = look,
                    readOnly = busy != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                )
            }
            if (busy != null) {
                Box(
                    Modifier.matchParentSize().padding(top = 8.dp).clip(RoundedCornerShape(8.dp))
                        .background(colors.surface.copy(alpha = 0.82f))
                        .clickable(enabled = true, onClick = {}),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(busy, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Text(
            if (nothingSelected) t("First select some words (press and hold a word), then tap B, I or S.", "पहले कुछ शब्द चुनें (शब्द को दबाकर रखें), फिर B, I या S दबाएँ।", "પહેલાં કેટલાક શબ્દ પસંદ કરો (શબ્દને દબાવી રાખો), પછી B, I કે S દબાવો.")
            else t("Select words, then pick Bold, Italic or Strikethrough in the menu over them, or tap B, I or S. WhatsApp shows them the same way. WhatsApp has no underline.", "शब्द चुनें, फिर उनके ऊपर खुले मेन्यू में बोल्ड, तिरछा या कटा हुआ चुनें, या B, I या S दबाएँ। WhatsApp में वैसे ही दिखेगा। WhatsApp में अंडरलाइन नहीं होती।", "શબ્દ પસંદ કરો, પછી તેમની ઉપર ખૂલેલા મેનુમાં બોલ્ડ, ત્રાંસું કે છેકેલું પસંદ કરો, અથવા B, I કે S દબાવો. WhatsApp માં એમ જ દેખાશે. WhatsApp માં અન્ડરલાઇન નથી."),
            style = MaterialTheme.typography.bodySmall,
            color = if (nothingSelected) colors.error else colors.onSurfaceVariant,
        )
    }
}

/** The message as the guest sees it in WhatsApp: formatted, without the marks. */
fun whatsAppText(text: String): AnnotatedString {
    val runs = WaFormat.runs(text)
    val hidden = HashSet<Int>()
    runs.forEach { hidden += it.start - 1; hidden += it.end }
    val map = IntArray(text.length + 1)
    val out = StringBuilder()
    for (i in text.indices) {
        map[i] = out.length
        if (i !in hidden) out.append(text[i])
    }
    map[text.length] = out.length
    val b = AnnotatedString.Builder(out.toString())
    runs.forEach { r -> b.addStyle(styleFor(r.style), map[r.start], map[r.end]) }
    return b.toAnnotatedString()
}

@Composable
fun MessageBubble(text: String, modifier: Modifier = Modifier) {
    // A new bubble for each new message. On some phones an updated bubble kept showing the
    // message from before (empty after Clear) until the host switched language and back.
    key(text) {
        Text(
            whatsAppText(text),
            modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFDCF8C6)).padding(12.dp),
            color = Color(0xFF111B21),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
