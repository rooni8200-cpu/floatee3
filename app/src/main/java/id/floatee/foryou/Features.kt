package id.floatee.foryou

import android.content.Context

/** Daftar fitur: dipakai beranda (baris Fitur) dan panel melayang (shortcut). */
class Feature(
    val id: String,
    val title: String,
    val desc: String,
    val kind: GlyphView.Kind,
    val colors: IntArray,
    val info: String,
    val usesNiel: Boolean = false
)

object Features {
    val all: List<Feature> = listOf(
        Feature("shot", "Screenshot", "Simpan layar ke Galeri.", GlyphView.Kind.SHOT,
            intArrayOf(0xFF38BDF8.toInt(), 0xFF6366F1.toInt()),
            "Ketuk bubble Niel, lalu Screenshot. Gambar tersimpan di Galeri (Pictures/FloateeForYou)."),
        Feature("crop", "Salin Teks", "Pilih area di layar, teks dibaca otomatis.", GlyphView.Kind.CROP,
            intArrayOf(0xFF34D399.toInt(), 0xFF059669.toInt()),
            "Ketuk Niel, lalu Salin Teks. Geser sudut kotak ke teks yang diinginkan lalu tekan centang. Hasilnya bisa disalin, diterjemahkan, dicari di browser, atau ditanyakan ke Niel AI."),
        Feature("translate", "Terjemah", "Pilih area teks, langsung jadi terjemahan.", GlyphView.Kind.TRANSLATE,
            intArrayOf(0xFFA78BFA.toInt(), 0xFF7C3AED.toInt()),
            "Sama seperti Salin Teks, tetapi hasilnya langsung diterjemahkan. Bahasa tujuan diatur lewat ikon roda gigi. Paket bahasa diunduh sekali, lalu bisa dipakai tanpa internet."),
        Feature("rec", "Rekam Layar", "Video MP4 tersimpan di Galeri.", GlyphView.Kind.REC,
            intArrayOf(0xFFFB7185.toInt(), 0xFFE11D48.toInt()),
            "Ketuk Niel, lalu Rekam Layar. Untuk berhenti, ketuk Niel lagi lalu Stop. Video tersimpan di Movies/FloateeForYou (tanpa suara)."),
        Feature("browser", "Browser", "Jendela web kecil yang bisa digeser.", GlyphView.Kind.WEB,
            intArrayOf(0xFFFBBF24.toInt(), 0xFFF97316.toInt()),
            "Geser jendela lewat judulnya, ubah ukuran lewat sudut kanan bawah. Tombol − menyembunyikan, X menutup."),
        Feature("ai", Ai.NAME, "Ngobrol, jelasin, ringkas, cari gambar.", GlyphView.Kind.STAR,
            intArrayOf(0xFF2DD4BF.toInt(), 0xFF0EA5E9.toInt()),
            "Ketuk Niel, lalu pilih " + Ai.NAME + " untuk ngobrol. Di jendela hasil teks ada tombol Jelaskan, Ringkas, dan Perbaiki. " +
                "Tombol gambar di kolom chat membuka pencarian gambar. Isi kunci gratis dulu di roda gigi, Kunci AI (Groq: console.groq.com, awalan gsk_).",
            usesNiel = true)
    )

    fun byId(id: String): Feature? = all.firstOrNull { it.id == id }

    fun selected(ctx: Context): List<Feature> = Prefs.shortcuts(ctx).mapNotNull { byId(it) }
}
