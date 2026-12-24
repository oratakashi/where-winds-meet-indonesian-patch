# Plan: Patch Guard untuk Android 7–10 (tanpa ADB)

Status: **Fase R, L0, L1, dan L2 selesai; L3: dirilis di 0.6.0-beta, belum diuji di HP asli** (2026-12-24). Ringkasan yang berlaku
sekarang ada di [halaman vault](../Obsidian-Vault/knowladge/Patch-Guard-Android.md). Melengkapi [plan utama](Patch-Guard-Android-Plan.md), yang
berlaku untuk Android 11 ke atas. Memuat juga [refactor kecil](#fase-r--refactor-kecil-sebelum-l1) untuk semua versi dan desktop. Hal yang masih dugaan ditandai **[uji L0-x]**, lihat [Fase L0](#fase-l0--uji-kelayakan).

## 1. Kesimpulan

- Game bisa dipasang mulai **Android 7.0**, jadi mendukung Android 7–10 masuk akal.
- Di Android 10 ke bawah **ADB tidak diperlukan**. App cukup diberi izin penyimpanan biasa untuk menulis ke
  folder game. Setup-nya lebih mudah: tanpa opsi developer, pairing, atau Wi-Fi.
- Android 11 ke atas tetap memakai ADB, karena izin penyimpanan tidak lagi membuka `Android/data` milik app lain.
- Satu APK melayani keduanya. Mode dipilih dari versi Android saat app dibuka.

| Android | Cara menulis ke folder game | Setelah reboot |
|---|---|---|
| 7.0–9 (API 24–28) | Izin penyimpanan | Menyala sendiri |
| 10 (API 29) | Izin penyimpanan + `requestLegacyExternalStorage` | Menyala sendiri |
| 11+ (API 30+) | Daemon `shell` lewat ADB (yang sekarang) | Perlu Wi-Fi/sambung lagi |

## 2. Hasil riset

### Persyaratan game

| Sumber | Isi |
|---|---|
| Manifest APK game v3.9 dan v4.01 (dibaca dari tablet dan emulator) | `minSdk 24` = **Android 7.0**, `targetSdk 36`, hanya `arm64-v8a` |
| Media game (mis. [GameSpace](https://gamespace.com/all-articles/news/where-winds-meet-mobile-system-requirements/)) | Umumnya menyebut Android 7.1+ dan RAM 8 GB; chipset minimumnya berbeda-beda antar-sumber |
| [FAQ mobile resmi](https://www.wherewindsmeetgame.com/news/official/MobileFAQ.html) | Tidak menyebut versi Android |

`minSdk` adalah batas yang ditegakkan Android saat memasang. Angka 7.1 dan 8 GB belum terkonfirmasi dari halaman
resmi. Kalau RAM 8 GB memang diperlukan, pengguna nyata kemungkinan besar ada di Android 9–10; HP Android 7–8
dengan spesifikasi itu jarang.

### Akses ke folder game

- [Dokumentasi Google](https://developer.android.com/training/data-storage/app-specific): di Android 9 ke bawah, app
  dengan izin penyimpanan **bisa membuka file milik app lain** di penyimpanan eksternal.
- [Dokumentasi Google](https://developer.android.com/training/data-storage/use-cases): untuk Android 10, matikan scoped
  storage lalu pakai cara Android 9. Flag-nya
  [diabaikan di Android 11+](https://developer.android.com/about/versions/11/privacy/storage) untuk app dengan
  target baru, jadi tidak memengaruhi mode ADB.
- Sudah dibuktikan di emulator Android 7.1, 9, dan 10, lihat [hasil L0](#hasil-l0-2026-12-24).

### Percobaan build

Sudah dicoba di salinan repo terpisah dengan `minSdk 24`:

- Semua library menerima `minSdk 24`, dan 52 unit test Kotlin lulus.
- `guardd` 0.3.2 berhasil dikompilasi untuk API 24.
- Lint menemukan 19 error di 5 file, semuanya API 26: `java.util.Base64` (14), kanal notifikasi (4), dan
  `PendingIntent.getForegroundService` (1).

## 3. Arsitektur

**Biner `guardd` yang sama dijalankan app sebagai proses anak**, bukan lewat ADB. Aturan guard, unduhan, verifikasi
tanda tangan, dan protokol IPC tidak ditulis ulang.

```mermaid
flowchart LR
    subgraph L["Android 7–10"]
        S["GuardService<br/>(foreground service)"] -->|menjalankan| D1["guardd<br/>UID app"]
        S <-->|"IPC bertanda tangan<br/>+ status game"| D1
        D1 -->|izin penyimpanan| F1["Folder game"]
    end
    subgraph N["Android 11+ (tidak berubah)"]
        A["App"] -->|ADB| D2["guardd<br/>UID shell"]
        D2 --> F2["Folder game"]
    end
```

### Yang berbeda karena `guardd` tidak berjalan sebagai `shell`

| Kebutuhan | Mode ADB | Mode Android 7–10 |
|---|---|---|
| Folder data | `/data/local/tmp/wwm-patch-guard` | Folder privat app |
| Tahu game terbuka | `/proc` + `dumpsys` | `UsageStatsManager` di Kotlin, dikirim ke `guardd` |
| Menutup game | `am force-stop` | `killBackgroundProcesses` di Kotlin |
| Memberi tahu app | `am broadcast` | `GuardService` selalu tersambung (`subscribe`) |
| Tetap hidup | Proses lepas dari app | Foreground service, notifikasi permanen |
| Ganti versi | `Reexec` | Android mematikan app saat update; service dinyalakan lagi oleh `MY_PACKAGE_REPLACED` |
| App dihapus | Daemon membersihkan datanya | Android menghapus folder privat app |

### Aturan status game

App biasa tidak bisa melihat proses app lain. Yang bisa diketahui hanya **game sedang di layar atau tidak**, lewat
izin "Akses penggunaan".

- Game di layar, atau baru ditinggalkan kurang dari 2 menit → dianggap terbuka, patch menunggu.
- Lebih lama dari itu → dianggap tertutup, patch dipasang. Sejak 0.6.0 hanya kalau memang diketahui: ada app yang
  dibuka atau ditinggalkan, atau HP menyala ulang, sejak pemantauan dimulai. Selain itu tidak diketahui.
- Izin ditolak, atau app berhenti mengirim status selama 30 detik → tidak diketahui. `guardd` menunggu sampai
  pengguna memilih "Tutup game dan pasang", sama seperti sekarang.
- Game **tidak pernah ditutup otomatis**: ia bisa sedang mengunduh update di latar belakang.

Akibatnya patch bisa terpasang saat game masih ada di memori. Rename tetap atomik dan file dengan hash tak dikenal
tetap tidak disentuh, jadi file tidak rusak. Teks Indonesia baru muncul setelah game dibuka ulang, dan notifikasinya
harus mengatakan itu. Kalau updater mengembalikan file lagi, guard memasangnya lagi.

### Alternatif yang ditolak

| Alternatif | Alasan |
|---|---|
| `adb tcpip` lewat PC | Harus diulang dengan PC setelah setiap reboot |
| `guard-core` lewat JNI | Perlu jembatan baru; proses anak memakai IPC yang sudah teruji |
| Menulis ulang guard di Kotlin | Dua salinan aturan yang harus selalu sama |
| APK terpisah | Dua jalur rilis dan update |
| Cara tanpa ADB untuk Android 11+ | Akses ke `Android/data` app lain ditutup sistem, termasuk lewat pemilih folder |

## 4. Perubahan kode

### Rust

- `guardd/bootstrap.rs`: perintah `start --in-app <folder data>`. Melewati syarat UID 2000, tetapi menolak root dan
  `shell`. `start` tanpa argumen itu tidak berubah.
- Implementasi `System` kedua untuk mode ini: status game dari app (kedaluwarsa setelah 30 detik), sisanya tidak
  melakukan apa-apa.
- `proto.rs`: perintah `set_game`, ditolak di mode ADB. Tambahkan ke `testdata/contract.json`.
- `store.rs` `copy_atomic`: `chmod` ditolak di Android 7 dan 9 (L0-2). `fs::copy` juga memanggilnya di dalam, jadi
  isinya disalin dengan `File::create` + `io::copy`. Penolakan `chmod` hanya diterima kalau berkasnya memang sudah
  bisa dibaca dan ditulis grup game; selain itu tetap gagal seperti sebelumnya.
- `tools/build_guardd.sh`: `API=24`. Versi `guardd` 0.5.0.

### Kotlin

- `build.gradle.kts`: `minSdk 24`, `versionCode 6`, `0.5.0-beta` (tidak dirilis; yang dirilis 0.6.0-beta dengan onboarding).
- Manifest: `requestLegacyExternalStorage`, serta izin penyimpanan, akses penggunaan, dan
  `KILL_BACKGROUND_PROCESSES`, semuanya dengan `maxSdkVersion="29"` supaya Android 11+ tidak ikut memintanya.
- `data/local/LocalDaemonLauncher`: implementasi `DaemonLauncher` kedua dengan `ProcessBuilder`. Pembacaan
  jawaban `start` dipakai bersama `AdbDaemonLauncher`.
- `data/device/GameWatcher`: membaca `UsageStatsManager`.
- `background/GuardService`: menjalankan daemon, meneruskan status game, dan menampilkan notifikasi lewat
  `ReportStatus` yang sudah ada.
- `BootReceiver` dan `VerifyInstallation`: menyalakan service, bukan menyambung ADB. Syarat "sudah pairing"
  menjadi "sudah setup".
- Koin memilih implementasi di satu tempat: `SDK_INT <= 29`.
- Perbaikan lint: `kotlin.io.encoding.Base64`, `NotificationChannelCompat`, `PendingIntentCompat`.

### Layar

- Setup Android 7–10 punya tiga langkah: izin penyimpanan, akses penggunaan (boleh dilewati, dengan penjelasan
  akibatnya), dan pengecualian baterai. Panduan pairing tidak tampil. Sejak app 0.6.0 tampil satu langkah per halaman,
  lihat [plan onboarding](Patch-Guard-Android-Onboarding-Plan.md).
- Pengaturan: bagian Wireless debugging disembunyikan.
- Beranda, riwayat, dan layar kejadian tidak berubah karena mode ini. Perubahan tampilannya ada di
  [Fase R](#fase-r--refactor-kecil-sebelum-l1).

## 5. Fase pengerjaan

### Fase L0 — Uji kelayakan

Tanpa mengubah app utama: app uji kecil ditambah game tiruan yang membuat folder yang sama.

| Kode | Yang diuji | Kalau gagal |
|---|---|---|
| L0-1 | App target 36 bisa membaca, menulis, dan rename di `Android/data/<app lain>` pada API 24, 28, 29 | Android 10: APK terpisah dengan target lebih rendah. Android 7–9: berhenti |
| L0-2 | `chmod`, pemilik file, dan apakah app lain bisa membaca lalu menimpa hasilnya | Abaikan `chmod` |
| L0-3 | `guardd` bisa dijalankan dari folder library app dan mengunduh lewat HTTPS | `guard-core` lewat JNI |
| L0-4 | Akses penggunaan melaporkan app dibuka dan ditinggalkan dengan benar | Selalu pakai tombol |
| L0-5 | `killBackgroundProcesses` benar-benar menutup app yang ditinggalkan | Minta pengguna menutupnya sendiri |

**Selesai jika:** L0-1 sampai L0-3 lulus di Android 10. Android yang gagal dikeluarkan dari cakupan.

#### Hasil L0 (2026-12-24)

Lulus di ketiganya, jadi cakupan Android 7–10 tetap. App uji menarget SDK 36.

| Kode | Android 10 (emulator resmi) | Android 9 (MEmu) | Android 7.1 (MEmu) |
|---|---|---|---|
| L0-1 baca, tulis, rename | Lulus; ditolak sebelum izin diberikan | Lulus | Lulus |
| L0-2 `chmod` | Boleh | **Ditolak (EPERM)** | **Ditolak (EPERM)** |
| L0-2 game membaca, menimpa, mengganti hasilnya | Lulus | Lulus | Lulus |
| L0-3 biner Rust: HTTPS, tanda tangan, pasang tanpa `chmod` | Lulus | Lulus | Lulus |
| L0-4 akses penggunaan | Lulus | Lulus | Lulus |
| L0-5 `killBackgroundProcesses` | Game tiruan tertutup | Game tiruan tertutup | Game tiruan tertutup |

- Berkas yang diganti tetap tercatat milik game dengan mode 660, jadi game bisa menimpanya lagi.
- **Ukuran lama sesaat (Android 7.1):** kadang pembaca langsung setelah penggantian mendapat isi baru dengan
  ukuran berkas lama, sisanya NUL (terlihat dua kali; sekali juga di Android 9). Isi di disk benar, dan pembacaan
  berikutnya setelah ukurannya ditanyakan juga benar. Terlihat di penyimpanan FUSE (MEmu), tidak di `sdcardfs`
  (emulator Android 10). Lama gejalanya belum diukur. Aturan "tunggu 2 menit setelah game ditinggalkan" mengurangi
  risikonya; sisanya kalau game dibuka tepat setelah pemasangan, dan membuka ulang game seharusnya memperbaikinya.
- Android 7 menulis peringatan linker (`unsupported flags DT_FLAGS_1`) ke stderr. Pembaca jawaban `start` tidak
  boleh mencampur stderr dengan stdout.
- **Batas buktinya:** MEmu mematikan SELinux dan memberi izin penyimpanan tanpa bertanya, jadi hasil Android 7 dan 9
  masih perlu HP asli. API 24 persis tidak dicoba (yang dicoba API 25). Game tiruan tidak punya service; game asli yang
  sedang mengunduh lewat foreground service mungkin tidak tertutup oleh L0-5.

### Fase R — Refactor kecil (sebelum L1)

Berlaku untuk semua versi Android dan desktop, tidak bergantung pada hasil L0, dan masuk lewat PR sendiri.
Dikerjakan lebih dulu supaya kode baru L1–L2 langsung mengikuti susunan package-nya. Satu commit per bagian.

#### R-1 Model dikumpulkan di `models`

| Lapisan | Sekarang | Menjadi |
|---|---|---|
| Domain | `domain/model` | `domain/models` (semua isinya, termasuk enum dan sealed interface) |
| Data | Tersebar di `data/daemon` | `data/models` |

- Pindah ke `data/models`: `SnapshotDto`, `IncidentDto`, `HistoryDto`, `RestoreDto`, `RefusalDto`,
  `AppReleaseDto`, `Request`, `Message`, `Hello`, `Challenge`, `Proof`, `StartRequest`, `StartReply`, dan
  `DaemonAddress`. Data class bersarang (`FileDto`, `TaskDto`) menjadi file sendiri; `FileDto` milik snapshot dan
  milik kejadian isinya berbeda, jadi namanya menjadi `SnapshotFileDto` dan `IncidentFileDto`.
- Tetap di tempatnya: kelas berisi logika (`Handshake`, `Transcript`, `DaemonConnection`) dan `Saved` yang
  privat di `PreferencesStore`.
- State layar tetap bersama ViewModel-nya, sesuai aturan yang sudah ada.
- `ArchitectureTest` mendapat satu aturan: data class yang tidak privat di `data` dan `domain` hanya boleh ada di `models`.

Murni pemindahan, tanpa perubahan perilaku. Nama field JSON tidak berubah, jadi data tersimpan dan
`contract.json` tetap cocok.

#### R-2 Judul halaman saat digulir

**Android:** judul besar mengecil ke bar atas saat halaman digulir, seperti `LargeTopAppBar` di Material. App ini
tidak memakai Material, jadi dibuat komponen sendiri: `FluentTitledPage` di `theme/component/LargeTitle.kt`, yang membaca posisi gulir:

- Ukuran huruf berubah mengikuti gulir, dari gaya `title` ke `bodyStrong`; bar yang mengecil tetap menempel di atas
  dengan latar solid dan garis tipis di bawahnya.
- Judul membesar lagi hanya saat halaman kembali ke paling atas.
- Dipasang di `Page`, sehingga Beranda, Pengaturan, Setup, dan layar kejadian ikut sekaligus. Riwayat memakai
  `LazyColumn`, jadi memakai komponen yang sama secara langsung.
- Halaman yang isinya pendek tidak ikut mengecil. Judul panjang di layar kejadian tetap utuh, dua baris bila perlu.
- Tetap satu heading untuk TalkBack. Gulir otomatis ke atas saat ada jawaban baru juga harus membesarkan judul lagi.

**Desktop:** judul menempel di atas, ukurannya tetap. Di `app/src/app.rs`, judul dikeluarkan dari area gulir `main`
menjadi baris tetap di atasnya, dengan lebar dan margin yang sama. `render` di `home.rs`, `history.rs`, dan
`settings.rs` tidak lagi membuat judul sendiri. Pesan error tetap di area gulir, di bawah judul.

#### R-3 Riwayat Android disamakan dengan desktop

| Bagian | Desktop (acuan) | Android sekarang |
|---|---|---|
| Di bawah judul | "Terakhir diperiksa …" + tombol **Hapus riwayat** | Tidak ada |
| Isi per hari | Satu kartu, baris dipisah garis | Satu kartu per baris |
| Baris | Jam di kiri, teks di kanan | Teks di kiri, jam di kanan |
| Kosong | Kartu dengan ikon dan penjelasan | Satu baris teks |
| Hapus | Dialog konfirmasi, tombol nonaktif kalau kosong | Tidak ada |

- `guardd`: perintah IPC baru `clear_history`, ditambahkan ke `contract.json`. Yang dihapus hanya `history.json`
  dan salinannya di memori. **Kejadian yang masih terbuka dan notifikasinya tidak ikut terhapus.**
- Gagal menulis file dilaporkan sebagai error; daftar di layar tidak dikosongkan seolah berhasil.
- Kotlin: `GuardRepository.clearHistory()`. `HistoryViewModel` memuat ulang daftar setelahnya, karena menghapus
  riwayat tidak mengubah status yang sekarang memicu pemuatan.
- Saat daemon mati, layar tetap menampilkan pesan yang sekarang, tanpa tombol hapus.
- Teks Indonesia dan Inggris disalin dari `app/locales`. `LazyColumn` dipertahankan, karena riwayat bisa 300 baris.

**Versi:** `guardd` 0.4.0, app Android `versionCode 5` / `0.4.0-beta`, desktop 0.7.4.

**Selesai jika:** semua test lulus; ada test baru untuk `clear_history` (riwayat kosong, kejadian terbuka tetap ada,
tetap kosong setelah daemon dinyalakan ulang) dan pemuatan ulang di `HistoryViewModel`; judul dan Riwayat
diperiksa di tablet, layar HP, dan desktop, tema terang dan gelap.

### Fase L1 — `guardd` mode in-app

Perubahan Rust di atas beserta unit test-nya. **Selesai jika:** semua test lama lulus tanpa diubah, dan siklus
"file ditimpa → terpasang lagi" berjalan di emulator.

#### Hasil L1 (2026-12-24)

`guardd` 0.5.0 dijalankan app uji sebagai proses anak, dengan rilis `latest` dan file asli game v2.5, di emulator
Android 7.1, 9, dan 10. Semua lulus di ketiganya:

- Status game belum dikirim, atau berhenti dikirim 30 detik: tidak diketahui, tidak ada yang dipasang.
- Game terbuka lalu file ditimpa: menunggu. Setelah game tertutup: terpasang lagi, dan game tiruan membaca isi yang benar.
- `start` kedua menggantikan daemon pertama, `restore` mengembalikan file asli, dan daemon ikut mati saat app dihentikan paksa.
- `--in-app` ditolak untuk root (Android 7.1, 9) dan `shell` (Android 10).
- Mode ADB di Android 10: tetap memasang, dan menolak `set_game`.

Untuk L2: kirim `set_game` lebih sering dari tiap 30 detik, dan sebelum `close_game_and_install` tutup game lalu kirim
`closed`, karena `guardd` di mode ini tidak menutup game sendiri.

### Fase L2 — App

Service, setup, dan pemilihan mode. **Selesai jika:** di emulator Android 7, 9, dan 10 patch terpasang lagi setelah
file ditimpa, setelah reboot, dan setelah app diperbarui, serta mode ADB diuji ulang di Android 15 dan 17.

#### Hasil L2 (2026-12-24)

App 0.5.0-beta, game tiruan dengan file asli v2.5, `guardd` `x86_64` sementara (APK rilis tetap hanya `arm64-v8a`).

| Uji | Android 7.1 (MEmu) | Android 9 (MEmu) | Android 10 (AVD) |
|---|---|---|---|
| File ditimpa saat game terbuka: menunggu dan memberi tahu; setelah game ditinggal 2 menit: terpasang | OK | OK | OK |
| Setelah reboot, tanpa membuka app | OK | OK | OK |
| Setelah app diperbarui, tanpa membuka app | OK, sekitar 6 menit | OK | OK |

- Android 7.1 di MEmu tidak mencatat siaran `MY_PACKAGE_REPLACED`; penjaga baru hidup lagi beberapa menit kemudian, diduga lewat
  `InstallCheckWorker` (paling lama sekitar 15 menit).
- Tanpa akses penggunaan (Android 10): status game tidak diketahui, dan "Tutup game dan pasang" memasang patch.
- Izin penyimpanan dicabut (Android 10): penjaga berhenti dan setup muncul lagi dengan penjelasan.
- Mode ADB di Android 15 (MuMu): app tersambung sendiri, `guardd` diganti ke 0.5.0, file yang ditimpa terpasang lagi.
- Mode ADB di Android 17 (Galaxy Tab A11+): app diperbarui dari 0.3.0-beta tanpa pairing ulang, `guardd` berganti ke 0.5.0,
  file yang ditimpa terpasang lagi dalam sekitar satu menit.
- Izin `READ_PHONE_STATE`, yang ditambahkan Android karena library ADB tidak menyebut versi target, dibuang.

Belum diuji: HP asli dan game asli di Android 10 ke bawah, serta Android 7.0 (API 24) persis.

### Fase L3 — Beta

README, `CLAUDE.md` + `AGENTS.md`, halaman vault, lalu rilis. **Selesai jika:** game asli menampilkan bahasa
Indonesia di minimal satu HP Android 10 ke bawah.

## 6. Pengujian

- **Emulator** dengan game tiruan: Android 10 resmi (`x86_64`), serta Android 7.1 dan 9 di MEmu. Cukup untuk L0–L2. Game asli hanya
  tersedia untuk `arm64-v8a`, dan emulator tidak mewakili perilaku penyimpanan atau baterai tiap merek.
- **HP asli Android 10 ke bawah** dibutuhkan untuk L3. Belum ada; perlu penguji dari komunitas.

## 7. Risiko

| Risiko | Dampak | Penanganan |
|---|---|---|
| HP Android 10 tertentu menolak mode penyimpanan lama, walau emulator menerimanya | Tidak bisa menulis | App memeriksa akses saat setup dan mengatakannya |
| Xiaomi, Oppo, Vivo mematikan foreground service | Pemasangan ulang tertunda | `InstallCheckWorker` tiap 15 menit, panduan baterai |
| HP naik dari Android 10 ke 11 | Mode berganti, perlu pairing; backup file asli ada di folder app yang tidak bisa dibaca `shell` | App menampilkan setup ADB; file asli bisa dipulihkan dengan perbaikan file dari game |
| Pengguna Android 7–10 sedikit | Usaha tidak sepadan | Putuskan setelah L0; Android 10 diprioritaskan |

## 8. Keputusan yang dibutuhkan

1. **Cakupan:** Android 7–10 sekaligus (disarankan; caranya sama, tambahannya hanya perbaikan lint), atau Android 10 saja.
2. ~~Unduhan untuk L0~~: selesai, hanya emulator resmi dan image Android 10.
3. **Penguji** dengan HP Android 10 ke bawah untuk L3.
