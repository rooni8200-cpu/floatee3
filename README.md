# Floatee for You

Panel melayang untuk Android 10+ (minSdk 29): bubble "Niel" -> kartu berisi Screenshot, Rekam Layar, Salin Teks (OCR), Browser mini.

## Cara membuat APK
1. Buka folder ini di Android Studio (Koala atau lebih baru, JDK 17) dan tunggu Gradle sync.
2. Build > Build APK(s), atau jalankan: `./gradlew assembleDebug`
3. APK ada di `app/build/outputs/apk/debug/app-debug.apk`.

## Pemakaian
1. Buka aplikasi, izinkan "Tampil di atas aplikasi lain" (dan notifikasi), tekan "Mulai Floatee".
2. Ketuk bubble "Niel" untuk membuka panel. Seret untuk memindahkan.
3. Screenshot / Rekam / Salin Teks meminta izin tangkap layar sekali per sesi.

## Catatan
- Hasil disimpan di Galeri: Pictures/FloateeForYou dan Movies/FloateeForYou.
- Rekaman tanpa suara. Aplikasi yang memblokir tangkap layar (FLAG_SECURE) akan tampil hitam.
- Font "Niel" memakai sans-serif-black miring; ganti di `displayTypeface()` pada Ui.kt untuk font lain.

## Build tanpa laptop (GitHub Actions)
1. Buat repo baru di GitHub, unggah seluruh isi folder ini (termasuk folder `.github`).
2. Buka tab Actions > "Build APK" (otomatis jalan, atau tekan Run workflow).
3. Setelah hijau, buka run-nya, unduh artifact "FloateeForYou-apk" (zip berisi app-debug.apk), ekstrak, lalu pasang di HP.

## Update 2
Tangkap instan via Aksesibilitas, UI utama baru, resize browser tanpa crop, fitur Terjemah (ML Kit on-device).
