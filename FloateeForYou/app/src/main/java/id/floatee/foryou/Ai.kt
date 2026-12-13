package id.floatee.foryou

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Pemanggil AI lewat REST (Gemini atau Groq, dikenali dari awalan kunci). Kunci milik pengguna, disimpan di HP. */
object Ai {
    private const val MODEL = "gemini-flash-latest"

    const val JELASKAN = "Jelasin arti dan maksud teks berikut dengan bahasa Indonesia yang santai, simpel, dan singkat."
    const val RINGKAS = "Ringkas teks berikut jadi poin-poin singkat dalam bahasa Indonesia yang santai."
    const val PERBAIKI = "Benerin ejaan dan tata bahasa teks berikut tanpa mengubah maknanya. Balas cuma dengan teks hasilnya, tanpa basa-basi."

    private const val NET_ERR = "Yah, nggak bisa nyambung nih. Cek internet kamu terus coba lagi ya."
    private const val BUSY_ERR = "Servernya lagi rame banget. Coba lagi bentar ya."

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
        "Gaya ngobrolmu santai, gaul, dan hangat ala anak muda Indonesia: pakai \"aku\" dan \"kamu\", " +
        "boleh slang ringan seperti btw, santuy, gas, atau mantul, dan emoji secukupnya (maksimal satu atau dua per jawaban). " +
        "Tetap akurat, jelas, dan sopan, jangan lebay. Jawab singkat kecuali diminta detail. " +
        "Kalau pengguna memakai bahasa lain, balas dengan bahasa itu. " +
        "Kalau pengguna minta cari gambar, arahkan untuk mengetik \"cari gambar ...\" atau menekan tombol gambar di kolom chat. " +
        "Jika ditanya soal teknologi di baliknya, jawab jujur bahwa kamu ditenagai model AI dari " + provider + "."

    /** Satu pertanyaan sekali jalan (dipakai tombol Jelaskan, Ringkas, Perbaiki). */
    fun run(ctx: Context, instruction: String, text: String, cb: (Boolean, String) -> Unit) {
        chat(ctx, listOf(Pair("user", instruction + "\n\n" + text)), cb)
    }

    /** Percakapan: daftar (peran "user" atau "model", isi). */
    fun chat(ctx: Context, turns: List<Pair<String, String>>, cb: (Boolean, String) -> Unit) {
        val key = Prefs.aiKey(ctx).trim()
        if (key.isEmpty()) {
            cb(false, "Kunci AI belum diisi nih. Buka aplikasi Floatee, ikon roda gigi, Kunci AI.")
            return
        }
        val safe = turns.map { Pair(it.first, it.second.take(4000)) }
        U.io.execute {
            var res: Pair<Boolean, String> = Pair(false, NET_ERR)
            for (attempt in 0..1) {
                res = try {
                    if (isGroq(key)) callGroq(key, safe) else callGemini(key, safe)
                } catch (e: Exception) {
                    Pair(false, NET_ERR)
                }
                val again = !res.first && (res.second == NET_ERR || res.second.startsWith(BUSY_ERR))
                if (!again || attempt == 1) break
                try {
                    Thread.sleep(1200)
                } catch (_: InterruptedException) {
                }
            }
            val out = res
            U.main.post { cb(out.first, out.second) }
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
                    if (out.isEmpty()) Pair(false, "Hmm, AI-nya belum ngasih jawaban. Coba lagi ya.") else Pair(true, out)
                } catch (e: Exception) {
                    Pair(false, "Hmm, AI-nya belum ngasih jawaban. Coba lagi ya.")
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
            if (out.isEmpty()) Pair(false, "Hmm, AI-nya belum ngasih jawaban. Coba lagi ya.") else Pair(true, out)
        } catch (e: Exception) {
            Pair(false, "Hmm, AI-nya belum ngasih jawaban. Coba lagi ya.")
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
            401, 403 -> "Kunci AI-nya ditolak. Cek lagi kuncinya di Pengaturan ya."
            429 -> "Kuota gratisnya lagi habis. Tunggu sebentar terus coba lagi ya."
            in 500..599 -> BUSY_ERR
            else -> "Aduh, AI-nya gagal jawab (kode $code)."
        }
        return if (msg.isEmpty()) base else base + "\n" + msg
    }
}
