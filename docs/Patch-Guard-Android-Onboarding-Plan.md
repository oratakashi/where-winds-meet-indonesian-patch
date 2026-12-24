# Plan: onboarding untuk setup Patch Guard Android

Status: **O1–O4 selesai dan dirilis di app 0.6.0-beta; uji di HP asli belum** (2026-12-24, lihat §7). Mengganti layar Setup di [plan utama](Patch-Guard-Android-Plan.md)
§8.6 dan §8.10, serta setup Android 7–10 di [plan legacy](Patch-Guard-Android-Legacy-Plan.md).

## 1. Tujuan

Setup sekarang satu halaman panjang: pengantar, peringatan, panduan animasi, petunjuk merek, lalu enam card langkah.
Panduan dan card menjelaskan hal yang sama dua kali, dan tombol yang harus ditekan berikutnya tidak menonjol.

Yang baru: **satu halaman, satu langkah, satu tombol utama.**

Keputusan pemilik repo:

| Hal | Keputusan |
|---|---|
| Animasi langkah di Settings | Tiruan layar Settings yang diputar otomatis, tidak bisa diketuk |
| Animasi langkah lain | Ilustrasi abstrak bergaya Fluent |
| Cakupan | Android 11+ (pairing) dan Android 7–10 (izin) memakai kerangka yang sama |
| antislop | Dipakai selama pengerjaan, ditutup Delivery Gate |

Tidak berubah: `PairingService`, daemon, cara membaca status perangkat, dan syarat pairing.

## 2. Arah desain

> Dibaca sebagai: setup app utilitas untuk pemain game yang belum tentu paham ADB, bergaya WinUI 3 / Microsoft 365,
> dial **ENERGY 2 / RHYTHM 2 / MOTION 2**.

- Memakai `GuardTheme` yang ada: warna sama dengan desktop, sudut 4 dp untuk kontrol dan 8 dp untuk panel, aksen
  sistem di Android 12+. Tidak ada token warna baru, gradien, blur, atau glow.
- Polanya mengikuti setup awal Windows 11: ilustrasi di satu sisi, judul dan teks **rata kiri**, tombol di kanan bawah.
- Aksen hanya untuk tombol utama, titik halaman aktif, dan satu hal yang ditunjuk ilustrasi.
- Teks tidak memakai em dash, emoji, atau label kecil di atas judul.

## 3. Alur

### Android 11 ke atas (8 halaman)

| # | Halaman | Ilustrasi | Tombol utama | Selesai saat |
|---|---|---|---|---|
| 1 | Siapkan Patch Guard | Abstrak | Mulai menyiapkan | selalu bisa lanjut |
| 2 | Sebelum mulai (risiko) | Abstrak | Saya mengerti | selalu bisa lanjut |
| 3 | Notifikasi | Abstrak | Izinkan | `notifications` |
| 4 | Wi-Fi | Abstrak | Buka Settings | `wifi` |
| 5 | Opsi developer | Tutorial | Buka Settings | `developerOptions` |
| 6 | Debug USB | Tutorial | Buka Settings | `usbDebugging` |
| 7 | Debug nirkabel | Tutorial | Buka Settings | `wirelessDebugging` |
| 8 | Pairing | Tutorial | Mulai pairing | `paired` (setup diganti Beranda) |

- Notifikasi dan Wi-Fi dipindah ke depan: keduanya cepat, dan Wi-Fi dibutuhkan sebelum debug nirkabel.
- Membuka kode dan mengetiknya di notifikasi tetap **satu** halaman. Pengguna melakukannya sekaligus di luar app, jadi
  harus melihat keduanya sebelum pergi.
- Petunjuk merek tampil di halaman yang terkait: Samsung dan Xiaomi di Debug USB, Oppo di Pairing.

### Android 7–10 (5 halaman)

| # | Halaman | Ilustrasi | Tombol utama | Wajib |
|---|---|---|---|---|
| 1 | Siapkan Patch Guard | Abstrak | Mulai menyiapkan | |
| 2 | Sebelum mulai (risiko) | Abstrak | Saya mengerti | |
| 3 | Izin penyimpanan | Abstrak | Izinkan | ya |
| 4 | Akses penggunaan | Tutorial | Buka Settings | tidak, ada **Lewati** |
| 5 | Baterai | Abstrak | Izinkan, lalu **Mulai menjaga** | tidak, **Mulai menjaga** juga tampil sebagai tombol kedua |

### Aturan pindah halaman

- Langkah belum selesai: tombol utama membuka Settings atau meminta izin. Setelah selesai, tombol yang sama menjadi
  **Lanjut** dan status "Sudah aktif" muncul. Halaman **tidak berpindah sendiri**, supaya pengguna yang baru kembali
  dari Settings sempat melihat hasilnya.
- Geser kiri/kanan bisa dipakai, tetapi berhenti di langkah wajib pertama yang belum selesai. Caranya: jumlah halaman
  pager dibatasi sampai langkah itu, bukan dengan menonaktifkan gestur.
- Pengguna tidak pernah dilempar mundur. Kalau Wi-Fi putus di halaman Pairing, halaman itu menampilkan InfoBar berisi
  apa yang kurang dan tombol ke langkahnya.
- Tombol Kembali di layar dan milik sistem mundur satu halaman; di halaman pertama keluar dari app.
- Pairing hilang (`lost`): langsung ke langkah wajib pertama yang belum selesai, atau Pairing kalau semua siap, dengan
  InfoBar penjelasannya. Di Android 7–10 langsung ke Izin penyimpanan.
- Tidak ada halaman "Selesai". Begitu pairing berhasil, app sudah membuka Beranda, dan statusnya tampil di sana.

## 4. Tata letak

```text
HP tegak (< 600 dp)              Tablet / mendatar (>= 600 dp)
+--------------------------+     +----------------------+----------------------+
|                          |     |                      |                      |
|        ilustrasi         |     |                      |  Debug nirkabel      |
|                          |     |      ilustrasi       |  Aktifkan Proses ... |
|               [ulangi]   |     |                      |  (InfoBar bila perlu)|
|  Debug nirkabel          |     |             [ulangi] |  v Sudah aktif       |
|  Aktifkan Proses ...     |     |                      |                      |
|  v Sudah aktif           |     +----------------------+----------------------+
+--------------------------+     | Kembali        o o o o o o O o       Lanjut |
|       o o o O o o o o    |     +---------------------------------------------+
| Kembali            Lanjut|
+--------------------------+
```

- **Baris bawah tetap di tempat**; hanya isi di atasnya yang bergeser. Isi halaman bisa digulir, jadi font 200% dan
  layar pendek tetap aman. Tinggi ilustrasi 200–320 dp, mengalah lebih dulu dari teks.
- **Layar pendek** (isi kurang dari 360 dp, misalnya layar terbagi): teks di atas, ilustrasi di bawahnya.
- **Syarat yang hilang** ditulis tepat di atas tombol yang dimatikannya, di luar area gulir.
- **Keyboard:** Tab berjalan dari halaman ke Kembali lalu tombol utama, dan tidak membalik halaman.
- **Titik halaman** meniru PipsPager WinUI. Hanya penunjuk, tidak bisa diketuk. TalkBack membacanya sebagai
  "Langkah 3 dari 8".
- Di HP titik punya baris sendiri di atas tombol. Kalau font besar membuat dua tombol tidak muat, keduanya bertumpuk.
- Judul halaman `title` 28 sp, dibaca sebagai heading. Teks `body` 14 sp, lebar maksimum 480 dp.

## 5. Motion

### Aturan

- Satu hal bergerak per halaman: ilustrasinya. Judul dan teks tidak ikut beranimasi.
- Ilustrasi diputar **sekali** setelah halaman berhenti bergeser (`settledPage`), lalu diam di gambar terakhir. Tidak
  ada loop. Pindah halaman menghentikannya.
- Tombol di bawah adegan: **Jeda** selama tutorial berjalan, **Lanjutkan** saat dijeda, **Putar ulang** setelah selesai. Ilustrasi abstrak
  (paling lama 2 detik) hanya punya Putar ulang.
- Durasi dan easing satu tempat, `theme/Motion.kt`, mengikuti token Fluent 2: 150 ms (tekan), 250 ms (elemen muncul),
  400 ms (perpindahan besar). Masuk melambat, keluar lebih cepat. Nilainya sama dengan `packages/tokens` di
  repo `microsoft/fluentui`.
- Hanya `graphicsLayer` dan `Canvas` yang dianimasikan, bukan ukuran layout.
- Animasi sistem dimatikan: tampil satu gambar diam. Untuk tutorial, gambar **sebelum** ketukan yang
  terpenting (toggle, Nomor versi, atau tombol kode), karena gambar akhirnya tidak menunjukkan itu.
- TalkBack melewati ilustrasi. Teks halaman sudah menyebut semua langkahnya.

### Ilustrasi abstrak

Digambar di Compose dari bentuk dan `GuardIcons`, tanpa gambar atau library tambahan.

| Halaman | Gerakan | Yang dijelaskan |
|---|---|---|
| Siapkan | Ubin file "ID" tertutup ubin file asli, lalu perisai masuk dan ubin "ID" kembali ke atas | Apa yang dikerjakan app |
| Sebelum mulai | Ubin app bank dan akun game mendapat tanda peringatan bergantian (Android 7–10: akun saja) | Risiko yang ditulis di teks |
| Notifikasi | Kartu notifikasi turun, kolom 6 angka di dalamnya terisi | Mengapa notifikasi dibutuhkan |
| Wi-Fi | Lengkung sinyal terisi dari bawah, lalu garis tersambung ke perangkat | Perangkat harus tersambung |
| Izin penyimpanan | Folder berisi tiga file, satu diganti, file lain diam | Hanya file bahasa yang disentuh |
| Baterai | Panel tidur turun menutupi layar, perisai tetap menyala di atasnya | Penjaga tidak ikut dihentikan |

### Adegan tutorial

Memakai tiruan Settings dan jari dari `PairingGuide` yang ada, dipotong per langkah.

| Halaman | Adegan |
|---|---|
| Opsi developer | Jari mengetuk Nomor versi 7 kali, hitungan mundur, "Kamu sekarang developer" |
| Debug USB | Ketuk toggle, dialog, OK, toggle menyala |
| Debug nirkabel | Ketuk toggle, dialog jaringan, Izinkan, toggle menyala |
| Pairing | Ketuk tulisan Proses debug nirkabel, ketuk Sambungkan perangkat, kotak kode muncul, notifikasi turun, kode diketik, Kirim |
| Akses penggunaan | Daftar app, ketuk Patch Guard, toggle menyala |

Label "Ilustrasi. Nama menu bisa sedikit berbeda di perangkatmu." tetap ada di bawah adegan tutorial.

## 6. Perubahan kode

Semua di `android/app/src/main/java/com/oratakashi/wwm/guard/`. Tanpa dependency baru: `HorizontalPager` sudah ada di
Compose Foundation.

| File | Perubahan |
|---|---|
| `presentation/setup/SetupPage.kt` | **Baru.** Enum halaman: selesai atau belum (`DeviceReadiness`), wajib atau tidak, urutan untuk dua mode, langkah wajib pertama yang kurang. Logika murni |
| `presentation/setup/Onboarding.kt` | **Baru.** Kerangka: pager, dua tata letak, baris bawah, tombol Kembali sistem |
| `presentation/setup/Illustrations.kt` | **Baru.** Enam ilustrasi abstrak |
| `presentation/setup/PairingGuide.kt` | Menjadi `SettingsScene.kt`: tombol, input, dan mode coba sendiri dihapus |
| `presentation/setup/GuideState.kt` | Menjadi `SceneState.kt`: satu adegan per halaman, tanpa mundur dan kode salah |
| `presentation/setup/Spot.kt` | Ditambah target adegan Akses penggunaan |
| `presentation/setup/SetupScreen.kt`, `LocalSetupScreen.kt` | Tinggal izin, tombol, dan petunjuk merek; tampilannya dari `Onboarding` |
| `presentation/setup/SetupViewModel.kt` | `step` dan pemantauan `dialogPort` dihapus; `PairingService` tetap memantaunya sendiri |
| `presentation/setup/GuideStep.kt`, `Step.kt` | **Dihapus** |
| `theme/component/PipsPager.kt`, `theme/Motion.kt` | **Baru** |
| `theme/GuardIcons.kt` | Ditambah ikon yang dipakai ilustrasi: lonceng, perisai, bank, akun, bulan, putar, ulangi |
| `res/values/strings.xml`, `values-en/strings.xml` | Teks per halaman; teks panduan dan card yang tidak dipakai dihapus dari keduanya |
| `PresentationTest.kt` | Tiga test panduan diganti, lihat §8 |
| `android/app/build.gradle.kts` | `versionCode` dan `versionName` naik saat rilis. `guardd` tidak berubah |

Yang perlu diperhatikan:

- `lost` baru terbaca sesaat setelah layar tampil (nilai awalnya `false`). Halaman awal harus menunggu nilai aslinya,
  kalau tidak pengguna lama melihat halaman pengantar.
- Halaman terakhir disimpan lewat `rememberPagerState`, karena Android bisa mematikan app selagi Settings terbuka.
- Jumlah halaman pager tidak boleh turun di bawah halaman yang sedang dilihat (aturan "tidak dilempar mundur").

## 7. Fase

| Fase | Isi | Selesai jika |
|---|---|---|
| **O1. Kerangka** | `SetupPage`, `Onboarding`, `PipsPager`, teks dua bahasa, kedua mode, ilustrasi masih gambar diam | Pairing dari awal di Android 11+ dan setup di Android 10 selesai lewat halaman baru |
| **O2. Tutorial** | `SettingsScene` dan `SceneState`, lima adegan, jeda dan putar ulang | Tiap adegan berjalan sampai akhir dan cocok dengan menu di Tab A11+ |
| **O3. Ilustrasi abstrak** | Enam ilustrasi, `Motion.kt`, ikon | Disetujui pemilik repo di HP asli, terang dan gelap |
| **O4. Penutup** | Uji §8, Delivery Gate antislop, dokumen (§8.6 dan §8.10 plan utama, plan legacy), versi | Semua baris di §8 lulus |

**Hasil O1:** unit test, lint, dan build lulus. Dicoba di emulator:

| Yang dicoba | Hasil |
|---|---|
| Android 10: izin ditolak lalu diberikan, lewati langkah opsional, selesai, izin dicabut | Lulus |
| App dimatikan selagi Settings terbuka | Kembali ke halaman yang sama |
| Mode ADB (dipaksa di Android 7, tanpa pairing): langkah wajib menahan, syarat hilang di halaman Pairing | Lulus |
| Lebar 360 dp, font 200%, layar mendatar | Lulus |
| Pairing sungguhan di Android 11+, TalkBack | **Belum dicoba** |

**Hasil O2:** `SceneState` menggantikan `GuideState` dan `GuideStep`; pemutarnya ada di `SettingsScene`. Unit test, lint,
dan build lulus. Dicoba di emulator Android 10 (mode ADB dipaksa):

| Yang dicoba | Hasil |
|---|---|
| Kelima adegan sampai akhir, jeda, lanjutkan | Lulus |
| Animasi sistem mati | Satu gambar per halaman, tanpa tombol putar |
| Tema gelap, teks Indonesia | Lulus |
| Font 200% | Lulus, setelah keterangan ilustrasi dipisah dari tombol putar di O4 |
| Nama menu di Tab A11+ dan menu Akses penggunaan berbahasa Indonesia | **Belum dicocokkan** |

**Hasil O3:** keenam ilustrasi ada di `Illustrations.kt`, digerakkan satu jam (`Picture`) yang hanya dibaca saat
menggambar. Unit test, lint, dan build lulus. Dicoba di emulator Android 10:

| Yang dicoba | Hasil |
|---|---|
| Keenam ilustrasi sampai akhir, putar ulang (Wi-Fi) | Lulus |
| Tema terang | Lulus, keenamnya |
| Tema gelap | Lulus, keenamnya |
| Animasi sistem mati | Gambar terakhir langsung tampil, tanpa tombol |
| Font 200%, layar mendatar | Lulus (contoh: Siapkan, Baterai) |
| HP asli | **Belum dicoba** |

**Hasil O4:** 62 unit test lulus, lint 0 error, build lulus. Dicoba di emulator Android 10, kedua mode:

| Yang dicoba | Hasil |
|---|---|
| Wi-Fi putus di halaman Pairing | Semula alasannya tersembunyi di bawah layar 360 x 640 dp; sekarang selalu terlihat |
| Keyboard: Tab, Enter, Spasi, bingkai fokus | Semula Tab membalik halaman; sekarang benar |
| Layar terbagi (360 x 380 dp) | Semula hanya gambar yang terlihat; sekarang teks dulu |
| Pohon aksesibilitas | Ilustrasi tersembunyi, "Langkah x dari y" terbaca, tombol mati ditandai |
| App dimatikan selagi Settings terbuka | Kembali ke halaman yang sama |
| Izin penyimpanan dicabut, lewati langkah opsional, selesai | Lulus; daemon arm64 memang tidak bisa jalan di emulator ini |
| Kontras teks dan ikon | Terang minimal 5,07:1, gelap minimal 9,07:1 |
| TalkBack, gestur kembali, menu Tab A11+, HP asli | **Belum dicoba** |

### Delivery Gate antislop

Dial: ENERGY 2 / RHYTHM 2 / MOTION 2. Arah desain: Fluent / WinUI 3, atas permintaan pemilik repo. Aturan khusus web
dibaca padanannya di Android.

| Aturan | Hasil | Bukti |
|---|---|---|
| R-02 em dash | PASS | Tidak ada di `strings.xml` kedua bahasa |
| R-03 layar kecil | PASS | 360 dp, layar pendek, font 200%, mendatar; tombol 48 dp |
| R-17, R-18, R-36, R-38 klaim dan data | PASS | Tidak ada statistik atau testimoni; kode dan alamat IP contoh ada di gambar berlabel "Ilustrasi" |
| R-23, R-37 aset dan arah | PASS | Jenis ilustrasi dan gaya Microsoft dipilih pemilik repo |
| R-24, R-26 tujuan tombol | PASS | Kembali, tombol utama, Lewati, Buka langkah itu, Jeda, dan Putar ulang bekerja |
| R-25 kontras | PASS | Dihitung untuk kedua tema, minimal 5,07:1 |
| R-27 keadaan | PASS | Belum, sudah aktif, syarat hilang, pairing atau izin hilang |
| R-28 FAQ | Tidak berlaku | |
| R-32, R-39 keyboard dan semantik | PASS | Diuji dengan keyevent dan pohon aksesibilitas; TalkBack sendiri belum |
| R-33 kode di sumber | PASS | Tidak ada skrip penambal di repo |
| R-34 kedua tema | PASS | Tema gelap dipaksa lewat build uji |
| R-35 dijalankan | PASS untuk emulator | Pairing sampai "patch dijaga" dijalankan di Android 15 (MuMu); setup izin sampai patch terpasang di Android 7.1 dan 9 (MEmu) |
| R-40 ruang gambar | PASS | Tinggi ilustrasi tetap, teks tidak melompat |
| R-01, R-06–R-10, R-12–R-14 hiasan | PASS | Tidak ada gradien, glow, kaca, badge, bayangan, atau card fitur |
| R-04, R-22 ikon dan ilustrasi | PASS | Tiap gambar menjelaskan teksnya (§5) |
| R-19 gerak | PASS | Satu hal per halaman, sekali putar, Jeda di tutorial, diam bila animasi sistem mati |
| Liveliness | PASS | Fokus: ilustrasi dan satu tombol aksen; motif: ubin file "ID" dan perisai |
| R-05, R-11, R-15, R-16, R-20, R-21, R-29, R-31, C-1–C-5 | PASS | Halaman mengikuti langkah nyata, tema ikut sistem, satu aksen |
| R-30 tiruan produk lain | PASS dengan pengecualian | Gaya WinUI diminta pemilik repo |

O1 sudah bisa dipakai sendiri. O2 dan O3 tidak saling bergantung.

## 8. Pengujian

**Unit test**

- Urutan halaman kedua mode dan langkah wajib pertama yang kurang, termasuk pairing hilang.
- Langkah opsional tidak menahan; langkah wajib menahan.
- Halaman yang sedang dilihat tetap ada saat syarat sebelumnya hilang.
- Setiap adegan tutorial berjalan sampai selesai.
- `ResourcesTest` (teks id dan en sama) dan `ArchitectureTest` tetap lulus.

**Di perangkat**

| Yang dicoba | Perangkat |
|---|---|
| Pairing dari awal, izin notifikasi ditolak lalu diberikan, Wi-Fi putus di halaman Pairing | Android 11+ |
| App dimatikan sistem selagi Settings terbuka, lalu dibuka lagi | Android 11+ |
| Pairing hilang; izin penyimpanan dicabut | Android 11+; Android 10 |
| Lewati langkah opsional | Android 7 dan 10 |
| Lebar 360 dp, tablet, mendatar, layar terbagi dengan Settings | HP dan tablet |
| Font 200%, terang/gelap, aksen sistem, animasi sistem mati | HP |
| TalkBack dan keyboard: urutan fokus, "Langkah x dari y", tombol yang berubah dibacakan | HP |

## 9. Risiko

| Risiko | Penanganan |
|---|---|
| Lebih banyak ketukan daripada satu halaman panjang | Tiap halaman satu tombol; halaman yang sudah selesai cukup "Lanjut" |
| Nama menu berbeda di merek lain | Label ilustrasi dan petunjuk merek tetap ada |
| Pengguna lupa langkah pairing setelah pindah ke Settings | Notifikasi pairing sudah berisi petunjuk yang sama; adegan bisa diputar ulang |
| Gestur kembali sistem di tepi layar bertabrakan dengan geser halaman | Tombol selalu tersedia; diuji di HP dengan navigasi gestur |

## 10. Tidak dikerjakan

- Lottie, video, atau gambar bitmap: Compose cukup dan mengikuti tema.
- Halaman promosi fitur, halaman "Selesai", dan pindah halaman otomatis.
- Membuka kembali onboarding dari Pengaturan.
- Perubahan pada setup versi desktop.
