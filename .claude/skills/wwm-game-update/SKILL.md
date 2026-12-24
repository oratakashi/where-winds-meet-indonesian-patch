---
name: wwm-game-update
description: Migrate this repo to a new Where Winds Meet game version or hotfix — compare the new translate_words_map_* files against their *.before copies, append new strings to unique_strings.jsonl as a new Update block, and update tools, CI workflows and the Obsidian vault docs. Use whenever the user says NetEase/WWM shipped an update, patch, or hotfix, drops new translate_words_map files in the repo root, or asks to "update ke versi baru", "cek patch terbaru", or retarget the release to a new game version.
---

# WWM game-update migration

The repeatable procedure for a new game version (sessions 126 = v2.3, 148 = v2.3 hotfix).
It is a **setup-only** migration: no translation happens here; translating the new block is
a normal translation session afterwards (see `Obsidian-Vault/progress/Resume-Procedure.md`).
Follow the repo rules in `CLAUDE.md`: no subagents, never run `translation_work/build_unique.py`,
never hand-edit the generated progress tables, and don't commit/push unless the user asks.

## 0. Preconditions

- The new files are in the repo root under their normal names; the previous version's copies
  are next to them as `*.before` (gitignored). If `.before` copies are missing, ask the user
  for them before going on — they're needed to tell what changed.
- `git status` shows only the game binaries as modified (otherwise ask what the other changes are).

- `sh tools/wwm.sh info <file>` decodes both files. Since v2.5 they are container v2 and need
  `cn/work/keystream_v2.bin` (see `docs/Developer-Guide.md`). `keystream salah?` means NetEase
  changed the keystream: recover it from the running client (`cn find-dict`) and re-encrypt
  `cn/keystream_v2.bin.gpg` before going on.
- Check **where** the launcher put the files (v2.5 moved them to `HD\oversea\v2\locale\`). A new
  folder also needs a Patch Guard change (`app/crates/guard-core/src/model.rs`, `app/src/core/locations.rs`; on
  Android `ANDROID_LOCALE*` in the same `model.rs` and a new APK) and the README.

## 1. Measure (read-only)

```bash
sh tools/wwm.sh compare-update
```

It reports, per `translate_words_map_*` file: byte-identical or not, block/entry/tombstone
counts vs `.before`, keys added/removed, values changed, how many texts aren't in the
dictionary yet, the combined new-string total with its future idx range, variants that
appeared or disappeared, and the projected `unique_strings.jsonl` size (GitHub warns at 50 MB,
**rejects at 100 MB**). `tools/wwm.sh` runs the Rust `wwm compare-update` when the binary is
built (fast), else the Python script (`PYTHONIOENCODING=utf-8` if the Windows console chokes).
Every command in this procedure goes through `sh tools/wwm.sh` — see `docs/Rust-Toolchain.md`.

Read the result carefully:
- **New variant** (no `.before`): confirm `sh tools/wwm.sh info <file>` parses it, then it
  must be added to the profile's `files` in `tools/profiles.json`, the release `files:` list, and
  possibly the profile's `dumps` (also in `tools/profiles.json`).
- **Variant gone** (only `.before`): check on the user's client(s) whether NetEase really
  dropped it (v2.3 dropped `__small`/`__small_diff`); then remove it from the profile's `files`
  and `dumps` in `tools/profiles.json`, the release and the README.
- **Parse error**: stop — the container/shard format changed; that's reverse-engineering
  work, not this procedure (see `Obsidian-Vault/knowladge/Format-Spec.md`).
- **Projected size > 100 MB**: stop and discuss with the user before appending.

## 2. Ask the user (one AskUserQuestion call)

Show the numbers from step 1, then ask:
- **Block name**: a new game version gets `Update-N` (next number); a hotfix of the current
  version may continue its letters (`Update-2D` after `2A/2B/2C`). It's the user's call.
- **Splitting**: blocks of ~30,000 strings (`Update-NA/B/C…`) if the total is large.
- **Scope**: setup only (recommended) vs. setup + translate in the same session.
- Anything structural the measurement raised (a new/removed variant, `_diff`-only change →
  whether to report `_diff` coverage, release title wording like "v2.3 Hotfix").

## 3. Apply

1. Re-dump the untracked dumps from the new binaries:
   `sh tools/wwm.sh dump translate_words_map_en strings.jsonl` and
   `sh tools/wwm.sh dump translate_words_map_en_diff strings_diff.jsonl` (plus any other
   variant, passed via `--extra`).
2. `sh tools/wwm.sh rebuild-unique --dry-run` → the count must equal step 1's total.
   Then run it for real. Confirm the appended idx range and that old rows are untouched
   (`git diff --stat translation_work/unique_strings.jsonl` shows only insertions).
3. `tools/profiles.json` (read by both the Python scripts and the Rust binary — no rebuild
   needed): add the block(s) to the profile's `phases` with exact inclusive idx ranges, and to
   `regions` (game region of the update); adjust `files` / `dumps` if variants changed. Add a
   dated line about the block to the history comment in `tools/profiles.py`. Don't create the
   empty `locale/updateN.jsonl` — the first translation session does that.
4. CI — keep the workflows in step with the profile:
   - `.github/workflows/translation-qa.yml`: the Python-only dump step must dump every profile
     dump before `progress --check` (the Rust path decodes binaries itself); `paths:` filters
     list every tracked binary.
   - `.github/workflows/release-patch.yml`: same Python-only dump step before "Compute progress
     summary"; the release `name:`, header comment and body text name the new game version;
     `files:` lists exactly the shipped variants; no `paths:` entry for gitignored files.
5. `sh tools/wwm.sh progress --write` (regenerates the tables in `Current-Status.md`).

## 4. Docs (all in the same session)

- `Obsidian-Vault/progress/Current-Status.md`: "Last updated" header (date, session number,
  target version); the intro paragraph under the generated block (previous version done, new
  active block, next idx); a new top session entry with the file stats, idx range, tool/CI
  changes and the overall line.
- `Obsidian-Vault/progress/Phase-Roadmap.md`: mark finished blocks `(done)`/`done`, add the new
  row(s) as **active**, update the unique-string total in the intro, add a paragraph for the
  update, and add the new coverage figures to the footnote.
- `Obsidian-Vault/translation_logs/`: a "How it was created" section in the parent
  `Update-N.md` (or a new `Update-N.md` for a new version), plus a stub log per new block
  (copy the style of `Update-2D.md`: range, output file, empty `## Batches`).
- `Obsidian-Vault/progress/Session-History.md`: append the session entry (check the previous
  session is there too — 147 was missed once).
- `README.md`: the snapshot line (entry/block/tombstone counts per file) and the
  "current release targets" note. `CLAUDE.md`: only if variants, dumps or format facts changed.

## 5. Verify, then report

```bash
sh tools/wwm.sh rebuild-unique --dry-run      # must report 0 new strings
sh tools/wwm.sh qa --locale "locale/*.jsonl"    # 0 findings
sh tools/wwm.sh progress --check                      # block up to date
sh tools/wwm.sh patch-all --outdir <scratchpad>/patched --level 10   # every variant repacks
```

`patch-all`'s match percentages should equal the coverage rows in the progress block. If
anything looks off, rerun with `WWM_TOOLCHAIN=python` and compare (`sh tools/parity_check.sh`).
Write its output to the scratchpad, never to the repo. Report to the user: what changed per
file, the new block(s) and idx range, the overall progress line (unique % and coverage per
tracked dump), anything skipped, and offer to commit. If the user asks to commit, stage the
files explicitly (binaries, `unique_strings.jsonl`, `tools/`, workflows, vault docs, README),
let the pre-commit hook run, and include the push warning about file size if GitHub prints it.
Then propose the translation of the new block as a follow-up session.

## WWM China (`--profile cn`)

A CN client update follows the same idea with the CN profile (`tools/profiles.json`, data in `cn/`):
copy the new `translate_words_map_zh_cn*` from `D:\yysls\yysls_fast\LocalData\Patch\HD\v2\locale\`
into `cn/` (keep `*.before`), check `sh tools/wwm.sh info` still decrypts them (a failure
means the keystream changed — rerun `sh tools/wwm.sh cn find-dict --pid …` from an admin
terminal), re-dump to `cn/work/`, then `sh tools/wwm.sh rebuild-unique --profile cn`
(appends only strings never translated in global, see `tools/bridge.py`), add an `Update-N`
block to the cn profile's `phases` in `tools/profiles.json` and
`sh tools/wwm.sh progress --profile cn --write`. Docs live in
`Obsidian-Vault/cn/`. A **global** update also changes the CN bridge: re-run the CN
rebuild after it (new global keys can turn CN-only strings into bridged ones — they stay in
`unique_strings.jsonl`, harmlessly, since idx are never removed).
