# Petik Android · Persiapan PK-31–36

**Status prarilis.** Paket `com.ra.petik`, Android 9 (API 28) ke atas. Skema Room, katalog dan pertukaran JSON masing-masing versi 1. Catatan ini untuk verifikasi lokal. APK debug tidak masuk distribusi publik.

## Identitas build

| Varian | versionName | versionCode | Penggunaan |
|---|---|---|---|
| Debug | 0.9.0-dev | 2 | Pengembangan, sertifikat debug |
| Kandidat | 0.9.0 | 2 | Uji rilis, sertifikat pemilik |
| Final | 1.0.0 | 3 | Sesudah verifikasi kandidat dan persetujuan pemilik |

Pertahankan ID dan sertifikat rilis saat memperbarui aplikasi. Sebelum distribusi, cocokkan kode versi dengan riwayat artefak yang dibagikan. Gunakan kode lebih tinggi untuk setiap pembaruan. Instalasi rilis dengan sertifikat berbeda memerlukan perangkat atau profil uji terpisah agar data pengguna tetap aman.

## PK-31–32 · Pengukuran

Gunakan build setara rilis tanpa debugger. Catat versi, commit, model, OS, sumber dan rute mikrofon, laju sampel, mode daya, suhu dan jenis gitar. Bandingkan Performance, Balanced dan Battery Saver dengan posisi, volume dan masukan yang sama. Jejak Android memisahkan `Petik.input.<sumber>.<Hz>`, `Petik.read`, `Petik.YIN`, `Petik.graph`, `Petik.score` dan `Petik.tunerDraw`. Nama jejak tidak berisi sampel atau metadata preset.

- Gunakan acuan waktu eksternal tersinkronisasi untuk awal petikan dan tampilan valid pertama. Catat 5 pemanasan lalu 20 upaya per senar. Urutkan 120 upaya termasuk timeout 1 detik sebagai tak terhingga. Laporkan p50, p95 pada posisi 114, maksimum dan kegagalan per senar. Target p95 ≤150 ms terpisah dari tahan 500 ms.
- Ulangi untuk E Standard, Drop C dan satu tuning terbuka. Pisahkan hasil tiap profil. Untuk sinus terkontrol pada 44,1 dan 48 kHz, laporkan cakupan, galat, penolakan dan oktaf. Target galat absolut setiap jendela stabil ≤1 cent.
- Bandingkan biaya baca, deteksi, grafik, gambar, blok hilang, memori dan frame lambat. Matikan grafik lalu ulangi. Simpan angka agregat tanpa merekam suara.

## PK-33–34 · Matriks penerimaan

Jalankan skenario rinci di `../petik-docs/TESTING.md` dan `USER_FLOW.md`. Untuk setiap ID simpan build, perangkat, langkah, hasil aktual, status dan bukti. Uji mode pesawat, izin baru dan ditolak, API 28 dan Android lebih baru, gitar akustik dan elektrik, bahasa Indonesia dan Inggris.

| ID | Bukti yang diperlukan |
|---|---|
| QA-01–04 | 50 pola dan 10 kategori, aset rusak, A4 ekstrem, capo sekali dan batas cents |
| QA-05–08 | Sinus, hening, dua senar, harmonik, blok pendek, grafik hidup dan mati |
| QA-09–14 | UF-01–04, UF-07. Batas tahan, jeda, dua putaran, E2 menuju C2, perubahan target, notasi |
| QA-15–20 | UF-05 dan UF-08. Izin, latar belakang, timeout, rotasi, interupsi, speaker, getaran, cache dan privasi |
| QA-21–22 | UF-06–07. Capture, draf invalid, duplikat, favorit, A4 global dan khusus sesudah restart |
| QA-23–24 | UF-09–10. Impor ganda, validasi, batal, penghentian proses sesudah jurnal, sesudah DataStore, saat transaksi Room dan setelah commit |
| QA-25–28 | UF-03–04 dan UF-08. Tampilan 320 dp, teks 200%, TalkBack, tema, tanpa warna, gerak dikurangi, 20 siklus input, tiga profil, peringatan New Standard dan salinannya |

Uji instalasi baru dan pembaruan langsung dengan sertifikat yang sama. Sebelum pembaruan buat preset Unicode, tag, catatan, favorit, tema dan kalibrasi, lalu ekspor cadangan. Setelah pembaruan cocokkan seluruh nilai, pulihkan salinan pada perangkat terisolasi, cek fallback katalog dan pastikan proses baru memulai E Standard. Periksa manifest gabungan, minifikasi, izin, FileProvider dan isi APK. Jangan hapus database untuk mengatasi kegagalan migrasi.

## PK-35–36 · Kandidat dan final

Dari checkout bersih jalankan pemeriksaan berikut pada lingkungan Android yang mendukung Gradle dan perangkat uji. Tes contoh bawaan proyek tidak membuktikan matriks di atas.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintRelease :app:assembleRelease
```

Gunakan alur penandatanganan Android Studio dengan kunci rilis yang dikendalikan pemilik. Jangan menaruh kunci, kata sandi atau data penguji dalam repo. Uji berkas kandidat yang benar-benar akan dibagikan. Setelah kandidat lulus, buat build final dengan `./gradlew -PpetikFinal=true :app:lintRelease :app:assembleRelease`, tandatangani menggunakan sertifikat yang sama, lalu ulangi pemeriksaan. Untuk masing-masing berkas bertanda tangan, tetapkan variabel `APK` ke lokasi artefak dan verifikasi.

```bash
apksigner verify --verbose --print-certs "$APK"
zipalign -c -P 16 4 "$APK"
aapt dump badging "$APK"
sha256sum "$APK"
```

Cocokkan sidik jari dengan sertifikat resmi. Simpan commit, versi, checksum dan hasil per perangkat bersama artefak. Tahan rilis jika bukti fisik belum lengkap, ada salah arah, centang palsu, mikrofon tertinggal, pemulihan parsial atau kebocoran data. Jika pembaruan gagal, pertahankan data lokal dan gunakan build koreksi dengan kode lebih tinggi.

## Draf catatan GitHub Releases

**Petik untuk Android · v1.0.0**

Setel gitar enam senar secara offline dengan Auto, Manual atau Guided. Pilih dari 50 tuning, bandingkan target, buat preset pribadi, dan gunakan capo, kalibrasi A4, kromatis atau nada acuan. Tampilan, sensitivitas dan umpan balik dapat disesuaikan. Cadangkan data sebelum memperbarui aplikasi. Berkas JSON dapat memuat catatan pribadi.

- Android minimum 9. Aplikasi memproses satu senar pada satu waktu.
- Lampirkan APK rilis yang telah diuji beserta SHA-256 dan identitas build.
- Lengkapi daftar perangkat teruji, hasil pengukuran, masalah terbuka, dampak pembaruan dan kontak dukungan sebelum publikasi.

Kandidat menggunakan label prarilis dan tag `v0.9.0`. Tag akhir `v1.0.0` mengikuti build final terverifikasi. Publikasi di GitHub tetap menunggu persetujuan pemilik atas versi dan tujuan.
