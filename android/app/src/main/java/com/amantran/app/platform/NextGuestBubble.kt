package com.amantran.app.platform

import com.amantran.app.model.t

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * A small Amantran panel that floats over WhatsApp while the host sends cards, so they can say
 * "Sent", skip a guest, or move to the previous or next guest without switching back to
 * Amantran each time. It only
 * shows Amantran's own buttons; it never reads or taps anything inside WhatsApp.
 * Needs Android's "Display over other apps" permission, which the host gives once.
 */
object NextGuestBubble {
    interface Actions {
        fun sent()
        fun skip()
        fun previous()
        fun next()
        fun openApp()
    }

    sealed interface State {
        /**
         * A guest's chat is open. [remaining] of [total] guests aren't sent yet. [alreadySent] when
         * the guest was marked sent some other way meanwhile. Until [ready], the chat has only just
         * opened, so Sent and Skip wait: a quick double tap can't mark a guest who never got the card.
         */
        data class Waiting(
            val name: String, val remaining: Int, val total: Int,
            val hasPrevious: Boolean, val hasNext: Boolean, val alreadySent: Boolean,
            val ready: Boolean = true,
        ) : State
        data class Preparing(val name: String, val hasPrevious: Boolean, val hasNext: Boolean) : State
        /** Every guest has their card. */
        data class Done(val total: Int) : State
        /** Nobody is left waiting, but some were skipped or failed; Previous and Next reach them. */
        data class Remaining(
            val remaining: Int, val total: Int, val skipped: Int, val failed: Int,
            val hasPrevious: Boolean, val hasNext: Boolean,
        ) : State
        data class Error(val message: String, val hasPrevious: Boolean, val hasNext: Boolean) : State
    }

    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var collapsed = false
    private var lastState: State? = null
    private var lastActions: Actions? = null

    val isShowing: Boolean get() = root != null

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    private fun Context.dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun Context.button(text: String, bg: Int, fg: Int, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        setTextColor(fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        background = rounded(bg, dp(22f).toFloat())
        isClickable = true
        setOnClickListener { onClick() }
    }

    fun show(context: Context, state: State, actions: Actions) {
        val app = context.applicationContext
        if (!canShow(app)) return
        lastState = state
        lastActions = actions
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = build(app, state, actions)
        val existing = root
        if (existing != null) {
            existing.removeAllViews()
            while (view.childCount > 0) {
                val child = view.getChildAt(0)
                view.removeViewAt(0)
                existing.addView(child)
            }
            return
        }
        val lp = WindowManager.LayoutParams(
            app.resources.displayMetrics.widthPixels - app.dp(24f),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = app.dp(96f)
        }
        try {
            wm.addView(view, lp)
            root = view
            params = lp
        } catch (_: Exception) {
            root = null
        }
    }

    fun hide(context: Context) {
        val view = root ?: return
        root = null
        try {
            (context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun build(app: Context, state: State, actions: Actions): LinearLayout {
        val maroon = Color.parseColor("#8B1E2D")
        val green = Color.parseColor("#2E6B4F")
        val panel = Color.parseColor("#F2241B16")
        val light = Color.parseColor("#F0E0D3")
        val muted = Color.parseColor("#3D332C")

        val outer = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(panel, app.dp(20f).toFloat())
            setPadding(app.dp(14f), app.dp(8f), app.dp(14f), app.dp(12f))
            elevation = app.dp(8f).toFloat()
        }

        // Header: drag it up or down to move the panel; tap it to fold the panel away.
        val header = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun left(remaining: Int, total: Int) = t("$remaining of $total remaining", "$total में से $remaining बाकी", "$total માંથી $remaining બાકી")
        val progress = when (state) {
            is State.Waiting -> left(state.remaining, state.total)
            is State.Done -> t("All ${state.total} sent", "सभी ${state.total} भेजे", "બધા ${state.total} મોકલ્યા")
            is State.Remaining -> left(state.remaining, state.total)
            else -> ""
        }
        val title = TextView(app).apply {
            text = "⠿  Amantran" + if (progress.isNotEmpty()) "  ·  $progress" else ""
            setTextColor(light)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, app.dp(6f), 0, app.dp(6f))
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val fold = TextView(app).apply {
            text = if (collapsed) "▾" else "▴"
            setTextColor(light)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(app.dp(12f), app.dp(4f), app.dp(12f), app.dp(4f))
        }
        header.addView(fold)
        val close = TextView(app).apply {
            text = "✕"
            setTextColor(light)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(app.dp(12f), app.dp(4f), app.dp(4f), app.dp(4f))
            contentDescription = t("Back to Amantran", "Amantran पर वापस", "Amantran પર પાછા")
            setOnClickListener { actions.openApp() }
        }
        header.addView(close)
        outer.addView(header)

        var downY = 0f
        var startY = 0
        var moved = false
        val dragListener = View.OnTouchListener { _, e ->
            val lp = params ?: return@OnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY; startY = lp.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.rawY - downY
                    if (abs(dy) > app.dp(6f)) moved = true
                    if (moved) {
                        lp.y = (startY + dy).toInt().coerceAtLeast(0)
                        root?.let { (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(it, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        collapsed = !collapsed
                        val s = lastState
                        val a = lastActions
                        if (s != null && a != null) show(app, s, a)
                    }
                    true
                }
                else -> false
            }
        }
        title.setOnTouchListener(dragListener)
        fold.setOnTouchListener(dragListener)
        if (collapsed) return outer

        val body = TextView(app).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, app.dp(2f), 0, app.dp(2f))
        }
        val hint = TextView(app).apply {
            setTextColor(light)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, 0, 0, app.dp(10f))
        }
        outer.addView(body)
        outer.addView(hint)
        val full = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

        /** Previous · Skip · Next, with the buttons that can't be used faded out. */
        fun navRow(hasPrevious: Boolean, hasNext: Boolean, withSkip: Boolean, skipEnabled: Boolean = true): LinearLayout {
            val row = LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, app.dp(8f), 0, 0)
            }
            fun add(label: String, enabled: Boolean, onClick: () -> Unit) {
                if (row.childCount > 0) row.addView(View(app), LinearLayout.LayoutParams(app.dp(8f), 1))
                val b = app.button(label, muted, light) { if (enabled) onClick() }.apply {
                    maxLines = 1
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(app.dp(6f), app.dp(10f), app.dp(6f), app.dp(10f))
                }
                if (!enabled) { b.alpha = 0.35f; b.isClickable = false }
                row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            add(t("◀ Previous", "◀ पिछला", "◀ પાછળનું"), hasPrevious) { actions.previous() }
            if (withSkip) add(t("Skip", "छोड़ें", "છોડો"), skipEnabled) { actions.skip() }
            add(t("Next ▶", "अगला ▶", "આગળનું ▶"), hasNext) { actions.next() }
            return row
        }

        when (state) {
            is State.Waiting -> {
                body.text = if (state.alreadySent) t("${state.name} · already sent", "${state.name} · पहले ही भेजा", "${state.name} · પહેલેથી મોકલ્યું")
                else t("Sending to ${state.name}", "${state.name} को भेज रहे हैं", "${state.name} ને મોકલીએ છીએ")
                hint.text = t("Tap Send in WhatsApp, then Sent · next guest here.", "WhatsApp में Send दबाएँ, फिर यहाँ भेजा · अगला मेहमान दबाएँ।", "WhatsApp માં Send દબાવો, પછી અહીં મોકલ્યું · આગળનો મહેમાન દબાવો.")
                outer.addView(app.button(t("✓  Sent · next guest", "✓  भेजा · अगला मेहमान", "✓  મોકલ્યું · આગળનો મહેમાન"), green, Color.WHITE) { if (state.ready) actions.sent() }.apply {
                    if (!state.ready) { alpha = 0.35f; isClickable = false }
                }, full)
                outer.addView(navRow(state.hasPrevious, state.hasNext, withSkip = true, skipEnabled = state.ready), full)
            }
            is State.Preparing -> {
                body.text = com.amantran.app.model.t("Opening ${state.name}…", "${state.name} खुल रहा है…", "${state.name} ખૂલે છે…")
                hint.text = t("Drawing their card.", "उनका कार्ड बन रहा है।", "તેમનું કાર્ડ બને છે.")
                // The same buttons in the same places as while sending, so quick taps on Previous
                // or Next keep landing; only Sent and Skip wait until the chat is open.
                outer.addView(app.button(t("✓  Sent · next guest", "✓  भेजा · अगला मेहमान", "✓  મોકલ્યું · આગળનો મહેમાન"), green, Color.WHITE) {}.apply {
                    alpha = 0.35f
                    isClickable = false
                }, full)
                outer.addView(navRow(state.hasPrevious, state.hasNext, withSkip = true, skipEnabled = false), full)
            }
            is State.Done -> {
                body.text = t("All sent 🎉", "सबको भेज दिया 🎉", "બધાને મોકલી દીધું 🎉")
                hint.text = t("Every guest has their card.", "हर मेहमान को कार्ड मिल गया।", "દરેક મહેમાનને કાર્ડ મળી ગયું.")
                outer.addView(app.button(t("Back to Amantran", "Amantran पर वापस", "Amantran પર પાછા"), maroon, Color.WHITE) { actions.openApp() }, full)
            }
            is State.Remaining -> {
                body.text = t("${state.skipped} skipped, ${state.failed} failed", "${state.skipped} छोड़े, ${state.failed} नहीं गए", "${state.skipped} છોડ્યા, ${state.failed} ન ગયા")
                hint.text = t("Everyone else has their card. Use Previous or Next to send to the rest, or open Amantran.", "बाकी सबको कार्ड मिल गया। बचे हुओं को भेजने के लिए पिछला या अगला दबाएँ, या Amantran खोलें।", "બાકી બધાને કાર્ડ મળી ગયું. બાકીનાને મોકલવા પાછળનું કે આગળનું દબાવો, અથવા Amantran ખોલો.")
                outer.addView(navRow(state.hasPrevious, state.hasNext, withSkip = false), full)
                outer.addView(View(app), LinearLayout.LayoutParams(1, app.dp(8f)))
                outer.addView(app.button(t("Back to Amantran", "Amantran पर वापस", "Amantran પર પાછા"), maroon, Color.WHITE) { actions.openApp() }, full)
            }
            is State.Error -> {
                body.text = t("Couldn't open WhatsApp", "WhatsApp नहीं खुला", "WhatsApp ન ખૂલ્યું")
                hint.text = state.message
                outer.addView(navRow(state.hasPrevious, state.hasNext, withSkip = false), full)
                outer.addView(View(app), LinearLayout.LayoutParams(1, app.dp(8f)))
                outer.addView(app.button(t("Back to Amantran", "Amantran पर वापस", "Amantran પર પાછા"), maroon, Color.WHITE) { actions.openApp() }, full)
            }
        }
        return outer
    }
}
