package id.floatee.foryou

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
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
                .addOnFailureListener {
                    cb(false, "Bahasa teks tidak dikenali.", "")
                }
        } catch (e: Exception) {
            cb(false, "Terjemahan tidak bisa dijalankan.", "")
        }
    }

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
                    .addOnFailureListener {
                        translator.close()
                        cb(false, "Gagal menerjemahkan. Coba lagi.", "")
                    }
            }
            .addOnFailureListener {
                translator.close()
                cb(false, "Model bahasa belum terunduh. Nyalakan internet lalu coba lagi.", "")
            }
    }
}
