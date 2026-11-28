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
 * "Sent" and jump to the next guest without switching back to Amantran each time. It only
 * shows Amantran's own buttons; it never reads or taps anything inside WhatsApp.
 * Needs Android's "Display over other apps" permission, which the host gives once.
 */
object NextGuestBubble {
    interface Actions {
        fun sent()
        fun skip()
        fun retry()
        fun openApp()
    }

    sealed interface State {
        data class Waiting(val name: String, val sent: Int, val total: Int) : State
        data class Preparing(val name: String) : State
        data class Done(val sent: Int, val total: Int) : State
        data class Error(val message: String) : State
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
        val progress = when (state) {
            is State.Waiting -> com.amantran.app.model.t("${state.sent} of ${state.total} sent", "${state.total} में से ${state.sent} भेजे", "${state.total} માંથી ${state.sent} મોકલ્યા")
            is State.Done -> com.amantran.app.model.t("${state.sent} of ${state.total} sent", "${state.total} में से ${state.sent} भेजे", "${state.total} માંથી ${state.sent} મોકલ્યા")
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

        when (state) {
            is State.Waiting -> {
                body.text = com.amantran.app.model.t("Sent to ${state.name}?", "${state.name} को भेजा?", "${state.name} ને મોકલ્યું?")
                hint.text = t("Tap Send in WhatsApp first, then confirm here.", "पहले WhatsApp में Send दबाएँ, फिर यहाँ पक्का करें।", "પહેલાં WhatsApp માં Send દબાવો, પછી અહીં ખાતરી કરો.")
                outer.addView(app.button(t("✓  Sent · next guest", "✓  भेजा · अगला मेहमान", "✓  મોકલ્યું · આગળનો મહેમાન"), green, Color.WHITE) { actions.sent() }, full)
                val row = LinearLayout(app).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, app.dp(8f), 0, 0)
                }
                val half = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                row.addView(app.button(t("Open again", "फिर खोलें", "ફરી ખોલો"), muted, light) { actions.retry() }, half)
                row.addView(View(app), LinearLayout.LayoutParams(app.dp(8f), 1))
                row.addView(app.button(t("Skip", "छोड़ें", "છોડો"), muted, light) { actions.skip() }, half)
                outer.addView(row, full)
            }
            is State.Preparing -> {
                body.text = com.amantran.app.model.t("Opening ${state.name}…", "${state.name} खुल रहा है…", "${state.name} ખૂલે છે…")
                hint.text = t("Drawing their card.", "उनका कार्ड बन रहा है।", "તેમનું કાર્ડ બને છે.")
            }
            is State.Done -> {
                body.text = t("All done 🎉", "सब हो गया 🎉", "બધું થઈ ગયું 🎉")
                hint.text = t("Everyone you can send to has their card.", "जिन्हें भेज सकते थे, सबको कार्ड मिल गया।", "જેમને મોકલી શકાય તે બધાને કાર્ડ મળી ગયું.")
                outer.addView(app.button(t("Back to Amantran", "Amantran पर वापस", "Amantran પર પાછા"), maroon, Color.WHITE) { actions.openApp() }, full)
            }
            is State.Error -> {
                body.text = t("Couldn't open WhatsApp", "WhatsApp नहीं खुला", "WhatsApp ન ખૂલ્યું")
                hint.text = state.message
                outer.addView(app.button(t("Back to Amantran", "Amantran पर वापस", "Amantran પર પાછા"), maroon, Color.WHITE) { actions.openApp() }, full)
            }
        }
        return outer
    }
}
