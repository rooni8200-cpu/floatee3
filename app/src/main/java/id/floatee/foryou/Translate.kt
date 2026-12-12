package id.floatee.foryou

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

/** Pengaturan kecil yang disimpan di SharedPreferences. */
object Prefs {
    private const val FILE = "floatee"
    private const val KEY_TARGET = "target_lang"

    /** Pasangan (kode bahasa ML Kit, nama tampilan) yang tersedia sebagai bahasa tujuan. */
    val targets: List<Pair<String, String>> = listOf(
        Pair(TranslateLanguage.INDONESIAN, "Indonesia"),
        Pair(TranslateLanguage.ENGLISH, "Inggris"),
        Pair(TranslateLanguage.JAPANESE, "Jepang"),
        Pair(TranslateLanguage.KOREAN, "Korea"),
        Pair(TranslateLanguage.CHINESE, "Mandarin"),
        Pair(TranslateLanguage.ARABIC, "Arab"),
        Pair(TranslateLanguage.FRENCH, "Prancis"),
        Pair(TranslateLanguage.GERMAN, "Jerman"),
        Pair(TranslateLanguage.SPANISH, "Spanyol")
    )

    fun target(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_TARGET, TranslateLanguage.INDONESIAN) ?: TranslateLanguage.INDONESIAN

    fun setTarget(ctx: Context, code: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_TARGET, code).apply()
    }

    /** Urutan id shortcut yang tampil di panel dan beranda. */
    val defaultShortcuts = listOf("shot", "crop", "translate", "rec", "browser", "ai")

    fun shortcuts(ctx: Context): List<String> {
        val raw = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("shortcuts", null)
            ?: return defaultShortcuts
        val ids = raw.split(",").filter { it in defaultShortcuts }.distinct()
        return if (ids.isEmpty()) defaultShortcuts else ids
    }

    fun setShortcuts(ctx: Context, ids: List<String>) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("shortcuts", ids.joinToString(",")).apply()
    }

    fun aiKey(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("ai_key", "") ?: ""

    fun setAiKey(ctx: Context, key: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("ai_key", key.trim()).apply()
    }

    fun langDone(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("lang_done", false)

    fun setLangDone(ctx: Context, v: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("lang_done", v).apply()
    }

    fun targetName(ctx: Context): String {
        val t = target(ctx)
        return targets.firstOrNull { it.first == t }?.second ?: "Indonesia"
    }
}

/** Terjemahan on-device (ML Kit). Model bahasa diunduh sekali, setelah itu bisa offline. */
object Translate {

    private fun nameOf(code: String): String {
        val n = Locale.forLanguageTag(code).getDisplayLanguage(Locale("id"))
        return if (n.isNullOrEmpty()) code else n.replaceFirstChar { it.uppercase() }
    }

    /**
     * [cb] dipanggil di thread utama: (berhasil, isi, label). Bila gagal, isi berupa pesan galat.
     * Label berbentuk "Inggris -> Indonesia".
     */
    fun run(ctx: Context, rawText: String, cb: (Boolean, String, String) -> Unit) {
        val text = rawText.replace(Regex("\\s*\\n\\s*"), " ").trim()
        if (text.isEmpty()) {
            cb(false, "Tidak ada teks untuk diterjemahkan.", "")
            return
        }
        val wanted = Prefs.target(ctx)
        try {
            LanguageIdentification.getClient().identifyLanguage(text)
                .addOnSuccessListener { detected ->
                    val src = if (detected == "und") TranslateLanguage.ENGLISH
                    else (TranslateLanguage.fromLanguageTag(detected) ?: TranslateLanguage.ENGLISH)
                    // bila teks sudah berbahasa tujuan, balik ke Inggris (atau Indonesia bila tujuannya Inggris)
                    val tgt = if (src != wanted) wanted
                    else if (wanted == TranslateLanguage.ENGLISH) TranslateLanguage.INDONESIAN
                    else TranslateLanguage.ENGLISH
                    translate(text, src, tgt, cb)
                }
                .addOnFailureListener { e ->
                    cb(false, "Bahasa teks tidak dikenali. (" + detail(e) + ")", "")
                }
        } catch (e: Exception) {
            cb(false, "Terjemahan tidak bisa dijalankan. (" + detail(e) + ")", "")
        }
    }

    private fun detail(e: Exception): String =
        (e.javaClass.simpleName + ": " + (e.message ?: "")).take(160)

    private fun translate(text: String, src: String, tgt: String, cb: (Boolean, String, String) -> Unit) {
        val label = nameOf(src) + " → " + nameOf(tgt)
        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(tgt).build()
        )
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                translator.translate(text)
                    .addOnSuccessListener { out ->
                        translator.close()
                        cb(true, out, label)
                    }
                    .addOnFailureListener { e ->
                        translator.close()
                        cb(false, "Gagal menerjemahkan. (" + detail(e) + ")", "")
                    }
            }
            .addOnFailureListener { e ->
                translator.close()
                cb(false, "Model bahasa " + nameOf(src) + " atau " + nameOf(tgt) +
                    " belum terunduh. Nyalakan internet lalu coba lagi. (" + detail(e) + ")", "")
            }
    }
}


/** Mengunduh semua paket bahasa terjemah sekaligus, supaya tidak menunggu saat dipakai. */
object LangPack {
    @Volatile var running = false
    @Volatile var done = 0
    @Volatile var total = 0

    fun codes(): List<String> =
        Prefs.targets.map { it.first }.filter { it != TranslateLanguage.ENGLISH }

    fun onWifi(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (e: Exception) {
            false
        }
    }

    /** [onChange] dipanggil di thread utama setiap ada kemajuan. */
    fun start(ctx: Context, onChange: () -> Unit) {
        if (running) return
        val app = ctx.applicationContext
        val list = codes()
        running = true
        done = 0
        total = list.size
        var failed = false
        val mgr = RemoteModelManager.getInstance()
        val cond = DownloadConditions.Builder().build()

        fun next(i: Int) {
            if (i >= list.size) {
                running = false
                if (!failed) Prefs.setLangDone(app, true)
                U.main.post(onChange)
                return
            }
            val model = TranslateRemoteModel.Builder(list[i]).build()
            mgr.download(model, cond)
                .addOnSuccessListener {
                    done++
                    U.main.post(onChange)
                    next(i + 1)
                }
                .addOnFailureListener {
                    failed = true
                    next(i + 1)
                }
        }
        U.main.post(onChange)
        next(0)
    }
}
