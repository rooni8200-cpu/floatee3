package id.floatee.foryou

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Tiga titik yang melompat bergantian saat AI sedang "mikir". */
class TypingDots(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7B3AED.toInt() }
    private var t = 0f
    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                t = it.animatedFraction
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val cy = height / 2f
        val gap = 11f * d
        val startX = width / 2f - gap
        for (i in 0..2) {
            val ph = (t - i * 0.16f)
            val w = sin(ph * 2f * PI.toFloat())
            val lift = if (w > 0f) w else 0f
            p.alpha = (110 + 145 * lift).toInt()
            c.drawCircle(startX + i * gap, cy - lift * 4.5f * d, (3.2f + 0.9f * lift) * d, p)
        }
    }
}

/** Pegangan di pojok kanan bawah untuk mengubah ukuran jendela. */
private class GripView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB9A8F2.toInt()
        strokeWidth = 2f * d
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(c: Canvas) {
        val r = width - 7f * d
        val b = height - 5f * d
        for (i in 1..3) {
            val o = i * 5f * d
            c.drawLine(r, b - o, r - o, b, p)
        }
    }
}

/** Jendela chat AI yang melayang: bisa digeser, diubah ukurannya, dan dikecilkan. */
class AiChatWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onCopy: (String) -> Unit,
    private val onImageSearch: (String) -> Unit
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

    private val ink = 0xFF1E1B4B.toInt()
    private val soft = 0xFF6B6490.toInt()

    private var root: KeyFrame? = null
    private var lp: WindowManager.LayoutParams? = null
    private var list: LinearLayout? = null
    private var scroll: ScrollView? = null
    private var input: EditText? = null
    private var sendBtn: View? = null
    private var added = false
    private var busy = false
    private var typer: ValueAnimator? = null
    private val turns = ArrayList<Pair<String, String>>()

    val isShown: Boolean get() = added

    fun show() {
        if (root == null) build()
        val r = root ?: return
        if (!added) {
            r.alpha = 0f
            r.scaleX = 0.94f
            r.scaleY = 0.94f
            wm.addView(r, lp)
            added = true
            r.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(DecelerateInterpolator(1.5f)).start()
        }
    }

    fun hide() {
        if (!added) return
        added = false
        hideKeyboard()
        root?.animate()?.cancel()
        try { wm.removeView(root) } catch (_: Exception) {}
    }

    fun close() {
        hide()
        typer?.cancel()
        typer = null
        root = null
        list = null
        scroll = null
        input = null
        sendBtn = null
        busy = false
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

    private fun roundButton(kind: GlyphView.Kind, size: Int, colors: IntArray, tint: Int, click: () -> Unit): View {
        val f = FrameLayout(ctx).apply {
            background = ovalBg(colors)
            setOnClickListener { click() }
            pressable()
        }
        f.addView(GlyphView(ctx, kind, tint),
            FrameLayout.LayoutParams(dp(size - 16), dp(size - 16), Gravity.CENTER))
        return f
    }

    private fun bubbleBg(mine: Boolean) =
        if (mine) gradientBg(intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET), 18f * d)
        else gradientBg(
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFF3EEFF.toInt()), 18f * d,
            GradientDrawable.Orientation.TL_BR, dp(1), 0xFFE6DDFF.toInt()
        )

    private fun popIn(v: View, mine: Boolean) {
        v.alpha = 0f
        v.translationY = dp(12).toFloat()
        v.scaleX = 0.94f
        v.scaleY = 0.94f
        v.pivotX = if (mine) v.width.toFloat().coerceAtLeast(1f) else 0f
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(240).setInterpolator(DecelerateInterpolator(1.6f)).start()
    }

    private fun bubble(text: String, mine: Boolean): TextView {
        val tv = TextView(ctx).apply {
            this.text = text
            setTextColor(if (mine) Color.WHITE else ink)
            textSize = 14.5f
            setLineSpacing(0f, 1.12f)
            setPadding(dp(13), dp(9), dp(13), dp(9))
            background = bubbleBg(mine)
            if (!mine) setOnLongClickListener { onCopy(this.text.toString()); true }
        }
        addRow(tv, mine)
        return tv
    }

    private fun addRow(v: View, mine: Boolean) {
        val lpv = LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(8)
            gravity = if (mine) Gravity.END else Gravity.START
            if (mine) leftMargin = dp(36) else rightMargin = dp(36)
        }
        list?.addView(v, lpv)
        popIn(v, mine)
        scrollDown()
    }

    private fun scrollDown() {
        scroll?.post { scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    /** Gelembung "lagi mikir": tiga titik beranimasi. */
    private fun typingBubble(): View {
        val box = FrameLayout(ctx).apply { background = bubbleBg(false) }
        box.addView(TypingDots(ctx), FrameLayout.LayoutParams(dp(58), dp(34)))
        addRow(box, false)
        return box
    }

    /** Jawaban muncul sedikit demi sedikit, bukan langsung utuh. */
    private fun typeOut(tv: TextView, full: String) {
        typer?.cancel()
        val ms = min(2400L, max(350L, full.length * 11L))
        typer = ValueAnimator.ofInt(0, full.length).apply {
            duration = ms
            interpolator = LinearInterpolator()
            addUpdateListener {
                val n = it.animatedValue as Int
                tv.text = full.substring(0, min(n, full.length))
                if (n % 12 == 0) scrollDown()
            }
            start()
        }
    }

    private val imageRegex =
        Regex("^(cari|carikan|cariin|search)\\s+(gambar|foto|image)\\s+(.+)$", RegexOption.IGNORE_CASE)

    private fun searchImage(q: String) {
        val t = q.trim()
        if (t.isEmpty()) {
            bubble("Ketik dulu mau cari gambar apa, terus tekan tombol gambar ya 🖼️", false)
            return
        }
        input?.setText("")
        bubble("Cari gambar: $t", true)
        bubble("Gas, aku cariin gambarnya di browser ya ✨", false)
        hideKeyboard()
        onImageSearch(t)
    }

    private fun send() {
        val field = input ?: return
        val t = field.text.toString().trim()
        if (t.isEmpty() || busy) return
        val m = imageRegex.find(t)
        if (m != null) {
            searchImage(m.groupValues[3])
            return
        }
        if (!Ai.hasKey(ctx)) {
            bubble("Kunci AI-nya belum diisi nih. Aku buka aplikasinya ya, isi di roda gigi lalu Kunci AI.", false)
            try {
                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
            return
        }
        field.setText("")
        bubble(t, true)
        turns.add(Pair("user", t))
        val wait = typingBubble()
        busy = true
        sendBtn?.alpha = 0.5f
        Ai.chat(ctx, ArrayList(turns.takeLast(12))) { ok, out ->
            if (root == null) return@chat // jendela sudah ditutup
            busy = false
            sendBtn?.alpha = 1f
            list?.removeView(wait)
            if (ok) {
                turns.add(Pair("model", out))
                val tv = bubble("", false)
                typeOut(tv, out)
            } else {
                if (turns.isNotEmpty()) turns.removeAt(turns.size - 1)
                bubble(out, false)
            }
            scrollDown()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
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
            background = gradientBg(
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFEFE8FF.toInt()), 24f * d,
                GradientDrawable.Orientation.TL_BR, dp(1), 0xFFE2D8FF.toInt()
            )
            roundClip(24f * d)
        }

        /* --- kepala (bisa digeser) --- */
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(10), 0)
        }
        header.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.niel_star)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { rightMargin = dp(8) })
        val titles = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(TextView(ctx).apply {
            text = Ai.NAME
            setTextColor(ink)
            textSize = 15f
            typeface = displayTypeface()
        })
        titles.addView(TextView(ctx).apply {
            text = "Online • siap ngobrol"
            setTextColor(soft)
            textSize = 10.5f
        })
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        val violetSoft = intArrayOf(0xFFEDE7FF.toInt(), 0xFFE4DAFF.toInt())
        header.addView(roundButton(GlyphView.Kind.MINUS, 30, violetSoft, 0xFF5B2FD1.toInt()) { hide() },
            LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(6) })
        header.addView(roundButton(GlyphView.Kind.CLOSE, 30, violetSoft, 0xFF5B2FD1.toInt()) { close() },
            LinearLayout.LayoutParams(dp(30), dp(30)))
        col.addView(header, LinearLayout.LayoutParams(-1, dp(48)))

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

        /* --- daftar pesan --- */
        val msgs = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(2), dp(12), dp(10))
        }
        list = msgs
        val sv = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        sv.addView(msgs, FrameLayout.LayoutParams(-1, -2))
        scroll = sv
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        /* --- kolom ketik --- */
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(2))
        }
        bar.addView(
            roundButton(GlyphView.Kind.IMAGE, 40,
                intArrayOf(0xFF2DD4BF.toInt(), 0xFF0EA5E9.toInt()), Color.WHITE) {
                searchImage(input?.text?.toString().orEmpty())
            },
            LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(8) }
        )
        val field = EditText(ctx).apply {
            setTextColor(ink)
            setHintTextColor(0xFF9A93BC.toInt())
            hint = "Tanya " + Ai.NAME + " apa aja…"
            textSize = 14f
            maxLines = 3
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = gradientBg(
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()), 20f * d,
                GradientDrawable.Orientation.TL_BR, dp(1), 0xFFDCD0FF.toInt()
            )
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
        val sb = roundButton(GlyphView.Kind.SEND, 40,
            intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET), Color.WHITE) { send() }
        sendBtn = sb
        bar.addView(sb, LinearLayout.LayoutParams(dp(40), dp(40)))
        col.addView(bar, LinearLayout.LayoutParams(-1, -2))

        /* --- baris bawah dengan pegangan ubah ukuran --- */
        val foot = FrameLayout(ctx)
        val grip = GripView(ctx)
        foot.addView(grip, FrameLayout.LayoutParams(dp(44), dp(26), Gravity.END or Gravity.BOTTOM))
        col.addView(foot, LinearLayout.LayoutParams(-1, dp(26)))

        var gx = 0f
        var gy = 0f
        var gw = 0
        var gh = 0
        grip.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    gx = e.rawX; gy = e.rawY; gw = params.width; gh = params.height
                    v.parent.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    val s = U.realSize(ctx)
                    val minW = dp(250)
                    val minH = dp(300)
                    params.width = (gw + (e.rawX - gx)).toInt().coerceIn(min(minW, s.x), max(minW, s.x - params.x))
                    params.height = (gh + (e.rawY - gy)).toInt().coerceIn(min(minH, s.y), max(minH, s.y - params.y))
                    if (added) wm.updateViewLayout(frame, params)
                }
            }
            true
        }

        frame.addView(col, FrameLayout.LayoutParams(-1, -1))
        root = frame
        bubble("Yo! Aku " + Ai.NAME + " ✨ Mau nanya apa nih? Atau ketik \"cari gambar kucing lucu\" buat nyari gambar.", false)
    }
}
