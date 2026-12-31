# Plan perbaikan hasil review (commit `c0e7e98`)

Status: **PR A (#64), B (#65), C (#67), I (#73), G (#75), D (#77), F (#79), dan H (#80) sudah merge; T8 (PR E) ditutup setelah diukur (#78); J di branch `refactor/worker-run`.** Sumber: dokumen "Hand-off Review" (T1–T13).
Nomor baris mengacu ke `c0e7e98`.

## Hasil verifikasi

| ID | Ada di kode? | Cara cek |
|---|---|---|
| T1, T2 | Ya | Baca `guard.rs` dan `store.rs` (reproduksi reviewer tidak saya jalankan ulang) |
| T3 | Ya | `AdbServiceFinder.kt:38` menutup flow, dua pemanggil memakai `.first()` |
| T4, T5, T6 | Ya | Baca workflow, `action.yml`, `dependabot.yml`, `requirements.txt` |
| T6 (audit) | Ya | `cargo audit` di `app/`: 7 unmaintained, plus 4 versi yanked (`serde`, `serde_core`, `serde_derive`, `pin-project-lite`) yang tidak disebut review |
| T7, T8, T9 | Ya | Baca `build.gradle.kts`, `system.rs`, `game.rs`, `SettingsViewModel.kt` |
| T10 | Ya | 503 hunk fmt, 2 warning `collapsible_if` di `guard-core`/`guardd` (crate app belum di-clippy) |
| T11, T12 | Ya | Tidak ada `androidTest`, tidak ada `SECURITY.md` |
| T13 | Ya | `Worker::run` mulai `engine.rs:354` |

### Yang terlewat di review

1. **Versi harus dinaikkan untuk T1/T2, bukan hanya T3.** `guard-core` ikut ter-compile ke app
   desktop dan `guardd`. Tanpa versi baru, self-update desktop tidak jalan dan daemon lama tidak
   diganti. Naikkan `app/Cargo.toml` (0.7.5), `guardd` (0.5.0), `versionCode`/`versionName`
   (7 / 0.6.0-beta), beserta `Cargo.lock`.
2. **`maybe_update` menelan error.** Semua kegagalan dilaporkan `Patched`. Untuk file yang
   berubah saat download, statusnya harus `Busy`.
3. **`Status::Busy` dari `install()` menjadi `Stage::Waiting`** ("menunggu game ditutup"), dan
   baris itu tidak dibersihkan engine. File yang berubah harus memakai `Stage::Failed`.
4. **`rust/rust-toolchain.toml` tidak terpakai saat CI build dari root** (`--manifest-path`),
   karena rustup mencari file itu dari direktori kerja. Pin harus di root.
5. **`verification-metadata.xml` hanya mem-pin `com.github.*` (2 komponen).** Scanner yang
   membacanya tidak akan melihat Conscrypt atau BouncyCastle.

## Urutan

A → B → C → I → G → D → E → F → H → J. Satu branch dan satu PR per huruf.
Merge ke `main` yang menyentuh `app/**` atau `android/**` langsung merilis ke user.

---

## PR A — T1 + T2 (P0)

Test ditulis dulu dan harus gagal sebelum perbaikan.

### T1: jangan timpa file yang berubah

- `guard.rs` `install()` (542), setelah cek `replaceable` dan sebelum `Stage::Installing`:
  `sha256_file(path)` tanpa cache. Beda dari `cur_sha` atau gagal dibaca → `forget_hash(path)`,
  kembalikan `Status::Busy`, tidak menulis apa pun. `install()` satu-satunya pemanggil
  `install_now`, jadi download, reinstall dari cache, dan force install ikut terlindungi.
- `maybe_update` (431): untuk kasus ini kembalikan `Busy`. Kegagalan lain tetap `Patched`
  (file masih patch kita).
- Komentari celah kecil antara hash ulang dan `rename`.
- Engine sudah mengulang `Busy` lewat `RETRY`; tidak perlu mekanisme baru.
- Test: `Fake::during` (tulis ulang file game saat download) untuk tiga jalur: original,
  patch lama (`maybe_update`), force install.

### T2: jangan pulihkan backup rusak

- `install_now` (571): jika backup belum ada **atau hash-nya salah**, salin, `sync_all()`,
  lalu cocokkan dengan `cur_sha`. Tidak cocok → hapus backup, batalkan install. `fsync` hanya
  untuk backup.
- `uninstall` (226), urutannya:
  1. hash backup,
  2. cek apakah file game memang patch kita (jika bukan, `continue` tanpa error),
  3. backup rusak → error, file game tidak disentuh.

  Hash backup lebih dulu supaya jarak antara cek file game dan penulisan tetap pendek.
- Bedakan **permanen** (hash tidak cocok, atau file backup hilang) dari **sementara** (file
  dipakai game, backup gagal dibaca). `remove_dir` melepas folder jika tidak ada error
  sementara, dan mengembalikan `(events, errors, removed)`. `engine.rs:457` memakai `removed`,
  bukan `errors.is_empty()`. Itu satu-satunya pemanggil.
- Teks baru `guard.backup_damaged` (suruh repair lewat launcher) dan `guard.file_changed` di
  `app/locales/id.json` **dan** `en.json`.
- Test: backup dikosongkan lalu `uninstall`; `remove_dir` tetap melepas folder; game kembali
  original → backup dibuat ulang; test restore lama tetap lulus.

Batas: backup rusak hanya bisa dibuat ulang saat file game masih original.

Terakhir: naikkan versi (lihat temuan 1).

## PR B — T3 (crash NSD)

- `AdbDaemonLauncher.kt:32` dan `AndroidWirelessDebugging.kt:34`:
  `filterNotNull().firstOrNull()` di dalam `withTimeoutOrNull` yang sudah ada.
- Test di `AdbTest.kt`: `launcher(flowOf(null))` → `WirelessDebuggingOff`. Pemanggil kedua butuh
  `Context`, jadi cukup dicek dengan grep bahwa `.first()` tidak tersisa di flow port.
- `PairingService.kt:69` hanya `collect`, tidak crash pada flow yang selesai.
- Naikkan `versionCode`/`versionName`.

## PR C — T4 + T5 + T6 (supply chain)

### T4

- `--locked` di: `release-patch.yml:155`, `app-ci.yml:74`, `before-packaging-command`
  (`app/Cargo.toml:63`), `build.gradle.kts:68` (argumen ke `build_guardd.sh`).
- Satu `rust-toolchain.toml` di root (`channel = "1.99.1"`, rustfmt + clippy), hapus yang di
  `rust/`. Samakan `toolchain:` di `android-ci.yml`, `app-ci.yml`, `release-patch.yml`, perbarui
  cache key di `action.yml`, dan tambahkan file ini ke path filter workflow.
- Mesin lokal perlu `rustup target add aarch64-linux-android` untuk versi itu.

### T5

- `action.yml`: input `allow_fallback` (default `true`). Jika `false` dan Rust tidak tersedia,
  gagal. `release-patch.yml` dan `release-patch-cn.yml` mengisi `false`. Pilihan `python`
  eksplisit tetap jalan. Script Python tidak dihapus.
- `requirements.txt`: `zstandard==<versi>` dengan `--hash` untuk Windows dan Linux. Pastikan
  `dependency-audit.yml` (cek libzstd ≥ 1.6.0) masih lulus.

### T6

- `dependabot.yml`: tambah cargo (`/app`, `/rust`), gradle (`/android`), pip (`/`), grup
  bulanan. Ignore `gpui-pre*` dan `libadb`. PR Gradle untuk library JitPack butuh hash baru.
- Scan Gradle: `gradle/actions/dependency-submission` (pin SHA) + Dependabot alerts
  (diaktifkan owner).
- `cargo update` untuk 4 versi yanked, commit terpisah.
- `chrono` hanya dipakai di `app/src/pages/mod.rs`. Saran: biarkan dulu, karena peringatannya
  bukan vulnerability.

## PR I — T12 `SECURITY.md`

Versi yang didukung, cara verifikasi installer/APK (minisign, sertifikat `ANDROID_CERT`),
ringkasan threat model. Pelaporan lewat GitHub private vulnerability reporting (diaktifkan
owner); tanpa email pribadi.

## PR G — T10 fmt + clippy (setelah A dan B merge, supaya tidak konflik)

- Butuh keputusan owner soal gaya. Saran: `app/rustfmt.toml` berisi `max_width = 100` dan
  `use_small_heuristics = "Max"`, hasil cek turun dari 503 ke 178 hunk.
- Commit format terpisah, lalu perbaiki warning clippy, lalu tambahkan
  `cargo fmt --check` dan `clippy -D warnings` ke `app-ci`.

## PR D — T7 R8

- `buildTypes.release` dengan `isMinifyEnabled` + `isShrinkResources`, `proguard-rules.pro`
  (mulai dengan keep utuh untuk libadb, Conscrypt, BouncyCastle).
- CI: `assembleRelease`; cek `libwwmguardd.so` ada di APK; catat ukuran sebelum/sesudah.
- **Perlu HP asli (owner):** pairing, TLS, start daemon, WorkManager. Jangan merge sebelum ini.
- Hasil: APK 13.686.748 → 5.953.440 byte. Tanpa keep BouncyCastle 3.811.746 byte (belum dipakai,
  coba setelah uji HP). Smoke test di emulator Android 10 (build x86_64 sementara): app, setup, semua
  layar, dan WorkManager jalan.
- Uji di tablet (SM-X230, Android 17, 2026-12-31), APK R8 menimpa 0.6.0-beta: sambung dengan kunci
  lama, pemeriksaan manual, sambung ulang setelah app ditutup paksa, hapus pairing, pairing dari nol,
  dan start daemon berhasil. Belum diuji: restart perangkat, sambung otomatis, pemasangan ulang
  patch setelah game menimpa file.

## PR E — T8 scan `/proc`

**Ditutup tanpa perubahan kode (2026-12-31).** Diukur di tablet (SM-X230, Android 17, 8 core,
±940 proses), tiap angka 3 menit:

| Keadaan | CPU daemon | Dari satu core |
|---|---|---|
| Game tertutup | 0,39 detik | 0,22% |
| Game jalan (cek tiap 5 detik) | 2,56 detik | 1,4% |

Membaca `cmdline` sampai ketemu game (347 file) ±57 ms, jadi cache PID hanya menghemat sekitar
1% dari satu core, sementara game sendiri memakai ±95%. Buka lagi kalau ada keluhan baterai.
Rencana semula, kalau dibutuhkan:

- **Ukur dulu** CPU time daemon saat game jalan (perlu HP). Kalau kecil, task ditutup.
- `game::state` menerima PID terakhir: cek `/proc/<pid>/cmdline` dulu, scan penuh jika hilang
  atau namanya beda. `Closed` hanya boleh dari scan penuh. Logika proses kecil dan `Unknown`
  tetap.
- Test: PID hilang, PID dipakai proses lain.

## PR F — T9 cabut izin

- `stopAutoConnect` (`SettingsViewModel.kt:82`): simpan preferensi dulu, lalu
  `pm revoke` lewat ADB jika tersedia. Jika tidak, tampilkan bahwa izin masih aktif dan cara
  mencabutnya.
- Perlu HP: apakah `pm revoke` mematikan proses app.

## PR H — T11 instrumented test

`androidTest` untuk `AdbIdentityStore` dan `KeystoreAppKey` dulu, lalu service dan alur boot.
Butuh job emulator di CI.

- Hasil: 10 test (`AdbIdentityStore`, `KeystoreAppKey`, job boot, manifest receiver), CI pakai managed device
  Android 11. Test menemukan bug: kunci ADB yang tersimpan tidak bisa dibaca ulang di Android 11/12
  (`ClassCastException`, app crash setelah prosesnya mulai lagi). Diperbaiki di 0.6.6-beta.
- Belum dicakup: `PairingService`, `GuardService`, `BootReceiver.onReceive`, semua yang butuh daemon.

## PR J — T13 pecah `Worker::run` (setelah A)

Ekstrak per tahap (kumpulkan batch, restore/lepas folder, cek, publikasi). Tanpa perubahan
perilaku. Urutan lock tetap config lalu snapshot.

- Hasil: `run` tinggal loop; tahapnya `next_batch`, `begin_pass`, `release`, `publish`, plus setup
  `report_progress` dan `watcher`. Tanpa perubahan versi.

---

## Keputusan owner (tidak dikerjakan tanpa persetujuan)

- File game di repo (risiko takedown) dan penulisan ulang history Git.
- Required reviewer di environment `release` dan branch protection `main`.
- Authenticode untuk installer Windows.
- Kapan Python dipensiunkan.
- Gaya rustfmt (PR G), Dependabot alerts (PR C), private vulnerability reporting (PR I).

## Verifikasi per PR

```bash
cd app && cargo test --locked -p wwm-guard-core -p wwm-guardd -p wwm-patch-guard --lib
cd android && ./gradlew testDebugUnitTest lintDebug assembleRelease
cd rust && cargo fmt --all --check && cargo clippy --all-targets --locked -- -D warnings && cargo test --locked
```

Test khusus Unix di `guardd` hanya jalan di Linux (CI). Tiap PR melaporkan: task, test yang
gagal lalu lulus, perintah yang dijalankan, hal yang tidak bisa diuji, risiko tersisa.
