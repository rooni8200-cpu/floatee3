package id.floatee.foryou

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Pemanggil Gemini lewat REST. Kunci API milik pengguna, disimpan di HP. */
object Ai {
    private const val MODEL = "gemini-flash-latest"

    const val JELASKAN = "Jelaskan arti dan maksud teks berikut dengan bahasa Indonesia yang sederhana dan singkat."
    const val RINGKAS = "Ringkas teks berikut menjadi poin-poin singkat dalam bahasa Indonesia."
    const val PERBAIKI = "Perbaiki ejaan dan tata bahasa teks berikut tanpa mengubah maknanya. Balas hanya dengan teks hasilnya."

    fun hasKey(ctx: Context) = Prefs.aiKey(ctx).isNotBlank()

    /** [cb] dipanggil di thread utama: (berhasil, isi atau pesan galat). */
    fun run(ctx: Context, instruction: String, text: String, cb: (Boolean, String) -> Unit) {
        val key = Prefs.aiKey(ctx).trim()
        if (key.isEmpty()) {
            cb(false, "Kunci Gemini belum diisi. Buka aplikasi Floatee, ikon roda gigi, Kunci Gemini.")
            return
        }
        U.io.execute {
            val res: Pair<Boolean, String> = try {
                val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000
                conn.readTimeout = 45000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                val part = JSONObject().put("text", instruction + "\n\n" + text)
                val body = JSONObject().put(
                    "contents",
                    JSONArray().put(JSONObject().put("parts", JSONArray().put(part)))
                )
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
                if (code in 200..299) parse(raw) else Pair(false, errorText(code))
            } catch (e: Exception) {
                Pair(false, "Tidak bisa terhubung. Cek internet lalu coba lagi.")
            }
            U.main.post { cb(res.first, res.second) }
        }
    }

    private fun parse(raw: String): Pair<Boolean, String> {
        return try {
            val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
            val out = sb.toString().trim()
            if (out.isEmpty()) Pair(false, "AI tidak memberi jawaban. Coba lagi.") else Pair(true, out)
        } catch (e: Exception) {
            Pair(false, "AI tidak memberi jawaban. Coba lagi.")
        }
    }

    private fun errorText(code: Int): String = when (code) {
        400, 401, 403 -> "Kunci Gemini ditolak. Periksa kuncinya di Pengaturan."
        429 -> "Kuota gratis sedang habis. Tunggu sebentar lalu coba lagi."
        in 500..599 -> "Layanan AI sedang sibuk. Coba lagi nanti."
        else -> "AI gagal menjawab (kode $code)."
    }
}
