# Phase Roadmap — Indonesian Translation

This is the **static roadmap** (strategy, phases, per-phase targets). It
rarely changes — read it once at the start of a session to know which phase
is active and the suggested batch size. For up-to-the-minute state (last
completed idx, exact resume point), see [[Current-Status]]; for the
session-by-session timeline, see [[Session-History]].

## Why the work is split into phases

The original 429,887 unique strings (461,704 after [[Update-1]], 534,257
after [[Update-2]] for game v2.3, 535,919 after the v2.3 hotfix, 733,662
after [[Update-3]] for game v2.4, 736,934 after the additional v2.4
update, 784,807 after [[Update-4]] for game v2.5, 792,814 after [[Update-5]]
for game v2.5.2) are too
much for one session (even several small ones). To keep each session light and the output careful (not just
haphazard translation), the work is split into **phases** based on `idx`
ranges in `translation_work/unique_strings.jsonl` (already sorted by
descending usage frequency). The "Suggested batch/session" column below
is only a starting guess — the actual batch size is whatever the user asks
for at the start of each session (see [[Current-Status]] §Batch size).

## Phases and targets

| Phase             | idx range         | Unique count | Cumulative line coverage*   | Suggested batch/session | Estimated sessions    | Output file            |
| ----------------- | ----------------- | ------------ | --------------------------- | ----------------------- | --------------------- | ---------------------- |
| 0 (done)          | 0 – 799           | 800          | ~16.2%                      | —                       | done                  | `locale/phase0.jsonl`  |
| 1 (done)          | 800 – 1,999       | 1,200        | ~21.28% (measured)          | —                       | done (3 sessions)     | `locale/phase1.jsonl`  |
| 2 (done)          | 2,000 – 4,999     | 3,000        | ~25–28% (measured)          | —                       | done (2 sessions)     | `locale/phase2.jsonl`  |
| 3 (done)          | 5,000 – 9,999     | 5,000        | ~33.5%                      | —                       | done (~6 sessions)    | `locale/phase3.jsonl`  |
| 4 (done)          | 10,000 – 19,999   | 10,000       | ~40.0%                      | —                       | done (7 sessions)     | `locale/phase4.jsonl`  |
| 5 (done)          | 20,000 – 49,999   | 30,000       | ~50.1%                      | —                       | done (15/15 sessions) | `locale/phase5.jsonl`  |
| 6 (done)          | 50,000 – 99,999   | 50,000       | ~60.5%                      | —                        | done                   | `locale/phase6.jsonl`  |
| 7 (done)          | 100,000 – 129,999 | 30,000       | ~64.6%                      | —                       | done                  | `locale/phase7.jsonl`  |
| 8 (done)          | 130,000 – 159,999 | 30,000       | ~68.7%                      | —                       | done                  | `locale/phase8.jsonl`  |
| 9 (done)          | 160,000 – 189,999 | 30,000       | ~72.8%                      | —                       | done                  | `locale/phase9.jsonl`  |
| 10 (done)       | 190,000 – 219,999 | 30,000       | ~76.9%                      | —           | done       | `locale/phase10.jsonl` |
| 11 (done)       | 220,000 – 249,999 | 30,000       | ~81.0%                      | —           | done       | `locale/phase11.jsonl` |
| 12 (done)         | 250,000 – 279,999 | 30,000       | ~85.1%                      | —                       | done                  | `locale/phase12.jsonl` |
| 13 (done)         | 280,000 – 309,999 | 30,000       | ~89.2%                      | —                       | done              | `locale/phase13.jsonl` |
| 14 (done)         | 310,000 – 339,999 | 30,000       | ~93.3%                      | —                       | done                  | `locale/phase14.jsonl` |
| 15 (done)         | 340,000 – 369,999 | 30,000       | ~96.3%                      | —                       | done                  | `locale/phase15.jsonl` |
| 16 (done)         | 370,000 – 399,999 | 30,000       | ~98.7%                      | —                       | done                  | `locale/phase16.jsonl` |
| 17 (done)         | 400,000 – 429,886 | 29,887       | 100%*                       | —                       | done                  | `locale/phase17.jsonl` |
| Update-1 (done)   | 429,887 – 461,703 | 31,817       | additional (see note below) | —                       | done                  | `locale/update1.jsonl` |
| Update-2A (done)  | 461,704 – 491,703 | 30,000       | additional (v2.3)           | —                       | done                  | `locale/update2a.jsonl` |
| Update-2B (done)  | 491,704 – 521,703 | 30,000       | additional (v2.3)           | —                       | done                  | `locale/update2b.jsonl` |
| Update-2C (done)  | 521,704 – 534,256 | 12,553       | additional (v2.3)           | —                       | done                  | `locale/update2c.jsonl` |
| Update-2D (done, v2.3 hotfix) | 534,257 – 535,918 | 1,662 | additional (`_diff` only)   | —                       | done                  | `locale/update2d.jsonl` |
| Update-3A (done) | 535,919 – 565,918 | 30,000 | additional (v2.4) | — | — | `locale/update3a.jsonl` |
| Update-3B (done) | 565,919 – 595,918 | 30,000 | additional (v2.4) | — | — | `locale/update3b.jsonl` |
| Update-3C (done) | 595,919 – 625,918 | 30,000 | additional (v2.4) | — | — | `locale/update3c.jsonl` |
| Update-3D (done) | 625,919 – 655,918 | 30,000 | additional (v2.4) | — | — | `locale/update3d.jsonl` |
| Update-3E (done) | 655,919 – 685,918 | 30,000 | additional (v2.4) | — | — | `locale/update3e.jsonl` |
| Update-3F (done) | 685,919 – 715,918 | 30,000 | additional (v2.4) | — | — | `locale/update3f.jsonl` |
| Update-3G (done) | 715,919 – 733,661 | 17,743 | additional (v2.4) | — | — | `locale/update3g.jsonl` |
| Update-3H (done, v2.4 additional update) | 733,662 – 736,933 | 3,272 | additional (`_diff` only) | — | — | `locale/update3h.jsonl` |
| Update-4A (done) | 736,934 – 766,933 | 30,000 | additional (v2.5) | — | — | `locale/update4a.jsonl` |
| Update-4B (done) | 766,934 – 784,806 | 17,873 | additional (v2.5) | — | — | `locale/update4b.jsonl` |
| **Update-5 (active)** | 784,807 – 792,813 | 8,007 | additional (v2.5.2) | — | — | `locale/update5.jsonl` |

\* Percentage of the 963,050 total lines in the pre-update `strings.jsonl`,
based on its frequency distribution. Figures from Phase 2 onward are rough
interpolations, not precise per-idx counts — don't treat them as exact. For
the actual current coverage per file, run `tools/patch_all.py` (it prints
the matched share; 2026-09-24: 64.2% of the base file's 826,388 entries;
2026-10-15, game v2.3 before any Update-2 work: 90.65% of 1,122,784 entries;
2026-10-18, v2.3 hotfix before any Update-2D work: 100% of the base and
73.01% of the 11,015 live `_diff` entries — `tools/progress.py` now reports
both; 2026-11-13, game v2.4 before any Update-3 work: 76.86% of 1,116,561 base
entries and 95.35% of 333,110 live `_diff` entries; 2026-11-26, additional v2.4
update before any Update-3H work: 100% of the base and 97.62% of 340,001 live
`_diff` entries; 2026-12-25, game v2.5.2 before any Update-5 work: 99.50% of
1,335,865 base entries and 18.04% of 7,534 live `_diff` entries).

**Update-1** (formerly labeled "Phase 9") was added on 2026-09-16 after a
game update — it is not part of the original 429,887 unique strings.
`tools/rebuild_unique_strings.py` appended idx 429,887–461,703 (31,817 new
strings) found in the updated `translate_words_map_en`, `_diff`, `__small`,
and `__small_diff` that had **never been recorded** in `unique_strings.jsonl`
before. idx 0–429,886 (Phases 0–17) were **not touched at all** — old
progress stays valid with no remapping needed. See [[Session-History]] and
[[Update-1]] for how `patch_all.py` applies the dictionary across all four
files at once.

**Update-2** (2026-10-15) is the **game v2.3** update. The v2.3 base
`translate_words_map_en` grew to 1,122,784 entries (from 826,388) while
`translate_words_map_en_diff` shrank to 8,422 entries — NetEase folded most
of the old `_diff` into the base. `translate_words_map_en__small` and
`__small_diff` are **no longer shipped** in v2.3 (Steam and the official
launcher), so the tooling and release now cover only the base + `_diff`.
`rebuild_unique_strings.py` appended **72,553** new strings as idx
461,704–534,256; at the user's request they are split into ~30,000-string
blocks **Update-2A / 2B / 2C** (letters, not new `Update-N` numbers, since
they all come from one game update). 29,022 older strings no longer occur in
v2.3 and are left in place — they cost nothing because matching is by source
text. See [[Update-2]].

**Update-2D** (2026-10-18) is the **v2.3 hotfix** (files dated 2026-10-17).
The base `translate_words_map_en` is byte-identical to v2.3; only
`translate_words_map_en_diff` changed (8,422 → 12,934 entries, 1,919
tombstones). `rebuild_unique_strings.py` appended **1,662** new strings as idx
534,257–535,918. It takes the next letter rather than `Update-3` at the
user's request, since it is a hotfix of the same v2.3 release. Update-2A/2B/2C
(all of v2.3) were completed on 2026-10-16. See [[Update-2]] and [[Update-2D]].

**Update-3** (2026-11-13) is **game v2.4 [Across Autumn Waters]**. The base
`translate_words_map_en` has 1,116,561 entries (−6,223 net) but NetEase
**rewrote the English of 305,768 of them** (rephrased dialogue, renamed
places/items), and `translate_words_map_en_diff` grew from 12,934 to 334,882
entries. `rebuild_unique_strings.py` appended **197,743** new strings as idx
535,919–733,661, split into 30,000-string blocks **Update-3A … 3G** (3G =
17,743). See [[Update-3]].

**Update-3H** (2026-11-26) is the **additional v2.4 update**. The base
`translate_words_map_en` is byte-identical; only `translate_words_map_en_diff`
changed (334,882 → 341,784 parsed entries, 1,783 tombstones, +6,917 / −15 keys).
`rebuild-unique` appended **3,272** new strings as idx 733,662–736,933. Like
Update-2D it takes the next letter of the current version's block. Completed the
same day (session 159). See
[[Update-3]] and [[Update-3H]].

**Update-4** (2026-12-10) is **game v2.5 [Blossoms in Bloom]** (region Hangzhou). Both files moved to
container v2. The base shrank to 1,031,315 entries and absorbed most of the v2.4 `_diff`; the new
`_diff` (325,123 entries) holds nearly all the new text. `rebuild-unique` appended **47,873** strings
as idx 736,934–784,806, split into **Update-4A** (30,000) and **Update-4B** (17,873). Before any
Update-4 work: 99.88% (base) / 71.21% (`_diff`). See [[Update-4]].

**Update-5** (2026-12-25) is **game v2.5.2 [Blossoms in Bloom]** (region Jiangnan). The base grew to
1,335,865 entries by absorbing the v2.5 `_diff`; the new `_diff` has only 8,212 entries. `rebuild-unique`
appended **8,007** strings as idx 784,807–792,813, one block. Before any Update-5 work: 99.50% (base) /
18.04% (`_diff`). See [[Update-5]].

**Naming convention going forward:** a game-update string batch (appended by
`rebuild_unique_strings.py`, always a disjoint idx block above the current
max) is always labeled **`Update-N`** (Update-1, Update-2, ...) — never a
`Phase N` number. This keeps the `Phase N` sequence meaning "progress through
the original 429,887-string corpus" and avoids a patch update ever forcing a
renumber of the main phase sequence again. `tools/expand_locale.py` and
`tools/patch_all.py` pick up both `locale/phase*.jsonl` and
`locale/update*.jsonl` automatically.

Live status for each active phase (next idx, most recent batch) lives in
[[Current-Status]] (generated by `progress --write` — a new `Update-N` or
phase file must also be added to the profile's `phases` in `tools/profiles.json`); the full history of which phase was worked when, and
every batch-size change, lives in [[Session-History]].

## Why the output is split into per-phase files

A single giant JSONL file (all 429,887+ lines) isn't practical to
read/diff/open. Each phase gets its own output file under `locale/`,
containing `{"idx": N, "v": "..."}` per line with **absolute** `idx` values
matching `unique_strings.jsonl` (never reset to 0 per file) — so files can
be merged later without any remapping. Resume/validation mechanics are in
[[Resume-Procedure]].

**Original estimate (100% was reached in session 162): 125–190+ sessions** to reach 100% of the unique
strings. This is a rough projection and can shift significantly depending on
how much of the distribution's tail (Phases 6–17) turns out to be short,
repetitive-pattern text (faster) vs. unique text needing context (slower).

## Reasonable stopping points (optional)

Coverage isn't linear — the further into the tail of the distribution, the
more effort is needed for smaller gains:

- **~50% of lines** (end of Phase 5, idx ~50,000) is a reasonable midpoint
  for a long pause and a re-evaluation of whether continuing into the tail
  is still worth it.
- Strings deep in the tail (Phases 7–17) are often rare items/skills, debug
  text, or minor variations of already-translated strings — lower gameplay
  value per unit of effort.
- `CLAUDE.md` and `patch` already support **partial translation** (an
  untranslated entry is automatically treated as "intentionally left as
  is", not an error) — so stopping at any point still produces a valid,
  usable patch.

Where to stop is the user's call — this document just gives that decision
some data to work with.

## Process decisions locked early on

- **Deduplicate first** (translate each unique string once), then expand to
  every row — approved by the user; see [[Initial-Brief]].
- **Tone**: character dialogue is casual (gue/lo); UI/system text is
  neutral-casual without gue/lo — approved by the user. Full tone/term
  rules live in [[Glossary]].
- Batch size per session has changed many times (1,000, 2,000, 3,000 and 4,000
  rows have all been used) — it is set by the user each session. The
  current state is in [[Current-Status]] and the full change history in
  [[Session-History]], not here, since it's a session-to-session
  preference rather than a fixed roadmap value.

## One-session procedure (summary — full detail in [[Resume-Procedure]])

1. Read [[Current-Status]] → know the last completed idx and the active
   phase.
2. Read [[Quick-Reference]] → follow the locked conventions (open a
   [[Glossary]] topic file only for a case it doesn't cover).
3. Pull the next batch from `translation_work/unique_strings.jsonl`, sized
   per the active phase's suggested batch size (see the table above).
4. Translate, append to `locale/phase{N}.jsonl` (N = the active phase — see
   the "Output file" column above). Never mix idx from another phase into
   the wrong file.
5. Run `sh tools/wwm.sh qa --locale` (see [[Resume-Procedure]]) — 0
   findings required before continuing.
6. Run `sh tools/wwm.sh progress --write` (regenerates the overall
   progress and phase tables in [[Current-Status]] — never edit those by
   hand), then update the rest of [[Current-Status]]: date, batch summary,
   and any new terminology decisions (also add those to [[Glossary]] and
   the relevant `translation_logs/Phase-N` file). Report the overall
   progress line to the user at the end of the session.
7. Stop cleanly for the session — don't push until context/tokens run out;
   a session that ends at a clean batch boundary, fully validated and
   logged, beats a longer one that gets cut off mid-batch.

## Turning translations into a patch

Already implemented — no need to wait for all phases. `tools/patch_all.py`
merges every `locale/phase*.jsonl` + `locale/update*.jsonl`, matches by
source text, and repacks every `translate_words_map_*` variant; see
[[Resume-Procedure]] §Building a playable patch.
