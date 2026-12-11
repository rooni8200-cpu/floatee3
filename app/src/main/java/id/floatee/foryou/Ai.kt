package id.floatee.foryou

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Pemanggil AI lewat REST (Gemini atau Groq, dikenali dari awalan kunci). Kunci milik pengguna, disimpan di HP. */
object Ai {
    private const val MODEL = "gemini-flash-latest"

    const val JELASKAN = "Jelaskan arti dan maksud teks berikut dengan bahasa Indonesia yang sederhana dan singkat."
    const val RINGKAS = "Ringkas teks berikut menjadi poin-poin singkat dalam bahasa Indonesia."
    const val PERBAIKI = "Perbaiki ejaan dan tata bahasa teks berikut tanpa mengubah maknanya. Balas hanya dengan teks hasilnya."

    fun hasKey(ctx: Context) = Prefs.aiKey(ctx).isNotBlank()

    const val NAME = "Niel AI"

    private val GROQ_MODELS = listOf(
        "llama-3.3-70b-versatile", "openai/gpt-oss-20b", "llama-3.1-8b-instant", "openai/gpt-oss-120b"
    )
    private val GEMINI_MODELS = listOf("gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash")

    /** Kunci Groq berawalan "gsk_", kunci Gemini berawalan "AIza". */
    private fun isGroq(key: String) = key.startsWith("gsk_")

    fun providerName(ctx: Context): String = if (isGroq(Prefs.aiKey(ctx).trim())) "Groq" else "Gemini"

    private fun system(provider: String) = "Kamu adalah " + NAME + ", asisten AI di dalam aplikasi Floatee for You. " +
        "Jawab singkat, jelas, dan ramah, dalam bahasa yang dipakai pengguna. " +
        "Jika ditanya soal teknologi di baliknya, jawab jujur bahwa kamu ditenagai model AI dari " + provider + "."

    /** Satu pertanyaan sekali jalan (dipakai tombol Jelaskan, Ringkas, Perbaiki). */
    fun run(ctx: Context, instruction: String, text: String, cb: (Boolean, String) -> Unit) {
        chat(ctx, listOf(Pair("user", instruction + "\n\n" + text)), cb)
    }

    /** Percakapan: daftar (peran "user" atau "model", isi). */
    fun chat(ctx: Context, turns: List<Pair<String, String>>, cb: (Boolean, String) -> Unit) {
        val key = Prefs.aiKey(ctx).trim()
        if (key.isEmpty()) {
            cb(false, "Kunci AI belum diisi. Buka aplikasi Floatee, ikon roda gigi, Kunci AI.")
            return
        }
        U.io.execute {
            val res: Pair<Boolean, String> = try {
                if (isGroq(key)) callGroq(key, turns) else callGemini(key, turns)
            } catch (e: Exception) {
                Pair(false, "Tidak bisa terhubung. Cek internet lalu coba lagi.")
            }
            U.main.post { cb(res.first, res.second) }
        }
    }

    /** Mengirim POST JSON, mengembalikan (kode HTTP, isi). */
    private fun post(url: String, headers: Map<String, String>, body: JSONObject): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 45000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        for ((k, v) in headers) conn.setRequestProperty(k, v)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()
        return Pair(code, raw)
    }

    private fun callGemini(key: String, turns: List<Pair<String, String>>): Pair<Boolean, String> {
        val contents = JSONArray()
        for (t in turns) {
            contents.put(
                JSONObject().put("role", t.first)
                    .put("parts", JSONArray().put(JSONObject().put("text", t.second)))
            )
        }
        val body = JSONObject()
            .put("systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system("Google Gemini")))))
            .put("contents", contents)
        var last: Pair<Boolean, String> = Pair(false, "AI gagal menjawab.")
        for (m in GEMINI_MODELS) {
            val r = post(
                "https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent",
                mapOf("x-goog-api-key" to key), body
            )
            if (r.first in 200..299) return parse(r.second)
            last = Pair(false, errorText(r.first, r.second))
            if (r.first != 400 && r.first != 404) break
        }
        return last
    }

    private fun callGroq(key: String, turns: List<Pair<String, String>>): Pair<Boolean, String> {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", system("Groq")))
        for (t in turns) {
            msgs.put(
                JSONObject().put("role", if (t.first == "model") "assistant" else "user")
                    .put("content", t.second)
            )
        }
        var last: Pair<Boolean, String> = Pair(false, "AI gagal menjawab.")
        for (m in GROQ_MODELS) {
            val body = JSONObject().put("model", m).put("messages", msgs)
            val r = post(
                "https://api.groq.com/openai/v1/chat/completions",
                mapOf("Authorization" to "Bearer " + key), body
            )
            if (r.first in 200..299) {
                return try {
                    val out = JSONObject(r.second).getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").optString("content").trim()
                    if (out.isEmpty()) Pair(false, "AI tidak memberi jawaban. Coba lagi.") else Pair(true, out)
                } catch (e: Exception) {
                    Pair(false, "AI tidak memberi jawaban. Coba lagi.")
                }
            }
            last = Pair(false, errorText(r.first, r.second))
            // model tidak ditemukan atau dihentikan: coba model berikutnya
            if (r.first != 400 && r.first != 404) break
        }
        return last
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

    private fun errorText(code: Int, raw: String = ""): String {
        val msg = try {
            val e = JSONObject(raw).opt("error")
            (if (e is JSONObject) e.optString("message") else e?.toString() ?: "").take(140)
        } catch (ex: Exception) {
            ""
        }
        val base = when (code) {
            401, 403 -> "Kunci AI ditolak. Periksa kuncinya di Pengaturan."
            429 -> "Kuota gratis sedang habis. Tunggu sebentar lalu coba lagi."
            in 500..599 -> "Layanan AI sedang sibuk. Coba lagi nanti."
            else -> "AI gagal menjawab (kode $code)."
        }
        return if (msg.isEmpty()) base else base + "\n" + msg
    }
}
