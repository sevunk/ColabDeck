# Status validasi v0.1.1

Toolchain yang dipakai pada build awal mencakup Gradle 8.11.1, AGP 8.10.1, Kotlin 2.2.10 dan GeckoView 143.0.20251003115653. Ukuran dapat berbeda ketika dibangun ulang.

| Pemeriksaan | Hasil |
| --- | --- |
| Debug arm64-v8a | Lulus, tanda tangan v2 terverifikasi, 116.677.807 byte |
| Release arm64-v8a | Lulus lintVitalRelease dan assembleRelease, unsigned, 105.990.571 byte |
| ScheduleTest | 3 lulus dengan jam simulasi |
| bridge.cjs dan mobile.cjs | Lulus simulasi pesan, filter URL, pengecualian editor dan CSS |
| Login setelah proses dihentikan, iframe output, Gboard, tampilan | Menunggu uji v0.1.1 di HP |
| Layar mati selama 3, 15 dan 30 menit | Menunggu tiga pengujian fisik terpisah |

## Temuan versi sebelumnya

Pada v0.1, login awal dan pertukaran pesan extension berhasil. Saat berpindah aplikasi, antarmuka melaporkan putus lalu tersambung kembali. Counter Python terus bertambah setiap lima detik selama rentang pengamatan singkat. Input Gboard di editor kode terkadang menggandakan atau menimpa karakter. URL uji terdeteksi di halaman utama sehingga pemindaian URL di iframe belum terbukti.

## Cara membaca hasil

RECORDED menunjukkan sampel terjadwal selesai. Catat secara terpisah apakah muncul banner putus, perlu reconnect manual, halaman reload, dan apakah ID proses Python tetap sama. Jika tidak ada bukti langsung status WebSocket, gunakan UNKNOWN. Gunakan [panduan pengujian](TESTING.md) untuk reproduksi.
