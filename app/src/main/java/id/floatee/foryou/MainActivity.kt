package id.floatee.foryou

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Latar kaca: gradasi lembut dengan gumpalan cahaya yang bergerak pelan. */
class AuroraView(ctx: Context) : View(ctx) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blob = Paint(Paint.ANTI_ALIAS_FLAG)
    private var anim: ValueAnimator? = null
    private var t = 0f
    private var shaders: Array<RadialGradient> = emptyArray()
    private var radii = FloatArray(3)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg.shader = LinearGradient(
            0f, 0f, w * 0.6f, h.toFloat(),
            intArrayOf(0xFFF4EEFF.toInt(), 0xFFE9E0FF.toInt(), 0xFFDDD0FF.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        val base = maxOf(w, h).toFloat()
        radii = floatArrayOf(base * 0.55f, base * 0.48f, base * 0.42f)
        val cols = intArrayOf(0x66B79FF5, 0x55C4B5FD, 0x4D8B5CF6)
        shaders = Array(3) { i ->
            RadialGradient(0f, 0f, radii[i], cols[i], 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 18000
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
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawRect(0f, 0f, w, h, bg)
        if (shaders.isEmpty()) return
        val a = t * 2f * PI.toFloat()
        val pos = arrayOf(
            floatArrayOf(w * (0.15f + 0.10f * sin(a)), h * (0.12f + 0.06f * cos(a))),
            floatArrayOf(w * (0.90f + 0.08f * cos(a * 1.0f + 1f)), h * (0.45f + 0.08f * sin(a + 2f))),
            floatArrayOf(w * (0.30f + 0.12f * sin(a + 4f)), h * (0.92f + 0.05f * cos(a + 3f)))
        )
        for (i in 0..2) {
            c.save()
            c.translate(pos[i][0], pos[i][1])
            blob.shader = shaders[i]
            c.drawCircle(0f, 0f, radii[i], blob)
            c.restore()
        }
    }
}

/** Gelombang dekoratif di dasar layar. */
class WaveView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.color = 0x66CDBBFA
        path.reset()
        path.moveTo(0f, h * 0.50f)
        path.cubicTo(w * 0.25f, h * 0.05f, w * 0.60f, h * 0.95f, w, h * 0.30f)
        path.lineTo(w, h); path.lineTo(0f, h); path.close()
        c.drawPath(path, p)
        p.color = 0x99B79FF5.toInt()
        path.reset()
        path.moveTo(0f, h * 0.72f)
        path.cubicTo(w * 0.30f, h * 0.40f, w * 0.65f, h * 1.00f, w, h * 0.55f)
        path.lineTo(w, h); path.lineTo(0f, h); path.close()
        c.drawPath(path, p)
    }
}

class MainActivity : Activity() {

    private val d by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    private val ink = 0xFF1E1B4B.toInt()
    private val soft = 0xFF6B6490.toInt()
    private val violet = 0xFF6D3BD9.toInt()
    private val white = Color.WHITE

    private lateinit var heroTitle: TextView
    private lateinit var heroSub: TextView
    private lateinit var startBtn: LinearLayout
    private lateinit var startLabel: TextView
    private lateinit var startGlyph: GlyphView
    private lateinit var heroBadge: FrameLayout
    private lateinit var overlayPill: TextView
    private lateinit var notifCell: View
    private lateinit var notifPill: TextView
    private lateinit var a11yCell: View
    private lateinit var a11yPill: TextView
    private lateinit var langPill: TextView
    private lateinit var featureRow: LinearLayout

    private val sections = ArrayList<View>()
    private var pulse: ValueAnimator? = null
    private var entered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        refresh()
        if (!Prefs.langDone(this) && !LangPack.running && LangPack.onWifi(this)) {
            LangPack.start(this) { if (!isDestroyed) refresh() }
        }
        startPulse()
        if (!entered) {
            entered = true
            playEntrance()
        }
    }

    override fun onPause() {
        super.onPause()
        pulse?.cancel()
        pulse = null
        startBtn.scaleX = 1f
        startBtn.scaleY = 1f
    }

    /* ------------------------------------------------------------------ */
    /*  Tampilan                                                           */
    /* ------------------------------------------------------------------ */

    private fun buildUi(): View {
        val root = FrameLayout(this)
        root.addView(AuroraView(this), FrameLayout.LayoutParams(-1, -1))

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(page, FrameLayout.LayoutParams(-1, -2))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(6))
        }
        page.addView(content, LinearLayout.LayoutParams(-1, -2))

        val header = buildHeader()
        val fitur = buildFeatures()
        val prep = buildPrep()
        val hero = buildHero()
        val tips = buildTips()
        content.addView(header, LinearLayout.LayoutParams(-1, -2))
        content.addView(fitur, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        content.addView(prep, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        content.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        content.addView(tips, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        sections.addAll(listOf(header, fitur, prep, hero, tips))
        for (v in sections) {
            v.alpha = 0f
            v.translationY = dp(26).toFloat()
        }

        page.addView(WaveView(this), LinearLayout.LayoutParams(-1, dp(120)))
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        return root
    }

    /** Tiap bagian naik dan muncul bergantian, lalu ikon fitur menyusul. */
    private fun playEntrance() {
        for ((i, v) in sections.withIndex()) {
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * 90L).setDuration(480)
                .setInterpolator(DecelerateInterpolator(1.8f)).start()
        }
        for (i in 0 until featureRow.childCount) {
            val tile = featureRow.getChildAt(i)
            tile.alpha = 0f
            tile.scaleX = 0.8f
            tile.scaleY = 0.8f
            tile.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(320L + i * 70L).setDuration(380)
                .setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
    }

    /** Tombol utama berdenyut halus saat siap dipakai. */
    private fun startPulse() {
        pulse?.cancel()
        pulse = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                val f = 1f + 0.03f * (it.animatedValue as Float)
                startBtn.scaleX = f
                startBtn.scaleY = f
            }
            start()
        }
    }

    private fun glass(radius: Float = 28f) = gradientBg(
        intArrayOf(0xD9FFFFFF.toInt(), 0xA6F3ECFF.toInt()), radius * d,
        GradientDrawable.Orientation.TL_BR, dp(1), 0xB3FFFFFF.toInt()
    )

    private fun buildHeader(): View {
        val header = FrameLayout(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = 8f * d
            roundClip(22f * d)
        }, LinearLayout.LayoutParams(dp(80), dp(80)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = "Floatee"
            setTextColor(ink)
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        })
        texts.addView(TextView(this).apply {
            text = "for You"
            setTextColor(0xFF8B5CF6.toInt())
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
        header.addView(row, FrameLayout.LayoutParams(-1, -2))

        val gear = FrameLayout(this).apply {
            background = gradientBg(
                intArrayOf(0xE6FFFFFF.toInt(), 0xB3EDE5FF.toInt()), 24f * d,
                GradientDrawable.Orientation.TL_BR, dp(1), 0xCCFFFFFF.toInt()
            )
            setOnClickListener { showSettings() }
            pressable()
        }
        gear.addView(GlyphView(this, GlyphView.Kind.GEAR, violet), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        header.addView(gear, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END))
        return header
    }

    private fun squircle(f: Feature, size: Int): View {
        val box = FrameLayout(this).apply {
            background = gradientBg(
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFEFE9FF.toInt()), size * 0.30f * d,
                GradientDrawable.Orientation.TL_BR, dp(1), 0xCCFFFFFF.toInt()
            )
            elevation = 3f * d
        }
        if (f.usesNiel) {
            box.addView(ImageView(this).apply {
                setImageResource(R.drawable.niel)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, FrameLayout.LayoutParams(dp(size - 14), dp(size - 14), Gravity.CENTER))
        } else {
            box.addView(GlyphView(this, f.kind, f.colors[1]),
                FrameLayout.LayoutParams(dp((size * 0.52f).toInt()), dp((size * 0.52f).toInt()), Gravity.CENTER))
        }
        return box
    }

    private fun buildFeatures(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(4), dp(14))
            background = glass()
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(14), 0)
        }
        head.addView(sectionTitle("Fitur"), LinearLayout.LayoutParams(0, -2, 1f))
        val all = TextView(this).apply {
            text = "Lihat semua  ›"
            setTextColor(violet)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(6), dp(4), dp(6))
            setOnClickListener { showAllFeatures() }
            pressable()
        }
        head.addView(all, LinearLayout.LayoutParams(-2, -2))
        card.addView(head, LinearLayout.LayoutParams(-1, -2))

        val hs = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        featureRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), dp(12), dp(2))
        }
        hs.addView(featureRow, FrameLayout.LayoutParams(-2, -2))
        card.addView(hs, LinearLayout.LayoutParams(-1, -2))
        fillFeatureRow()
        return card
    }

    private fun fillFeatureRow() {
        featureRow.removeAllViews()
        for (f in Features.selected(this)) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setOnClickListener { showInfo(f.title, f.info) }
                pressable()
            }
            tile.addView(squircle(f, 68), LinearLayout.LayoutParams(dp(68), dp(68)))
            tile.addView(TextView(this).apply {
                text = f.title
                setTextColor(ink)
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
            featureRow.addView(tile, LinearLayout.LayoutParams(dp(86), -2))
        }
    }

    private fun buildPrep(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = glass()
        }
        card.addView(sectionTitle("Persiapan"), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(10) })

        val o = prepCell(GlyphView.Kind.LAYERS, "Tampil di atas aplikasi lain", "Wajib, agar panel bisa melayang")
        overlayPill = o.second
        overlayPill.setOnClickListener { openOverlaySettings() }
        val a = prepCell(GlyphView.Kind.SHOT, "Tangkap instan (Aksesibilitas)", "Disarankan, tanpa dialog izin tiap kali.")
        a11yCell = a.first
        a11yPill = a.second
        a11yPill.setOnClickListener { showA11yGuide() }
        val n = prepCell(GlyphView.Kind.BELL, "Notifikasi", "Agar status layanan terlihat.")
        notifCell = n.first
        notifPill = n.second
        notifPill.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
            }
        }
        val l = prepCell(GlyphView.Kind.TRANSLATE, "Paket bahasa terjemah", "Diunduh otomatis lewat Wi-Fi, sekali saja.")
        langPill = l.second
        langPill.setOnClickListener {
            if (!LangPack.running) {
                Toast.makeText(this, "Mengunduh paket bahasa…", Toast.LENGTH_SHORT).show()
                LangPack.start(this) { if (!isDestroyed) refresh() }
            }
        }

        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(o.first, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        r1.addView(a.first, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r2.addView(n.first, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        r2.addView(l.first, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        card.addView(r1, LinearLayout.LayoutParams(-1, -2))
        card.addView(r2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        return card
    }

    private fun prepCell(kind: GlyphView.Kind, title: String, sub: String): Pair<LinearLayout, TextView> {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val icon = FrameLayout(this).apply {
            background = gradientBg(
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFEFE9FF.toInt()), 16f * d,
                GradientDrawable.Orientation.TL_BR, dp(1), 0xCCFFFFFF.toInt()
            )
            elevation = 2f * d
        }
        icon.addView(GlyphView(this, kind, violet), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        cell.addView(icon, LinearLayout.LayoutParams(dp(50), dp(50)).apply { rightMargin = dp(10) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title
            setTextColor(ink)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        texts.addView(TextView(this).apply {
            text = sub
            setTextColor(soft)
            textSize = 11.5f
        })
        val pill = TextView(this).apply {
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(5))
            pressable()
        }
        texts.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
        cell.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        return Pair(cell, pill)
    }

    private fun buildHero(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            background = glass(26f)
        }
        heroBadge = FrameLayout(this).apply {
            background = ovalBg(intArrayOf(0xFF8B5CF6.toInt(), 0xFF5B2FD1.toInt()))
            elevation = 4f * d
        }
        heroBadge.addView(GlyphView(this, GlyphView.Kind.CHECK), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        bar.addView(heroBadge, LinearLayout.LayoutParams(dp(46), dp(46)))
        val narrow = resources.displayMetrics.widthPixels / d < 390f
        if (narrow) heroBadge.visibility = View.GONE
        bar.addView(View(this).apply { setBackgroundColor(0x336D3BD9) },
            LinearLayout.LayoutParams(dp(1), dp(40)).apply {
                leftMargin = dp(if (narrow) 0 else 12); rightMargin = dp(12)
                if (narrow) width = 0
            })

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroTitle = TextView(this).apply {
            setTextColor(0xFF4C1D95.toInt())
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        }
        heroSub = TextView(this).apply {
            setTextColor(soft)
            textSize = 12.5f
        }
        texts.addView(heroTitle)
        texts.addView(heroSub)
        bar.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))

        startBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(16), 0)
            elevation = 6f * d
            setOnClickListener { onStartStop() }
            pressable()
        }
        startGlyph = GlyphView(this, GlyphView.Kind.PLAY)
        startLabel = TextView(this).apply {
            setTextColor(white)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        }
        startBtn.addView(startGlyph, LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(8) })
        startBtn.addView(startLabel, LinearLayout.LayoutParams(-2, -2))
        bar.addView(startBtn, LinearLayout.LayoutParams(-2, dp(50)).apply { leftMargin = dp(8) })
        return bar
    }

    private fun buildTips(): View {
        val tips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(14), dp(14))
            background = glass(24f)
            setOnClickListener {
                showInfo(
                    "Tips Penggunaan",
                    "• Aktifkan \"Tangkap instan\" agar Screenshot, Salin Teks, dan Terjemah tidak meminta izin berulang.\n" +
                        "• Ketuk Niel untuk membuka panel, seret untuk memindahkannya.\n" +
                        "• Atur shortcut yang tampil lewat Lihat semua di bagian Fitur.\n" +
                        "• Di Niel AI, ketik \"cari gambar ...\" untuk mencari gambar."
                )
            }
            pressable()
        }
        tips.addView(GlyphView(this, GlyphView.Kind.BULB, violet), LinearLayout.LayoutParams(dp(34), dp(34)))
        tips.addView(View(this).apply { setBackgroundColor(0x336D3BD9) },
            LinearLayout.LayoutParams(dp(1), dp(38)).apply { leftMargin = dp(12); rightMargin = dp(12) })
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        t.addView(TextView(this).apply {
            text = "Tips Penggunaan"
            setTextColor(0xFF4C1D95.toInt())
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })
        t.addView(TextView(this).apply {
            text = "Gunakan Floatee untuk bekerja lebih cepat dan efisien!"
            setTextColor(soft)
            textSize = 12.5f
        })
        tips.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        tips.addView(GlyphView(this, GlyphView.Kind.CHEVRON_RIGHT, 0xFF6D3BD9.toInt()),
            LinearLayout.LayoutParams(dp(22), dp(22)))
        return tips
    }

    private fun sectionTitle(t: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(View(this).apply {
            background = gradientBg(
                intArrayOf(violet, 0xFF9F7BF5.toInt()), 3f * d, GradientDrawable.Orientation.TOP_BOTTOM
            )
        }, LinearLayout.LayoutParams(dp(5), dp(24)).apply { rightMargin = dp(10) })
        row.addView(TextView(this).apply {
            text = t
            setTextColor(ink)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        })
        return row
    }

    private fun stylePill(tv: TextView, granted: Boolean, okLabel: String, actionLabel: String) {
        if (granted) {
            tv.text = okLabel
            tv.setTextColor(0xFF15803D.toInt())
            tv.background = gradientBg(intArrayOf(0xFFDCFCE7.toInt(), 0xFFDCFCE7.toInt()), 16f * d)
            tv.isClickable = false
        } else {
            tv.text = actionLabel
            tv.setTextColor(white)
            tv.background = gradientBg(
                intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET), 16f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
            tv.isClickable = true
        }
    }

    /* ------------------------------------------------------------------ */
    /*  Keadaan                                                            */
    /* ------------------------------------------------------------------ */

    private fun overlayOk() = Settings.canDrawOverlays(this)

    private fun notifOk() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun refresh() {
        val overlay = overlayOk()
        stylePill(overlayPill, overlay, "Aktif ✓", "Izinkan")
        notifCell.visibility = if (Build.VERSION.SDK_INT >= 33) View.VISIBLE else View.INVISIBLE
        stylePill(notifPill, notifOk(), "Aktif ✓", "Izinkan")
        a11yCell.visibility = if (Build.VERSION.SDK_INT >= 30) View.VISIBLE else View.INVISIBLE
        stylePill(a11yPill, FloateeAccessibilityService.instance != null, "Aktif ✓", "Aktifkan")
        if (LangPack.running) {
            langPill.text = "Unduh " + LangPack.done + "/" + LangPack.total
            langPill.setTextColor(0xFF5B2FD1.toInt())
            langPill.background = gradientBg(intArrayOf(0xFFEDE7FF.toInt(), 0xFFEDE7FF.toInt()), 16f * d)
            langPill.isClickable = false
        } else {
            stylePill(langPill, Prefs.langDone(this), "Siap ✓", "Unduh")
        }

        val running = FloatingService.instance != null
        if (running) {
            heroTitle.text = "Sedang aktif"
            heroSub.text = "Ketuk bubble Niel."
            startLabel.text = "Hentikan"
            startGlyph.changeKind(GlyphView.Kind.CLOSE)
            startBtn.background = gradientBg(
                intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt()), 26f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
            heroBadge.background = ovalBg(intArrayOf(0xFF34D399.toInt(), 0xFF059669.toInt()))
        } else {
            if (overlay) {
                heroTitle.text = "Siap digunakan!"
                heroSub.text = "Mulai gunakan Floatee sekarang."
                heroBadge.background = ovalBg(intArrayOf(0xFF8B5CF6.toInt(), 0xFF5B2FD1.toInt()))
            } else {
                heroTitle.text = "Satu langkah lagi"
                heroSub.text = "Izinkan tampil di atas aplikasi lain."
                heroBadge.background = ovalBg(intArrayOf(0xFFFBBF24.toInt(), 0xFFF97316.toInt()))
            }
            startLabel.text = "Mulai Floatee"
            startGlyph.changeKind(GlyphView.Kind.PLAY)
            startBtn.background = gradientBg(
                intArrayOf(0xFF8B5CF6.toInt(), 0xFF5B2FD1.toInt()), 26f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
        }
    }

    private fun onStartStop() {
        if (FloatingService.instance != null) {
            stopService(Intent(this, FloatingService::class.java))
            startBtn.postDelayed({ refresh() }, 450)
            return
        }
        if (!overlayOk()) {
            openOverlaySettings()
            return
        }
        try {
            startForegroundService(Intent(this, FloatingService::class.java))
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal memulai layanan", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Floatee aktif — ketuk \"Niel\" untuk membuka panel", Toast.LENGTH_SHORT).show()
        startBtn.postDelayed({ refresh() }, 350)
        moveTaskToBack(true)
    }

    private fun openOverlaySettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan > Aplikasi > Floatee for You > Tampil di atas aplikasi lain", Toast.LENGTH_LONG).show()
        }
    }

    /* ---------- dialog ---------- */

    private fun showInfo(title: String, msg: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Mengerti", null)
            .show()
    }

    /** Semua fitur, dengan sakelar untuk memilih mana yang jadi shortcut di beranda dan panel. */
    private fun showAllFeatures() {
        val selected = Prefs.shortcuts(this).toMutableList()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }
        box.addView(TextView(this).apply {
            text = "Nyalakan untuk menampilkan sebagai shortcut di beranda dan di panel Niel. Ketuk baris untuk melihat caranya."
            setTextColor(soft)
            textSize = 12.5f
            setPadding(0, 0, 0, dp(8))
        })
        for (f in Features.all) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { showInfo(f.title, f.info) }
            }
            row.addView(squircle(f, 46), LinearLayout.LayoutParams(dp(46), dp(46)).apply { rightMargin = dp(12) })
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            t.addView(TextView(this).apply {
                text = f.title
                setTextColor(ink)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
            })
            t.addView(TextView(this).apply {
                text = f.desc
                setTextColor(soft)
                textSize = 12f
            })
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            val sw = Switch(this).apply { isChecked = f.id in selected }
            sw.setOnCheckedChangeListener { _, on ->
                if (on) {
                    if (f.id !in selected) selected.add(f.id)
                } else if (selected.size <= 1) {
                    sw.isChecked = true
                    Toast.makeText(this, "Minimal satu shortcut harus aktif", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                } else {
                    selected.remove(f.id)
                }
                val ordered = Prefs.defaultShortcuts.filter { it in selected }
                Prefs.setShortcuts(this, ordered)
                fillFeatureRow()
            }
            row.addView(sw)
            box.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        val sv = ScrollView(this)
        sv.addView(box)
        AlertDialog.Builder(this)
            .setTitle("Semua fitur")
            .setView(sv)
            .setPositiveButton("Selesai", null)
            .show()
    }

    private fun showA11yGuide() {
        AlertDialog.Builder(this)
            .setTitle("Aktifkan tangkap instan")
            .setMessage(
                "Dengan ini, Screenshot, Salin Teks, dan Terjemah langsung jalan tanpa dialog izin tangkap layar.\n\n" +
                    "1. Tekan Buka Pengaturan.\n" +
                    "2. Pilih Floatee for You, lalu nyalakan.\n\n" +
                    "Layanan ini hanya mengambil screenshot saat kamu menekan tombolnya. Tidak membaca atau menyimpan isi layar.\n\n" +
                    "Kalau tombolnya abu-abu (setelan terbatas): buka Info aplikasi Floatee for You, tekan titik tiga di kanan atas, pilih Izinkan setelan terbatas, lalu ulangi."
            )
            .setPositiveButton("Buka Pengaturan") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Exception) {
                    Toast.makeText(this, "Buka Pengaturan > Aksesibilitas", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun showSettings() {
        val items = arrayOf(
            "Bahasa tujuan terjemah: " + Prefs.targetName(this),
            "Aktifkan tangkap instan (Aksesibilitas)",
            "Kunci AI (Gemini atau Groq): " + (if (Ai.hasKey(this)) "sudah diisi" else "belum diisi"),
            "Unduh paket bahasa sekarang",
            "Atur shortcut fitur",
            "Info aplikasi Android"
        )
        AlertDialog.Builder(this)
            .setTitle("Pengaturan")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> pickLanguage()
                    1 -> showA11yGuide()
                    2 -> askKey()
                    3 -> {
                        if (!LangPack.running) {
                            Toast.makeText(this, "Mengunduh paket bahasa…", Toast.LENGTH_SHORT).show()
                            LangPack.start(this) { if (!isDestroyed) refresh() }
                        }
                    }
                    4 -> showAllFeatures()
                    else -> {
                        try {
                            startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun askKey() {
        val input = EditText(this).apply {
            hint = "Tempel kunci API (AIza... atau gsk_...)"
            setSingleLine(true)
            setText(Prefs.aiKey(this@MainActivity))
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }
        AlertDialog.Builder(this)
            .setTitle("Kunci AI")
            .setMessage(
                "Tempel kunci gratis dari Groq (console.groq.com, awalan gsk_) atau Google Gemini (aistudio.google.com, awalan AIza). Jenisnya dikenali otomatis. " +
                    "Kunci hanya disimpan di HP ini. Saat AI dipakai, teks yang kamu kirim diteruskan ke penyedia kunci itu."
            )
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                Prefs.setAiKey(this, input.text.toString())
                Toast.makeText(this, "Tersimpan", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Hapus") { _, _ ->
                Prefs.setAiKey(this, "")
                Toast.makeText(this, "Kunci dihapus", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun pickLanguage() {
        val names = Prefs.targets.map { it.second }.toTypedArray()
        val current = Prefs.targets.indexOfFirst { it.first == Prefs.target(this) }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Bahasa tujuan terjemah")
            .setSingleChoiceItems(names, current) { dlg, which ->
                Prefs.setTarget(this, Prefs.targets[which].first)
                dlg.dismiss()
                Toast.makeText(this, "Tujuan: " + Prefs.targets[which].second, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }
}
