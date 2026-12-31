# Security Policy

## Reporting a vulnerability

Please report it privately through
[**GitHub private vulnerability reporting**](https://github.com/oratakashi/where-winds-meet-indonesian-patch/security/advisories/new)
(Security tab → *Report a vulnerability*). Do not open a public issue for it.

Say which app and version, what happens, and how to reproduce it. The project has one maintainer:
reports are answered on a best-effort basis.

Translation mistakes are not security problems; use a normal issue for those.

## Supported versions

Only what is attached to the [`latest` release](https://github.com/oratakashi/where-winds-meet-indonesian-patch/releases/tag/latest):
the patch files, WWM Patch Guard for Windows and for Android. Fixes are not backported. The China
client release (`cn-latest`) is no longer maintained.

## Checking a download

### Windows installer and patch manifest (minisign)

Releases are signed with [minisign](https://jedisct1.github.io/minisign/). The public keys are in
[`app/signing/`](app/signing/):

| Key | Public key |
| --- | --- |
| Active | `RWQ3NNCjWOZ0E1WeUOSeQ3L0OIz89POgpWLEQXAXV32iTAIQHp/2w2th` |
| Backup (kept offline) | `RWQeJB1xuDzxmv+P8SPw9s+Y8lZQbQgYRyhcKBXnAzXKs7ShiqlaMQn7` |

The `.sig` files are base64-wrapped minisign signatures, so unwrap one before checking it
(PowerShell, in the folder with the downloaded file and its `.sig`):

```powershell
$f = "wwm-patch-guard-setup.exe"
[IO.File]::WriteAllBytes("$PWD\$f.minisig", [Convert]::FromBase64String((Get-Content "$f.sig" -Raw).Trim()))
minisign -Vm $f -x "$f.minisig" -P RWQ3NNCjWOZ0E1WeUOSeQ3L0OIz89POgpWLEQXAXV32iTAIQHp/2w2th
```

The trusted comment that minisign prints must name the same file (`file:wwm-patch-guard-setup.exe`).

The patch zip is not signed itself: check `manifest.json` the same way, then compare the zip's
SHA-256 (`Get-FileHash wwm-indonesian-patch.zip`) with `archive.sha256` in it.

The installer has no Authenticode signature, so Windows SmartScreen may warn about it.

### Android APK

`apksigner verify --print-certs wwm-patch-guard.apk` must show this certificate SHA-256:

```
12ebbbd6400ca0344cac76da096c663765784fddd3398dfccc74986a9527be2d
```

## Threat model

Patch Guard decides what is written into a game folder and, on Windows, installs its own updates.

**What it defends against**

- A tampered or swapped release file: the manifest and the Windows update are only used with a valid
  minisign signature that names that file, and a manifest older than one already used is refused.
- Damage to game files: a file that is neither a known original nor a patch Patch Guard recognises
  is not overwritten unless you confirm a forced install.
- Network attackers: release builds download over HTTPS only.
- Other apps on Android: app and daemon talk over `127.0.0.1` and both prove who they are with a
  P-256 signature on every connection. No command takes a URL, package name or shell text, and a
  path is only accepted if it is a folder already guarded. The ADB key is encrypted with the Android
  Keystore and app backup is off.
- A leaked signing key in a build job: the job that holds the keys runs no code from the repository,
  and third-party GitHub Actions are pinned to a commit.

**What it does not defend against**

- Someone who already controls your Windows account or a rooted phone.
- Someone who can change the `main` branch of this repository or its release settings: a signature
  shows that a file came from this project's release workflow, not that the code is harmless.
- The game, its launcher and NetEase's servers.

**Privileges on Android to know about**

- On Android 11 and newer the daemon runs as the `shell` user, started over ADB, so USB debugging
  and (for pairing) Wireless debugging have to be on. That is a powerful setting for the whole phone.
- The app may hold `WRITE_SECURE_SETTINGS`, used to turn Wireless debugging on when it reconnects
  by itself. Turning that option off, or removing the pairing, takes the permission back over ADB.
  If ADB cannot be reached then, or the app is connecting with Wireless debugging turned on by itself,
  the permission stays: Settings says so and has a button to remove
  it (after removing the pairing, once paired again), and uninstalling removes it too.
