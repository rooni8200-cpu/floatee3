package id.floatee.foryou

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.Display
import android.net.Uri
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Warna & helper umum. */
object Pal {
    const val VIOLET_LIGHT = 0xFF9F6BFF.toInt()
    const val VIOLET = 0xFF7B3AED.toInt()
    const val VIOLET_DARK = 0xFF4C1D95.toInt()
    const val INDIGO_DEEP = 0xFF2A1070.toInt()
    const val INDIGO_NIGHT = 0xFF1B0B4B.toInt()
    const val LAVENDER = 0xFFEDE7FF.toInt()
    const val RED = 0xFFFF4D6D.toInt()
    const val GREEN = 0xFF22C55E.toInt()
    const val SKY = 0xFF60A5FA.toInt()
}

object U {
    val main = Handler(Looper.getMainLooper())
    val io = Executors.newSingleThreadExecutor()

    fun dp(ctx: Context, v: Float): Float = v * ctx.resources.displayMetrics.density
    fun dpi(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    /** Ukuran layar nyata (ikut rotasi saat ini). */
    @Suppress("DEPRECATION")
    fun realSize(ctx: Context): Point {
        val dm = DisplayMetrics()
        val dsp = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        dsp.getRealMetrics(dm)
        return Point(dm.widthPixels, dm.heightPixels)
    }

    fun toast(ctx: Context, msg: String) {
        main.post { Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    /** Simpan PNG ke Galeri (Pictures/FloateeForYou). Panggil dari thread background. */
    fun saveImage(ctx: Context, bmp: Bitmap): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Floatee_${stamp()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FloateeForYou")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val r = ctx.contentResolver
        val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            r.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            r.update(uri, done, null, null)
            uri
        } catch (e: Exception) {
            try { r.delete(uri, null, null) } catch (_: Exception) {}
            null
        }
    }

    /** Buat entri video baru di Galeri (Movies/FloateeForYou). */
    fun newVideoUri(ctx: Context): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Floatee_${stamp()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/FloateeForYou")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        return ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
    }

    fun finishVideo(ctx: Context, uri: Uri, ok: Boolean) {
        try {
            if (ok) {
                val v = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                ctx.contentResolver.update(uri, v, null, null)
            } else {
                ctx.contentResolver.delete(uri, null, null)
            }
        } catch (_: Exception) {
        }
    }
}

/** OCR offline memakai ML Kit (aksara Latin, termasuk bahasa Indonesia). */
object Ocr {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    fun read(bmp: Bitmap, cb: (String?) -> Unit) {
        try {
            recognizer.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { cb(it.text) }
                .addOnFailureListener { cb(null) }
        } catch (e: Exception) {
            cb(null)
        }
    }
}
