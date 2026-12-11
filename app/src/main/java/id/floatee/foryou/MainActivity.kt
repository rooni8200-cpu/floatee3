package id.floatee.foryou

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

/** Ilustrasi kecil di kartu "Siap digunakan!". */
class IllustrationView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        // percikan
        line.color = 0xFF6D3BD9.toInt()
        line.strokeWidth = 2.5f * d
        c.drawLine(w * 0.80f, h * 0.20f, w * 0.86f, h * 0.06f, line)
        c.drawLine(w * 0.86f, h * 0.30f, w * 0.99f, h * 0.24f, line)
        c.drawLine(w * 0.74f, h * 0.14f, w * 0.74f, h * 0.00f + 2f * d, line)

        c.save()
        c.rotate(-8f, w * 0.45f, h * 0.55f)
        val card = RectF(w * 0.06f, h * 0.22f, w * 0.80f, h * 0.90f)
        fill.color = 0xFFF6F1FF.toInt()
        c.drawRoundRect(card, 14f * d, 14f * d, fill)
        line.color = 0xFFB9A4F5.toInt()
        line.strokeWidth = 2f * d
        c.drawRoundRect(card, 14f * d, 14f * d, line)
        // batang judul
        val bar = RectF(card.left + 7f * d, card.top + 7f * d, card.right - 7f * d, card.top + 23f * d)
        fill.color = 0xFF9F7BF5.toInt()
        c.drawRoundRect(bar, 8f * d, 8f * d, fill)
        fill.color = Color.WHITE
        c.drawCircle(bar.left + 8f * d, bar.centerY(), 2.6f * d, fill)
        c.drawCircle(bar.left + 17f * d, bar.centerY(), 2.6f * d, fill)
        // baris isi
        fill.color = 0xFFCDBDF9.toInt()
        val lx = card.left + 10f * d
        c.drawRoundRect(RectF(lx, card.top + 33f * d, lx + (card.width() - 52f * d), card.top + 40f * d), 4f * d, 4f * d, fill)
        c.drawRoundRect(RectF(lx, card.top + 46f * d, lx + (card.width() - 70f * d), card.top + 53f * d), 4f * d, 4f * d, fill)
        c.drawRoundRect(RectF(lx, card.top + 59f * d, lx + (card.width() - 82f * d), card.top + 66f * d), 4f * d, 4f * d, fill)
        // lingkaran
        fill.color = 0xFFB9A4F5.toInt()
        c.drawCircle(card.right - 18f * d, card.top + 46f * d, 11f * d, fill)
        c.restore()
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
    private lateinit var overlayPill: TextView
    private lateinit var notifRow: View
    private lateinit var notifPill: TextView
    private lateinit var a11yRow: View
    private lateinit var a11yPill: TextView
    private lateinit var langPill: TextView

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
    }

    /* ------------------------------------------------------------------ */
    /*  Tampilan                                                           */
    /* ------------------------------------------------------------------ */

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFF3ECFF.toInt(), 0xFFFAF8FF.toInt(), 0xFFF1EAFF.toInt())
            )
        }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(page, FrameLayout.LayoutParams(-1, -2))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(6))
        }
        page.addView(content, LinearLayout.LayoutParams(-1, -2))

        content.addView(buildHeader(), LinearLayout.LayoutParams(-1, -2))
        content.addView(buildHero(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        content.addView(buildPrep(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        content.addView(sectionTitle("Fitur"), LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(22); bottomMargin = dp(10); leftMargin = dp(4)
        })
        content.addView(buildFeatures(), LinearLayout.LayoutParams(-1, -2))
        content.addView(buildTips(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        page.addView(WaveView(this), LinearLayout.LayoutParams(-1, dp(110)))
        return scroll
    }

    private fun buildHeader(): View {
        val header = FrameLayout(this)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = 6f * d
            roundClip(24f * d)
        }, LinearLayout.LayoutParams(dp(92), dp(92)))

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = "Floatee"
            setTextColor(ink)
            textSize = 32f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }, LinearLayout.LayoutParams(-2, -2))
        texts.addView(TextView(this).apply {
            text = "for You"
            setTextColor(violet)
            textSize = 32f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }, LinearLayout.LayoutParams(-2, -2))
        texts.addView(TextView(this).apply {
            text = "Panel melayang yang ringan: screenshot, rekam layar, salin teks dari layar, terjemah, dan browser mini — di atas aplikasi apa pun."
            setTextColor(soft)
            textSize = 13.5f
            setLineSpacing(0f, 1.12f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
        header.addView(row, FrameLayout.LayoutParams(-1, -2))

        val gear = FrameLayout(this).apply {
            background = ovalBg(intArrayOf(0xFFE9DFFF.toInt(), 0xFFE9DFFF.toInt()))
            setOnClickListener { showSettings() }
            pressable()
        }
        gear.addView(GlyphView(this, GlyphView.Kind.GEAR, violet), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        header.addView(gear, FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP or Gravity.END))
        return header
    }

    private fun buildHero(): View {
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = gradientBg(
                intArrayOf(0xFFEFE8FF.toInt(), 0xFFE7DEFF.toInt()), 26f * d,
                strokePx = dp(1), strokeColor = 0xFFDCCFFF.toInt()
            )
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(IllustrationView(this), LinearLayout.LayoutParams(dp(108), dp(92)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroTitle = TextView(this).apply {
            setTextColor(ink)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        }
        heroSub = TextView(this).apply {
            setTextColor(soft)
            textSize = 13.5f
            setLineSpacing(0f, 1.1f)
        }
        texts.addView(heroTitle, LinearLayout.LayoutParams(-1, -2))
        texts.addView(heroSub, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        top.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
        hero.addView(top, LinearLayout.LayoutParams(-1, -2))

        startBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setOnClickListener { onStartStop() }
            pressable()
        }
        startGlyph = GlyphView(this, GlyphView.Kind.PLAY)
        startLabel = TextView(this).apply {
            setTextColor(white)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        }
        startBtn.addView(startGlyph, LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(10) })
        startBtn.addView(startLabel, LinearLayout.LayoutParams(-2, -2))
        hero.addView(startBtn, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(14) })
        return hero
    }

    private fun buildPrep(): View {
        val card = whiteCard()
        card.addView(sectionTitle("Persiapan"), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(6) })

        val o = permRow(GlyphView.Kind.LAYERS, "Tampil di atas aplikasi lain", "Wajib, agar panel bisa melayang")
        overlayPill = o.second
        overlayPill.setOnClickListener { openOverlaySettings() }
        card.addView(o.first)

        val n = permRow(GlyphView.Kind.BELL, "Notifikasi", "Agar status layanan terlihat")
        notifRow = n.first
        notifPill = n.second
        notifPill.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
            }
        }
        card.addView(notifRow)

        val a = permRow(GlyphView.Kind.SHOT, "Tangkap instan (Aksesibilitas)",
            "Disarankan: tanpa dialog izin tiap kali")
        a11yRow = a.first
        a11yPill = a.second
        a11yPill.setOnClickListener { showA11yGuide() }
        card.addView(a11yRow)

        val l = permRow(GlyphView.Kind.TRANSLATE, "Paket bahasa terjemah",
            "Diunduh otomatis lewat Wi-Fi, sekali saja")
        langPill = l.second
        langPill.setOnClickListener {
            if (!LangPack.running) {
                Toast.makeText(this, "Mengunduh paket bahasa\u2026", Toast.LENGTH_SHORT).show()
                LangPack.start(this) { if (!isDestroyed) refresh() }
            }
        }
        card.addView(l.first)
        return card
    }

    private fun buildFeatures(): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val r1 = gridRow()
        r1.addView(featureCard(GlyphView.Kind.SHOT, "Screenshot", "Simpan layar ke Galeri.",
            intArrayOf(0xFF38BDF8.toInt(), 0xFF6366F1.toInt()),
            "Ketuk bubble Niel, lalu Screenshot. Gambar tersimpan di Galeri (Pictures/FloateeForYou)."))
        r1.addView(featureCard(GlyphView.Kind.REC, "Rekam Layar", "Video MP4 tersimpan di Galeri.",
            intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt()),
            "Ketuk Niel, lalu Rekam Layar. Untuk berhenti, ketuk Niel lagi lalu Stop. Video tersimpan di Movies/FloateeForYou (tanpa suara)."))
        val r2 = gridRow()
        r2.addView(featureCard(GlyphView.Kind.CROP, "Salin Teks", "Pilih area di layar, teks dibaca otomatis.",
            intArrayOf(0xFF34D399.toInt(), 0xFF059669.toInt()),
            "Ketuk Niel, lalu Salin Teks. Geser sudut kotak ke teks yang diinginkan lalu tekan centang. Hasilnya bisa disalin, diterjemahkan, atau dicari di browser."))
        r2.addView(featureCard(GlyphView.Kind.WEB, "Browser", "Jendela web kecil yang bisa digeser.",
            intArrayOf(0xFFFBBF24.toInt(), 0xFFF97316.toInt()),
            "Geser jendela lewat judulnya, ubah ukuran lewat sudut kanan bawah. Tombol − menyembunyikan, X menutup."))
        val r3 = gridRow()
        r3.addView(featureCard(GlyphView.Kind.TRANSLATE, "Terjemah", "Pilih area teks, langsung jadi terjemahan.",
            intArrayOf(0xFFA78BFA.toInt(), 0xFF7C3AED.toInt()),
            "Sama seperti Salin Teks, tetapi hasilnya langsung diterjemahkan. Bahasa tujuan diatur lewat ikon roda gigi di atas. Model bahasa diunduh sekali saat pertama dipakai (perlu internet), lalu bisa offline."))
        r3.addView(featureCard(GlyphView.Kind.STAR, Ai.NAME, "Chat dengan AI, juga di hasil teks.",
            intArrayOf(0xFF2DD4BF.toInt(), 0xFF0EA5E9.toInt()),
            "Ketuk Niel, lalu pilih " + Ai.NAME + " untuk chat. Di jendela hasil teks ada tombol Jelaskan, Ringkas, dan Perbaiki. " +
                "Isi kunci gratis dulu di roda gigi, Kunci AI (Groq: console.groq.com, awalan gsk_). Teks yang kamu kirim diteruskan ke penyedia kunci itu."))
        wrap.addView(r1, LinearLayout.LayoutParams(-1, -2))
        wrap.addView(r2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        wrap.addView(r3, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        return wrap
    }

    private fun buildTips(): View {
        val tips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = gradientBg(
                intArrayOf(0xFFEEE7FF.toInt(), 0xFFE9E0FF.toInt()), 22f * d,
                strokePx = dp(1), strokeColor = 0xFFDCCFFF.toInt()
            )
            setOnClickListener {
                showInfo(
                    "Tips Penggunaan",
                    "• Aktifkan \"Tangkap instan\" agar Screenshot, Salin Teks, dan Terjemah tidak meminta izin berulang.\n" +
                        "• Ketuk Niel untuk membuka panel, seret untuk memindahkannya.\n" +
                        "• Setelah beberapa detik, Niel memudar supaya tidak mengganggu.\n" +
                        "• Ubah bahasa tujuan terjemah lewat ikon roda gigi."
                )
            }
            pressable()
        }
        val ic = FrameLayout(this).apply { background = ovalBg(intArrayOf(0xFFF8F5FF.toInt(), 0xFFF8F5FF.toInt())) }
        ic.addView(GlyphView(this, GlyphView.Kind.BULB, violet), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        tips.addView(ic, LinearLayout.LayoutParams(dp(52), dp(52)).apply { rightMargin = dp(12) })
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        t.addView(TextView(this).apply {
            text = "Tips Penggunaan"
            setTextColor(ink)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })
        t.addView(TextView(this).apply {
            text = "Gunakan Floatee untuk bekerja lebih cepat dan efisien!"
            setTextColor(soft)
            textSize = 13f
        })
        tips.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        tips.addView(GlyphView(this, GlyphView.Kind.CHEVRON_RIGHT, 0xFF8B7BC8.toInt()),
            LinearLayout.LayoutParams(dp(20), dp(20)))
        return tips
    }

    /* ---------- komponen kecil ---------- */

    private fun whiteCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(10))
        background = gradientBg(
            intArrayOf(white, white), 24f * d,
            strokePx = dp(1), strokeColor = 0xFFE8DEFF.toInt()
        )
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
        }, LinearLayout.LayoutParams(dp(5), dp(22)).apply { rightMargin = dp(10) })
        row.addView(TextView(this).apply {
            text = t
            setTextColor(ink)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        })
        return row
    }

    private fun permRow(kind: GlyphView.Kind, title: String, sub: String): Pair<LinearLayout, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val icon = FrameLayout(this).apply {
            background = gradientBg(intArrayOf(0xFFF0EAFF.toInt(), 0xFFF0EAFF.toInt()), 16f * d)
        }
        icon.addView(GlyphView(this, kind, violet), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        row.addView(icon, LinearLayout.LayoutParams(dp(52), dp(52)).apply { rightMargin = dp(14) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title
            setTextColor(ink)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        })
        texts.addView(TextView(this).apply {
            text = sub
            setTextColor(soft)
            textSize = 12.5f
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val pill = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(9), dp(16), dp(9))
            pressable()
        }
        row.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
        return Pair(row, pill)
    }

    private fun gridRow() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

    private fun featureCard(kind: GlyphView.Kind, title: String, desc: String, colors: IntArray, info: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(88)
            setPadding(dp(12), dp(12), dp(10), dp(12))
            background = gradientBg(
                intArrayOf(white, white), 20f * d,
                strokePx = dp(1), strokeColor = 0xFFE8DEFF.toInt()
            )
            setOnClickListener { showInfo(title, info) }
            pressable()
        }
        val ic = FrameLayout(this).apply { background = ovalBg(colors) }
        ic.addView(GlyphView(this, kind), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        box.addView(ic, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(8) })
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        t.addView(TextView(this).apply {
            text = title
            setTextColor(ink)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
        })
        t.addView(TextView(this).apply {
            text = desc
            setTextColor(soft)
            textSize = 11.5f
            maxLines = 3
        })
        box.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        box.layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply {
            leftMargin = dp(5); rightMargin = dp(5)
        }
        return box
    }

    private fun stylePill(tv: TextView, granted: Boolean, okLabel: String, actionLabel: String) {
        if (granted) {
            tv.text = okLabel
            tv.setTextColor(0xFF15803D.toInt())
            tv.background = gradientBg(intArrayOf(0xFFDCFCE7.toInt(), 0xFFDCFCE7.toInt()), 18f * d)
            tv.isClickable = false
        } else {
            tv.text = actionLabel
            tv.setTextColor(white)
            tv.background = gradientBg(
                intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET), 18f * d, GradientDrawable.Orientation.LEFT_RIGHT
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
        notifRow.visibility = if (Build.VERSION.SDK_INT >= 33) View.VISIBLE else View.GONE
        stylePill(notifPill, notifOk(), "Aktif ✓", "Izinkan")
        a11yRow.visibility = if (Build.VERSION.SDK_INT >= 30) View.VISIBLE else View.GONE
        stylePill(a11yPill, FloateeAccessibilityService.instance != null, "Aktif ✓", "Aktifkan")

        if (LangPack.running) {
            langPill.text = "Unduh " + LangPack.done + "/" + LangPack.total
            langPill.setTextColor(0xFF5B2FD1.toInt())
            langPill.background = gradientBg(intArrayOf(0xFFEDE7FF.toInt(), 0xFFEDE7FF.toInt()), 18f * d)
            langPill.isClickable = false
        } else {
            stylePill(langPill, Prefs.langDone(this), "Siap \u2713", "Unduh")
        }

        val running = FloatingService.instance != null
        if (running) {
            heroTitle.text = "Sedang aktif"
            heroSub.text = "Ketuk bubble Niel untuk membuka panel."
            startLabel.text = "Hentikan Floatee"
            startGlyph.changeKind(GlyphView.Kind.CLOSE)
            startBtn.background = gradientBg(
                intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt()), 28f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
        } else {
            if (overlay) {
                heroTitle.text = "Siap digunakan!"
                heroSub.text = "Mulai gunakan Floatee sekarang untuk pengalaman lebih praktis."
            } else {
                heroTitle.text = "Satu langkah lagi"
                heroSub.text = "Izinkan tampil di atas aplikasi lain di bagian Persiapan dulu."
            }
            startLabel.text = "Mulai Floatee"
            startGlyph.changeKind(GlyphView.Kind.PLAY)
            startBtn.background = gradientBg(
                intArrayOf(0xFF6D3BD9.toInt(), 0xFF5B2FD1.toInt()), 28f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
        }
    }

    private fun onStartStop() {
        if (FloatingService.instance != null) {
            stopService(Intent(this, FloatingService::class.java))
            startBtn.postDelayed({ refresh() }, 350)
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
                            Toast.makeText(this, "Mengunduh paket bahasa\u2026", Toast.LENGTH_SHORT).show()
                            LangPack.start(this) { if (!isDestroyed) refresh() }
                        }
                    }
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
