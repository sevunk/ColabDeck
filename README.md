# ColabDeck

ColabDeck adalah prototipe Android untuk membuka Google Colab, menulis draf Python dengan keyboard Android, dan mengukur apa yang terjadi saat aplikasi berpindah ke latar belakang.

**Phase 0.1 · v0.1.1 · ARM64 · Android 10+**  
Build debug dan release berhasil. Uji layar mati pada perangkat fisik masih tertunda. Eksekusi Python di server dapat berlanjut saat antarmuka Colab terputus.

## Mulai

Gunakan JDK 17 atau 21, Android SDK 35, Build Tools 35.0.0, dan Node.js 18+ untuk tes JavaScript. Arahkan ANDROID_HOME ke SDK atau isi sdk.dir dalam local.properties. Gradle mengunduh dependensi dari Google, Maven Central dan Mozilla.

```sh
sh ./gradlew testDebugUnitTest assembleDebug assembleRelease
node tests/bridge.cjs
node tests/mobile.cjs
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Di Windows gunakan gradlew.bat. Debug memakai `com.colabdeck.spike.mobile` sehingga bisa berdampingan dengan Spike awal. Varian release memakai `com.colabdeck.spike` dan belum ditandatangani. Instalasi pembaruan memerlukan kunci yang sama.

## Kontrol utama

| Kontrol | Fungsi |
| --- | --- |
| CODE | Editor draf native dengan TAB dan tombol simbol. COPY + CLOSE menyalin teks untuk ditempel manual ke sel kosong. |
| FOCUS / COMPACT | Menyederhanakan tampilan notebook melalui CSS yang dapat dikembalikan. |
| FGS / BAT FIX | Mengontrol foreground service dan membuka pengaturan pengecualian baterai. Hentikan service setelah pengujian untuk melepas wake lock. |
| NET / UI / EXT | Status jaringan Android, petunjuk dari tampilan Colab, dan komunikasi extension. Ketiganya tidak memastikan koneksi WebSocket. |
| TEST / LOGS | Merekam pengujian layar mati dan menampilkan diagnostik. Geser bilah untuk melihat semua kontrol. |

## Validasi

- [Panduan uji perangkat](docs/TESTING.md) dan [notebook 3, 15, 30 menit](ColabDeck-XOS-Test.ipynb)
- [Status validasi dan batasan](docs/VALIDATION.md)
- [Template hasil uji](results.example.csv)

## Struktur kode

| Komponen | Tanggung jawab |
| --- | --- |
| [MainActivity](app/src/main/java/com/colabdeck/spike/MainActivity.kt) | Compose, draf kode, pemasangan dan pelepasan GeckoView |
| [SpikeSessionService](app/src/main/java/com/colabdeck/spike/SpikeSessionService.kt) | Sesi browser, notifikasi, wake lock dan komunikasi native |
| [Probe](app/src/main/java/com/colabdeck/spike/Probe.kt) dan [ScreenSchedule](app/src/main/java/com/colabdeck/spike/ScreenSchedule.kt) | Sampel memori, baterai, jaringan dan jadwal pengujian |
| [WebExtension](app/src/main/assets/extensions/colabdeck_spike/) | Pemindaian output, CSS dan pengiriman pesan melalui background script |

## Privasi dan batasan

Gunakan akun uji. GeckoView 143 adalah versi lama yang dipilih untuk SDK 35. Perbarui dan uji engine sebelum penggunaan harian. Login memakai profil browser persisten. Draf berada di memori hingga service dihancurkan dan tombol salin menggunakan clipboard sistem. Laporan terakhir disimpan dalam penyimpanan privat aplikasi. Jangan unggah log mentah, URL tunnel aktif, token, atau keluaran notebook pribadi ke issue publik.

Aplikasi tidak menjamin runtime tetap tersedia. Ikuti [ketentuan pemakaian Colab](https://research.google.com/colaboratory/faq.html). Proyek independen ini masih dalam tahap validasi.
