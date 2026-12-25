# Update-5 Translation Log (idx 784,807–792,813)

Update-5 is the batch of strings added by **game v2.5.2 [Blossoms in Bloom]** (2026-12-25, region
Jiangnan). Output: `locale/update5.jsonl` (created by the first translation session). 8,007 strings, one
block. See [[Phase-Roadmap]] for how it fits and [[Session-History]] for the timeline. All standard
[[Glossary]] / [[Quick-Reference]] conventions apply, and the [[Update-4A]] / [[Update-4B]] decisions carry over.

## How it was created (session 163)

| v2.5.2 file | Entries | Tombstones | Change vs v2.5 (2026-12-10) | Unique texts not yet in the dictionary |
| --- | ---: | ---: | --- | ---: |
| `translate_words_map_en` | 1,335,865 (5,220 blocks; v2.5: 1,031,315 / 4,030) | 0 | +306,981 keys, −2,431 keys, 23,086 values changed | 3,906 |
| `translate_words_map_en_diff` | 8,212 (index total 1,336,919) | 678 | +6,218 keys, −323,129 keys, 1,957 values changed | 4,153 |
| **Combined (deduplicated)** | | | | **8,007** (~0.96M characters) |

- NetEase folded the v2.5 `_diff` into the base: 298,158 of the 306,981 new base keys and 21,818 of the
  23,086 changed values equal the v2.5 `_diff`, which was already translated. The base therefore starts
  at 99.50%. The new `_diff` is small (7,534 live entries) and almost all new text, hence 18.04%.
- On Steam, text that only exists in the `_diff` stays English until NetEase folds it into the base.

## Batches

- **idx 784,807–792,813** (8,007 rows, whole block) — 2026-12-25, session 164. Translated by 10
  subagents (owner's request), merged and checked; QA 0 findings on all 792,814 locale rows.
  7,450 rows changed; 557 kept verbatim (names, titles, developer labels).

## Decisions & notes

- "Tide Inquiry Ceremony" and "Physique" stay English ("fisik" also occurs for the latter in running
  text, as in older blocks); "Postur Tubuh" was replaced.
- Social-deduction mode (Game of Fates): role and faction names (Court, Assassin, Hunter, …) stay English.
- The style prompt at idx 792804 stays English, like the leaked prompts in [[Update-4B]].
- Idx 785967, 786020 and 786068 lack the closing `]` in the source; the effect text is translated and
  the bracket stays missing.
- Parallel chunks may still differ in small wording (e.g. "Senior Brother" vs "Kakak Seperguruan").
