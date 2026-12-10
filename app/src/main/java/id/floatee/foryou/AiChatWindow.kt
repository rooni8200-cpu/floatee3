package id.floatee.foryou

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.content.Intent
import kotlin.math.max

/** Jendela chat AI yang melayang, bisa digeser. */
class AiChatWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onCopy: (String) -> Unit
) {
    private class KeyFrame(ctx: Context, val onBack: () -> Unit) : FrameLayout(ctx) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) onBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    private var root: KeyFrame? = null
    private var lp: WindowManager.LayoutParams? = null
    private var list: LinearLayout? = null
    private var scroll: ScrollView? = null
    private var input: EditText? = null
    private var added = false
    private var busy = false
    private val turns = ArrayList<Pair<String, String>>()

    val isShown: Boolean get() = added

    fun show() {
        if (root == null) build()
        val r = root ?: return
        if (!added) {
            r.alpha = 0f
            r.scaleX = 0.96f
            r.scaleY = 0.96f
            wm.addView(r, lp)
            added = true
            r.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
        }
    }

    fun hide() {
        if (!added) return
        added = false
        hideKeyboard()
        try { wm.removeView(root) } catch (_: Exception) {}
    }

    fun close() {
        hide()
        root = null
        list = null
        scroll = null
        input = null
        turns.clear()
    }

    /** Mulai dengan teks yang sudah ada, misalnya dari hasil Salin Teks. */
    fun ask(text: String) {
        show()
        input?.setText(text)
    }

    private fun hideKeyboard() {
        val f = input ?: return
        try {
            ctx.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0)
        } catch (_: Exception) {
        }
        f.clearFocus()
    }

    private fun iconButton(kind: GlyphView.Kind, size: Int, click: () -> Unit): View {
        val f = FrameLayout(ctx).apply {
            background = ovalBg(intArrayOf(0x26FFFFFF, 0x26FFFFFF))
            setOnClickListener { click() }
            pressable()
        }
        f.addView(GlyphView(ctx, kind), FrameLayout.LayoutParams(dp(size - 12), dp(size - 12), Gravity.CENTER))
        return f
    }

    private fun bubble(text: String, mine: Boolean): TextView {
        val tv = TextView(ctx).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 14.5f
            setLineSpacing(0f, 1.12f)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = if (mine)
                gradientBg(intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET), 16f * d)
            else
                gradientBg(intArrayOf(0x2EFFFFFF, 0x1FFFFFFF), 16f * d)
            if (!mine) {
                setTextIsSelectable(false)
                setOnLongClickListener { onCopy(this.text.toString()); true }
            }
        }
        val lpv = LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(8)
            gravity = if (mine) Gravity.END else Gravity.START
            if (mine) leftMargin = dp(40) else rightMargin = dp(40)
        }
        list?.addView(tv, lpv)
        scrollDown()
        return tv
    }

    private fun scrollDown() {
        scroll?.post { scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun send() {
        val field = input ?: return
        val t = field.text.toString().trim()
        if (t.isEmpty() || busy) return
        if (!Ai.hasKey(ctx)) {
            bubble("Kunci AI belum diisi. Mengalihkan ke aplikasi…", false)
            try {
                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
            return
        }
        field.setText("")
        bubble(t, true)
        turns.add(Pair("user", t))
        val wait = bubble("Mengetik…", false)
        wait.alpha = 0.7f
        busy = true
        val sendTurns = ArrayList(turns.takeLast(12))
        Ai.chat(ctx, sendTurns) { ok, out ->
            busy = false
            wait.alpha = 1f
            wait.text = out
            if (ok) turns.add(Pair("model", out)) else turns.removeAt(turns.size - 1)
            scrollDown()
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun build() {
        val size = U.realSize(ctx)
        val wpx = (size.x * 0.92f).toInt()
        val hpx = (size.y * 0.55f).toInt()
        val params = overlayParams(
            wpx, hpx,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        ).apply {
            x = (size.x - wpx) / 2
            y = (size.y * 0.08f).toInt()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        lp = params

        val frame = KeyFrame(ctx) { hide() }
        frame.isFocusable = true
        frame.isFocusableInTouchMode = true

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = gradientBg(intArrayOf(0xFF2E1580.toInt(), 0xFF1B0B4B.toInt()), 22f * d)
            roundClip(22f * d)
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        header.addView(GlyphView(ctx, GlyphView.Kind.STAR, 0xFFD8C6FF.toInt()),
            LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(6) })
        header.addView(TextView(ctx).apply {
            text = Ai.NAME
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = displayTypeface()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(iconButton(GlyphView.Kind.MINUS, 30) { hide() },
            LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(6) })
        header.addView(iconButton(GlyphView.Kind.CLOSE, 30) { close() },
            LinearLayout.LayoutParams(dp(30), dp(30)))
        col.addView(header, LinearLayout.LayoutParams(-1, dp(42)))

        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        header.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = params.x; oy = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val s = U.realSize(ctx)
                    params.x = (ox + (e.rawX - sx)).toInt().coerceIn(0, max(0, s.x - params.width))
                    params.y = (oy + (e.rawY - sy)).toInt().coerceIn(0, max(0, s.y - params.height))
                    if (added) wm.updateViewLayout(frame, params)
                }
            }
            true
        }

        val msgs = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(2), dp(12), dp(10))
        }
        list = msgs
        val sv = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        sv.addView(msgs, FrameLayout.LayoutParams(-1, -2))
        scroll = sv
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(8))
        }
        val field = EditText(ctx).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(0x99FFFFFF.toInt())
            hint = "Tanya " + Ai.NAME
            textSize = 14f
            maxLines = 3
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = gradientBg(intArrayOf(0x2EFFFFFF, 0x2EFFFFFF), 18f * d)
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) { send(); true } else false
            }
        }
        input = field
        bar.addView(field, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
        val sendBtn = FrameLayout(ctx).apply {
            background = ovalBg(intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET))
            setOnClickListener { send() }
            pressable()
        }
        sendBtn.addView(GlyphView(ctx, GlyphView.Kind.CHEVRON_RIGHT),
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        bar.addView(sendBtn, LinearLayout.LayoutParams(dp(40), dp(40)))
        col.addView(bar, LinearLayout.LayoutParams(-1, -2))

        frame.addView(col, FrameLayout.LayoutParams(-1, -1))
        root = frame
        bubble("Halo! Aku " + Ai.NAME + ". Mau tanya apa?", false)
    }
}
