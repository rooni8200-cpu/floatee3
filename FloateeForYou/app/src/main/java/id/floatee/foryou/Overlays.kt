package id.floatee.foryou

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

fun overlayParams(w: Int, h: Int, flags: Int): WindowManager.LayoutParams =
    WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Matikan animasi jendela bawaan sistem (geser/pudar dari tepi) yang membuat
        // panel tampak berkedip; animasi kita sendiri yang dipakai.
        windowAnimations = R.style.NoWinAnim
        try {
            val f = WindowManager.LayoutParams::class.java.getField("privateFlags")
            f.setInt(this, f.getInt(this) or 0x40) // PRIVATE_FLAG_NO_MOVE_ANIMATION
        } catch (_: Throwable) {
        }
    }

/* ====================================================================== */
/*  Pemilih area teks (di atas screenshot yang dibekukan)                  */
/* ====================================================================== */

class CropView(ctx: Context, private val onChange: (RectF) -> Unit) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    val sel = RectF()
    private var inited = false

    private enum class Mode { NONE, MOVE, DRAG }

    private var mode = Mode.NONE
    private var ax = 0f
    private var ay = 0f
    private var lastX = 0f
    private var lastY = 0f

    private val dim = Paint().apply { color = 0x99000000.toInt() }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Pal.SKY
        strokeWidth = 2f * d
    }
    private val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pal.SKY }
    private val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 2f * d
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (!inited && w > 0 && h > 0) {
            inited = true
            sel.set(w * 0.10f, h * 0.38f, w * 0.90f, h * 0.38f + max(h * 0.12f, 90f * d))
            onChange(sel)
        }
    }

    override fun onDraw(c: Canvas) {
        c.save()
        c.clipOutRect(sel)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
        c.restore()
        c.drawRoundRect(sel, 4f * d, 4f * d, border)
        val r = 8f * d
        for ((x, y) in corners()) {
            c.drawCircle(x, y, r, dotFill)
            c.drawCircle(x, y, r, dotRing)
        }
    }

    private fun corners() = listOf(
        Pair(sel.left, sel.top), Pair(sel.right, sel.top),
        Pair(sel.left, sel.bottom), Pair(sel.right, sel.bottom)
    )

    private fun clampX(x: Float) = x.coerceIn(0f, width.toFloat())
    private fun clampY(y: Float) = y.coerceIn(0f, height.toFloat())

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = clampX(e.x)
        val y = clampY(e.y)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val slop = 32f * d
                var hit = false
                for ((cx, cy) in corners()) {
                    if (abs(x - cx) <= slop && abs(y - cy) <= slop) {
                        // titik tetap = sudut di seberangnya
                        ax = if (cx == sel.left) sel.right else sel.left
                        ay = if (cy == sel.top) sel.bottom else sel.top
                        hit = true
                        break
                    }
                }
                if (hit) {
                    mode = Mode.DRAG
                } else if (sel.contains(x, y)) {
                    mode = Mode.MOVE
                    lastX = x
                    lastY = y
                } else {
                    mode = Mode.DRAG
                    ax = x
                    ay = y
                    sel.set(x, y, x, y)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    Mode.MOVE -> {
                        var dx = x - lastX
                        var dy = y - lastY
                        dx = dx.coerceIn(-sel.left, width - sel.right)
                        dy = dy.coerceIn(-sel.top, height - sel.bottom)
                        sel.offset(dx, dy)
                        lastX = x
                        lastY = y
                    }
                    Mode.DRAG -> sel.set(min(ax, x), min(ay, y), max(ax, x), max(ay, y))
                    Mode.NONE -> {}
                }
                invalidate()
                onChange(sel)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.DRAG) {
                    val minW = 56f * d
                    val minH = 36f * d
                    if (sel.width() < minW) sel.right = min(width.toFloat(), sel.left + minW)
                    if (sel.height() < minH) sel.bottom = min(height.toFloat(), sel.top + minH)
                    if (sel.width() < minW) sel.left = max(0f, sel.right - minW)
                    if (sel.height() < minH) sel.top = max(0f, sel.bottom - minH)
                }
                mode = Mode.NONE
                invalidate()
                onChange(sel)
            }
        }
        return true
    }
}

class CropOverlay(
    private val ctx: Context,
    private val wm: WindowManager,
    private val shot: Bitmap,
    private val onConfirm: (Bitmap) -> Unit,
    private val onCancel: () -> Unit
) {
    private val d = ctx.resources.displayMetrics.density
    private val root = FrameLayout(ctx)
    private var added = false
    private var cropView: CropView? = null
    private var pill: LinearLayout? = null
    private var hint: TextView? = null

    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    fun show() {
        val size = U.realSize(ctx)

        root.addView(ImageView(ctx).apply {
            setImageBitmap(shot)
            scaleType = ImageView.ScaleType.FIT_XY
        }, FrameLayout.LayoutParams(-1, -1))

        val pillW = dp(124)
        val pillH = dp(60)
        val pillView = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = gradientBg(intArrayOf(0xEE1B0B4B.toInt(), 0xEE2A1070.toInt()), 30f * d)
        }
        pillView.addView(roundButton(GlyphView.Kind.CLOSE, Pal.RED) { cancel() },
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { rightMargin = dp(8) })
        pillView.addView(roundButton(GlyphView.Kind.CHECK, Pal.GREEN) { confirm() },
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { leftMargin = dp(8) })
        pill = pillView

        val cv = CropView(ctx) { sel -> placePill(sel, size.x, size.y, pillW, pillH) }
        cropView = cv
        root.addView(cv, FrameLayout.LayoutParams(-1, -1))
        root.addView(pillView, FrameLayout.LayoutParams(pillW, pillH, Gravity.TOP or Gravity.START))

        val tip = TextView(ctx).apply {
            text = "Seret sudut untuk memilih teks, lalu tekan ✓"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = gradientBg(intArrayOf(0xCC2A1070.toInt(), 0xCC3B1D96.toInt()), 18f * d)
        }
        hint = tip
        root.addView(tip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(56)
        })
        tip.postDelayed({ tip.animate().alpha(0f).setDuration(400).start() }, 3200)

        val lp = overlayParams(
            size.x, size.y,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        ).apply {
            x = 0
            y = 0
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30)
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        root.alpha = 0f
        wm.addView(root, lp)
        added = true
        root.animate().alpha(1f).setDuration(160).start()
    }

    private fun roundButton(kind: GlyphView.Kind, color: Int, click: () -> Unit): View {
        val f = FrameLayout(ctx).apply {
            background = ovalBg(intArrayOf(color, color))
            setOnClickListener { click() }
            pressable()
        }
        f.addView(GlyphView(ctx, kind), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        return f
    }

    private fun placePill(sel: RectF, sw: Int, sh: Int, pw: Int, ph: Int) {
        val p = pill ?: return
        val m = 10f * d
        val x = (sel.centerX() - pw / 2f).coerceIn(m, max(m, sw - pw - m))
        var y = sel.bottom + 14f * d
        if (y + ph > sh - 24f * d) y = sel.top - ph - 14f * d
        if (y < 24f * d) y = sh - ph - 40f * d
        p.x = x
        p.y = y
    }

    private fun confirm() {
        val cv = cropView ?: return
        val sel = cv.sel
        if (cv.width <= 0 || cv.height <= 0) return
        val sx = shot.width / cv.width.toFloat()
        val sy = shot.height / cv.height.toFloat()
        val l = (sel.left * sx).toInt().coerceIn(0, shot.width - 1)
        val t = (sel.top * sy).toInt().coerceIn(0, shot.height - 1)
        val cw = ((sel.right - sel.left) * sx).toInt().coerceIn(1, shot.width - l)
        val ch = ((sel.bottom - sel.top) * sy).toInt().coerceIn(1, shot.height - t)
        val out = try {
            Bitmap.createBitmap(shot, l, t, cw, ch)
        } catch (e: Exception) {
            null
        }
        dismiss()
        if (out != null) onConfirm(out) else onCancel()
    }

    private fun cancel() {
        dismiss()
        onCancel()
    }

    fun dismiss() {
        if (added) {
            added = false
            try { wm.removeView(root) } catch (_: Exception) {}
        }
    }
}

/* ====================================================================== */
/*  Kartu hasil teks                                                       */
/* ====================================================================== */

class MaxHeightScroll(ctx: Context, private val maxH: Int) : ScrollView(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST))
    }
}

class ResultOverlay(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onCopy: (String) -> Unit,
    private val onSearch: (String) -> Unit,
    private val onClose: () -> Unit
) {
    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    private var card: LinearLayout? = null
    private var added = false
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var transLabel: TextView
    private lateinit var trans: TextView
    private lateinit var actions: LinearLayout
    private lateinit var transBtn: TextView
    private lateinit var aiLabel: TextView
    private lateinit var aiText: TextView
    private lateinit var aiRow: LinearLayout
    private var lastOut = ""
    private var aiBusy = false
    private var current = ""
    private var translated = ""
    private var busy = false

    fun show() {
        val size = U.realSize(ctx)
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
            background = gradientBg(
                intArrayOf(0xFF3B1D96.toInt(), 0xFF22105F.toInt()), 22f * d,
                strokePx = dp(1), strokeColor = 0x33FFFFFF
            )
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(GlyphView(ctx, GlyphView.Kind.STAR, 0xFFD8C6FF.toInt()),
            LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(6) })
        title = TextView(ctx).apply {
            text = "Hasil Teks"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = displayTypeface()
        }
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val x = FrameLayout(ctx).apply {
            background = ovalBg(intArrayOf(0x26FFFFFF, 0x26FFFFFF))
            setOnClickListener { onClose() }
            pressable()
        }
        x.addView(GlyphView(ctx, GlyphView.Kind.CLOSE), FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        head.addView(x, LinearLayout.LayoutParams(dp(28), dp(28)))
        c.addView(head, LinearLayout.LayoutParams(-1, -2))

        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        body = TextView(ctx).apply {
            setTextColor(0xFFF3EEFF.toInt())
            textSize = 14.5f
            setLineSpacing(0f, 1.15f)
        }
        transLabel = TextView(ctx).apply {
            setTextColor(0xFFD8C6FF.toInt())
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        trans = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            textSize = 14.5f
            setLineSpacing(0f, 1.15f)
            visibility = View.GONE
        }
        aiLabel = TextView(ctx).apply {
            setTextColor(0xFFD8C6FF.toInt())
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        aiText = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            textSize = 14.5f
            setLineSpacing(0f, 1.15f)
            visibility = View.GONE
        }
        inner.addView(body, LinearLayout.LayoutParams(-1, -2))
        inner.addView(transLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        inner.addView(trans, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        inner.addView(aiLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        inner.addView(aiText, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        c.addView(MaxHeightScroll(ctx, (size.y * 0.32f).toInt()).apply { addView(inner) },
            LinearLayout.LayoutParams(-1, -2))

        actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(pillButton("Salin", intArrayOf(0x33FFFFFF, 0x33FFFFFF)) {
            val t = if (lastOut.isNotEmpty()) lastOut else current
            if (t.isNotEmpty()) onCopy(t)
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        transBtn = pillButton("Terjemah", intArrayOf(0xFFA78BFA.toInt(), 0xFF7C3AED.toInt())) { translate() }
        actions.addView(transBtn, LinearLayout.LayoutParams(0, dp(42), 1.2f).apply {
            leftMargin = dp(4); rightMargin = dp(4)
        })
        actions.addView(pillButton("Cari", intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET)) {
            if (current.isNotEmpty()) onSearch(current)
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        c.addView(actions, LinearLayout.LayoutParams(-1, -2))

        aiRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        aiRow.addView(TextView(ctx).apply {
            text = "AI"
            setTextColor(0xFFD8C6FF.toInt())
            textSize = 13f
            typeface = displayTypeface()
        }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        val aiColors = intArrayOf(0xFF34D399.toInt(), 0xFF059669.toInt())
        aiRow.addView(pillButton("Jelaskan", aiColors) { askAi("Jelaskan", Ai.JELASKAN) },
            LinearLayout.LayoutParams(0, dp(38), 1f).apply { rightMargin = dp(4) })
        aiRow.addView(pillButton("Ringkas", aiColors) { askAi("Ringkasan", Ai.RINGKAS) },
            LinearLayout.LayoutParams(0, dp(38), 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
        aiRow.addView(pillButton("Perbaiki", aiColors) { askAi("Perbaikan", Ai.PERBAIKI) },
            LinearLayout.LayoutParams(0, dp(38), 1f).apply { leftMargin = dp(4) })
        c.addView(aiRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        card = c

        val width = min(size.x - dp(32), dp(440))
        val lp = overlayParams(
            width, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(36)
        }
        showLoading()
        c.alpha = 0f
        c.translationY = dp(24).toFloat()
        wm.addView(c, lp)
        added = true
        c.animate().alpha(1f).translationY(0f).setDuration(220).start()
    }

    private fun pillButton(label: String, colors: IntArray, click: () -> Unit) = TextView(ctx).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 13.5f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = gradientBg(colors, 21f * d)
        setOnClickListener { click() }
        pressable()
    }

    fun showLoading() {
        current = ""
        translated = ""
        lastOut = ""
        body.text = "Membaca teks\u2026"
        body.alpha = 0.7f
        transLabel.visibility = View.GONE
        trans.visibility = View.GONE
        aiLabel.visibility = View.GONE
        aiText.visibility = View.GONE
        actions.visibility = View.GONE
        aiRow.visibility = View.GONE
    }

    fun showText(text: String?, autoTranslate: Boolean) {
        val t = text?.trim().orEmpty()
        current = t
        translated = ""
        lastOut = ""
        aiLabel.visibility = View.GONE
        aiText.visibility = View.GONE
        if (t.isEmpty()) {
            body.text = "Tidak ada teks yang terbaca. Coba pilih area yang lebih jelas."
            body.alpha = 0.8f
            actions.visibility = View.GONE
            aiRow.visibility = View.GONE
        } else {
            body.text = t
            body.alpha = 1f
            actions.visibility = View.VISIBLE
            aiRow.visibility = View.VISIBLE
            if (autoTranslate) translate()
        }
    }

    private fun askAi(name: String, instruction: String) {
        if (current.isEmpty() || aiBusy) return
        if (!Ai.hasKey(ctx)) {
            aiLabel.visibility = View.VISIBLE
            aiLabel.text = "Kunci AI belum diisi. Mengalihkan ke aplikasi\u2026"
            aiText.visibility = View.GONE
            try {
                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
            return
        }
        aiBusy = true
        aiLabel.visibility = View.VISIBLE
        aiLabel.text = "AI sedang menjawab\u2026"
        aiText.visibility = View.GONE
        Ai.run(ctx, instruction, current) { ok, out ->
            aiBusy = false
            if (ok) {
                lastOut = out
                aiLabel.text = name + "  (" + Ai.NAME + ")"
                aiText.text = out
                aiText.visibility = View.VISIBLE
            } else {
                aiLabel.text = out
                aiText.visibility = View.GONE
            }
        }
    }

    private fun translate() {
        if (current.isEmpty() || busy) return
        busy = true
        transLabel.visibility = View.VISIBLE
        transLabel.text = "Menerjemahkan\u2026 (pertama kali perlu internet untuk mengunduh bahasa)"
        trans.visibility = View.GONE
        transBtn.alpha = 0.6f
        Translate.run(ctx, current) { ok, text, label ->
            busy = false
            transBtn.alpha = 1f
            if (ok) {
                translated = text
                lastOut = text
                transLabel.text = "Terjemahan  (" + label + ")"
                trans.text = text
                trans.visibility = View.VISIBLE
            } else {
                translated = ""
                transLabel.text = text
                trans.visibility = View.GONE
            }
        }
    }

    fun dismiss() {
        if (added) {
            added = false
            try { wm.removeView(card) } catch (_: Exception) {}
        }
    }
}
