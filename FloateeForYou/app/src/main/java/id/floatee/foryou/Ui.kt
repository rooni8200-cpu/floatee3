package id.floatee.foryou

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.max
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
        TRANSLATE, GEAR, PLAY, LAYERS, BELL, BULB, CHEVRON_RIGHT, IMAGE, SEND, AI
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
            Kind.IMAGE -> {
                val cr = s * 0.14f
                c.drawRoundRect(RectF(0.12f * s, 0.18f * s, 0.88f * s, 0.82f * s), cr, cr, stroke)
                c.drawCircle(0.34f * s, 0.40f * s, 0.07f * s, fill)
                path.moveTo(0.16f * s, 0.74f * s); path.lineTo(0.42f * s, 0.52f * s)
                path.lineTo(0.58f * s, 0.66f * s); path.lineTo(0.70f * s, 0.56f * s)
                path.lineTo(0.84f * s, 0.72f * s)
                c.drawPath(path, stroke)
            }
            Kind.AI -> {
                c.drawPath(sparklePath(0.42f * s, 0.58f * s, 0.34f * s, path), fill)
                c.drawPath(sparklePath(0.77f * s, 0.23f * s, 0.16f * s), fill)
                c.drawCircle(0.80f * s, 0.74f * s, 0.045f * s, fill)
            }
            Kind.SEND -> {
                path.moveTo(0.14f * s, 0.14f * s); path.lineTo(0.88f * s, 0.50f * s)
                path.lineTo(0.14f * s, 0.86f * s); path.lineTo(0.28f * s, 0.50f * s); path.close()
                c.drawPath(path, fill)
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

/* ---------- permukaan kaca ---------- */

/** Kaca buram: isi tembus pandang, kilau di sisi atas, dan garis tepi terang yang tipis. */
class GlassDrawable(
    private val radius: Float,
    private val topColor: Int,
    private val bottomColor: Int,
    private val borderPx: Float,
    private val glowColor: Int = 0x26A78BFA
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    override fun onBoundsChange(b: Rect) {
        fill.shader = LinearGradient(
            0f, b.top.toFloat(), 0f, b.bottom.toFloat(), topColor, bottomColor, Shader.TileMode.CLAMP
        )
        sheen.shader = LinearGradient(
            b.left.toFloat(), b.top.toFloat(), b.left + b.width() * 0.85f, b.top + b.height() * 0.6f,
            0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
    }

    override fun draw(c: Canvas) {
        rect.set(bounds)
        c.drawRoundRect(rect, radius, radius, fill)
        c.drawRoundRect(rect, radius, radius, sheen)
        val bw = borderPx
        edge.strokeWidth = bw
        edge.color = 0xB3FFFFFF.toInt()
        rect.inset(bw / 2f, bw / 2f)
        c.drawRoundRect(rect, radius - bw / 2f, radius - bw / 2f, edge)
        glow.strokeWidth = bw * 2f
        glow.color = glowColor
        rect.inset(bw * 1.5f, bw * 1.5f)
        c.drawRoundRect(rect, max(0f, radius - bw * 2f), max(0f, radius - bw * 2f), glow)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/* ---------- gelembung Niel (kaca ungu + bintang) ---------- */

class BubbleView(ctx: Context) : View(ctx) {
    var recording: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    private val d = ctx.resources.displayMetrics.density
    private val bmp: Bitmap? = try {
        BitmapFactory.decodeResource(ctx.resources, R.drawable.niel_star)
    } catch (e: Throwable) {
        null
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(0xFFFFFFFF.toInt(), android.graphics.PorterDuff.Mode.SRC_IN)
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dst = RectF()
    private var phase = 0f
    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3200
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedFraction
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
        val w = width.toFloat()
        val cx = w / 2f
        val cy = height / 2f
        val breathe = 0.5f + 0.5f * sin(phase * 2f * Math.PI.toFloat())
        val r = w / 2f - 5f * d

        // cahaya ungu halus di tepi
        glow.shader = RadialGradient(
            cx, cy, w / 2f,
            intArrayOf(0x00000000, ((0x28 + 0x30 * breathe).toInt() shl 24) or 0x007C3AED, 0x00000000),
            floatArrayOf(0.62f, 0.86f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, w / 2f, glow)

        // badan kaca: gradasi ungu tembus pandang
        body.shader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            0xE6B79CFF.toInt(), 0xE65B2FD1.toInt(), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, body)

        // kilau kaca di bagian atas
        sheen.shader = LinearGradient(
            cx, cy - r, cx, cy + r * 0.2f, 0x77FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        dst.set(cx - r * 0.82f, cy - r * 0.94f, cx + r * 0.82f, cy + r * 0.12f)
        c.drawOval(dst, sheen)

        // tepi putih tipis + cincin cahaya dalam
        edge.strokeWidth = 1.3f * d
        edge.color = 0xCCFFFFFF.toInt()
        c.drawCircle(cx, cy, r - 0.65f * d, edge)
        edge.strokeWidth = 2.2f * d
        edge.color = 0x22FFFFFF
        c.drawCircle(cx, cy, r - 2.4f * d, edge)

        // simbol bintang Niel
        val size = r * 1.34f * (1f + 0.03f * breathe)
        dst.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
        if (bmp != null) c.drawBitmap(bmp, null, dst, paint)

        if (recording) {
            ring.strokeWidth = 3f * d
            ring.color = ((0x80 + (0x7F * breathe).toInt()) shl 24) or 0x00F43F5E
            c.drawCircle(cx, cy, r, ring)
        }
    }
}

/* ---------- ikon fitur: satu gaya untuk beranda dan panel ---------- */

fun featureIcon(ctx: Context, f: Feature, sizePx: Int): View {
    val box = FrameLayout(ctx).apply {
        background = GlassDrawable(sizePx * 0.30f, 0xF2FFFFFF.toInt(), 0xB3EDE5FF.toInt(), max(1f, sizePx / 46f))
    }
    if (f.usesNiel) {
        box.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.niel_star)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams((sizePx * 0.66f).toInt(), (sizePx * 0.66f).toInt(), Gravity.CENTER))
    } else {
        box.addView(GlyphView(ctx, f.kind, f.colors[1]),
            FrameLayout.LayoutParams((sizePx * 0.52f).toInt(), (sizePx * 0.52f).toInt(), Gravity.CENTER))
    }
    return box
}

/* ---------- kartu panel (kaca terang, senada dengan beranda) ---------- */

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
    private val ink = 0xFF2A1070.toInt()
    private val soft = 0xFF5F5588.toInt()
    private var recGlyph: GlyphView? = null
    private var recLabel: TextView? = null
    private var recOn = false
    private var recText = "Stop"
    private val tiles = ArrayList<View>()

    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    init {
        orientation = VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(14))
        applyBlur(false)
        rebuild()
    }

    /** Dengan blur nyata di belakang jendela, isi kaca dibuat lebih tipis dan lebih ungu. */
    fun applyBlur(real: Boolean) {
        background = if (real)
            GlassDrawable(24f * d, 0x72E6DAFF, 0x66B99CF5, 1.2f * d, 0x558B5CF6)
        else
            GlassDrawable(24f * d, 0xC4E9DFFF.toInt(), 0xB8C9B5FA.toInt(), 1.2f * d, 0x558B5CF6)
    }

    /** Dibangun ulang tiap panel dibuka, supaya perubahan shortcut langsung terlihat. */
    fun rebuild() {
        removeAllViews()
        tiles.clear()
        recGlyph = null
        recLabel = null
        val ctx = context

        val header = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(FrameLayout(ctx).apply {
            background = GlassDrawable(10f * d, 0xCCB79CFF.toInt(), 0xCC5B2FD1.toInt(), 1f * d)
            addView(ImageView(ctx).apply {
                setImageResource(R.drawable.niel_star)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setColorFilter(android.graphics.PorterDuffColorFilter(0xFFFFFFFF.toInt(), android.graphics.PorterDuff.Mode.SRC_IN))
            }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        }, LayoutParams(dp(32), dp(32)).apply { rightMargin = dp(8) })
        val titles = LinearLayout(ctx).apply { orientation = VERTICAL }
        titles.addView(TextView(ctx).apply {
            text = "Floatee for You"
            setTextColor(ink)
            textSize = 16f
            typeface = displayTypeface()
        })
        titles.addView(TextView(ctx).apply {
            text = "Alat cepat di mana saja"
            setTextColor(soft)
            textSize = 11f
        })
        header.addView(titles, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        header.addView(roundButton(GlyphView.Kind.CHEVRON) { cb.onCollapse() },
            LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(6) })
        header.addView(roundButton(GlyphView.Kind.CLOSE) { cb.onClose() }, LayoutParams(dp(30), dp(30)))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val feats = Features.selected(ctx)
        var row: LinearLayout? = null
        for ((i, f) in feats.withIndex()) {
            if (i % 2 == 0) {
                row = LinearLayout(ctx).apply { orientation = HORIZONTAL }
                addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(if (i == 0) 12 else 8)
                })
            }
            row?.addView(tile(f))
        }
        if (feats.size % 2 == 1) {
            row?.addView(View(ctx), LayoutParams(0, 1, 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
        }
        setRecording(recOn, recText)
    }

    private fun roundButton(kind: GlyphView.Kind, click: () -> Unit): View {
        val f = FrameLayout(context).apply {
            background = GlassDrawable(15f * d, 0x80FFFFFF.toInt(), 0x4DEDE6FF, 1f * d)
            setOnClickListener { click() }
            pressable()
        }
        f.addView(GlyphView(context, kind, 0xFF4C1D95.toInt()),
            FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        return f
    }

    private fun dispatch(id: String) {
        when (id) {
            "shot" -> cb.onShot()
            "rec" -> cb.onRecord()
            "crop" -> cb.onCrop()
            "translate" -> cb.onTranslate()
            "browser" -> cb.onBrowser()
            "ai" -> cb.onAi()
        }
    }

    private fun tile(f: Feature): View {
        val ctx = context
        val box = LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(10), dp(4), dp(10))
            background = GlassDrawable(18f * d, 0x73FFFFFF, 0x3DEDE6FF, 1f * d)
            setOnClickListener { dispatch(f.id) }
            pressable()
        }
        val glyph = GlyphView(ctx, f.kind, f.colors[1])
        val icon = FrameLayout(ctx).apply {
            background = GlassDrawable(dp(12).toFloat(), 0xF2FFFFFF.toInt(), 0xB3EDE5FF.toInt(), 1f * d)
        }
        if (f.usesNiel) {
            icon.addView(ImageView(ctx).apply {
                setImageResource(R.drawable.niel_star)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
        } else {
            icon.addView(glyph, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }
        box.addView(icon, LayoutParams(dp(42), dp(42)))
        val tv = TextView(ctx).apply {
            text = f.title
            setTextColor(ink)
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
        }
        box.addView(tv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        if (f.id == "rec") {
            recGlyph = glyph
            recLabel = tv
        }
        box.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = dp(4); rightMargin = dp(4)
        }
        tiles.add(box)
        return box
    }

    /** Tiap kisi muncul bergantian dari bawah supaya terasa hidup. */
    fun playIn() {
        for ((i, t) in tiles.withIndex()) {
            t.animate().cancel()
            t.alpha = 0f
            t.translationY = dp(14).toFloat()
            t.scaleX = 0.92f
            t.scaleY = 0.92f
            t.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(60L + i * 40L).setDuration(260)
                .setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
    }

    fun setRecording(on: Boolean, label: String) {
        recOn = on
        recText = label
        recGlyph?.changeKind(if (on) GlyphView.Kind.STOP else GlyphView.Kind.REC)
        recLabel?.text = if (on) label else "Rekam Layar"
    }
}
