package id.floatee.foryou

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/* ---------- helper kecil ---------- */

/** Efek tekan: mengecil sedikit lalu kembali, tanpa menelan klik. */
fun View.pressable() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN ->
                v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(80).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
        }
        false
    }
}

fun View.roundClip(radiusPx: Float) {
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }
    clipToOutline = true
}

fun gradientBg(
    colors: IntArray,
    radiusPx: Float,
    orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR,
    strokePx: Int = 0,
    strokeColor: Int = 0
): GradientDrawable = GradientDrawable(orientation, colors).apply {
    cornerRadius = radiusPx
    if (strokePx > 0) setStroke(strokePx, strokeColor)
}

fun ovalBg(colors: IntArray): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { shape = GradientDrawable.OVAL }

/** Font tampilan: tebal-miring, dipakai untuk "Niel" dan judul. */
fun displayTypeface(): Typeface =
    Typeface.create(Typeface.create("sans-serif-black", Typeface.NORMAL), 900, true)

fun sparklePath(cx: Float, cy: Float, r: Float, out: Path = Path()): Path {
    val k = 0.17f
    out.reset()
    out.moveTo(cx, cy - r)
    out.lineTo(cx + r * k, cy - r * k)
    out.lineTo(cx + r, cy)
    out.lineTo(cx + r * k, cy + r * k)
    out.lineTo(cx, cy + r)
    out.lineTo(cx - r * k, cy + r * k)
    out.lineTo(cx - r, cy)
    out.lineTo(cx - r * k, cy - r * k)
    out.close()
    return out
}

/* ---------- ikon yang digambar langsung (ringan, tajam di semua layar) ---------- */

class GlyphView(ctx: Context, var kind: Kind, var tint: Int = Color.WHITE) : View(ctx) {
    enum class Kind {
        SHOT, REC, STOP, CROP, WEB, CLOSE, CHECK, CHEVRON, STAR, BACK, RELOAD, MINUS,
        TRANSLATE, GEAR, PLAY, LAYERS, BELL, BULB, CHEVRON_RIGHT
    }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    private fun baseline(cy: Float): Float {
        val fm = txtP.fontMetrics
        return cy - (fm.ascent + fm.descent) / 2f
    }

    fun changeKind(k: Kind) {
        kind = k
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        if (s <= 0f) return
        c.save()
        c.translate((width - s) / 2f, (height - s) / 2f)
        stroke.color = tint
        stroke.strokeWidth = s * 0.085f
        fill.color = tint
        path.reset()

        when (kind) {
            Kind.SHOT -> {
                val a = 0.18f * s
                val b = 0.82f * s
                val l = 0.22f * s
                path.moveTo(a, a + l); path.lineTo(a, a); path.lineTo(a + l, a)
                path.moveTo(b - l, a); path.lineTo(b, a); path.lineTo(b, a + l)
                path.moveTo(b, b - l); path.lineTo(b, b); path.lineTo(b - l, b)
                path.moveTo(a + l, b); path.lineTo(a, b); path.lineTo(a, b - l)
                c.drawPath(path, stroke)
                c.drawCircle(s / 2, s / 2, s * 0.09f, fill)
            }
            Kind.REC -> {
                c.drawCircle(s / 2, s / 2, s * 0.34f, stroke)
                fill.color = Pal.RED
                c.drawCircle(s / 2, s / 2, s * 0.17f, fill)
            }
            Kind.STOP -> {
                c.drawCircle(s / 2, s / 2, s * 0.34f, stroke)
                fill.color = Pal.RED
                c.drawRoundRect(RectF(s * 0.38f, s * 0.38f, s * 0.62f, s * 0.62f), s * 0.05f, s * 0.05f, fill)
            }
            Kind.CROP -> {
                path.moveTo(0.30f * s, 0.14f * s); path.lineTo(0.30f * s, 0.70f * s); path.lineTo(0.86f * s, 0.70f * s)
                path.moveTo(0.14f * s, 0.30f * s); path.lineTo(0.70f * s, 0.30f * s); path.lineTo(0.70f * s, 0.86f * s)
                c.drawPath(path, stroke)
            }
            Kind.WEB -> {
                c.drawCircle(s / 2, s / 2, s * 0.34f, stroke)
                c.drawOval(RectF(s * 0.36f, s * 0.16f, s * 0.64f, s * 0.84f), stroke)
                path.moveTo(0.16f * s, 0.5f * s); path.lineTo(0.84f * s, 0.5f * s)
                c.drawPath(path, stroke)
            }
            Kind.CLOSE -> {
                path.moveTo(0.28f * s, 0.28f * s); path.lineTo(0.72f * s, 0.72f * s)
                path.moveTo(0.72f * s, 0.28f * s); path.lineTo(0.28f * s, 0.72f * s)
                c.drawPath(path, stroke)
            }
            Kind.CHECK -> {
                stroke.strokeWidth = s * 0.11f
                path.moveTo(0.24f * s, 0.52f * s); path.lineTo(0.43f * s, 0.71f * s); path.lineTo(0.77f * s, 0.31f * s)
                c.drawPath(path, stroke)
            }
            Kind.CHEVRON -> {
                path.moveTo(0.28f * s, 0.40f * s); path.lineTo(0.50f * s, 0.62f * s); path.lineTo(0.72f * s, 0.40f * s)
                c.drawPath(path, stroke)
            }
            Kind.BACK -> {
                path.moveTo(0.62f * s, 0.24f * s); path.lineTo(0.36f * s, 0.50f * s); path.lineTo(0.62f * s, 0.76f * s)
                c.drawPath(path, stroke)
            }
            Kind.MINUS -> {
                path.moveTo(0.26f * s, 0.5f * s); path.lineTo(0.74f * s, 0.5f * s)
                c.drawPath(path, stroke)
            }
            Kind.RELOAD -> {
                val r = 0.27f * s
                val oval = RectF(s / 2 - r, s / 2 - r, s / 2 + r, s / 2 + r)
                c.drawArc(oval, 25f, 285f, false, stroke)
                // kepala panah di ujung busur (sudut 310 derajat)
                val th = Math.toRadians(310.0)
                val ex = (s / 2 + r * cos(th)).toFloat()
                val ey = (s / 2 + r * sin(th)).toFloat()
                val tx = (-sin(th)).toFloat()
                val ty = cos(th).toFloat()
                val px = cos(th).toFloat()
                val py = sin(th).toFloat()
                val len = 0.17f * s
                val wid = 0.12f * s
                path.moveTo(ex + tx * len, ey + ty * len)
                path.lineTo(ex + px * wid, ey + py * wid)
                path.lineTo(ex - px * wid, ey - py * wid)
                path.close()
                c.drawPath(path, fill)
            }
            Kind.STAR -> {
                c.drawPath(sparklePath(s / 2, s / 2, s * 0.47f, path), fill)
            }
            Kind.CHEVRON_RIGHT -> {
                path.moveTo(0.38f * s, 0.26f * s); path.lineTo(0.62f * s, 0.50f * s); path.lineTo(0.38f * s, 0.74f * s)
                c.drawPath(path, stroke)
            }
            Kind.PLAY -> {
                path.moveTo(0.30f * s, 0.20f * s); path.lineTo(0.30f * s, 0.80f * s)
                path.lineTo(0.80f * s, 0.50f * s); path.close()
                c.drawPath(path, fill)
                stroke.strokeWidth = s * 0.06f
                c.drawPath(path, stroke)
            }
            Kind.GEAR -> {
                c.drawCircle(s / 2, s / 2, s * 0.24f, stroke)
                c.drawCircle(s / 2, s / 2, s * 0.09f, stroke)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val ca = cos(a).toFloat()
                    val sa = sin(a).toFloat()
                    c.drawLine(
                        s / 2 + ca * s * 0.31f, s / 2 + sa * s * 0.31f,
                        s / 2 + ca * s * 0.41f, s / 2 + sa * s * 0.41f, stroke
                    )
                }
            }
            Kind.LAYERS -> {
                path.moveTo(0.50f * s, 0.16f * s); path.lineTo(0.86f * s, 0.36f * s)
                path.lineTo(0.50f * s, 0.56f * s); path.lineTo(0.14f * s, 0.36f * s); path.close()
                path.moveTo(0.14f * s, 0.56f * s); path.lineTo(0.50f * s, 0.76f * s); path.lineTo(0.86f * s, 0.56f * s)
                c.drawPath(path, stroke)
            }
            Kind.BELL -> {
                c.drawArc(RectF(0.28f * s, 0.16f * s, 0.72f * s, 0.60f * s), 180f, 180f, false, stroke)
                path.moveTo(0.28f * s, 0.38f * s); path.lineTo(0.20f * s, 0.68f * s)
                path.lineTo(0.80f * s, 0.68f * s); path.lineTo(0.72f * s, 0.38f * s)
                c.drawPath(path, stroke)
                c.drawArc(RectF(0.42f * s, 0.72f * s, 0.58f * s, 0.88f * s), 0f, 180f, false, stroke)
            }
            Kind.BULB -> {
                c.drawCircle(0.5f * s, 0.38f * s, 0.22f * s, stroke)
                path.moveTo(0.40f * s, 0.68f * s); path.lineTo(0.60f * s, 0.68f * s)
                path.moveTo(0.43f * s, 0.80f * s); path.lineTo(0.57f * s, 0.80f * s)
                c.drawPath(path, stroke)
            }
            Kind.TRANSLATE -> {
                val cr = s * 0.10f
                c.drawRoundRect(RectF(0.10f * s, 0.12f * s, 0.60f * s, 0.62f * s), cr, cr, stroke)
                txtP.color = tint
                txtP.textSize = s * 0.32f
                c.drawText("A", 0.35f * s, baseline(0.37f * s), txtP)
                c.drawRoundRect(RectF(0.42f * s, 0.42f * s, 0.90f * s, 0.90f * s), cr, cr, fill)
                txtP.color = 0xFF3B1D96.toInt()
                c.drawText("文", 0.66f * s, baseline(0.66f * s), txtP)
            }
        }
        c.restore()
    }
}

/* ---------- gelembung "Niel" ---------- */

class BubbleView(ctx: Context) : View(ctx) {
    var recording: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gloss = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val star = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = displayTypeface()
        letterSpacing = 0.03f
        setShadowLayer(3f * d, 0f, 1f * d, 0x77000000)
    }
    private val starPath = Path()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val cx = w / 2f
        val cy = height / 2f
        val r = w / 2f - 5f * d

        fill.shader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET, Pal.VIOLET_DARK),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        fill.setShadowLayer(6f * d, 0f, 2f * d, 0x66000000)
        c.drawCircle(cx, cy, r, fill)

        gloss.shader = RadialGradient(
            cx - r * 0.35f, cy - r * 0.5f, r * 1.1f,
            0x59FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, gloss)

        ring.strokeWidth = if (recording) 3f * d else 1.5f * d
        ring.color = if (recording) Pal.RED else 0x73FFFFFF
        c.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)

        txt.textSize = 17f * d
        val maxW = r * 1.55f
        val tw = txt.measureText("Niel")
        if (tw > maxW) txt.textSize = txt.textSize * maxW / tw
        val ty = cy - (txt.descent() + txt.ascent()) / 2f
        c.drawText("Niel", cx, ty, txt)

        c.drawPath(sparklePath(cx + r * 0.74f, cy - r * 0.70f, 6.5f * d, starPath), star)
    }
}

/* ---------- kartu panel ---------- */

class PanelCard(ctx: Context, private val cb: Callbacks) : LinearLayout(ctx) {

    interface Callbacks {
        fun onShot()
        fun onRecord()
        fun onCrop()
        fun onTranslate()
        fun onBrowser()
        fun onAi()
        fun onCollapse()
        fun onClose()
    }

    private val d = ctx.resources.displayMetrics.density
    private var recGlyph: GlyphView? = null
    private var recLabel: TextView? = null

    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    init {
        orientation = VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(14))
        background = gradientBg(
            intArrayOf(0xFF3B1D96.toInt(), 0xFF22105F.toInt()), 24f * d,
            GradientDrawable.Orientation.TL_BR, dp(1), 0x33FFFFFF
        )

        // judul
        val header = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(GlyphView(ctx, GlyphView.Kind.STAR, 0xFFD8C6FF.toInt()),
            LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(6) })
        val titles = LinearLayout(ctx).apply { orientation = VERTICAL }
        titles.addView(TextView(ctx).apply {
            text = "Floatee for You"
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = displayTypeface()
        })
        titles.addView(TextView(ctx).apply {
            text = "Alat cepat di mana saja"
            setTextColor(0xB3FFFFFF.toInt())
            textSize = 11f
        })
        header.addView(titles, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val chev = FrameLayout(ctx).apply {
            background = ovalBg(intArrayOf(0x26FFFFFF, 0x26FFFFFF))
            addView(GlyphView(ctx, GlyphView.Kind.CHEVRON),
                FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener { cb.onCollapse() }
            pressable()
        }
        header.addView(chev, LayoutParams(dp(30), dp(30)))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // kisi 2 + 2 + 3
        val rows = listOf(tileRow(), tileRow(), tileRow())
        rows[0].addView(tile(GlyphView.Kind.SHOT, "Screenshot",
            intArrayOf(0xFF38BDF8.toInt(), 0xFF6366F1.toInt())) { cb.onShot() })
        rows[0].addView(tile(GlyphView.Kind.REC, "Rekam Layar",
            intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt())) { cb.onRecord() })
        rows[1].addView(tile(GlyphView.Kind.CROP, "Salin Teks",
            intArrayOf(0xFF34D399.toInt(), 0xFF059669.toInt())) { cb.onCrop() })
        rows[1].addView(tile(GlyphView.Kind.TRANSLATE, "Terjemah",
            intArrayOf(0xFFA78BFA.toInt(), 0xFF7C3AED.toInt())) { cb.onTranslate() })
        rows[2].addView(tile(GlyphView.Kind.WEB, "Browser",
            intArrayOf(0xFFFBBF24.toInt(), 0xFFF97316.toInt())) { cb.onBrowser() })
        rows[2].addView(tile(GlyphView.Kind.STAR, Ai.NAME,
            intArrayOf(0xFF2DD4BF.toInt(), 0xFF0EA5E9.toInt())) { cb.onAi() })
        rows[2].addView(tile(GlyphView.Kind.CLOSE, "Tutup",
            intArrayOf(0xFF94A3B8.toInt(), 0xFF475569.toInt())) { cb.onClose() })
        for ((i, r) in rows.withIndex()) {
            addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(if (i == 0) 10 else 8)
            })
        }
    }

    private fun tileRow() = LinearLayout(context).apply { orientation = HORIZONTAL }

    private fun tile(kind: GlyphView.Kind, label: String, colors: IntArray, onClick: () -> Unit): View {
        val ctx = context
        val box = LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(10), dp(4), dp(10))
            background = gradientBg(intArrayOf(0x24FFFFFF, 0x14FFFFFF), 16f * d)
            setOnClickListener { onClick() }
            pressable()
        }
        val iconWrap = FrameLayout(ctx).apply { background = ovalBg(colors) }
        val glyph = GlyphView(ctx, kind)
        iconWrap.addView(glyph, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        box.addView(iconWrap, LayoutParams(dp(40), dp(40)))
        val tv = TextView(ctx).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 11.5f
            gravity = Gravity.CENTER
            maxLines = 1
        }
        box.addView(tv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        if (kind == GlyphView.Kind.REC) {
            recGlyph = glyph
            recLabel = tv
        }
        box.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = dp(4); rightMargin = dp(4)
        }
        return box
    }

    fun setRecording(on: Boolean, label: String) {
        recGlyph?.changeKind(if (on) GlyphView.Kind.STOP else GlyphView.Kind.REC)
        recLabel?.text = if (on) label else "Rekam Layar"
    }
}
