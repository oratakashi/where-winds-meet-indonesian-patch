# Plan: WWM Patch Guard untuk Android

Status: **Fase 0–4 selesai dibuat, Fase 5 (rilis beta) berjalan** (2026-12-24). Status tiap fase ada di [bagian 12](#12-fase-pengerjaan).
Hal yang masih berupa dugaan ditandai **[uji P0-x]** dan merujuk ke tabel di [Fase 0](#fase-0--uji-kelayakan-di-hp).

## 1. Tujuan

- Memasang patch Indonesia di Android dan memasangnya lagi saat updater NetEase mengembalikan file asli.
- Tanpa root dan **tanpa app Shizuku**: pairing ADB dan proses berhak akses `shell` ada di app kita sendiri.
- Aturan guard sama persis dengan versi PC: satu kode Rust, satu set unit test.
- Tech stack: Kotlin (UI + koneksi ADB) dan Rust (guard).
- Tampilan bergaya WinUI 3, sama dengan versi desktop.
- Kotlin memakai clean architecture dan Koin.

### Di luar cakupan v1

- Android 10 ke bawah (pairing langsung di HP baru ada sejak Android 11). Didukung sejak app 0.5.0 tanpa ADB, lihat
  [plan Android 7–10](Patch-Guard-Android-Legacy-Plan.md).
- Root/Magisk, profil kerja, dan fitur "dual apps" (hanya user 0).
- Klien China (`cn`): sudah tidak dirawat.
- Distribusi lewat Play Store.
- Menyediakan akses `shell` untuk app lain seperti Shizuku.

## 2. Batasan yang membentuk desain

| Fakta | Dampak ke desain |
|---|---|
| App biasa tidak bisa membuka `Android/data/<app lain>` di Android 11+ | Butuh proses ber-UID `shell` (2000) |
| `adb push` ke folder game sudah menjadi cara resmi di README | UID `shell` cukup; terbukti di game v2.4. Terbukti juga di v2.5 (P0-3) |
| Semua proses `shell` hilang saat reboot | Perlu alur "sambungkan lagi"; tidak bisa 100% otomatis |
| Banyak OEM mematikan app di background | Guard tidak boleh bergantung pada proses app |
| Android tidak mengunci file yang sedang dibuka, berbeda dari Windows | `replaceable()` di `guard.rs` selalu `true` di luar Windows, jadi perlu pengganti |
| `Metadata::created()` di Rust std tidak didukung di Android | Cache hash butuh penanda lain (`ctime`) |
| Android menghapus file tak dikenal di folder locale saat update | Backup selalu di luar folder game |

## 3. Arsitektur

```mermaid
flowchart LR
    subgraph APP["App Kotlin (UID app)"]
        UI["UI Compose"]
        VM["Domain: use case +<br/>GuardRepository"]
        ADB["AdbBootstrap<br/>pairing + koneksi"]
        IPC["DaemonClient"]
        BG["BootReceiver, InstallCheckWorker,<br/>DaemonEventReceiver"]
    end
    ADBD["adbd<br/>(Wireless Debugging)"]
    subgraph D["wwm-guardd, Rust (UID shell)"]
        SRV["Server IPC"]
        LOOP["Loop guard"]
        CORE["guard-core<br/>Guard + Store + Remote"]
    end
    GH["GitHub release latest"]
    GAME["Android/data/com.netease.yysls/.../locale"]

    UI --> VM --> IPC
    BG --> VM
    VM --> ADB
    ADB -- "TLS, hanya saat start" --> ADBD
    ADBD -- "menjalankan binary" --> D
    IPC -- "TCP loopback + tanda tangan" --> SRV
    SRV --> LOOP --> CORE
    CORE -- "HTTPS + minisign" --> GH
    CORE -- "cek hash, pasang" --> GAME
    LOOP -- "am broadcast" --> BG
```

Ada tiga komponen:

1. **App Kotlin**: UI, pairing, menyalakan daemon, notifikasi. Tidak pernah menyentuh file game.
2. **`wwm-guardd`**: binary Rust yang memegang semua keputusan dan semua penulisan file.
3. **`guard-core`**: crate bersama untuk PC dan daemon.

### Keputusan utama

**K1. Daemon berupa binary native, bukan proses Java.** Shizuku menjalankan `app_process` karena ia
meneruskan panggilan Binder. Kita hanya mengurus file. Binary biasa menghindari hidden API dan kode
`UserService` yang dilaporkan crash di Android 17, HyperOS, dan TCL
([#2800](https://github.com/RikkaApps/Shizuku/issues/2800),
[#2871](https://github.com/RikkaApps/Shizuku/issues/2871),
[#2648](https://github.com/RikkaApps/Shizuku/issues/2648)).

**K2. Daemon yang mengunduh dan memverifikasi rilis, bukan app.** Alasannya:
- Guard tetap bekerja walau OEM mematikan app.
- `Guard<HttpRemote>` dipakai utuh, termasuk aturan anti-rollback; tidak ada verifikasi kedua di Kotlin.
- Tidak perlu mengirim file 43 MB lewat IPC.

Konsekuensinya, proses `shell` membuka koneksi internet. Risikonya dibatasi: hanya https ke rilis
repo ini, manifest wajib bertanda tangan, dan ukuran unduhan dibatasi.

**K3. ADB hanya dipakai untuk menyalakan daemon.** Setelah itu koneksi ditutup dan app berbicara
langsung ke daemon.

**K4. Tidak ada JNI.** Protokol IPC cukup kecil untuk ditulis di Kotlin. APK hanya membawa satu
artefak Rust, yaitu binary daemon.

**K5. Patch dipasang saat game tertutup.** Ini meniru perilaku di Windows, di mana file terkunci
selama game berjalan. Detailnya di [bagian 7](#7-aturan-guard-di-android).

**K6. Kotlin monolith: satu modul Gradle, clean architecture sebagai package.** Lebih sederhana untuk
app sekecil ini; pemisahan modul bisa menyusul kalau memang dibutuhkan. Detail di
[8.1](#81-clean-architecture).

**K7. Dependency injection memakai Koin.** Detail di [8.2](#82-dependency-injection-koin).

**K8. Design system WinUI 3 buatan sendiri** di atas Compose Foundation. Detail di
[8.3](#83-design-system-winui-3).

**K9. WorkManager sebagai pengawas, bukan pengganti daemon.** Detail di
[8.8](#88-pengecekan-terjadwal-dengan-workmanager).

### Alternatif yang ditolak

| Alternatif | Alasan |
|---|---|
| Bergantung pada Shizuku | App tambahan untuk pengguna; rilis terakhir Mei 2025 |
| Menyalin server Shizuku | Membawa Binder dan hidden API yang tidak kita perlukan |
| Klien ADB di Rust (`adb_client`) | v4.0.1 hanya bisa pairing lewat server ADB terpisah |
| Guard di foreground service app | Mati bersama app, dan tetap butuh `shell` untuk menulis |
| Hanya WorkManager, tanpa daemon | Worker tidak punya akses ke file game dan paling cepat tiap 15 menit |
| Material 3 | Tampilannya berbeda dari versi desktop |
| SAF (`ACTION_OPEN_DOCUMENT_TREE`) | Akses ke `Android/data` diblokir di Android baru |

## 4. Struktur repo

```text
app/                          # tetap; menjadi root Cargo workspace
  Cargo.toml                  # package wwm-patch-guard + [workspace]
  locales/{id,en}.json        # tetap satu sumber teks
  signing/*.pub               # tetap
  crates/
    guard-core/               # dipindah dari app/src/core + i18n.rs
      src/{guard,model,store,remote,signature,i18n,host}.rs
    guardd/                   # binary Android
      src/{main,bootstrap,server,proto,runner,game,events}.rs
  src/                        # desktop: engine, locations, update, shell, fluent, pages
android/                      # proyek Gradle, satu modul :app
  app/src/main/
    java/com/oratakashi/wwm/guard/
      domain/{model,repository,usecase}/
      data/{adb,daemon,settings}/
      presentation/{setup,home,history,settings,navigation}/
      background/             # worker, receiver, service, notifikasi
      theme/                  # design system WinUI 3: token + komponen
      di/                     # modul Koin
    jniLibs/arm64-v8a/libwwmguardd.so   # hasil build, di-gitignore
```

### Pemisahan `guard-core`

| Modul sekarang | Tujuan | Perubahan |
|---|---|---|
| `guard.rs` | core | Kunci file lewat trait `Host` |
| `store.rs` | core | `HashEntry` mendapat penanda `ctime` |
| `model.rs` | core | `Client::Android`; folder locale memakai `/` |
| `remote.rs` | core | User agent diberikan oleh pemanggil |
| `update.rs`: `verify`, `Signed`, `KEYS` | core, `signature.rs` | Dipindah tanpa mengubah aturan |
| `update.rs` sisanya | desktop | Khusus installer NSIS |
| `i18n.rs`, `t!`, `tf!` | core | `build.rs` memeriksa key di semua crate |
| `engine.rs`, `locations.rs` | desktop | Tidak berubah selain import |

Dua hal yang mudah terlewat:
- Bahasa per-thread di `i18n.rs` memakai `cfg(test)`, yang hanya aktif saat crate itu sendiri diuji.
  Setelah dipindah, test desktop butuh feature `test-util` di `guard-core` supaya tidak saling balapan.
- CI menjalankan `cargo test -p wwm-patch-guard --lib`. Perintah ini harus ditambah
  `-p wwm-guard-core`. Kalau tidak, test aturan guard **diam-diam tidak dijalankan lagi**.

Trait baru:

```rust
/// Hal yang berbeda antar platform saat mengganti file game.
pub trait Host {
    /// Windows: file bisa dibuka dengan akses DELETE. Android: game tidak berjalan.
    fn replaceable(&self, path: &Path) -> bool;
}
```

`guardd` tidak memakai ulang `engine.rs`. File itu berisi watcher Windows, update installer, dan
deteksi folder PC. Loop daemon jauh lebih kecil, dan memisahkannya menjaga versi PC dari regresi.

## 5. Daemon `wwm-guardd`

Target `aarch64-linux-android`, API 24. Target `x86_64-linux-android` hanya untuk emulator.

### Paket binary

Binary diberi nama `libwwmguardd.so` dan dipasang dengan `jniLibs.useLegacyPackaging = true`, supaya
Android mengekstraknya ke `nativeLibraryDir`. Shizuku memakai cara yang sama untuk starter-nya.
Segmen ELF disejajarkan 16 KB.

### Urutan start

```mermaid
sequenceDiagram
    participant A as App
    participant B as adbd
    participant G as wwm-guardd
    A->>B: connect 127.0.0.1:port (TLS, kunci hasil pairing)
    A->>B: exec:<nativeLibraryDir>/libwwmguardd.so start
    B->>G: jalankan sebagai UID 2000
    A->>G: stdin: {"app_pub": kunci publik app, "lang": "id"}
    G->>G: cek UID, fork, setsid
    G->>G: kunci instance, bind 127.0.0.1:0, buat pasangan kunci
    G-->>A: stdout: {"proto":1,"port":N,"daemon_pub":"...","version":"..."}
    G->>G: fd ke /dev/null (stdout tertutup = daemon sudah lepas)
    A->>B: tutup koneksi ADB
    A->>G: TCP loopback, saling membuktikan tanda tangan
```

- Dipakai service `exec:`, bukan `shell:`, supaya tidak ada PTY yang mengubah data.
- Yang bertukar lewat ADB hanya **kunci publik**. Koneksi ADB sudah terenkripsi dan terautentikasi, jadi
  tidak ada pihak lain yang bisa menukar kuncinya di tengah jalan.
- `fork` dilakukan sebelum thread apa pun dibuat. Kalau gagal, stdout berisi `{"error": "..."}`.
- App baru menutup koneksi ADB setelah stdout tertutup. Itu tandanya daemon sudah berdiri sendiri.
- Satu instance dijaga dengan `flock` pada `/data/local/tmp/wwm-patch-guard.lock`. Letaknya di luar folder
  data, karena folder itu dihapus saat app di-uninstall. Start baru menghentikan yang lama setelah operasi filenya selesai,
  atau mematikannya setelah 20 detik. Itu aman, karena file game hanya diganti lewat rename.
- Daemon menolak berjalan jika UID bukan 2000.

### Thread

| Thread | Tugas |
|---|---|
| `guard` | Satu-satunya yang memegang `Guard` dan menulis file |
| `ipc` | Menerima koneksi (maks. 4), memvalidasi, mengirim perintah lewat channel |
| `game` | Memantau proses game, memberi tahu `guard` saat game ditutup |

Snapshot dibagikan lewat `Arc<Mutex<Snapshot>>`. Lock tidak pernah dipegang saat I/O, sama seperti
aturan di `engine.rs`.

### Data

Lokasi: `/data/local/tmp/wwm-patch-guard/`, mode `0700`.

```text
config.json  state.json  hashes.json  history.json   # format sama dengan PC
events.json                                          # kejadian untuk notifikasi (8.9)
patched/<sha256>  originals/<sha256>                 # cache dan backup
daemon.log                                           # log dibatasi 1 MB
```

Dengan rilis saat ini, cache dan backup memakai sekitar 103 MB, dengan puncak sekitar 200 MB saat
memasang dan lebih tinggi saat mengganti build lama. Daemon mengecek ruang kosong 300 MB sebelum mengunduh.

Kalau folder ini terhapus, backup hilang tetapi game tidak rusak: file asli bisa diambil ulang oleh
updater game. UI harus mengatakan ini, bukan menampilkan "berhasil dipulihkan".

### Berhenti dan bersih-bersih

- `Shutdown` dari app: selesaikan operasi berjalan, simpan state, keluar.
- Tiap 10 menit daemon mengecek `pm path <paket>`. Kalau app sudah di-uninstall, daemon menghapus
  datanya dan keluar. File game yang sudah dipatch dibiarkan.
- App di-update: app mengirim `Reexec`. Daemon mencari sendiri lokasi binary baru lewat `pm path`,
  lalu `exec()` ke sana dengan UID yang sama. Jadi update app **tidak butuh ADB lagi**.

## 6. Protokol IPC

**Transport:** TCP di `127.0.0.1` dengan port acak. Unix socket lebih rapi, tetapi belum ditemukan
izin SELinux di AOSP untuk app yang menyambung ke socket milik `shell`.

**Autentikasi: tanda tangan ECDSA P-256 dua arah.** App lain di perangkat bisa menyambung ke port
loopback, jadi app dan daemon harus saling membuktikan identitas.

| Kunci privat | Dibuat | Disimpan |
|---|---|---|
| App | Sekali, saat pertama dipakai | Android Keystore, tidak bisa diekspor |
| Daemon | Setiap kali daemon dinyalakan | Hanya di memori daemon |

Masing-masing hanya memegang kunci publik pihak lain, yang ditukar lewat ADB saat daemon dinyalakan.

```text
app    -> daemon : nonce_app (32 byte acak)
daemon -> app    : nonce_daemon, sign(daemon, T("daemon"))
app    -> daemon : sign(app, T("app"))

T(peran) = "wwm-guard-ipc-v1" 0x00 | peran 0x00 | port (u16 big-endian) | nonce_app | nonce_daemon
           | sha256(pub_app) | sha256(pub_daemon)
```

- Nonce baru di setiap koneksi mencegah rekaman lama dipakai ulang.
- `peran` mencegah tanda tangan satu pihak dipantulkan kembali seolah dari pihak lain.
- `port` mencegah app lain di port lama meneruskan handshake ke daemon di port baru. App mencocokkannya
  dengan port yang benar-benar ia hubungi.
- App memeriksa daemon lebih dulu dan tidak mengirim perintah sebelum handshake selesai.
- Kunci publik dikirim sebagai X.509 SubjectPublicKeyInfo dan tanda tangan sebagai ASN.1 DER, keduanya
  base64. Itu format bawaan `KeyFactory` dan `SHA256withECDSA` di Android.
- Handshake dibatasi 3 detik. Koneksi yang belum terbukti dibatasi 32 dan dihitung terpisah
  dari koneksi app. Kalau penuh, yang paling lama menunggu diputus, jadi socket yang diam saja tidak
  menghalangi app. App lain yang terus membanjiri koneksi baru masih bisa mengganggu app saat menyambung;
  app cukup mencoba lagi, dan guard serta koneksi yang sudah terbukti tidak terpengaruh. Kegagalan tidak diberi jeda: jeda justru bisa dipakai app lain
  untuk mengunci app kita, sedangkan tanda tangan P-256 tidak bisa ditebak.
- Saat `Reexec`, kunci daemon diteruskan ke proses baru lewat pipe yang diwariskan, tidak ditulis ke disk.
  Port dan `flock` ikut diwariskan, jadi app tetap memakai port dan kunci yang sama.
- Kalau data app dihapus, kunci app ikut hilang dan daemon harus dinyalakan ulang lewat ADB.

Di Rust dipakai `ring`, yang sudah ada di `Cargo.lock` lewat `rustls`. Tanda tangan membuktikan
identitas, bukan menyembunyikan isi. Itu cukup, karena IPC tidak membawa data rahasia dan app biasa
tidak bisa menyadap koneksi loopback app lain.

**Kenapa kunci tidak ditanam di kode?** APK bisa diunduh dan dibongkar siapa saja. Kunci privat di dalam
binary Rust akan sama untuk semua pengguna dan bisa diambil, lalu dipakai app lain untuk menyamar
sebagai daemon. Kunci yang dibuat di tiap perangkat tidak punya masalah itu. Kunci tanam juga hanya
membuktikan daemon ke app, padahal yang lebih penting adalah membuktikan app ke daemon.

**Frame:** `u32` little-endian (panjang) + JSON UTF-8, maksimum 256 KB.

| Perintah | Isi | Catatan |
|---|---|---|
| `snapshot` | – | Status sekarang |
| `subscribe` | – | Snapshot dikirim setiap ada perubahan |
| `check_now` | – | Mengabaikan cache manifest |
| `ack_events` | `up_to`: ID kejadian terakhir | Kejadian yang sudah ditampilkan boleh dihapus |
| `verify` | – | Satu putaran cek biasa; dipakai worker terjadwal |
| `set_config` | `paused`, `auto_update`, `lang` | Hanya tiga field ini |
| `force_install` | `dir`: folder yang dilihat pengguna saat konfirmasi | UI wajib meminta konfirmasi. Ditolak (`folder_changed`) kalau folder game sudah berubah |
| `restore` | – | Mengaktifkan jeda dulu, lalu memulihkan. Status game dicek untuk tiap file; `restart_game` di jawaban berarti game terbuka saat pemulihan, dan `failed` berisi file yang tidak sempat dipulihkan. Hanya file yang isinya patch kita; file asli yang lebih baru dibiarkan |
| `close_game_and_install` | – | Hanya dari ketukan pengguna |
| `history` | – | Riwayat, dalam bahasa yang sedang dipakai. Rincian kegagalan tetap dalam bahasa saat kejadian |
| `clear_history` | – | Mengosongkan riwayat. Kejadian yang masih terbuka tetap ada. Sejak `guardd` 0.4.0 |
| `read_log` | – | Untuk laporan bug |
| `reexec`, `shutdown` | – | Siklus hidup |

**Tidak ada perintah yang menerima path, URL, nama paket, atau teks shell.** Kalau autentikasi tertembus,
kerusakan maksimum adalah memasang atau melepas patch dan menutup game.

Versi protokol dikirim di balasan start dan snapshot. App dan daemon wajib mendukung versi N-1,
karena daemon lama bisa masih berjalan setelah app di-update.

## 7. Aturan guard di Android

### Menentukan folder

Daemon hanya mencari di `/storage/emulated/0/Android/data/<paket>/files/`, dengan daftar paket tetap
di kode (awalnya `com.netease.yysls`), lalu mencoba berurutan:

1. `LocalData/Patch/HD/oversea/v2/locale` (v2.5, terbukti di Tab A11+)
2. `LocalData/Patch/HD/oversea/locale` (v2.4)

Folder dipakai hanya jika berisi `translate_words_map_en` dengan nama persis. Di v2.5 folder lama masih
ada dan bisa berisi sisa seperti `.bak`, jadi keberadaan folder saja tidak cukup. Pencarian diulang saat
file hilang, karena game bisa memindahkan foldernya lagi.

### Alur saat updater mengembalikan file

```mermaid
flowchart TD
    A["Cek berkala"] --> B{"Hash file"}
    B -- "= patched" --> OK["Terpasang"]
    B -- "= original yang dikenal" --> T["Catat kejadian,<br/>beri tahu pengguna"] --> C{"Game berjalan?"}
    B -- "tidak dikenal" --> U["Jangan sentuh.<br/>Tunggu rilis baru, beri notifikasi"]
    C -- "tidak" --> I["Backup, pasang, cek ulang"]
    C -- "ya" --> W["Tunggu game ditutup.<br/>Notifikasi menjelaskan alasannya"]
    W -- "game ditutup" --> I
    I --> OK2["Terpasang lagi.<br/>Notifikasi diperbarui"]
```

- **Setiap kali file ditimpa, pengguna diberi tahu**, termasuk saat patch langsung bisa dipasang lagi.
  Isi pesannya ada di [8.9](#89-notifikasi-dan-background).
- **Kenapa menunggu:** saat updater baru selesai, game kemungkinan sudah atau sedang memuat teks
  Inggris, jadi restart tetap diperlukan. Menulis saat updater masih bekerja juga bisa memicu
  unduh ulang.
- **"Tutup game dan pasang"** menjalankan `am force-stop` untuk paket game, hanya setelah pengguna mengetuknya.
- Game terdeteksi berjalan lewat nama proses di `/proc`. Namanya harus **persis** `com.netease.yysls`,
  karena `com.netease.yysls:PushService` berjalan sebagai proses terpisah dan bukan tanda game terbuka. Kalau deteksi gagal, anggap
  game berjalan dan tampilkan tombol; jangan menebak.
- **Game bisa dibuka di tengah pemasangan.** Android tidak mengunci file, jadi `replaceable()` hanya benar
  pada saat ditanya. Rename tetap atomik, sehingga file tidak pernah setengah jadi, tetapi game bisa sudah
  memuat teks Inggris. Karena itu `guardd` mengecek proses game lagi setelah rename. Kalau game sudah
  berjalan, notifikasinya "Buka ulang game untuk memakai teks Indonesia", bukan "selesai".
- `locked_retry()` bisa mundur sampai 5 menit. Thread `game` harus memicu cek langsung saat game ditutup.

### Mendeteksi perubahan

Cek metadata dua file tiap 30 detik, atau 5 detik saat game berjalan. Hash hanya dihitung ulang kalau
ukuran, `mtime`, atau `ctime` berubah. `inotify` tidak dijadikan andalan, karena event untuk tulisan
app lain di penyimpanan bersama tidak terjamin **[uji P0-6]**.

`SETTLE` naik dari 2 menjadi 10 detik di Android, supaya file yang masih ditulis tidak disentuh.

### Menulis file

Tetap `copy_atomic`: salin ke file sementara di folder yang sama, lalu `rename`. Pemilik file hasilnya
seharusnya sama dengan `adb push`, yang juga menghapus lalu membuat file baru sebagai `shell`.
Terbukti di Tab A11+: game membacanya dan updater bisa menimpanya lagi (P0-3).

## 8. App Kotlin

`minSdk 24` (30 sampai app 0.4.0), `targetSdk 36`, `applicationId com.oratakashi.wwm.guard`, UI Jetpack Compose dengan
komponen bergaya WinUI 3 buatan sendiri.
Target 36 dipilih karena izin `ACCESS_LOCAL_NETWORK`
[baru wajib untuk target 37](https://developer.android.com/privacy-and-security/local-network-permission).

### 8.1 Clean architecture

Satu modul Gradle (`:app`); tiap lapisan menjadi package di `com.oratakashi.wwm.guard`.

```mermaid
flowchart TD
    P["presentation<br/>layar + ViewModel"] --> DOMAIN["domain<br/>model, use case, interface"]
    P --> THEME["theme<br/>design system"]
    B["background<br/>worker, receiver, service"] --> DOMAIN
    DATA["data<br/>ADB, IPC, penyimpanan"] --> DOMAIN
    DI["di<br/>Koin"] -.-> P
    DI -.-> B
    DI -.-> DATA
    DI -.-> DOMAIN
```

| Package | Isi | Tidak boleh mengimpor |
|---|---|---|
| `domain` | Model, use case, interface repository | `android.*`, `androidx.*`, Koin, package lain di app |
| `data` | Implementasi interface, ADB, IPC, DataStore, mapper DTO | `presentation`, `background`, `theme` |
| `presentation` | Layar Compose, ViewModel, navigasi | `data` |
| `background` | Worker, receiver, service, notifikasi | `data` |
| `theme` | Token, tema, komponen WinUI 3 | Semua package lain di app |
| `text` | Teks kejadian dan tautan ke layar, dipakai bersama oleh layar dan notifikasi | Semua package lain di app, kecuali `domain` |
| `di` | Definisi Koin; satu-satunya yang mengenal semua lapisan | – |

Dalam satu modul, compiler **tidak** mencegah import yang salah arah. Sebagai gantinya, satu unit test
(`ArchitectureTest`) membaca baris `import` di tiap package dan gagal kalau melanggar tabel di atas.
Kelas di `data` juga diberi `internal` jika memungkinkan, supaya siap dipisah jadi modul nanti.

**Domain**

| Interface | Tanggung jawab | Implementasi di `data` |
|---|---|---|
| `GuardRepository` | Status guard dan perintah ke daemon | `DaemonGuardRepository` |
| `DaemonLauncher` | Menyalakan daemon | `AdbDaemonLauncher` |
| `PairingRepository` | Pairing dan status kunci ADB | `AdbPairingRepository` |
| `SettingsRepository` | Pengaturan app dan status terakhir | `DataStoreSettingsRepository` |

| Use case | Dipakai oleh |
|---|---|
| `ObserveGuardStatus` | Beranda |
| `CheckNow`, `CloseGameAndInstall`, `RestoreOriginals`, `ForceInstall` | Beranda, Pengaturan, notifikasi |
| `PairDevice` | Setup, `PairingService` |
| `EnsureDaemonRunning` | Beranda, `BootReceiver`, worker |
| `VerifyInstallation` | Worker terjadwal |
| `UpdateGuardSettings` | Pengaturan |

Aturannya:
- **Keputusan soal file tetap di Rust.** Domain Kotlin tidak menghitung hash dan tidak memutuskan kapan
  patch dipasang. Kalau tidak, aturan guard terduplikasi.
- Use case hanya dibuat kalau berisi logika atau dipakai lebih dari satu tempat.
- Error menjadi tipe domain (`DaemonUnavailable`, `NotPaired`, `WifiRequired`, `PairingRejected`),
  bukan exception dari ADB atau socket.
- Alur data satu arah: `Flow` dari repository, `StateFlow<UiState>` dari ViewModel, event dari layar.

### 8.2 Dependency injection: Koin

Dipakai Koin BOM 4.2.2 (stabil terbaru saat plan ditulis; 4.3.0 masih beta) dengan
`koin-androidx-compose` dan `koin-androidx-workmanager`.

```kotlin
// package di
val dataModule = module {
    single<GuardRepository> { DaemonGuardRepository(get(), get()) }
    single<DaemonLauncher> { AdbDaemonLauncher(get(), get()) }
}

val domainModule = module {
    factoryOf(::VerifyInstallation)
    factoryOf(::EnsureDaemonRunning)
}
val presentationModule = module {
    viewModelOf(::HomeViewModel)
    worker { params -> InstallCheckWorker(params.get(), params.get(), get()) }
}

class GuardApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@GuardApplication)
            workManagerFactory()
            modules(dataModule, domainModule, presentationModule)
        }
    }
}
```

- Dependensi selalu lewat constructor. `KoinComponent`/`inject()` hanya untuk kelas yang dibuat
  Android: receiver dan service.
- Semua definisi ada di package `di`. `domain` tidak mengenal Koin.
- `WorkManagerInitializer` bawaan **harus dihapus** dari manifest
  ([dokumentasi Koin](https://github.com/insertkoinio/koin/blob/main/docs/reference/koin-android/workmanager.md)).
  Kalau tidak, worker tidak dibuat lewat Koin.
- Dependensi yang kurang di Koin baru ketahuan saat runtime, jadi CI menjalankan test `verify()`
  untuk semua modul.

### 8.3 Design system: WinUI 3

Tujuannya tampilan yang dikenali sebagai app yang sama dengan versi desktop. Package `theme` ditulis di
atas Compose Foundation, **tanpa Material 3**, dengan token dipindahkan dari
`app/src/fluent/theme.rs`.

```text
theme/
  GuardTheme.kt       # penyedia tema, terang/gelap, aksen sistem
  Colors.kt  Typography.kt  Shapes.kt  Icons.kt
  component/          # FluentButton, FluentToggle, FluentCard, ...
```

Library [Compose Fluent](https://github.com/compose-fluent/compose-fluent-ui) (Apache-2.0) mendukung
Android, tetapi README-nya menyebut statusnya eksperimental dan API bisa berubah tanpa pemberitahuan;
rilis terakhirnya v0.1.0 (Agustus 2025). Library ini dipakai sebagai referensi saja. Keputusan yang
sama diambil di desktop: komponen yang dibutuhkan sedikit, jadi lebih aman dibuat sendiri.

**Token** (nilai sama dengan desktop pada mode tanpa Mica)

| Token | Terang | Gelap |
|---|---|---|
| `background` | `#F3F3F3` | `#202020` |
| `card` | `#FBFBFB` | `#2B2B2B` |
| `foreground` | `#1A1A1A` | `#FFFFFF` |
| `mutedForeground` | `#5D5D5D` | `#FFFFFF` 70% |
| `border` | `#000000` 8% | `#FFFFFF` 8% |
| `accent` (cadangan) | `#005FB8` | `#60CDFF` |
| `success` / `warning` / `destructive` | `#0F7B0F` / `#9D5D00` / `#C42B1C` | `#6CCB5F` / `#FCE100` / `#FF99A4` |

Bentuk dan teks: sudut 4 dp untuk kontrol dan 8 dp untuk card; teks 12/16, 14/20, dan 28/36 sp.

**Komponen**

| Komponen | Padanan desktop | Penyesuaian HP |
|---|---|---|
| `FluentButton` (Accent, Standard, Subtle) | `Button` | Tinggi visual 32 dp, area sentuh minimal 48 dp |
| `FluentToggle` | `Toggle` | Ukuran 40×20 dp, seluruh baris bisa disentuh |
| `FluentCard`, `FluentRow`, `FluentGroup` | `card`, `card_row`, `group` | Satu card per pengaturan, judul grup di luar card |
| `FluentStatusCard` | `hero` di Beranda | Status utama, satu per halaman |
| `FluentRadio` | `Radio` | Pilihan bahasa |
| `FluentInfoBar` | `info_bar` | Tombol aksi turun ke baris baru jika sempit |
| `FluentStatus` | `status_label` | Ikon bulat berisi tanda + teks, bukan pil berwarna |
| `FluentContentDialog` | ContentDialog di `app.rs` | Tombol penuh selebar dialog |
| `FluentProgressBar`, `FluentProgressRing` | Teks di card Aktivitas | Baru |
| `FluentNavigation` | NavigationView 208 px | Lihat di bawah |

**Bentuk navigasi** mengikuti lebar layar:
- di bawah 600 dp: bar bawah dengan indikator aksen, supaya terjangkau satu tangan;
- 600–839 dp: panel kiri berisi ikon;
- 840 dp ke atas: panel kiri 208 dp seperti desktop.

**Yang tidak bisa sama persis dengan Windows**

| Hal | Di Android |
|---|---|
| Mica | Tidak ada padanan sistem. Dipakai warna solid, sama seperti versi desktop di Windows 10 |
| Font Segoe UI Variable | Milik Microsoft dan tidak dibundel. Diganti [Selawik](https://github.com/microsoft/Selawik) (OFL-1.1), cadangannya font sistem |
| Segoe Fluent Icons | Diganti [Fluent UI System Icons](https://github.com/microsoft/fluentui-system-icons) (MIT), hanya ikon yang dipakai |
| Warna aksen Windows | Aksen sistem di Android 12+, warna cadangan di Android 11 |
| Efek hover | Diganti efek tekan; hover tetap ada untuk mouse |

Tema terang/gelap mengikuti sistem. Teks harus tetap terbaca pada skala font 200%, semua kontrol punya
label TalkBack, dan aksen sistem yang kontrasnya di bawah 4,5:1 diganti warna cadangan.

Test membandingkan token Kotlin dengan `theme.rs`, supaya perubahan warna di desktop tidak terlewat.

### 8.4 Navigasi: Jetpack Navigation 3

Dipakai `androidx.navigation3` 1.2.2 (stabil terbaru; 1.3.0 masih alpha),
`lifecycle-viewmodel-navigation3`, dan `koin-compose-navigation3`. `navigation3-ui` tidak bergantung pada
Material, jadi cocok dengan `theme` buatan sendiri.

```kotlin
@Serializable sealed interface Route : NavKey
@Serializable data object Setup : Route
@Serializable data object Home : Route
@Serializable data object History : Route
@Serializable data object Settings : Route
@Serializable data class EventDetail(val eventId: String) : Route
```

- Tiap layar didaftarkan dengan DSL `navigation<Route>` dari Koin di package `di`, lalu dipakai
  `NavDisplay` lewat `koinEntryProvider()`.
- Beranda, Riwayat, dan Pengaturan masing-masing punya back stack sendiri, mengikuti pola resmi
  [multiple back stacks](https://developer.android.com/guide/navigation/navigation-3/migration-guide).
  Tombol kembali dari Riwayat atau Pengaturan menuju Beranda, lalu keluar.
- Dekorator `rememberSaveableStateHolderNavEntryDecorator` dan `rememberViewModelStoreNavEntryDecorator`
  dipasang berurutan, supaya state layar dan ViewModel mengikuti umur entri.
- `Setup` menggantikan seluruh back stack saat belum pairing, dan dihapus setelah selesai, sehingga
  tombol kembali tidak membawa pengguna ke setup lagi.
- Notifikasi membuka stack `[Home, EventDetail(id)]`.
- ViewModel tidak memegang back stack. Ia mengirim event, dan `presentation/navigation` yang berpindah layar.
- Bar bawah dan panel kiri hanya dua tampilan dari state navigasi yang sama, jadi rotasi tablet tidak
  mengubah posisi pengguna.

### 8.5 State koneksi

```mermaid
stateDiagram-v2
    [*] --> Memeriksa
    Memeriksa --> Aktif: daemon menjawab
    Memeriksa --> PerluPairing: belum ada kunci
    Memeriksa --> PerluSambung: ada kunci, daemon mati
    PerluPairing --> Pairing: pengguna mulai
    Pairing --> PerluSambung: kode benar
    Pairing --> PerluPairing: gagal atau batal
    PerluSambung --> Menyalakan: Wireless Debugging ditemukan
    Menyalakan --> Aktif: handshake sukses
    Menyalakan --> PerluSambung: gagal
    PerluSambung --> PerluPairing: kunci ditolak
    Aktif --> PerluSambung: daemon tidak menjawab
```

### 8.6 Pairing pertama kali

1. App memandu mengaktifkan Developer options, USB debugging, dan Wireless debugging, dengan tombol ke halaman Settings terkait.
2. Foreground service mencari `_adb-tls-pairing._tcp` lewat `NsdManager`.
3. Pengguna membuka "Pair device with pairing code". Kode diketik di **balasan notifikasi**, karena
   dialog kode tertutup kalau pengguna berpindah ke app.
4. App melakukan pairing, mencari port `_adb-tls-connect._tcp`, lalu menyalakan daemon.

#### Panduan animasi interaktif

Setup menampilkan tiruan layar Settings yang bisa dicoba, bukan video. Prototipenya ada di
[`docs/prototypes/patch-guard-pairing.html`](prototypes/patch-guard-pairing.html), buka langsung di browser.

| Langkah | Yang ditiru | Lanjut otomatis di app saat |
|---|---|---|
| 1. Opsi developer | Ketuk Build number 7 kali | `DEVELOPMENT_SETTINGS_ENABLED` aktif |
| 2. USB dan Wireless debugging | Dua toggle dan dialognya | `ADB_ENABLED` aktif dan layanan `_adb-tls-connect._tcp` ditemukan |
| 3. Kode pairing | Kotak berisi 6 angka | Layanan `_adb-tls-pairing._tcp` ditemukan |
| 4. Ketik kode | Balasan notifikasi, termasuk contoh kode salah | Pairing berhasil |
| 5. Selesai | Status "Patch dijaga" | Daemon menjawab |

- Dua mode: **coba sendiri** (target diberi bingkai aksen) dan **putar contoh** (jari bergerak otomatis).
- Tiap langkah punya tombol "Buka Settings" ke halaman aslinya. Di tablet, panduan dan Settings bisa
  dibuka berdampingan.
- Dibuat dengan Compose Animation, tanpa Lottie atau video: mengikuti tema, bisa diterjemahkan, dan ringan.
- Kalau animasi sistem dimatikan, langkah tampil sebagai gambar diam. TalkBack membaca teks langkahnya.
- Nama menu berbeda tiap merek. Teks awal mengikuti One UI dan dicocokkan di Tab A11+ sebelum rilis;
  merek lain memakai varian sendiri. Tampilannya diberi label "Ilustrasi".

Hanya layanan mDNS dengan alamat IP milik HP ini yang diterima, dan koneksi selalu ke `127.0.0.1`.

Library: `libadb-android` 3.1.1 (GPL-3.0+ atau Apache-2.0, cocok dengan GPL-3.0 kita), di-pin dan
dibungkus interface `AdbTransport`. Library ini belum pernah diaudit. Kalau bermasalah, penggantinya
kode Shizuku (Apache-2.0, sekitar 1.150 baris Kotlin dan 230 baris C++ untuk pairing). Nama dan ikon
Shizuku tidak boleh dipakai.

### 8.7 Setelah reboot

| Mode | Cara kerja | Syarat |
|---|---|---|
| Manual (default) | Notifikasi "Patch Guard nonaktif", ketuk untuk menyambung | Wi-Fi, Wireless debugging aktif |
| Otomatis (opt-in) | App menyalakan Wireless debugging, menyambung, menyalakan daemon | Android 13+, Wi-Fi tepercaya, izin `WRITE_SECURE_SETTINGS` |

Izin `WRITE_SECURE_SETTINGS` diberikan lewat ADB saat pengguna menyalakan "Sambungkan otomatis" di
Pengaturan dan menyetujui penjelasannya, jadi Wireless debugging harus aktif saat itu. Kalau app yang menyalakan Wireless
debugging, app mematikannya lagi setelah daemon aktif, asalkan USB debugging tetap aktif (terbukti di P0-9).

Kalau penyambungan **gagal**, Wireless debugging juga harus dimatikan lagi. App mencatat "dinyalakan oleh
app" ke penyimpanan sebelum menyalakannya, dan menghapus catatan itu setelah mematikannya. Gagal, batas waktu
habis, atau app dimatikan di tengah jalan: catatan dibaca saat app atau worker berikutnya berjalan, lalu
Wireless debugging dimatikan. Kalau pengguna yang menyalakannya, tidak ada catatan dan app tidak mengubahnya.

Keterbatasannya: tanpa Wi-Fi, daemon tidak bisa dinyalakan. Patch yang sudah terpasang tetap ada;
yang berhenti hanya pemasangan ulang otomatis.

### 8.8 Pengecekan terjadwal dengan WorkManager

**Bisa, tetapi sebagai lapisan kedua.** WorkManager berjalan dengan UID app, jadi worker **tidak bisa
membaca file game sendiri**. Worker harus bertanya ke daemon.

| | Daemon | WorkManager |
|---|---|---|
| Interval | 5–30 detik | [Minimal 15 menit](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest), bisa tertunda oleh Doze |
| Bisa membaca file game | Ya | Tidak, hanya lewat daemon |
| Bertahan setelah reboot | Tidak | Ya, jadwalnya tersimpan |
| Tugas | Mendeteksi dan memasang ulang | Memastikan daemon hidup, memberi tahu pengguna |

Keduanya saling menutupi: daemon cepat tetapi hilang saat reboot, sedangkan jadwal WorkManager tetap ada.

```mermaid
flowchart TD
    W["InstallCheckWorker, tiap 15 menit"] --> Q{"Daemon menjawab?"}
    Q -- "ya" --> V["Perintah verify"]
    V --> R{"Hasil"}
    R -- "terpasang" --> S["Simpan waktu cek, tanpa notifikasi"]
    R -- "file asli, game tertutup" --> I["Daemon memasang ulang"]
    R -- "file asli, game terbuka" --> N1["Notifikasi: Tutup game dan pasang"]
    R -- "versi tidak dikenal" --> N2["Notifikasi: menunggu rilis patch"]
    Q -- "tidak" --> M{"Mode otomatis aktif<br/>dan ada Wi-Fi?"}
    M -- "ya" --> E["EnsureDaemonRunning"]
    E -- "berhasil" --> V
    E -- "gagal" --> N3["Notifikasi: sambungkan lagi"]
    M -- "tidak" --> N3
```

Detail implementasi:
- `CoroutineWorker` + `enqueueUniquePeriodicWork` dengan kebijakan `UPDATE`, memakai WorkManager 2.12.0.
- Tanpa constraint jaringan, karena bertanya ke daemon hanya memakai koneksi lokal.
- Worker tipis: hanya memanggil `VerifyInstallation` dan memetakan hasilnya.
- Selesai dengan `success` walau daemon mati. `retry` hanya untuk gangguan sementara, supaya kuota tidak habis.
- Kejadian yang sama hanya diberitahukan sekali, berdasarkan ID kejadian. Timpaan baru tetap diberitahukan.
- `verify` hanya membandingkan file dan tidak mengabaikan cache manifest, berbeda dari `check_now`.

Saat daemon mati, status file **tidak diketahui**. UI menampilkan "Terakhir dicek terpasang pada
14.30", bukan "Terpasang".

Batasan yang perlu diketahui:
- Di bucket *restricted*, job hanya jalan
  [sekali sehari](https://developer.android.com/topic/performance/appstandby).
- Setelah app di-force stop, jadwal berhenti sampai app dibuka lagi. App mendaftarkan ulang jadwal setiap dibuka.
- Xiaomi, Oppo, dan sejenisnya bisa membatasi lebih ketat. Setup menawarkan pengecualian baterai, tetapi tidak mewajibkannya.

### 8.9 Notifikasi dan background

- App tidak menjalankan foreground service permanen. Daemon hidup sendiri.
- Daemon mengirim kejadian penting lewat `am broadcast` eksplisit ke `DaemonEventReceiver`, yang
  dilindungi izin `android.permission.DUMP`. UID `shell` punya izin itu, app biasa tidak.
  Broadcast hanya berisi jenis kejadian; detailnya diambil lewat IPC.
- Broadcast memakai `FLAG_INCLUDE_STOPPED_PACKAGES`, supaya notifikasi tetap muncul walau app sudah dihentikan.
- `BootReceiver` menjadwalkan satu kali kerja `VerifyInstallation` setelah reboot, tanpa menunggu 15 menit.

#### Pemberitahuan saat file ditimpa

Satu kejadian = satu notifikasi yang **diperbarui di tempat**, dari terdeteksi sampai selesai. Kedua
file biasanya ditimpa bersamaan, jadi keduanya disebut dalam satu notifikasi, bukan dua. Kejadian
baru selalu memunculkan notifikasi baru.

Isinya menjawab empat hal: file mana yang ditimpa, kapan, apakah pengguna harus berbuat sesuatu, dan kenapa.

| Situasi | Judul | Isi | Tombol |
|---|---|---|---|
| Ditimpa, game tertutup | Patch Indonesia dipasang lagi | Teks utama dan Teks update diganti pukul 14.30. Patch sudah dipasang ulang, tidak perlu melakukan apa-apa. | Lihat detail |
| Ditimpa, game terbuka | Tutup game untuk memasang patch | Teks utama dan Teks update diganti pukul 14.30. Game masih memakai teks Inggris yang sudah dimuat, jadi perlu ditutup dulu. Patch dipasang otomatis setelah itu. | Tutup game dan pasang, Nanti |
| Selesai setelah game ditutup | Patch Indonesia dipasang lagi | Buka game lagi untuk memakai teks Indonesia. | Buka game |
| Versi file belum dikenal | Menunggu patch versi baru | Game memakai file versi baru yang belum ada patch-nya. File tidak diubah. Patch dipasang otomatis setelah rilisnya tersedia. | Lihat detail |
| Gagal memasang | Patch belum terpasang | Penyebabnya, misalnya ruang penyimpanan kurang 120 MB. | Coba lagi |
| Guard dijeda | Patch ditimpa, guard sedang dijeda | File tidak dipasang ulang karena guard dijeda. | Lanjutkan guard |

- "Teks utama" adalah `translate_words_map_en`, "Teks update" adalah `translate_words_map_en_diff`.
  Nama file asli tampil di halaman detail.
- **"Tutup game dan pasang" meminta konfirmasi**, karena menutup paksa game bisa memutus pertarungan
  atau aktivitas online. Teks konfirmasinya menyebut hal itu.
- Dua channel: "Perlu tindakan" (muncul di atas layar) dan "Info patch" (tanpa suara). Pengguna bisa
  mematikan salah satunya.
- Android 13+ butuh izin notifikasi, diminta saat setup. Kalau ditolak, pesan yang sama tampil sebagai
  `FluentInfoBar` di Beranda dan tetap tercatat di Riwayat.
- Daemon menyimpan kejadian yang belum diterima app dan mengirimnya lagi saat app tersambung, sehingga
  kejadian tidak hilang. Tiap kejadian punya ID, jadi worker dan broadcast tidak memunculkannya dua kali.

### 8.10 Layar

| Layar | Isi |
|---|---|
| Setup | Langkah pairing, izin notifikasi, petunjuk khusus Xiaomi, Oppo, dan Samsung |
| Beranda | Status daemon dan tiap file, progres, "Periksa sekarang", "Tutup game dan pasang" |
| Riwayat | Log dari daemon per hari, waktu cek terakhir, hapus riwayat |
| Pengaturan | Jeda, update otomatis, mode setelah reboot, bahasa, pulihkan file asli, ekspor log |

Teks status guard berasal dari `guard-core` sesuai bahasa yang dipilih. Teks UI memakai `strings.xml` (id, en).

## 9. Keamanan

| Ancaman | Penanganan |
|---|---|
| Kunci ADB dicuri (setara akses `shell` penuh) | Dienkripsi AES-GCM dengan kunci Android Keystore, `allowBackup=false`, tombol hapus kunci |
| App lain memerintah daemon | Tanda tangan app wajib; kunci privatnya di Android Keystore dan tidak bisa diekspor |
| App lain menyamar sebagai daemon | App memeriksa tanda tangan daemon lebih dulu |
| Rilis palsu atau versi lama | minisign + anti-rollback dari `guard-core`, tidak diubah |
| Daemon disalahgunakan | Tidak menerima path, URL, atau perintah; paket game tetap di kode |
| APK dibongkar | Tidak ada kunci privat di dalam APK atau binary Rust |
| APK palsu | Tanda tangan APK; sidik jari sertifikat ditulis di README |
| Rahasia bocor lewat log | Kode pairing dan kunci privat tidak pernah dicatat |

Risiko yang harus dijelaskan ke pengguna saat setup:
- Developer options yang aktif bisa ditolak sebagian app perbankan.
- Belum diketahui apakah game mendeteksi ADB atau file yang diubah. App tidak boleh menjanjikan "aman dari ban".

## 10. Build, CI, dan rilis

**Build lokal:** Android SDK, NDK r28+, target Rust `aarch64-linux-android`. Task Gradle
`buildGuardd` menjalankan `tools/build_guardd.sh` lalu menyalin hasilnya ke `jniLibs`.

**CI PR (`android-ci.yml`, ubuntu):** unit test Kotlin (termasuk
`verify()` Koin), lint, dan `assembleRelease`. Workflow yang sama dipanggil saat rilis. Action di-pin ke commit SHA seperti workflow lain.
Test Rust `guard-core` dan `guardd` ada di `app-ci.yml`.

**Rilis (`release-patch.yml`):**
1. Filter `android` baru: `android/**`, `app/crates/**`, `app/locales/**`, `app/signing/**`, `app/Cargo.*`.
2. Job `build-android` menghasilkan APK **tanpa tanda tangan**.
3. Job `sign` menandatangani APK dengan `apksigner`. Keystore baru disimpan di environment `release`,
   terpisah dari kunci minisign, dengan salinan offline.
4. APK `wwm-patch-guard.apk` dan `patch-guard-android.json(.sig)` masuk ke rilis `latest`.
5. Kedua nama itu **wajib ditambahkan ke daftar di "Remove stale release assets"**. Kalau tidak,
   langkah itu menghapusnya pada rilis berikutnya.

> [!IMPORTANT]
> Kalau keystore APK hilang, pengguna harus uninstall lalu memasang ulang app. Buat cadangan
> offline sebelum rilis pertama.

**Update app:** v1 hanya memberi tahu ada versi baru dan membuka halaman unduhan. Pemasangan dari dalam
app lewat `PackageInstaller` menyusul. Daemon tidak akan memasang APK diam-diam, walaupun UID `shell` bisa.

**Verifikasi developer Google:** berlaku di Indonesia sejak 30 September 2026, tetapi hanya untuk toko
tertentu; APK yang diunduh langsung [belum terkena](https://developer.android.com/developer-verification/guides/faq)
sampai perluasan global pada 2027 (dicek 2026-12-24). Akun gratis dibatasi 50 perangkat; distribusi penuh berbiaya $25. Tanpa registrasi,
pengguna mungkin harus melewati "advanced flow" yang punya masa tunggu satu hari.

## 11. Pengujian

| Lapisan | Yang diuji |
|---|---|
| `guard-core` | Semua test yang ada, ditambah `Host` palsu, `ctime`, dan folder Android |
| `guardd` (host Linux) | Handshake (kunci salah, nonce lama, peran tertukar, port berbeda), frame rusak atau terlalu besar, versi N-1, dua instance |
| `domain` | Use case dengan repository palsu, tanpa emulator |
| `data` | Klien protokol dengan server palsu, penyimpanan kunci, pemetaan error |
| Koin | `verify()` untuk semua modul |
| Worker | `work-testing`: daemon hidup, daemon mati |
| Navigasi | Back stack tiap menu, tombol kembali, buka dari notifikasi, rotasi, proses dimatikan sistem |
| Notifikasi | Semua situasi di 8.9, kejadian ganda, app mati saat kejadian, izin ditolak |
| `ArchitectureTest` | Arah import antar package |
| `theme` | Screenshot test terang/gelap dan skala font 200%, kesamaan token dengan `theme.rs` |
| Kontrak | Contoh JSON yang sama dibaca test Rust dan Kotlin, supaya protokol tidak menyimpang |
| Emulator | Start daemon dan pasang ulang di folder game tiruan (debug build saja) |
| HP asli | Skenario di bawah |

Skenario wajib di HP asli: pasang pertama, update game sungguhan, game terbuka saat file dikembalikan,
app dimatikan dari recents, worker terjadwal saat daemon mati, layar mati semalaman, Wi-Fi berganti, reboot, update app, dan uninstall.

Perangkat uji utama: **Samsung Galaxy Tab A11+, Android 17**. Ini mewakili tablet, One UI, dan versi
Android terbaru, tetapi belum membuktikan apa pun untuk HP, Xiaomi, Oppo, atau Android 11–16. Selama
belum ada penguji lain, rilis disebut beta untuk perangkat di luar itu.

Sebagai tablet, perangkat ini juga menguji navigasi panel kiri, rotasi, dan layar terbagi (game dan app
terlihat bersamaan). Navigasi bar bawah diuji di emulator HP.

Target perangkat selanjutnya: Pixel atau Android polos, Samsung One UI, Xiaomi HyperOS, dan Oppo/Realme ColorOS;
minimal satu Android 11–12 dan satu Android 17.

## 12. Fase pengerjaan

### Fase 0 — Uji kelayakan di HP

Dikerjakan dengan `adb` dari PC, sebelum menulis app. Langkah baca dilakukan lebih dulu; file asli
di-backup ke PC sebelum ada yang ditulis.

| ID | Pertanyaan | Cara uji | Kalau gagal |
|---|---|---|---|
| P0-1 | Di mana folder locale v2.5? | `ls -lR` pada `LocalData/Patch/HD/oversea` | Perbaiki daftar folder |
| P0-2 | Apakah hash file asli sama dengan PC? | `sha256sum`, bandingkan dengan `original_sha256` di manifest | Rilis perlu varian Android; lihat catatan |
| P0-3 | Apakah file hasil `rename` terbaca game dan bisa ditimpa updater? | Pasang, buka game, tunggu update berikutnya | Tulis di tempat, dengan penanda operasi |
| P0-4 | Apakah proses `setsid` bertahan? | Tutup ADB, matikan Wireless debugging, lalu USB debugging | Debugging harus tetap aktif |
| P0-5 | Apakah `shell` bisa melihat proses game? | `pidof com.netease.yysls` | Pemasangan dipicu tombol |
| P0-6 | Apakah `inotify` melihat tulisan game? | Pantau folder saat game memperbarui file | Tetap cek berkala |
| P0-7 | Apakah binary di `nativeLibraryDir` bisa dijalankan `shell`? | APK minimal berisi binary uji | Salin binary ke `/data/local/tmp` |
| P0-8 | Apakah app bertarget SDK 36 bisa menemukan ADB lokal di Samsung Android 17 tanpa dialog berulang? | APK minimal dengan pencarian mDNS | Minta izin jaringan lokal, atau pengguna memilih perangkat tiap menyambung |
| P0-9 | Apakah daemon bertahan saat Wireless debugging mati (misalnya Wi-Fi putus) tetapi USB debugging aktif? | Nyalakan keduanya, lalu matikan Wireless debugging dan Wi-Fi | Daemon mati setiap Wi-Fi putus; perlu alur sambung ulang yang lebih sering |

P0-8 ditambahkan karena [fork Shizuku bertarget SDK 37](https://github.com/thedjchi/Shizuku/issues/302)
memunculkan dialog "Choose a device to connect" setiap menyambung di Samsung Android 17.

**Hasil, 23 Desember 2026** (Galaxy Tab A11+ `SM-X230`, Android 17/SDK 37, One UI 9, game v2.5):

| ID | Hasil |
|---|---|
| P0-1 | **Lolos.** Folder aktif `LocalData/Patch/HD/oversea/v2/locale`, bisa dibaca `shell` |
| P0-2 | **Lolos.** Hash `en` dan `en_diff` sama persis dengan `original_sha256` di rilis `latest` |
| P0-5 | **Lolos.** `pidof` menemukan game saat terbuka dan kosong setelah ditutup |
| P0-3 | **Lolos.** File sementara + `rename` berhasil, teks Indonesia tampil di game, hash tetap utuh setelah peluncuran normal (20.29), dan updater terbukti bisa menimpa file milik `shell` (20.17) |
| P0-4 | **Lolos selama debugging aktif.** Proses `setsid` bertahan setelah sesi ADB ditutup dan kabel dicabut, lalu mati saat USB debugging dimatikan (detail di bawah) |
| P0-9 | **Lolos.** Dengan USB debugging aktif, proses dan `adbd` tetap sama saat Wireless debugging dimatikan maupun saat Wi-Fi diputus 67 detik |
| P0-6 | Belum |
| P0-7 | **Lolos** (24 Desember 2026). `shell` bisa menjalankan `libwwmguardd.so` dari `lib/arm64` milik APK |
| P0-8 | **Lolos** di Tab A11+ (24 Desember 2026). App bertarget SDK 36 menemukan ADB lokal saat pairing dan saat menyambung ulang; tidak ada dialog pilihan perangkat di layar yang direkam |

Update server hari itu ikut terekam: log updater menunjukkan `pkg_en` berubah, 272.058 file dicek, dan
125 diunduh ulang. Kedua file `en` ditulis ulang pukul 20.08, sedangkan bahasa lain tetap bertanggal
10 Desember. Isinya sama dengan file asli yang sudah dikenal, jadi rilis lama tetap bisa langsung dipasang lagi.

**Kenapa daemon mati saat debugging dimatikan (P0-4).** Proses yang dibuat lewat ADB berada di cgroup milik
`adbd`. Detak terakhir tercatat 20.41.19, dua detik sebelum `AdbService` menerima `setAdbEnabled(false)` pada
20.41.21. Dugaan kuat: `init` mematikan seluruh cgroup saat `adbd` berhenti, dan `setsid` tidak melindungi dari itu.
`shell` tidak punya izin tulis untuk pindah cgroup; Shizuku juga hanya melakukannya sebagai root. Dampaknya:

- Debugging harus tetap aktif selama patch dijaga. Ini wajib dijelaskan saat setup.
- **Setup wajib menyalakan USB debugging juga.** Dengan begitu `adbd` tidak berhenti saat Wireless debugging atau
  Wi-Fi mati (terbukti di P0-9). Kasus hanya Wireless debugging yang aktif belum diuji dan tidak didukung.
- Saat layar mati tanpa kabel, detak berhenti 108 detik lalu lanjut lagi, jadi daemon ikut tidur bersama
  perangkat. Jadwal harus tahan lompatan waktu dan langsung mengecek setelah bangun.

**Penimpaan bukan hanya saat update server.** Patch yang dipasang pukul 20.13 tertimpa pada 20.17, padahal
versi server sama. Log mencatat paket data game `hexi` dan `pvp` dihapus, lalu `local_patch_md5=0 (del)`, sehingga
updater mengecek ulang semua file dan mengunduh tepat 2 file: patch kita. Pada peluncuran 20.28 penanda itu
normal dan cek dilewati (`md5_finished`). Jadi guard harus tetap mengecek setelah setiap peluncuran game,
bukan hanya saat versi berubah, dan teks notifikasi tidak boleh selalu menyebut "update game".

**P0-2 paling menentukan.** Guard hanya memasang patch kalau hash aslinya cocok. Kalau file Android
berbeda dari PC, patch tidak akan pernah terpasang otomatis, dan repo perlu melacak binary Android
secara terpisah.

**Lanjut jika:** P0-1 sampai P0-3 terjawab dan P0-4 lolos minimal selama debugging tetap aktif.
**Syarat ini terpenuhi pada 23 Desember 2026** di satu perangkat (Tab A11+). P0-7 dan P0-8 diuji dengan APK pertama.

### Fase 1 — Pisahkan `guard-core`

Refactor tanpa perubahan perilaku PC. **Selesai jika:** semua test lama lulus, jumlah test tidak
berkurang, CI menguji kedua crate, dan installer Windows berfungsi seperti sebelumnya.

**Dikerjakan 23 Desember 2026** di branch `refactor/guard-core`. Semua 91 test lama ikut pindah dan
lulus; totalnya kini 125 (88 di `guard-core`, 37 di desktop). Yang berbeda dari rencana:

- Pemeriksa locale pindah ke build script `guard-core` (`crates/guard-core/build/`), karena build
  Android juga melewatinya. `app/build.rs` hanya menanam ikon.
- `Guard::new` menerima `impl Host`; versi PC memakai `DesktopHost`.
- CI mendapat job Linux (`core-linux`) untuk membuktikan `guard-core` tidak bergantung pada Windows
  dan menjalankan test `ctime`.

Belum dicek: job Linux tersebut dan installer Windows, keduanya baru berjalan di CI.

### Fase 2 — `guardd`

Daemon lengkap, dinyalakan manual lewat `adb shell`. **Selesai jika:** file asli yang dikembalikan
manual terpasang ulang sendiri setelah game ditutup, dan daemon bertahan semalaman di satu HP.

**Status 23 Desember 2026:** kode dan unit test selesai di branch `feat/guardd`, dan binary Android bisa
dibangun dengan `sh tools/build_guardd.sh`. Hasil uji di Tab A11+ (Android 17, dinyalakan lewat ADB):

- File asli yang dikembalikan manual terpasang ulang sendiri dalam 14 detik saat game tertutup.
- Saat game terbuka tidak ada yang ditulis. Setelah `close_game_and_install`, kedua file terpasang.
- `restore`, pergantian daemon oleh start baru, dan penolakan kunci yang salah berjalan benar.
- Memori daemon sekitar 3,6 MB.
- **Temuan:** Android menjalankan proses latar bernama persis `com.netease.yysls` untuk pekerjaan
  terjadwal, juga sesaat setelah game ditutup paksa. Proses seperti itu dianggap "game tertutup" hanya
  kalau puncak memorinya di bawah 200 MB (terukur 129 MB; game 380 MB) **dan** `dumpsys activity
  activities` memastikan game tidak punya activity. Selain itu tetap dianggap berjalan.
- **Bertahan semalaman (24 Desember 2026):** proses yang sama hidup 9 jam 40 menit dengan CPU sekitar
  0,2%, dan setelahnya masih memasang ulang file asli dalam 18 detik. Tablet tersambung ke USB saat
  diperiksa dan baterainya tetap 80%, jadi bertahan dengan baterai saja (Doze penuh) belum terbukti.
- Build setelah review PR 53 diuji ulang di tablet yang sama dengan hasil sama (pasang ulang 28 detik).
- Belum diuji: semalaman tanpa USB, dan `reexec` di perangkat (butuh app terpasang; di CI Linux sudah
  ada test-nya).

Menguji tanpa app, dari folder `app/` di Git Bash (`export MSYS_NO_PATHCONV=1` dulu):

```bash
sh ../tools/build_guardd.sh --release
adb push target/aarch64-linux-android/release/wwm-guardd /data/local/tmp/wwm-guardd
adb shell chmod 700 /data/local/tmp/wwm-guardd
# 1. kunci app: dicetak kunci publiknya, kunci privatnya disimpan di app.key
PUB=$(cargo run -q -p wwm-guardd --example ctl -- key app.key)
# 2. nyalakan; jawabannya berisi "port" dan "daemon_pub"
echo "{\"app_pub\":\"$PUB\",\"lang\":\"id\"}" | adb shell -T '/data/local/tmp/wwm-guardd start --standalone'
# 3. kirim perintah: <kunci> <daemon_pub> <port lokal> <port daemon> <perintah> [detik mendengarkan]
adb forward tcp:47999 tcp:<port>
cargo run -q -p wwm-guardd --example ctl -- app.key <daemon_pub> 47999 <port> '{"id":1,"cmd":"subscribe"}' 60
```

`app.key` hanya untuk uji; jangan di-commit.

### Fase 3 — Pairing dan bootstrap

Kerangka package dan Koin, lalu app minimal: pairing, menyalakan daemon, menampilkan status. **Selesai jika:** berhasil tanpa PC di
minimal tiga merek HP. Kalau gagal di sebagian besar merek, berhenti dan evaluasi ulang di sini.

**Status 24 Desember 2026:** app minimal ada di `android/` (branch `feat/android-app`) dan terpasang di Tab A11+,
dengan 18 unit test. **Alur lengkap berhasil di Tab A11+ (Android 17)**, baru satu dari tiga merek:

| Uji | Hasil |
|---|---|
| Pairing dengan kode lewat notifikasi | Berhasil; daemon menyala sekitar 1 detik kemudian dan menggantikan daemon uji lama |
| File asli dikembalikan | Dipasang ulang dalam 27 detik |
| App diperbarui (`adb install -r`) | Daemon tetap hidup |
| App dihentikan paksa | Daemon tetap hidup; app tersambung lagi saat dibuka |
| Daemon dimatikan | App menampilkan "tidak aktif"; tombol Sambungkan menyalakannya lagi dalam kurang dari 1 detik |

Belum diuji: merek lain, setelah restart HP, dan pesan saat Wireless debugging mati. Kabel USB terpasang selama uji.

Catatan:

- `libadb-android` 3.1.1 bisa menunggu selamanya saat membaca stream sampai habis, jadi app hanya membaca
  satu baris jawaban daemon dan membatasi waktunya. Bukti bahwa daemon berdiri sendiri adalah handshake IPC.
- Sertifikat ADB dibuat dengan `bcprov`, yang memang dibawa `libadb-android`; tidak perlu library sertifikat lain.
- `app/crates/guardd/testdata/contract.json` dibaca test Rust dan Kotlin, supaya protokolnya tidak menyimpang.
- Compose BOM ditahan di 2026.09.00, karena versi lebih baru meminta `compileSdk` 37.1.

Build: `cd android && ./gradlew assembleDebug testDebugUnitTest`, dengan `JAVA_HOME` (JDK 21), `ANDROID_HOME`, dan NDK
seperti di `tools/build_guardd.sh`. Daemon ikut dibangun oleh task `buildGuardd`.

### Fase 4 — App lengkap

Package `theme` lengkap dan semua layar, `InstallCheckWorker`, notifikasi, mode setelah reboot, serta update
daemon lewat `Reexec`. **Selesai jika:**
semua skenario wajib lulus.

**Status 24 Desember 2026:** semua kode sudah ditulis dan terpasang di Tab A11+ (app dan daemon 0.2.1), dengan
43 unit test Kotlin dan 191 test Rust yang lulus. **Belum selesai**: reboot dan beberapa skenario lain belum diuji.

| Skenario | Hasil |
|---|---|
| Update app | Lulus. Daemon 0.1.0 pindah ke 0.2.0 lewat `Reexec` beberapa detik setelah pemasangan, dengan PID yang sama dan tanpa ADB |
| File asli dikembalikan, game tertutup, app mati, layar mati | Lulus. Dipasang ulang dan diberitahukan dalam sekitar 15 detik |
| Game terbuka saat file dikembalikan | Lulus. Muncul "Tutup game untuk memasang patch"; setelah game ditutup, dipasang dalam 5 detik dan notifikasi yang sama menjadi "Buka game". Tombol "Tutup game dan pasang" juga dicoba, lengkap dengan konfirmasinya. Heads-up tidak dipastikan muncul: Mode Game Samsung menyalakan Jangan ganggu |
| Worker saat daemon mati | Lulus lewat worker sekali jalan. Notifikasi "Patch Guard tidak aktif" muncul, lalu hilang setelah app menyalakan daemon. Jadwal 15 menit belum diamati |
| App ditutup dari recents | Lulus. Daemon tetap hidup, dan file yang dikembalikan dipasang ulang serta diberitahukan dalam sekitar 12 detik |
| Pairing dari awal | Lulus oleh pemilik repo, setelah app kembali ke layar Setup. Pasang pertama setelah uninstall belum |
| Layar mati sekitar 25 menit | **Gagal di 0.2.0**, lihat catatan soal koneksi mati. Sudah diperbaiki di 0.2.1, tetapi belum diuji ulang dengan layar mati lama |
| Tampilan: Beranda, Riwayat, Pengaturan, detail kejadian, panduan pairing | Baik. Yang dicoba: tema gelap, font 200%, tablet mendatar dan tegak, serta lebar HP; tidak semua kombinasi di semua layar |
| Reboot dengan sambungan otomatis, 24 Desember 2026 | Lulus pada percobaan kedua. Daemon menyala sendiri sekitar 2 menit setelah tablet hidup, walaupun app sempat dimatikan sistem; Wireless debugging hanya aktif 1,5 detik. Percobaan pertama gagal, lihat catatan soal reboot |
| Reboot tanpa sambungan otomatis (harus dibuka manual) | Belum |
| Wi-Fi berganti, layar mati semalaman, uninstall | Belum |
| Update game sungguhan | Belum; menunggu NetEase |

Catatan:

- Koin hanya memberi `WorkerParameters` ke worker; `Context` diambil dari `androidContext()`. `verify()` milik
  Koin tidak menangkap kesalahan ini.
- **Koneksi HTTP tidak dipakai ulang lagi** (`guard-core/src/remote.rs`, jadi desktop ikut). Koneksi yang mati selama
  layar mati membuat daemon menunggu lebih dari 4 menit tanpa menjaga file, karena batas waktu baca `ureq`
  tidak berlaku untuk koneksi dari pool.
- **Pengecekan setelah reboot memakai `JobService` sendiri** (`BootCheckService`), bukan WorkManager. WorkManager
  menjalankan pekerjaan tertunda di dalam proses app sebelum job Android menahan proses itu; Samsung
  membekukannya 0,3 detik kemudian, lalu mematikannya.
- **Wi-Fi harus ditandai "Selalu izinkan di jaringan ini"** supaya sambungan otomatis jalan. Tanpa itu Android
  menampilkan dialog setiap kali app menyalakan Wireless debugging. App menunggu jawaban 90 detik, lalu
  memberi tahu apa yang harus dicentang dan tidak memunculkan dialog lagi di latar belakang.
- Panduan memakai nama menu Android berbahasa Indonesia, dengan nama Inggrisnya di teks penjelasan.
- Android menghapus notifikasi app setiap kali app diperbarui, jadi setelah update "tidak aktif" boleh muncul lagi.
- Ikon digambar sendiri dan font memakai font sistem. Selawik dan Fluent UI System Icons belum diunduh.
- Pilihan bahasa di dalam app hanya ada di Android 13+; versi lebih lama mengikuti bahasa sistem.
- Menghapus pairing menutup app, karena `libadb-android` menyimpan kunci lama selama prosesnya hidup.

### Fase 5 — Rilis

CI, tanda tangan APK, beta terbatas, README, halaman vault, serta `CLAUDE.md` dan `AGENTS.md`
bersamaan. **Selesai jika:** beta melewati minimal satu update game sungguhan.

Keputusan 2026-12-24: tidak lewat Google Play; APK berlabel **beta** di rilis `latest` bersama app Windows.
Registrasi developer Google ditunda sampai aturan globalnya mulai (2027). Build Android yang gagal tidak menahan
rilis patch. Belum teruji: semalaman tanpa USB, dan HP merek selain Samsung.

Update game sungguhan (12,41 GB, v3.9 ke v4.01) diuji 2026-12-24 di emulator MuMu (Android 15): daemon pindah
sendiri ke folder `v2/locale`, dan patch yang ditimpa game terpasang lagi setelah game ditutup. Temuannya:

- **File yang dipasang harus bisa dibaca game** (`copy_atomic`, mode 0666). Daemon berjalan dengan umask 077;
  di tablet Samsung mode itu tidak terlihat, di emulator filenya benar-benar hanya milik `shell`.
- **Riwayat rotasi layar di `dumpsys activity activities` menyebut layar game yang sudah ditutup** (`source=…`),
  jadi baris itu dilewati saat memeriksa apakah game terbuka.
- Di emulator, proses latar belakang game memakai 320 MB, di atas batas 200 MB, jadi tetap dianggap terbuka.
  Patch menunggu sampai proses itu hilang atau pengguna memilih "Tutup game dan pasang".
- MuMu melarang app bangun sendiri. Setelah app diperbarui, daemon baru berganti saat app dibuka.
  Setelah reboot pun daemon menyala lagi saat app dibuka, tanpa pairing ulang.

Fase 1 bisa berjalan tanpa menunggu Fase 0, tetapi manfaatnya kecil kalau Fase 0 gagal.

## 13. Risiko

| Risiko | Peluang | Dampak | Penanganan |
|---|---|---|---|
| Daemon dimatikan OEM | Sedang | Pasang ulang berhenti | `InstallCheckWorker`, panduan per merek, uji di Fase 2 |
| Hash asli Android berbeda | Rendah; sama di v2.5 | Tidak bisa memasang | Cek ulang tiap game update |
| Pengguna mematikan debugging | Sedang | Daemon mati | Notifikasi "Patch Guard nonaktif" dengan alasannya; `InstallCheckWorker` mendeteksi daemon mati |
| Google membatasi ADB lokal | Rendah–sedang | App tidak bisa menyala | `AdbTransport` bisa diganti; pasang manual tetap ada di README |
| Setup terlalu rumit | Sedang | Pengguna berhenti di tengah | Panduan bergambar, balasan notifikasi, video |
| Bug di `libadb-android` | Rendah–sedang | Pairing gagal | Pin versi, ganti ke kode Shizuku |
| Game menindak file yang diubah | Belum diketahui | Akun pengguna | Jelaskan saat setup, jangan menjanjikan aman |

## 14. Keputusan

### Sudah diputuskan (2026-12-23)

| Hal | Keputusan |
|---|---|
| Struktur Kotlin | Monolith satu modul; clean architecture dan `theme` berupa package |
| Autentikasi IPC | Tanda tangan dengan kunci yang dibuat di tiap perangkat, bukan kunci tanam |
| Navigasi | Jetpack Navigation 3 |
| Panduan pairing | Animasi interaktif di dalam app |
| File ditimpa | Pengguna diberi tahu setiap kali, dengan penjelasan kalau game perlu ditutup |
| Versi Android | Minimum Android 11 untuk versi pertama; Android 7–10 menyusul di app 0.5.0 tanpa ADB |
| Perangkat uji | Samsung Galaxy Tab A11+, Android 17 |

### Masih dibutuhkan dari pemilik repo

1. **Registrasi developer Google:** daftar distribusi penuh ($25, identitas pemilik terverifikasi) atau
   biarkan pengguna memakai advanced flow? Ditunda sampai 2027 (lihat Fase 5).
2. **Penguji tambahan** dengan HP Xiaomi, Oppo/Realme, dan Android 11–13. Dibutuhkan sebelum Fase 3 selesai,
   karena syaratnya berhasil di minimal tiga merek.
