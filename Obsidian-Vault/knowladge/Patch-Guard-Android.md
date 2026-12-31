# Patch Guard for Android — `android/` + `app/crates/guardd`

The Android version of [[Patch-Guard]]: it puts the Indonesian patch back after a game update, **without root**.
Beta, `arm64-v8a`, Android 7 and newer, not on Google Play. Released on `latest` next to the Windows app.

This page is the overview: how it works now, how to release it, what is not tested. The reasons behind it are in the
plans (Indonesian):

| Document | Holds |
| --- | --- |
| `docs/Patch-Guard-Android-Plan.md` | Architecture, daemon (§5), IPC protocol (§6), guard rules (§7), app (§8), security (§9), tests per phase (§12) |
| `docs/Patch-Guard-Android-Legacy-Plan.md` | Android 7–10 without ADB, and its test results |
| `docs/Patch-Guard-Android-Onboarding-Plan.md` | The setup pages and their pictures |
| `README.md` → "WWM Patch Guard for Android (beta)" | Steps for players |
| [Video tutorial](https://youtu.be/SxHu-j5SL9Q) (Indonesian, 2026-12-24) | The same steps on screen |

## Two parts

| Part | Does |
| --- | --- |
| **App** (`android/`, Kotlin, `com.oratakashi.wwm.guard`) | Setup, starts the daemon, shows its state, notifications. On Android 11+ it cannot read the game's files at all. |
| **Daemon** (`app/crates/guardd`, Rust, packed in the APK as `libwwmguardd.so`) | Everything with game files and downloads, with the same rules, signatures and texts as Windows (`guard-core`) |

They talk over TCP on `127.0.0.1` (random port). Both prove who they are with a P-256 signature on every connection;
the public keys are exchanged when the app starts the daemon. No command takes a path, URL, package name or shell
text. `app/crates/guardd/testdata/contract.json` holds sample messages that the Rust and the Kotlin tests both read.

The daemon looks for `translate_words_map_en` under
`/storage/emulated/0/Android/data/com.netease.yysls/files/`, first in `LocalData/Patch/HD/oversea/v2/locale` (game
v2.5+), then in `LocalData/Patch/HD/oversea/locale`. A new folder needs a change in
`app/crates/guard-core/src/model.rs` (`ANDROID_LOCALE*`) **and a new APK**.

## Two ways to run the daemon

`DAEMON_IN_APP` (`SDK_INT <= 29`, `data/device/AndroidAppInfo.kt`) decides, in `di/Modules.kt`.

| | Android 11 and newer | Android 7–10 (app 0.6.0+) |
| --- | --- | --- |
| Daemon runs as | `shell`, started over ADB (`guardd start`) | a child of the app (`guardd start --in-app <folder>`) |
| Opens `Android/data` through | the `shell` user | the storage permission (`requestLegacyExternalStorage`) |
| Setup | pairing with Wireless debugging (needs Wi-Fi) | storage; usage access and no battery saving recommended |
| Data folder | `/data/local/tmp/wwm-patch-guard` | `guard` in the app's `noBackupFilesDir` |
| Kept alive by | nothing, it is detached from the app | `GuardService` (foreground service); it dies with the app |
| After a reboot | connect again from the app, or by itself with **Sambungkan otomatis** (Android 13+, trusted Wi-Fi) | starts by itself |
| Game open? | the daemon looks itself | the app tells it (`set_game`, on every change and every 15 s, forgotten after 30 s) |
| "Tutup game dan pasang" | the daemon force-stops the game | the app calls `killBackgroundProcesses`, then tells the daemon what it sees |
| App uninstalled | the daemon notices (checked every 10 min) and deletes its data | Android deletes everything |

The patched game files stay in both cases when the app is uninstalled.

### Is the game open? (Android 7–10)

An app only sees what is **on screen**, through usage access (`GameScreenTime`, `AndroidGameWatcher`):

- On screen, or left less than 2 minutes ago → open, the patch waits.
- Closed only when that is known: an app came or went, or the phone booted, since watching began. Otherwise unknown.
- Without usage access → unknown, nothing is installed until the user taps **Tutup game dan pasang**. That counts as
  closed only while the request runs. **Kembalikan file asli** closes the game too in that case, and its dialog says so.
- The game is never closed without a tap: it may be downloading an update in the background.
- Known limit, left as it is: with split screen the game can be visible and still count as closed. The files are
  replaced in one rename, so they are not damaged; the game has to be reopened to show Indonesian.

## Background work

- The daemon looks at the files every 30 s, every 5 s while the game runs.
- `InstallCheckWorker` (WorkManager, every 15 min) makes sure there is a daemon, and tells the user if there is not.
- `BootReceiver` → `BootCheckService` brings it back after a reboot. This is a `JobService` on purpose: Samsung freezes
  a WorkManager job that is overdue at boot.
- Update of the app: on Android 11+ the running daemon replaces itself (`reexec`) without ADB, **only if the version of
  `guardd` changed**. On Android 7–10 Android stops the app, and the service starts the new daemon.
- One notification per incident, updated in place. Android removes them when the app is updated.

## Build, test, release

Needs JDK 21, the Android SDK, the NDK (r28+) and `rustup target add aarch64-linux-android`. Gradle builds the daemon
itself; `sh tools/build_guardd.sh` builds only the daemon.

```bash
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug
cd app && cargo test -p wwm-guard-core -p wwm-guardd -p wwm-patch-guard --lib
```

- `ArchitectureTest` checks the import rules between packages, `ResourcesTest` that Indonesian (`values`) and English
  (`values-en`) have the same keys, `KoinModulesTest` the dependency graph.
- **Instrumented tests** (`app/src/androidTest`): `AdbIdentityStore`, `KeystoreAppKey`, the boot job and what
  the manifest gives the receivers. CI runs `./gradlew api30DebugAndroidTest -PtestAbi=x86_64` (Gradle downloads
  the emulator); on an emulator that is already running: `connectedDebugAndroidTest -PtestAbi=x86_64`. They
  delete the app's Keystore keys and uninstall it, so never on a device in use. Not covered: `PairingService`,
  `GuardService`, `BootReceiver.onReceive` (only the system may send its actions), anything with a daemon.
- **RSA keys on old Conscrypt:** up to at least Android 12, `generatePrivate(PKCS8EncodedKeySpec)` answers with a
  key that is no `RSAPrivateCrtKey`. Build it from an `RSAPrivateCrtKeySpec` (`AdbIdentityStore.privateKey`).
- An emulator with x86_64 cannot run the arm64 daemon, unless it translates ARM. For a test, build the daemon for
  `x86_64-linux-android` too; never release that APK.
- A **debug build has another signature** than the release: uninstall one before installing the other, which means
  pairing again and losing the backups of the original files.
- **Release builds run R8** since 0.6.4 (`android/app/proguard-rules.pro`): unused code and resources are
  removed, names are not changed (WorkManager and Koin find a worker by its saved class name), and
  libadb, spake2, Conscrypt and Bouncy Castle are kept whole. Line numbers in a crash report are
  rewritten: decode them with `retrace` and the `android-mapping` artifact of the run that built the
  APK (GitHub keeps it 90 days). Unit tests run
  the unshrunk classes, so after changing the rules or a library try the **release** APK on a phone:
  pairing, daemon start, the background check. APK: 13.7 MB → 6.0 MB (3.8 MB without the Bouncy Castle
  keep rule, not tried on a phone).

Release: raise `versionCode` + `versionName` in `android/app/build.gradle.kts`, and the version of `guardd` if it
changed, then merge to `main`. `release-patch.yml` calls `android-ci.yml`, signs the APK in its `sign` job and puts
`wwm-patch-guard.apk` + `patch-guard-android.json(.sig)` on `latest`. **A failed Android build does not hold back the
patch**, so check afterwards that `patch-guard-android.json` has the new version. The daemon reads that file (at
most 6 h later) and the app shows a banner that opens the release page; the app never installs an update itself.

### APK signing key

- Keystore made 2026-12-24 with `keytool` (RSA 4096, PKCS12, alias `patch-guard`, valid until 2076). It is only on
  the owner's PC: `~\.wwm-patch-guard\android-release.p12` + `android-release.password`
  (`android-release.p12.base64` is the same keystore as text for the secret). **Copy both to offline
  storage**: without them no update can be installed over an existing app, every user has to
  uninstall and pair again.
- CI: secrets `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD` of the environment `release`, used
  only by the `sign` job. Without them the release goes out without a new APK (a warning in the run).
  The certificate's SHA-256 is pinned as `ANDROID_CERT` in `release-patch.yml`, so an APK signed with
  another key is never published.
- Google's developer verification does not cover APKs downloaded directly yet; the global rollout is
  planned for 2027. Then: register ($25, identity check) or let users turn on Android's "advanced flow".

## Tested, and not

| Where | Result |
| --- | --- |
| Galaxy Tab A11+, Android 17 | Main device. Pairing, reinstall, reboot with automatic connection, app update. With 0.6.0-beta (debug build): pairing, daemon and file check only; the reinstall was last run with 0.5.0-beta |
| MuMu, Android 15 | A real game update (12.41 GB): the daemon moved to `v2/locale` by itself and put the patch back. Onboarding with pairing. 0.6.5-beta (debug): `WRITE_SECURE_SETTINGS` taken back by the switch, the **Cabut** button and deleting the pairing, without ending the app; shown as still on with Wi-Fi off. Its adbd keeps listening with Wireless debugging off |
| Android 7.1 and 9 (MEmu), 10 (AVD) | Reinstall, reboot, app update, with a **stand-in for the game** |

Not tested: a real phone or the real game on Android 10 or older (the last open point of the Android 7–10 plan, needs
a tester from the community); **Tutup game dan pasang** and **Kembalikan file asli** without usage access on a device
since their last change (unit tests only); API 24 exactly; TalkBack; phones of other brands than Samsung; a night with
the screen off.

If someone with Android 7–10 reports a problem, start with "Is the game open?" above and ask for the log
(settings → **Ekspor log**).

## Version history

Released versions are in bold.

| App | `guardd` | Change |
| --- | --- | --- |
| 0.2.1 | 0.2.1 | First complete app |
| **0.3.0-beta** | 0.3.2 | First release: signed APK on `latest`, tells when a new version is out |
| **0.4.0-beta** | 0.4.0 | Titles that shrink on scroll, History like on the desktop with **Hapus riwayat** |
| 0.5.0-beta | 0.5.0 | Android 7–10 without ADB |
| **0.6.0-beta** (`versionCode` 7, 2026-12-24) | 0.5.0 | Setup as an onboarding with one step per page, update banner on top of Home |
| **0.6.1-beta** (`versionCode` 8) | 0.5.1 | A game file replaced during a download is no longer overwritten; a damaged cached original is no longer restored |
| **0.6.2-beta** (`versionCode` 9) | 0.5.1 | No more crash when Android cannot start looking for the Wireless debugging port |
| **0.6.3-beta** (`versionCode` 10) | 0.5.1 | Bouncy Castle 1.81 → 1.87 (security alerts); no behaviour change |
| **0.6.4-beta** (`versionCode` 11) | 0.5.1 | Smaller APK (R8); no behaviour change |
| **0.6.5-beta** (`versionCode` 12) | 0.5.1 | Turning automatic connections off (or removing the pairing) takes `WRITE_SECURE_SETTINGS` back over ADB; what cannot be taken back is shown in Settings |
| **0.6.6-beta** (`versionCode` 13) | 0.5.1 | Android 11 and 12 (Conscrypt source; 13 not checked): the app could no longer read its stored ADB key after its process restarted, and crashed when connecting |
