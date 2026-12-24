# Patch Guard — `app/`

**WWM Patch Guard** is the Windows tray app players run to keep the Indonesian patch
installed. NetEase's patcher puts the original `translate_words_map_*` files back after a
game update (see "Deployment gotcha" in `CLAUDE.md`), and Patch Guard reinstalls the patch on
its own. It needs no codec: it compares sha256 hashes against the release `manifest.json` and
copies files.

Related: [[Format-Spec]] (the files it copies), [[Current-Status]] (translation progress the
releases carry). Developer quick start: `docs/Developer-Guide.md` §"WWM Patch Guard".

## Which folders it guards

| Client | Folder guarded | Why |
| --- | --- | --- |
| Official launcher (global, `wwm_lite`) | `LocalData\Patch\HD\oversea\v2\locale` (game v2.5+), `LocalData\Patch\HD\oversea\locale` before | The patch holds here between updates; every server update restores the originals (whole `pkg_en` re-hashed). |
| Steam | `Package\HD\oversea\locale` **only** (or `Package\HD\oversea\v2\locale` if that is where the files are) | Steam's in-game patcher re-downloads the `LocalData\Patch` overlay on every launch. `Package\…` is only replaced by a Steam depot update. |
| China client (frozen) | `LocalData\Patch\HD\v2\locale` | Only while its originals still match the frozen `cn-latest` release. |

`core/locations.rs` finds installs: Steam via registry `SteamPath` → `libraryfolders.vdf` →
`appmanifest_3564740.acf`; the NetEase launchers via their uninstall registry entries.

### The folder move in game v2.5 (Patch Guard 0.7.2)

Game v2.5 (2026-12-10) moved the launcher's locale files from `oversea\locale` to
`oversea\v2\locale`. File names did not change, and the old folder still exists (only
`patch_version.json` is left in it), so 0.7.1 reports both files as missing. Since 0.7.2:

- `locations::moves` compares the saved folders with the disk. A global folder that holds **no**
  locale file, while its `v2\locale` counterpart holds one, is replaced by that one. While the old
  folder still has a file nothing moves. A target that is already guarded is not added twice.
- It runs on **every guard pass** (so at most one 30 s poll after a game update), not only at
  start. `Worker::follow` then updates the config in memory, the persist thread writes it, the
  window shows the new path at once and the new folder is watched.
- The old folder's backups, installed builds and hashes are **forgotten without restoring them**
  (`Guard::forget_dir`). This happens before an uninstall or "Berhenti menjaga" of the same pass:
  those put a missing file back when its folder still exists, which would leave stale files there.
- "Berhenti menjaga" queued for the old folder applies to the new one; a queued force install
  does not (the user confirmed it for another file).
- **Steam:** the `LocalData` overlay is never guarded, old or v2. `Package\HD\oversea\v2\locale` is
  a guess (Steam was not checked on v2.5 when 0.7.2 was written) and only used when it holds the
  files.

Rules (`crates/guard-core/src/guard.rs`, unit-tested):

- The file is the original the release was built from → reinstall the cached patched build.
- The file is a **new** original (real game update) → wait for a release built for exactly that
  file. Never install an outdated patch over a newer game.
- The file matches no known original → leave it alone; installing anyway is a user-confirmed
  "force install".
- Backups of replaced originals live outside the game folder (the patcher deletes unknown files
  there, Android even deleted `.ori` backups).

## Architecture (GPUI, since v0.4)

```text
app/src/
  main.rs        update helper first (--apply-update), then app::run()
  app.rs         single instance → pending update? → engine → GPUI window + command loop (Cmd)
  state.rs       window state + actions (AppState)
  core/          no UI code
    engine.rs    guard thread (watch + 30 s poll) and app-update thread (every 6 h)
    update.rs    self-update: version compare, download, helper
    locations.rs installed-game discovery
  shell/         tray (tray-icon), single instance (named mutex + event), autostart, system
  fluent/        WinUI 3 look-alike controls (Button, Toggle, Radio, status label, card rows, info bar)
  pages/         Home, Settings, History
app/crates/guard-core/   no UI, no OS integration; shared with the Android version
  build/         build script: checks locales/*.json against the code of every crate
  src/
    guard.rs     install/restore rules
    host.rs      trait Host: can this file be replaced now? (DesktopHost = opened for DELETE)
    remote.rs    release downloads: signed manifest.json, zip, small assets
    signature.rs minisign check, trusted KEYS
    store.rs     the data folder, %LOCALAPPDATA%\com.oratakashi.wwm on Windows (config, history,
                 state, hashes, caches)
    model.rs     profiles, clients and their locale folders, manifest, events
    i18n.rs      UI language, t! / tf!
app/crates/guardd/       the Android daemon; design and protocol:
                 docs/Patch-Guard-Android-Plan.md §5-7; build: sh tools/build_guardd.sh
```

### Android: two ways to run the daemon (app 0.6.0+)

| | Android 11 and newer | Android 7–10 |
| --- | --- | --- |
| Daemon runs as | `shell`, started over ADB (`guardd start`) | the app itself (`guardd start --in-app <folder>`) |
| Opens `Android/data` through | the `shell` user | the storage permission (`requestLegacyExternalStorage`) |
| Setup | pairing with Wireless debugging | storage; usage access and no battery saving recommended |
| Kept alive by | nothing, it is detached from the app | `GuardService` (foreground service); it dies with the app |
| Game open? | the daemon looks itself | the app tells it (`set_game`, repeated every 15 s, forgotten after 30 s) |
| "Close the game and install" | the daemon force-stops the game | `killBackgroundProcesses`, then `set_game closed` |

- Up to Android 10 the game counts as open while on screen and for 2 minutes after. Without usage access it is
  unknown, and nothing is installed until the user asks for it.
- Since 0.6.0 both setups are an onboarding with one step per page (`presentation/setup/Onboarding.kt`, pages in
  `SetupPage.kt`): `docs/Patch-Guard-Android-Onboarding-Plan.md`.
- The choice is `AndroidAppInfo.DAEMON_IN_APP` (`SDK_INT <= 29`), used in `di/Modules.kt`.
- Test results and limits: `docs/Patch-Guard-Android-Legacy-Plan.md`. Not tested on a real phone with Android 10 or
  older yet.

`app/src/lib.rs` re-exports the core modules, so desktop code still writes `crate::guard`,
`crate::store`… The feature `test-util` (dev-dependencies only) gives other crates' tests a
per-thread language and throwaway signing keys.

v0.3 and earlier were Tauri 2 + Leptos; `docs/Patch-Guard-GPUI-Plan.md` records the port. The data
folder name kept Tauri's identifier, so config and history carried over.

## Release assets

Built by `.github/workflows/release-patch.yml` on every push to `main` (rolling tag `latest`);
`release-patch-cn.yml` (manual only) builds `cn-latest`.

| Asset | Written by | Read by Patch Guard as |
| --- | --- | --- |
| `wwm-indonesian-patch.zip` | `wwm manifest --archive` | the patched files, flat, by name; trusted through its sha256 in the manifest |
| `manifest.json` (schema 2) | `wwm manifest` | original + patched sha256/size per file, zip sha256/size |
| `manifest.json.sig` | `sign` job | **required** from v0.5: a manifest without a valid signature is not read at all |
| `wwm-patch-guard-setup.exe` | `build-app` job (cargo-packager NSIS) | the installer, only rebuilt when `app/` changed or `build_app` is dispatched |
| `wwm-patch-guard-setup.exe.sig` | `sign` job | installer signature |
| `patch-guard-update.json` (+ `.sig`) | `sign` job | `{version, name, sha256, size, signature, notes, pub_date}` for the self-update |
| `wwm-patch-guard.apk` | `build-android` (`android-ci.yml`), signed in `sign` | the Android app (beta); only rebuilt when it changed or `build_android` is dispatched |
| `patch-guard-android.json` (+ `.sig`) | `sign` job | `{version_code, version}`: `guardd` reads it with the manifest, the app then offers the download |

Jobs (since v0.6.1): `changes` → `build-app` (Windows, optional), `build-android` (Ubuntu, optional,
a failure does not stop the release) and `build-patch` (Ubuntu) build
**without any secret** and upload unsigned artifacts → `sign` (environment `release`, no checkout,
no cache, pinned `cargo-packager@0.11.8`) signs them → `publish` (`contents: write`) uploads.

The "Remove stale release assets" step deletes everything else; when the app was not rebuilt,
the installer, its `.sig` and `patch-guard-update.json(.sig)` from the previous run are kept.

## Signing (minisign)

- Key pairs made with `cargo packager signer generate` (minisign format, base64-wrapped the
  cargo-packager/Tauri way). Since v0.6.1 the app trusts a **list** (`KEYS` in `guard-core`'s `signature.rs`,
  `include_str!`): `app/signing/patch-guard.pub` (**active**, CI signs with it) and
  `app/signing/patch-guard-backup.pub` (**backup**, generated 2026-11-24; its private key is only
  on the owner's PC in `~\.wwm-patch-guard\patch-guard-backup.key` and must be copied to offline
  storage — it is never put in GitHub until it is needed). Private keys never enter the repo.
- CI secrets: **`PATCH_GUARD_SIGN_KEY`** (the private key file's content) and
  **`PATCH_GUARD_SIGN_KEY_PASSWORD`** (optional: GitHub rejects empty secrets, so leave it unset for a
  key without a password). Keep them as secrets of the **environment `release`** (Settings →
  Environments → `release`: deployment branches = `main` only; a required reviewer is possible but
  would hold every translation release until approved), not as repository secrets. Only the
  `sign` job (and the CN workflow's single job) use that environment. They reach cargo-packager as
  `CARGO_PACKAGER_SIGN_PRIVATE_KEY` / `CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD` environment
  variables, never on the command line. A missing secret fails the run.
- Signed: `manifest.json` (global and CN), the installer, `patch-guard-update.json`.
  `make_manifest.py` / `wwm manifest` stay unsigned and unchanged, so the parity check is unaffected.
- **What a signature vouches for** (v0.6.1+): besides the bytes, the minisign *trusted comment*,
  which the global signature covers. cargo-packager writes `timestamp:<unix secs>\tfile:<name>`;
  `update::verify(data, sig, file)` requires `file` to be the asset it was fetched as
  (`manifest.json`, `patch-guard-update.json`, the installer's `name`), so one signed asset cannot
  be passed off as another, and returns the timestamp. **Anti-rollback**: the guard keeps the
  newest manifest timestamp per profile in `state.json` (`manifest_signed_at`) and refuses an
  older one ("manifest.json … lebih lama"), so an old signed release served again cannot roll the
  translation back. A newer timestamp is written to `state.json` **before** the manifest is used;
  if that write fails the manifest is refused for now and retried next pass (a disk that cannot
  take `state.json` cannot take an install either); the self-update was already monotonic (only a newer `version` installs).
  There is deliberately **no expiry date**: `cn-latest` is frozen and app releases can be months
  apart, so an expiring signature would break working installs; the player's clock is not used
  either (a wrong clock must not block the guard).
- `cn-latest` has **no `manifest.json.sig`** (last built 2026-10-21, before signing): v0.5+ cannot
  read it. Dispatch `release-patch-cn.yml` once if CN guarding should work again.
- **Rotation (planned)**: (1) every shipped build already trusts the backup key; (2) generate a new
  backup pair, put its `.pub` in `app/signing/` as the new backup and the old backup as active,
  drop the old active `.pub`; (3) replace the `release` environment's `PATCH_GUARD_SIGN_KEY` with
  the old backup's private key; (4) push `app/` (version bump) — that release is signed with a key
  every copy trusts, and the build it installs no longer trusts the retired key.
- **Revocation (key leaked)**: same steps, immediately. Removing a key from `KEYS` is the
  revocation; copies that have not updated yet still trust it until they install that release,
  so also delete the leaked secret and re-run the release at once. If *both* keys are lost, every
  installed copy must be reinstalled by hand from a build with new keys.
- Why it is required, not optional: the manifest's hashes decide what gets written into the game
  folder, and the installer runs on the player's PC. A signature ties both to the owner's key.

### APK signing key (Android)

- Keystore made 2026-12-24 with `keytool` (RSA 4096, PKCS12, alias `patch-guard`, valid until 2076). It is only on
  the owner's PC: `~\.wwm-patch-guard\android-release.p12` + `android-release.password`
  (`android-release.p12.base64` is the same keystore as text for the secret). **Copy both to offline
  storage**: without them no update can be installed over an existing app, every user has to
  uninstall and pair again.
- CI: secrets `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD` of the environment `release`, used
  only by the `sign` job. Without them the release goes out without a new APK (a warning in the run).
  The certificate's SHA-256 is pinned as `ANDROID_CERT` in `release-patch.yml`, so an APK signed with
  another key is never published.
- A debug build has another key: uninstall it before installing the released APK.
- Google's developer verification does not cover APKs downloaded directly yet; the global rollout is
  planned for 2027. Then: register ($25, identity check) or let users turn on Android's "advanced flow".

## Self-update (v0.5+)

VS Code style: download in the background, install when the user restarts.

1. The update thread (`engine.rs` `Updater`) checks 20 s after start, then every 6 h, when
   **Perbarui Patch Guard otomatis** is on (Settings, default on; `Config::auto_update_app`).
   **Periksa update** in Settings checks right away, even when it is off.
2. `update::check` reads `patch-guard-update.json` + `.sig` from `latest`, verifies the signature,
   compares `version` with `CARGO_PKG_VERSION` (`major.minor.patch`).
3. `Updates::fetch` downloads the installer (by name from the same release, capped at `size + 1`)
   to `<data>\updates\<version>\` and stores the signed `patch-guard-update.json` + `.sig` next
   to it, exactly as served. There is no `pending.json` any more (v0.6.1+): every reader
   (`Updates::pending`, the helper) re-verifies the folder each time — JSON signature, folder
   name = signed `version`, version newer than the running build, installer size, sha256 and
   installer signature, the installer read through a handle that denies writes and deletes.
   Any failure deletes `updates\`; nothing unverified is ever run. `version` and `name` must be
   plain file names (`[A-Za-z0-9.+_-]`, no `..`, the name ending in `.exe`). The download is
   written to `<data>\updates-staging\` and moved into `updates\` in one rename; scans, clean-ups
   and that rename hold `<data>\updates.lock` (opened without sharing, so it covers the app, its
   update thread and the helper), never the download itself.
4. The window shows an info bar **"Patch Guard vX siap dipasang — Restart sekarang"**, the tray
   menu gets **Restart untuk update ke vX**, and History logs it.
5. Installing (`update::apply`): copy the running exe to a fresh folder
   `<data>\updater\<pid>-<nanos>\wwm-patch-guard-updater.exe` (not `%TEMP%`: an exe there would
   load any DLL dropped next to it), start it detached with
   `--apply-update --wait-pid <pid> [--relaunch [--minimized]]`, then quit. **The helper takes no
   paths** (v0.6.1+; any other argument → exit 2, nothing done): it finds the data folder itself
   (`system::data_dir`), waits for the app to exit, verifies the pending update again (step 3)
   and keeps the installer locked while it runs it with `/S` (per-user NSIS install, no UAC),
   writes `<data>\update-result.json` (`{version, ok, code, at}`, v0.6+), deletes `updates\`,
   and — with `--relaunch` — starts **the installed exe only**: `InstallLocation` of
   `HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\WWM Patch Guard` +
   `wwm-patch-guard.exe` (`system::installed_exe`; a dev build that was never installed is not
   relaunched). So starting the exe with `--apply-update` by hand can only install a signed,
   newer Patch Guard. The copy is needed because the installer replaces the exe the app runs
   from. Leftover helper folders (and v0.6.0's `%TEMP%` copies) are deleted on the next normal
   start. `main` also calls `SetDefaultDllDirectories(LOAD_LIBRARY_SEARCH_DEFAULT_DIRS)` first.
6. When it installs:
   - **Restart sekarang** (window) or the tray item → install, then start again. Always.
   - Only with **Pasang update Patch Guard otomatis** on (Settings; `Config::auto_install_app`,
     v0.6.1+, **default off**, a config without the field = off):
     - **Keluar** from the tray with an update waiting → install, no restart.
     - Start with an update still waiting (e.g. the PC was shut down) → install first, then start
       the installed copy the same way (`--minimized` from autostart stays).
   - With it off, a downloaded update just waits for "Restart sekarang" (the info bar says so).
     Downloading in the background stays on by default (`auto_update_app`).
   - It first waits (up to 1 min) for a guard pass that may be writing game files.
7. If the installer fails, the helper still clears `updates\` and starts the old version, so it
   cannot loop. Since v0.6 the next start reads `update-result.json` (then deletes it), logs
   "Patch Guard diperbarui ke vX" or "Pembaruan … gagal (kode N)" in History, shows the failure
   in Settings, and the **automatic** check does not download that version again — only
   **Periksa update** retries it. (A helper from v0.5 writes no result file.)

## Download / install progress (v0.7)

Before v0.7 a press of **Periksa sekarang** looked like it did nothing while the release zip
downloaded and installed, and an app update just turned up when it was done. Now Home has an
**Aktivitas** card (like the update list of Windows Update): one row per profile being patched,
plus one for a Patch Guard download, each with a line of status text and no progress bar:
`Mengunduh 25%` → `Memverifikasi` → `Memasang` → `Selesai · 14:32`, or
`Menunggu game ditutup` / `Gagal: <reason>`. While a row is still running, the hero reads
**Sedang memperbarui patch**.

- Model: `model::{Task, TaskKind, Stage}` in `Snapshot::tasks`. `Stage::text()` phrases it in
  the current language (`task.*` keys).
- Bytes: `remote::copy_with_progress` (64 KiB chunks, still capped at `size + 1`) feeds
  `Remote::download` / `HttpRemote::download_to`. The percentage comes from the **signed**
  size (`archive.size`, `UpdateInfo.size`), never from `Content-Length`, and a stage is only
  reported when the whole percentage changes (≤ 101 window refreshes per download).
- Patch: `Guard::on_progress` gets `Downloading` (in `fetch_archive`), `Verifying` (extract +
  sha256), `Installing` (in `install`, after the locked-file check), and at the end of the pass
  one outcome per profile, where a failure beats a file still waiting, which beats done. A
  pass that only looks at files reports nothing, and a reinstall that is blocked by the game
  holding the file reports nothing either, so a running game does not add a row every few
  seconds (only a pass that downloaded something shows `Menunggu game ditutup`).
- Rows: a pass someone asked for (Check, a file change, a setting) drops the finished patch
  rows first; a waiting row stays. The 30 s poll leaves them alone.
- App update: `Updates::fetch` reports `Downloading` / `Verifying`. Once verified, the row goes
  away and the existing **siap dipasang** bar takes over (the install runs in the helper after
  the app quits, so the app never shows "Memasang" for itself). A failed download stays as
  `Gagal: …`. Settings shows the same stage under **Periksa update**.

## Background cost (v0.6.2)

The guard runs from login until "Keluar", so it must stay out of the game's way:

- **Locked game file → no copy.** Before installing, `guard::replaceable` opens the game file
  for delete access with full sharing; while the game or patcher holds it open that fails, and
  nothing is copied (v0.6.1 and earlier wrote a full 50–85 MB temp copy every 5 s and threw it
  away). The retry backs off 5 s → 10 s → … → 5 min (`Guard::locked_retry`) and resets once the
  file is free.
- **Hashes survive restarts**: `hashes.json` keeps sha256 + size + write time + creation time per
  path, so autostart does not re-read every file. Entries for files that are gone are dropped
  on save. After an install the file's cached hash is dropped, so the next look re-reads what
  is really on disk (recording the patched hash would pair it with metadata read after the
  rename, which another writer could have replaced; installs are rare, so one read is fine).
- **Autostart waits 30 s** (`FIRST_PASS_AT_LOGIN` in `app.rs`, only with `--minimized`).
- Both background threads start at `THREAD_MODE_BACKGROUND_BEGIN` (low CPU and disk I/O priority); a guard pass the user asked for ("Periksa sekarang", force install) switches the guard thread to normal priority for that pass (v0.7.1).
- **Quiet polls**: the 30 s poll no longer flashes "checking" or wakes the window first; the main
  thread only touches the tray menu when the update item changes and only reloads the window
  state when a window is open. Our own `.wwmpg-tmp` files do not trigger passes.
- The game-folder scan (`locations::discover`) never runs on the UI thread, and only after
  actions that change the guarded folders.

## Robustness (v0.6)

- A failed manifest fetch (offline, or the release mid-replacement) is cached for only 60 s
  (`ERROR_TTL` in `guard.rs`), not the 10 min / 6 h TTL of a good manifest. Since v0.6.2 the
  wait doubles with each failure in a row, up to 10 min (`ERROR_TTL_MAX`); a success or
  **Periksa sekarang** resets it.
- A signature mismatch between `manifest.json` and `.sig` is retried 3× with a 3 s pause
  (`remote.rs` `with_sig_retry`) before it is reported as "rilis mungkin sedang diperbarui".
- A cached patched build (`patched/<sha>`) is re-hashed before it is installed (`Guard::cached`,
  hash cached per size + mtime). A damaged copy is deleted and downloaded again, so it never
  turns the game file into "unknown".
- **Berhenti menjaga** (v0.6.3) asks first, then the guard thread restores that folder's
  originals and only then drops it from the config and forgets its `backups` / `installed` /
  hash entries (so `originals/<sha>` is pruned). If a file cannot be restored (the game holds
  it) the folder stays guarded and the History says why (`Guard::remove_dir`,
  `Msg::RemoveFolder`). A file missing from a folder that still exists is put back from its
  backup too (also on **Kembalikan file asli**); a game folder that is gone is just forgotten.
- Both restore actions replace a file only when it still is our patch (its sha256 is the build
  recorded in `installed`, or the cached build when the path has no record). Anything else, such
  as a newer original from a game update that is not patched yet, is left alone and is not an
  error (`Guard::uninstall`; 0.7.3). Before, the old original was put over it.
- A `config.json` that exists but does not parse is copied to `config.json.bad` before the
  defaults are used, and the window shows an error (v0.6.3) — also when the copy cannot be
  written, which the error then says. Every JSON file in the data
  folder is written through a temp file that is `sync_all`ed before the rename, so a power
  cut leaves the old or the new file, never an empty one.
- A leftover `.<name>.wwmpg-tmp` (the app quit or crashed mid-copy) is deleted at the start
  of each pass (v0.6.3).
- When the update helper cannot be started at launch or quit (with **Pasang otomatis** on),
  that version is marked failed in `update-failed.json`, so it is not retried at every start
  and not downloaded again; the verified installer stays offered, so **Restart sekarang**
  (or **Periksa update**) can still install it (v0.6.3).
- The single-instance mutex and show event carry the user's SID
  (`Local\com.oratakashi.wwm.instance.<SID>`), so another account's process in the same
  session cannot take the names first (v0.6.3). v0.6.2 and older use the names without SID.

## Language (v0.6)

The UI is **Indonesian by default**, English on request: Settings → **Bahasa / Language**
(`Config::language`, `"id"` / `"en"`; a config without it is Indonesian).

- **All UI text lives in `app/locales/id.json` and `app/locales/en.json`**: flat, namespaced
  keys sorted alphabetically (`common.*`, `home.*`, `settings.*`, `history.*`, `tray.*`,
  `notify.*`, `dialog.*`, `guard.*`, `remote.*`, `update.*`, `engine.*`, `log.*`, `date.month.NN`,
  `lang.name`). Placeholders are named: `"Versi {v} siap dipasang"`. Both files are embedded in
  the exe (`include_str!`), so players cannot break the app by editing them.
- Code names keys only: `t!("home.restart_now")` (`&'static str`) and
  `tf!("common.version", v = version)` (`String`, fills `{v}`). `guard-core`'s `i18n.rs` holds the
  tables and macros; a key missing in the current language falls back to Indonesian, then to
  the key itself.
- The build script of `guard-core` (`app/crates/guard-core/build/`) scans every crate and fails the build when the two files have different keys, a key's placeholders
  differ between languages, the code uses a key that does not exist, `t!` is used for a text with
  placeholders, or `tf!` passes other names than the text has. It warns about unused keys.
- **Adding a text:** add the key to both JSON files, use `t!`/`tf!` in the code, build.
- The language is process-wide (an atomic), set from the config in `Engine::start` before any
  thread runs.
- Switching (`AppState::set_language`) saves the config, relabels the tray
  (`Cmd::LanguageChanged` → `Tray::relabel`), refreshes the window and runs a guard pass so the
  status details are phrased again. That pass logs no "new" problems (`problem_lines`).
- History: `LogLine.msg` (`LogMsg`) stores what happened, so those lines follow the language;
  free-form lines (OS/network errors) and history from before v0.6 show their saved `text`.
  `Snapshot.app_update_note` is an `AppNote`, phrased when shown.
- The installer (NSIS, run silently) and the README are not translated.

Players on **v0.4.x or older** must install v0.5 by hand once: they cannot update themselves, and
from v0.5 releases carry signed manifests anyway.

## Build, test, release

```bash
cd app
# all crates: guard rules, signatures, texts (core) + Android daemon + engine, versions, pending/helper args
cargo test -p wwm-guard-core -p wwm-guardd -p wwm-patch-guard --lib
cargo run                             # debug build with a console
cargo packager --release --formats nsis
```

- On the owner's PC the release exe gets "Access is denied" (Kaspersky), so test with the debug
  build; the installer comes from CI.
- Local end-to-end test without a real release: generate a test key
  (`cargo packager signer generate --ci --path <tmp>\test.key`), serve
  `<srv>/latest/{patch-guard-update.json(.sig), wwm-patch-guard-setup.exe(.sig), manifest.json(.sig)}`
  with `python -m http.server`, and start the debug build with
  `WWM_PATCH_GUARD_BASE_URL=http://127.0.0.1:<port>`, `WWM_PATCH_GUARD_DATA_DIR=<tmp>\data` and
  `WWM_PATCH_GUARD_PUBKEY=<content of test.key.pub>`. Since v0.6.1 **all three overrides exist
  only in debug builds** (release builds ignore them, always use GitHub and refuse plain http,
  redirects included — `https_only`); the helper relaunches only an installed copy.
  Manifest hashes must be 64 lowercase hex digits and the zip name a plain name, and
  `state.json` entries with other hashes are dropped on load (they become file names).
  Checked on 2026-11-23: download and verification → `pending.json`; start with a pending update →
  helper → relaunch; a tampered installer or a JSON signed by another key is rejected and logged.
- Releasing a new version: bump `version` in `app/Cargo.toml`, push to `main` →
  `release-patch.yml` rebuilds the installer, signs it, and writes `patch-guard-update.json`.
  Check that the `latest` release has all assets from the table above. Installed copies pick
  it up within 6 h.
- Dependency advisories: `dependency-audit.yml` runs `cargo audit` on `app/Cargo.lock` and
  `rust/Cargo.lock` on every PR that touches them, on `main` and weekly (Monday). A RustSec
  vulnerability fails the job; fix it with `cargo update -p <crate> --precise <fixed>` when the
  parent's version requirement allows it (v0.6.4: `url` 2.5.9 under `gpui-pre`).

## Responsiveness while patching (v0.7.1)

"Not Responding" during a patch was never the patch itself (it runs on the `guard` thread): the
UI thread blocked on a mutex the guard thread held across a slow disk write. Rules since v0.7.1:

- **Never do I/O while holding the snapshot / config lock.** `config.json` and `history.json`
  are written by a `persist` thread (`engine.rs` `Persister`): requests are coalesced and each
  write takes the state as it is when it runs (latest wins). `Engine::update_config` only
  changes memory and returns; a failed write becomes a history line. `Engine::busy()` also
  covers queued writes, so quitting waits for them. `history.json` is not fsynced, `config.json` is.
- **Progress ticks are rationed.** An event-less `Cmd::Engine` is queued only once at a time
  (`REFRESH_QUEUED` in `app.rs`), download percentages wake the window at most every 100 ms
  (`PROGRESS_TICK`), and `Snapshot::log` is an `Arc<Vec<_>>` so a snapshot copy does not clone it.
- **Hashes are computed while writing**: `Remote::download` and `remote::extract` return the
  sha256 of the bytes they wrote (`store::HashingWriter`) instead of re-reading the file; the
  comparison with the signed manifest is unchanged. The install still re-reads the cached
  patched build once before touching the game folder (deliberate: never install a damaged cache).
- Debug builds print `[wwm-perf] waited … for the snapshot lock` when the UI thread waits
  over 50 ms for the lock.

## Version history

| Version | Change |
| --- | --- |
| 0.3.x | Tauri 2 + Leptos; release zip + manifest schema 2 |
| 0.4.0 | Native GPUI port (no WebView2), WinUI-style UI |
| 0.5.0 | Self-update (VS Code style) and minisign signatures; unsigned manifests are rejected |
| 0.6.0 | Indonesian/English UI; short error TTL, signature retry, cache re-verification; failed self-updates are reported |
| 0.6.1 | Update helper takes no paths and re-verifies the signed update before installing; signatures bound to their file name, manifest anti-rollback, active + backup key; installing on quit/start is opt-in (`auto_install_app`); CI signs in a separate `sign` job (environment `release`) |
| 0.6.3 | Bugs: Berhenti menjaga restores the folder first and drops its backups, a broken `config.json` is kept as `.bad` and reported, durable JSON saves, leftover temp copies removed, a helper that cannot start is not retried every start, SID in the single-instance names |
| 0.6.2 | Background cost: no copying over a locked game file (backoff instead), hashes kept across restarts, 30 s delay at autostart, background thread priority, quiet polls, offline backoff |
| 0.6.4 | Dependency security: transitive `url` 2.5.8 → 2.5.9 (RUSTSEC-2026-0592, unbounded recursion in `Url::origin()` on nested `blob:` URLs); `cargo audit` in CI |
| 0.7.0 | Download / install progress: Home **Aktivitas** card with a status line per patch and app update (`Mengunduh 25%`, `Memverifikasi`, `Memasang`, `Selesai`) |
| 0.7.1 | Responsiveness while patching: disk writes off the locks (persist thread), rationed progress refreshes, hashes computed while downloading/extracting, normal I/O priority for user-requested passes |
| 0.7.2 | Game v2.5: follows the locale folder to `oversea\v2\locale`, also while running; the old folder is forgotten without writing into it |
| 0.7.3 | UI closer to WinUI 3; dead connections after sleep no longer stall the guard; uninstalling does not put an old original over a newer game file |
| 0.7.4 | The page title stays in place while the page scrolls |
