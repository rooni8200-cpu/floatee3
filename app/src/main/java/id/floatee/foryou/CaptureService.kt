package id.floatee.foryou

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor

/**
 * Memegang sesi MediaProjection. Satu VirtualDisplay dipakai seterusnya (aturan Android 14+),
 * permukaannya ditukar: nol saat diam, ImageReader saat screenshot, MediaRecorder saat merekam.
 */
class CaptureService : Service() {

    companion object {
        const val ACTION_START = "id.floatee.foryou.CAPTURE_START"
        const val ACTION_STOP = "id.floatee.foryou.CAPTURE_STOP"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL = "floatee_capture"
        private const val NOTIF_ID = 2

        @Volatile
        var instance: CaptureService? = null

        /** Dipanggil (thread utama) ketika sesi siap dipakai. */
        var onReady: (() -> Unit)? = null

        /** Dipanggil ketika sesi berakhir (dihentikan sistem / pengguna). */
        var onEnded: (() -> Unit)? = null

        /** Dipanggil saat status rekaman berubah. */
        var onRecordingChanged: ((Boolean) -> Unit)? = null

        fun ready(): Boolean = instance?.display != null
    }

    private val handler = Handler(Looper.getMainLooper())

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var latest: Image? = null
    private val lock = Any()

    private var w = 0
    private var h = 0
    private var dpi = 0

    private var recorder: MediaRecorder? = null
    private var recPfd: ParcelFileDescriptor? = null
    private var recUri: Uri? = null
    var recording = false
        private set
    private var recStartMs = 0L
    private var shuttingDown = false
    private var capturing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startAsForeground()
                @Suppress("DEPRECATION")
                val data: Intent? = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                else intent.getParcelableExtra(EXTRA_DATA)
                val code = intent.getIntExtra(EXTRA_CODE, 0)
                if (data == null || !setup(code, data)) {
                    shutdown()
                }
            }
            ACTION_STOP -> shutdown()
            else -> if (projection == null) shutdown()
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Sesi tangkap layar", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Floatee for You")
            .setContentText("Sesi tangkap layar aktif")
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "Hentikan", stop).build()
            )
            .build()
        startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun evenSize(): Pair<Int, Int> {
        val s = U.realSize(this)
        return Pair(s.x and 1.inv(), s.y and 1.inv())
    }

    private fun setup(code: Int, data: Intent): Boolean {
        return try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val mp = mpm.getMediaProjection(code, data) ?: return false
            projection = mp
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    handler.post { shutdown() }
                }
            }, handler)

            val (ew, eh) = evenSize()
            w = ew
            h = eh
            dpi = resources.displayMetrics.densityDpi
            rebuildReader()
            display = mp.createVirtualDisplay(
                "FloateeCapture", w, h, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                null, null, handler
            )
            if (display == null) return false
            onReady?.invoke()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun rebuildReader() {
        synchronized(lock) {
            latest?.close()
            latest = null
        }
        reader?.setOnImageAvailableListener(null, null)
        reader?.close()
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ ir ->
            val img = try { ir.acquireLatestImage() } catch (e: Exception) { null }
            if (img != null) {
                synchronized(lock) {
                    latest?.close()
                    latest = img
                }
            }
        }, handler)
        reader = r
    }

    /** Sesuaikan ukuran bila layar diputar (hanya saat tidak merekam). */
    private fun ensureSize() {
        val (nw, nh) = evenSize()
        if (nw != w || nh != h) {
            w = nw
            h = nh
            display?.resize(w, h, dpi)
            rebuildReader()
        }
    }

    /**
     * Ambil satu frame layar. [hideUi] dipanggil sesudah permukaan terpasang supaya panel
     * ikut hilang dari hasil. [done] dipanggil di thread utama; null bila gagal.
     */
    fun capture(hideUi: () -> Unit, done: (Bitmap?) -> Unit) {
        if (recording || capturing || display == null) {
            done(null)
            return
        }
        capturing = true
        try {
            ensureSize()
            synchronized(lock) { latest?.close(); latest = null }
            display?.surface = reader?.surface
        } catch (e: Exception) {
            capturing = false
            done(null)
            return
        }
        handler.postDelayed({ hideUi() }, 80)
        handler.postDelayed({
            var bmp = grab()
            if (bmp == null) {
                // layar statis & belum ada frame: pasang ulang permukaan lalu coba lagi
                try {
                    display?.surface = null
                    display?.surface = reader?.surface
                } catch (_: Exception) {
                }
                handler.postDelayed({
                    bmp = grab()
                    finishCapture(bmp, done)
                }, 450)
            } else {
                finishCapture(bmp, done)
            }
        }, 380)
    }

    private fun finishCapture(bmp: Bitmap?, done: (Bitmap?) -> Unit) {
        try {
            if (!recording) display?.surface = null
        } catch (_: Exception) {
        }
        synchronized(lock) { latest?.close(); latest = null }
        capturing = false
        done(bmp)
    }

    private fun grab(): Bitmap? {
        val img: Image = synchronized(lock) { latest } ?: return null
        return try {
            val plane = img.planes[0]
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * img.width
            val padded = Bitmap.createBitmap(
                img.width + rowPadding / pixelStride, img.height, Bitmap.Config.ARGB_8888
            )
            padded.copyPixelsFromBuffer(plane.buffer)
            if (rowPadding == 0) padded
            else Bitmap.createBitmap(padded, 0, 0, img.width, img.height).also { padded.recycle() }
        } catch (e: Exception) {
            null
        }
    }

    /* ---------------- rekam layar ---------------- */

    fun startRecording(): Boolean {
        if (recording || capturing) return false
        val dsp = display ?: return false
        var uri: Uri? = null
        var pfd: ParcelFileDescriptor? = null
        var mr: MediaRecorder? = null
        return try {
            ensureSize()
            uri = U.newVideoUri(this) ?: return false
            pfd = contentResolver.openFileDescriptor(uri, "w") ?: return false
            mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mr.setVideoSize(w, h)
            mr.setVideoFrameRate(30)
            mr.setVideoEncodingBitRate(minOf(12_000_000, w * h * 4))
            mr.setOutputFile(pfd.fileDescriptor)
            mr.prepare()
            dsp.surface = mr.surface
            mr.start()

            recorder = mr
            recPfd = pfd
            recUri = uri
            recording = true
            recStartMs = System.currentTimeMillis()
            onRecordingChanged?.invoke(true)
            true
        } catch (e: Exception) {
            try { mr?.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
            uri?.let { U.finishVideo(this, it, false) }
            try { display?.surface = null } catch (_: Exception) {}
            false
        }
    }

    fun recordingSeconds(): Int =
        if (recording) ((System.currentTimeMillis() - recStartMs) / 1000).toInt() else 0

    /** @return true bila berkas video berhasil disimpan. */
    fun stopRecording(): Boolean {
        if (!recording) return false
        recording = false
        var ok = true
        val mr = recorder
        try {
            mr?.stop()
        } catch (e: RuntimeException) {
            ok = false // dihentikan terlalu cepat, belum ada frame
        }
        try { mr?.reset() } catch (_: Exception) {}
        try { mr?.release() } catch (_: Exception) {}
        try { display?.surface = null } catch (_: Exception) {}
        try { recPfd?.close() } catch (_: Exception) {}
        recUri?.let { U.finishVideo(this, it, ok) }
        recorder = null
        recPfd = null
        recUri = null
        onRecordingChanged?.invoke(false)
        return ok
    }

    /* ---------------- penutupan ---------------- */

    private fun shutdown() {
        if (shuttingDown) return
        shuttingDown = true
        if (recording) stopRecording()
        try { reader?.setOnImageAvailableListener(null, null) } catch (_: Exception) {}
        synchronized(lock) { latest?.close(); latest = null }
        try { display?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        display = null
        reader = null
        val mp = projection
        projection = null
        try { mp?.stop() } catch (_: Exception) {}
        onEnded?.invoke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        shutdown()
        if (instance === this) instance = null
        super.onDestroy()
    }
}
