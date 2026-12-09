package id.floatee.foryou

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent

/**
 * Layanan aksesibilitas yang HANYA dipakai untuk mengambil screenshot secara instan
 * (tanpa dialog izin tangkap layar). Tidak membaca isi layar atau mengamati event apa pun.
 */
class FloateeAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: FloateeAccessibilityService? = null

        fun ready(): Boolean = Build.VERSION.SDK_INT >= 30 && instance != null
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** Ambil satu frame layar (Android 11+). [done] dipanggil di thread utama; null bila gagal. */
    fun grab(done: (Bitmap?) -> Unit, retry: Boolean = true) {
        if (Build.VERSION.SDK_INT < 30) {
            done(null)
            return
        }
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    var out: Bitmap? = null
                    try {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        out = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hw?.recycle()
                    } catch (e: Exception) {
                        out = null
                    }
                    try { result.hardwareBuffer.close() } catch (_: Exception) {}
                    done(out)
                }

                override fun onFailure(errorCode: Int) {
                    if (retry && errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                        handler.postDelayed({ grab(done, false) }, 1100)
                    } else {
                        done(null)
                    }
                }
            })
        } catch (e: Exception) {
            done(null)
        }
    }
}
