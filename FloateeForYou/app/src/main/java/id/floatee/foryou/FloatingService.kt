package id.floatee.foryou

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import java.util.Locale
import kotlin.math.max

/** Panel melayang: gelembung "Niel" + kartu fitur. Berjalan di atas aplikasi lain. */
class FloatingService : Service(), PanelCard.Callbacks {

    companion object {
        @Volatile
        var instance: FloatingService? = null

        const val ACTION_STOP = "id.floatee.foryou.STOP_PANEL"
        private const val CHANNEL = "floatee_panel"
        private const val NOTIF_ID = 1
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var ui: Context
    private lateinit var bubble: BubbleView
    private lateinit var card: PanelCard
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var cardLp: WindowManager.LayoutParams
    private var cardAttached = false
    private var cardAbove = false

    private var d = 1f
    private var bubbleSize = 0
    private var cardW = 0
    private var gap = 0
    private var margin = 0
    private var cardH = 0
    private var screen = Point()

    private var attached = false
    private var expanded = false
    private var collapsing = false
    private var closing = false
    private var side = 1 // 1: gelembung di kanan kartu, -1: di kiri
    private var posAnim: ValueAnimator? = null

    private var browser: BrowserWindow? = null
    private var aiChat: AiChatWindow? = null
    private var crop: CropOverlay? = null
    private var result: ResultOverlay? = null
    private var pending: (() -> Unit)? = null

    private val fade = Runnable {
        if (!expanded && !closing) bubble.animate().alpha(0.72f).setDuration(500).start()
    }

    private val ticker = object : Runnable {
        override fun run() {
            val cs = CaptureService.instance
            if (cs != null && cs.recording) {
                val s = cs.recordingSeconds()
                card.setRecording(true, String.format(Locale.US, "Stop %d:%02d", s / 60, s % 60))
                handler.postDelayed(this, 1000)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        d = resources.displayMetrics.density
        bubbleSize = (60 * d).toInt()
        cardW = (252 * d).toInt()
        gap = (8 * d).toInt()
        margin = (6 * d).toInt()
        wm = getSystemService(WindowManager::class.java)
        ui = ContextThemeWrapper(this, R.style.Theme_Floatee)
        screen = U.realSize(this)

        startAsForeground()
        buildPanel()
        attachPanel()
        scheduleFade()

        CaptureService.onRecordingChanged = { rec -> onRecordingChanged(rec) }
        CaptureService.onEnded = {
            pending = null
            attachPanel()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) closeAnimated()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Panel Floatee", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 2,
            Intent(this, FloatingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Floatee for You aktif")
            .setContentText("Ketuk \"Niel\" untuk membuka panel")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Tutup", stop).build()
            )
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    /* ------------------------------------------------------------------ */
    /*  Panel                                                              */
    /* ------------------------------------------------------------------ */

    @SuppressLint("ClickableViewAccessibility")
    private fun buildPanel() {
        bubble = BubbleView(ui)
        card = PanelCard(ui, this)

        val prefs = getSharedPreferences("floatee", MODE_PRIVATE)
        val right = prefs.getBoolean("right", true)
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        // Gelembung dan kartu adalah dua jendela terpisah: gelembung tidak pernah berubah ukuran
        // atau pindah saat panel dibuka/ditutup, jadi tidak ada lagi kedipan.
        lp = overlayParams(bubbleSize, bubbleSize, flags).apply {
            x = if (right) screen.x - bubbleSize - margin else margin
            y = prefs.getInt("y", (screen.y * 0.35f).toInt())
                .coerceIn(0, max(0, screen.y - bubbleSize))
        }
        cardLp = overlayParams(cardW, WindowManager.LayoutParams.WRAP_CONTENT, flags)

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        var moved = false
        bubble.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false
                    posAnim?.cancel()
                    handler.removeCallbacks(fade)
                    bubble.animate().cancel()
                    bubble.alpha = 1f
                    bubble.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - sx
                    val dy = e.rawY - sy
                    if (!moved && dx * dx + dy * dy > slop * slop) moved = true
                    if (moved) {
                        lp.x = (ox + dx).toInt().coerceIn(0, max(0, screen.x - bubbleSize))
                        lp.y = (oy + dy).toInt().coerceIn(0, max(0, screen.y - bubbleSize))
                        pushLayout()
                        if (expanded) positionCard()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    bubble.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                    if (e.actionMasked == MotionEvent.ACTION_UP && !moved) {
                        toggle()
                    } else if (!expanded) {
                        if (moved) snapToEdge()
                        scheduleFade()
                    }
                }
            }
            true
        }
    }

    private fun measureCard(): Int {
        card.measure(
            View.MeasureSpec.makeMeasureSpec(cardW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        cardH = card.measuredHeight
        return cardH
    }

    private fun pushLayout() {
        if (attached) {
            try { wm.updateViewLayout(bubble, lp) } catch (_: Exception) {}
        }
    }

    /** Menaruh kartu di bawah (atau di atas) gelembung, sisinya sejajar dengan gelembung. */
    private fun positionCard() {
        val h = if (cardH > 0) cardH else measureCard()
        side = if (lp.x + bubbleSize / 2 < screen.x / 2) -1 else 1
        cardLp.x = (if (side == -1) lp.x else lp.x + bubbleSize - cardW).coerceIn(0, max(0, screen.x - cardW))
        val below = lp.y + bubbleSize + gap
        cardLp.y = if (cardAbove) max(0, lp.y - gap - h) else below.coerceAtMost(max(0, screen.y - h))
        if (cardAttached) {
            try { wm.updateViewLayout(card, cardLp) } catch (_: Exception) {}
        }
    }

    private fun attachPanel() {
        if (attached || closing) return
        try {
            wm.addView(bubble, lp)
            attached = true
        } catch (_: Exception) {
        }
    }

    private fun removeCard() {
        if (cardAttached) {
            cardAttached = false
            try { wm.removeView(card) } catch (_: Exception) {}
        }
        card.animate().cancel()
        card.alpha = 1f
        card.scaleX = 1f
        card.scaleY = 1f
    }

    private fun detachPanel() {
        removeCard()
        expanded = false
        collapsing = false
        if (!attached) return
        attached = false
        try { wm.removeView(bubble) } catch (_: Exception) {}
    }

    private fun scheduleFade() {
        handler.removeCallbacks(fade)
        handler.postDelayed(fade, 2500)
    }

    private fun toggle() {
        if (expanded) collapse() else expand()
    }

    /** Blur nyata di belakang panel (Android 12+), bila sistem mengaktifkannya; kalau tidak, isi kaca lebih pekat. */
    private fun applyBlur() {
        var real = false
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                if (wm.isCrossWindowBlurEnabled) {
                    cardLp.flags = cardLp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    cardLp.blurBehindRadius = (26 * resources.displayMetrics.density).toInt()
                    real = true
                }
            } catch (_: Throwable) {
            }
        }
        if (!real) {
            cardLp.flags = cardLp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        }
        card.applyBlur(real)
    }

    private fun expand() {
        if (expanded || collapsing || closing || !attached) return
        screen = U.realSize(this)
        handler.removeCallbacks(fade)
        bubble.animate().cancel()
        bubble.animate().alpha(1f).setDuration(120).start()
        posAnim?.cancel()
        card.rebuild()
        applyBlur()
        val h = measureCard()
        cardAbove = lp.y + bubbleSize + gap + h > screen.y && lp.y - gap - h >= 0
        positionCard()
        card.pivotX = if (side == -1) 0f else cardW.toFloat()
        card.pivotY = if (cardAbove) h.toFloat() else 0f
        card.alpha = 0f
        card.scaleX = 0.88f
        card.scaleY = 0.88f
        try {
            wm.addView(card, cardLp)
            cardAttached = true
        } catch (e: Exception) {
            return
        }
        expanded = true
        card.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(260).setInterpolator(OvershootInterpolator(0.9f)).start()
        card.playIn()
    }

    private fun collapse(after: (() -> Unit)? = null) {
        if (!expanded) {
            after?.invoke()
            return
        }
        if (collapsing) return
        collapsing = true
        card.animate().cancel()
        card.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(140)
            .withEndAction {
                finishCollapse()
                after?.invoke()
            }.start()
    }

    private fun finishCollapse() {
        screen = U.realSize(this)
        removeCard()
        expanded = false
        collapsing = false
        snapToEdge()
        scheduleFade()
    }

    private fun snapToEdge() {
        val toRight = lp.x + bubbleSize / 2 >= screen.x / 2
        val target = if (toRight) screen.x - bubbleSize - margin else margin
        posAnim?.cancel()
        posAnim = ValueAnimator.ofInt(lp.x, target).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                lp.x = it.animatedValue as Int
                pushLayout()
            }
            start()
        }
        getSharedPreferences("floatee", MODE_PRIVATE).edit()
            .putBoolean("right", toRight).putInt("y", lp.y).apply()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        screen = U.realSize(this)
        if (!attached) return
        if (expanded) {
            collapse()
        } else {
            lp.y = lp.y.coerceIn(0, max(0, screen.y - bubbleSize))
            snapToEdge()
        }
    }

    /* ------------------------------------------------------------------ */
    /*  Aksi dari kartu                                                    */
    /* ------------------------------------------------------------------ */

    override fun onCollapse() = collapse()

    override fun onClose() {
        closeAnimated()
    }

    /** Menutup panel dengan memudar dulu, supaya gelembung tidak berkedip atau tertinggal di layar. */
    private fun closeAnimated() {
        if (closing) return
        closing = true
        handler.removeCallbacks(fade)
        posAnim?.cancel()
        val go = {
            if (!attached) {
                stopSelf()
            } else {
                bubble.animate().cancel()
                bubble.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).setDuration(180)
                    .withEndAction {
                        detachPanel()
                        stopSelf()
                    }.start()
            }
        }
        if (expanded) collapse { go() } else go()
    }

    /** Saat merekam lewat MediaProjection, permukaannya dipakai perekam, jadi tangkap lewat jalur itu tidak bisa. */
    private fun recordingBlocksCapture(): Boolean =
        CaptureService.instance?.recording == true && !FloateeAccessibilityService.ready()

    override fun onShot() {
        collapse {
            if (recordingBlocksCapture()) U.toast(this, "Hentikan rekaman dulu") else doShot()
        }
    }

    override fun onCrop() {
        startCrop(false)
    }

    override fun onTranslate() {
        startCrop(true)
    }

    private fun startCrop(translate: Boolean) {
        collapse {
            if (recordingBlocksCapture()) U.toast(this, "Hentikan rekaman dulu") else doCrop(translate)
        }
    }

    override fun onRecord() {
        collapse {
            if (CaptureService.instance?.recording == true) stopRec()
            else withSession { startRec() }
        }
    }

    override fun onBrowser() {
        collapse { openBrowser() }
    }

    override fun onAi() {
        collapse { openAi() }
    }

    private fun openAi() {
        val w = aiChat ?: AiChatWindow(ui, wm, { copyText(it) }, { q -> searchImages(q) }).also { aiChat = it }
        try {
            w.show()
        } catch (e: Exception) {
            U.toast(this, "Tidak bisa membuka AI")
        }
    }

    /* ---------- sesi tangkap layar ---------- */

    private fun withSession(action: () -> Unit) {
        if (CaptureService.ready()) {
            action()
            return
        }
        pending = action
        CaptureService.onReady = {
            CaptureService.onReady = null
            U.main.postDelayed({
                val p = pending
                pending = null
                if (p != null && CaptureService.ready()) p() else attachPanel()
            }, 500)
        }
        try {
            startActivity(
                Intent(this, CaptureRequestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            // sembunyikan panel agar tidak menutupi dialog izin milik sistem
            browser?.hide()
            aiChat?.hide()
            detachPanel()
        } catch (e: Exception) {
            onCaptureDenied()
        }
    }

    fun onCaptureDenied() {
        pending = null
        CaptureService.onReady = null
        attachPanel()
        U.toast(this, "Izin tangkap layar dibatalkan")
    }

    /* ---------- tangkap layar ---------- */

    /**
     * Ambil layar. Bila layanan aksesibilitas aktif (Android 11+), langsung tanpa dialog izin.
     * Bila tidak, memakai sesi MediaProjection (izin diminta sekali).
     */
    private fun captureScreen(done: (Bitmap?) -> Unit) {
        val a11y = FloateeAccessibilityService.instance
        if (Build.VERSION.SDK_INT >= 30 && a11y != null) {
            detachPanel()
            handler.postDelayed({ a11y.grab(done) }, 250)
            return
        }
        withSession {
            val cs = CaptureService.instance
            if (cs == null) {
                done(null)
            } else {
                cs.capture({ detachPanel() }, done)
            }
        }
    }

    /* ---------- screenshot ---------- */

    private fun doShot() {
        captureScreen { bmp ->
            attachPanel()
            if (bmp == null) {
                U.toast(this, "Gagal mengambil layar. Coba lagi.")
            } else {
                U.io.execute {
                    val uri = U.saveImage(this, bmp)
                    U.toast(this, if (uri != null) "Screenshot tersimpan di Galeri" else "Gagal menyimpan screenshot")
                }
            }
        }
    }

    /* ---------- salin teks / terjemah (crop + OCR) ---------- */

    private fun doCrop(translate: Boolean) {
        captureScreen { bmp ->
            if (bmp == null) {
                attachPanel()
                U.toast(this, "Gagal mengambil layar. Coba lagi.")
            } else {
                showCrop(bmp, translate)
            }
        }
    }

    private fun showCrop(shot: Bitmap, translate: Boolean) {
        val c = CropOverlay(
            ui, wm, shot,
            onConfirm = { cropped ->
                crop = null
                attachPanel()
                showResult(cropped, translate)
            },
            onCancel = {
                crop = null
                attachPanel()
            }
        )
        crop = c
        try {
            c.show()
        } catch (e: Exception) {
            crop = null
            attachPanel()
            U.toast(this, "Tidak bisa menampilkan pemilih area")
        }
    }

    private fun showResult(cropped: Bitmap, translate: Boolean) {
        result?.dismiss()
        val ro = ResultOverlay(
            ui, wm,
            onCopy = { text -> copyText(text) },
            onSearch = { text ->
                closeResult()
                openBrowser()
                browser?.search(text)
            },
            onClose = { closeResult() }
        )
        result = ro
        try {
            ro.show()
        } catch (e: Exception) {
            result = null
            return
        }
        Ocr.read(cropped) { text -> ro.showText(text, translate) }
    }

    private fun closeResult() {
        result?.dismiss()
        result = null
    }

    private fun copyText(text: String) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Floatee", text))
        U.toast(this, "Teks disalin")
    }

    /* ---------- browser ---------- */

    private fun searchImages(query: String) {
        aiChat?.hide()
        val b = browser ?: BrowserWindow(ui, wm).also { browser = it }
        try {
            b.searchImages(query)
        } catch (e: Exception) {
            U.toast(this, "Tidak bisa membuka pencarian gambar")
        }
    }

    private fun openBrowser() {
        val b = browser ?: BrowserWindow(ui, wm).also { browser = it }
        try {
            b.show()
        } catch (e: Exception) {
            U.toast(this, "Tidak bisa membuka browser")
        }
    }

    /* ---------- rekam layar ---------- */

    private fun startRec() {
        val cs = CaptureService.instance
        if (cs == null || !cs.startRecording()) {
            attachPanel()
            U.toast(this, "Tidak bisa memulai rekaman")
            return
        }
        attachPanel()
        U.toast(this, "Merekam layar… buka panel lalu ketuk Stop untuk selesai")
    }

    private fun stopRec() {
        val cs = CaptureService.instance ?: return
        val ok = cs.stopRecording()
        U.toast(this, if (ok) "Video tersimpan di Galeri" else "Rekaman terlalu singkat, tidak disimpan")
    }

    private fun onRecordingChanged(rec: Boolean) {
        bubble.recording = rec
        card.setRecording(rec, "Stop")
        handler.removeCallbacks(ticker)
        if (rec) handler.post(ticker)
    }

    /* ------------------------------------------------------------------ */

    override fun onDestroy() {
        instance = null
        closing = true
        handler.removeCallbacksAndMessages(null)
        posAnim?.cancel()
        try { bubble.animate().cancel() } catch (_: Exception) {}
        detachPanel()
        CaptureService.onReady = null
        CaptureService.onEnded = null
        CaptureService.onRecordingChanged = null
        try { crop?.dismiss() } catch (_: Exception) {}
        try { result?.dismiss() } catch (_: Exception) {}
        try { browser?.close() } catch (_: Exception) {}
        try { aiChat?.close() } catch (_: Exception) {}
        try { stopService(Intent(this, CaptureService::class.java)) } catch (_: Exception) {}
        super.onDestroy()
    }
}
