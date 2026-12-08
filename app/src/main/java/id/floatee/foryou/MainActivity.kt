package id.floatee.foryou

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val d by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    private lateinit var overlayAction: TextView
    private lateinit var notifRow: LinearLayout
    private lateinit var notifAction: TextView
    private lateinit var startBtn: TextView
    private lateinit var statusChip: TextView

    private val ink = 0xFF2A1070.toInt()
    private val soft = 0xFF6B5B95.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFF1E9FF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF6F1FF.toInt())
            )
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        scroll.addView(col, FrameLayout.LayoutParams(-1, -2))

        // logo + judul
        col.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = 8f * d
            roundClip(22f * d)
        }, LinearLayout.LayoutParams(dp(92), dp(92)))
        col.addView(TextView(this).apply {
            text = "Floatee for You"
            setTextColor(0xFF3B1A8C.toInt())
            textSize = 30f
            typeface = displayTypeface()
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })
        col.addView(TextView(this).apply {
            text = "Panel melayang yang ringan: screenshot, rekam layar, salin teks dari layar, dan browser mini — di atas aplikasi apa pun."
            setTextColor(soft)
            textSize = 14f
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.15f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(18) })

        // kartu persiapan
        val prep = cardBox()
        prep.addView(sectionTitle("Persiapan"))
        val overlayRow = permRow("Tampil di atas aplikasi lain", "Wajib, agar panel bisa melayang")
        overlayAction = overlayRow.second
        overlayAction.setOnClickListener { openOverlaySettings() }
        prep.addView(overlayRow.first)
        val nr = permRow("Notifikasi", "Agar status layanan terlihat")
        notifRow = nr.first
        notifAction = nr.second
        notifAction.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
            }
        }
        prep.addView(notifRow)
        col.addView(prep, LinearLayout.LayoutParams(-1, -2))

        // tombol mulai
        statusChip = TextView(this).apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        col.addView(statusChip, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(18) })

        startBtn = TextView(this).apply {
            textSize = 16.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            pressable()
            setOnClickListener { onStartStop() }
        }
        col.addView(startBtn, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) })

        // daftar fitur
        val feat = cardBox()
        feat.addView(sectionTitle("Fitur"))
        feat.addView(featureRow(GlyphView.Kind.SHOT, "Screenshot", "Simpan layar ke Galeri.",
            intArrayOf(0xFF38BDF8.toInt(), 0xFF6366F1.toInt())))
        feat.addView(featureRow(GlyphView.Kind.REC, "Rekam Layar", "Video MP4 tersimpan di Galeri.",
            intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt())))
        feat.addView(featureRow(GlyphView.Kind.CROP, "Salin Teks", "Pilih area di layar, teks dibaca otomatis.",
            intArrayOf(0xFF34D399.toInt(), 0xFF059669.toInt())))
        feat.addView(featureRow(GlyphView.Kind.WEB, "Browser", "Jendela web kecil yang bisa digeser.",
            intArrayOf(0xFFFBBF24.toInt(), 0xFFF97316.toInt())))
        col.addView(feat, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        col.addView(TextView(this).apply {
            text = "Ketuk gelembung \"Niel\" untuk membuka panel, seret untuk memindahkannya. Gunakan dengan bijak dan sesuai aturan tempat belajar atau bekerjamu."
            setTextColor(soft)
            textSize = 12f
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.15f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        return scroll
    }

    private fun cardBox() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(10))
        background = gradientBg(
            intArrayOf(Color.WHITE, Color.WHITE), 22f * d,
            strokePx = dp(1), strokeColor = 0xFFE4D8FF.toInt()
        )
    }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t
        setTextColor(ink)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, 0, 0, dp(8))
    }

    /** Baris izin: judul + keterangan di kiri, tombol/status di kanan. */
    private fun permRow(title: String, sub: String): Pair<LinearLayout, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title
            setTextColor(ink)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        })
        texts.addView(TextView(this).apply {
            text = sub
            setTextColor(soft)
            textSize = 12f
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val action = TextView(this).apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            pressable()
        }
        row.addView(action, LinearLayout.LayoutParams(-2, -2))
        return Pair(row, action)
    }

    private fun featureRow(kind: GlyphView.Kind, title: String, sub: String, colors: IntArray): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        val icon = FrameLayout(this).apply { background = ovalBg(colors) }
        icon.addView(GlyphView(this, kind), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        row.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(14) })
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        t.addView(TextView(this).apply {
            text = title
            setTextColor(ink)
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        t.addView(TextView(this).apply {
            text = sub
            setTextColor(soft)
            textSize = 12.5f
        })
        row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    /* ------------------------------------------------------------------ */

    private fun overlayOk() = Settings.canDrawOverlays(this)

    private fun notifOk() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun styleAction(tv: TextView, granted: Boolean) {
        if (granted) {
            tv.text = "Aktif ✓"
            tv.setTextColor(0xFF15803D.toInt())
            tv.background = gradientBg(intArrayOf(0xFFDCFCE7.toInt(), 0xFFDCFCE7.toInt()), 16f * d)
            tv.isClickable = false
        } else {
            tv.text = "Izinkan"
            tv.setTextColor(Color.WHITE)
            tv.background = gradientBg(
                intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET), 16f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
            tv.isClickable = true
        }
    }

    private fun refresh() {
        styleAction(overlayAction, overlayOk())
        notifRow.visibility = if (Build.VERSION.SDK_INT >= 33) View.VISIBLE else View.GONE
        styleAction(notifAction, notifOk())

        val running = FloatingService.instance != null
        if (running) {
            statusChip.text = "●  Panel sedang aktif"
            statusChip.setTextColor(0xFF15803D.toInt())
            statusChip.background = gradientBg(intArrayOf(0xFFDCFCE7.toInt(), 0xFFDCFCE7.toInt()), 16f * d)
            startBtn.text = "Hentikan Floatee"
            startBtn.background = gradientBg(
                intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt()), 28f * d, GradientDrawable.Orientation.LEFT_RIGHT
            )
        } else {
            statusChip.text = if (overlayOk()) "Siap dijalankan" else "Izinkan tampil di atas aplikasi lain dulu"
            statusChip.setTextColor(if (overlayOk()) ink else 0xFFB45309.toInt())
            statusChip.background = gradientBg(
                intArrayOf(if (overlayOk()) 0xFFEDE7FF.toInt() else 0xFFFEF3C7.toInt(),
                    if (overlayOk()) 0xFFEDE7FF.toInt() else 0xFFFEF3C7.toInt()), 16f * d
            )
            startBtn.text = "Mulai Floatee"
            startBtn.background = gradientBg(
                intArrayOf(Pal.VIOLET_LIGHT, Pal.VIOLET, Pal.VIOLET_DARK), 28f * d,
                GradientDrawable.Orientation.LEFT_RIGHT
            )
        }
        statusChip.setPadding(dp(14), dp(6), dp(14), dp(6))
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

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }
}
