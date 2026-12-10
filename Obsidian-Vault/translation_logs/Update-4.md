# Update-4 Translation Log (idx 736,934–784,806)

Update-4 is the batch of strings added by **game v2.5 [Blossoms in Bloom]** (2026-12-10, region
Hangzhou). See [[Phase-Roadmap]] for how it fits and [[Session-History]] for the timeline. All standard
[[Glossary]] / [[Quick-Reference]] conventions apply; this file records Update-4-specific decisions.

## How it was created (session 160)

| v2.5 file | Entries | Tombstones | Change vs v2.4 (2026-11-26) | Unique texts not yet in the dictionary |
| --- | ---: | ---: | --- | ---: |
| `translate_words_map_en` | 1,031,315 (4,030 blocks) | 0 | +16,551 keys, −101,797 keys, 308,365 values changed | 1,052 |
| `translate_words_map_en_diff` | 325,123 (index total 1,329,744) | 2,387 | +294,279 keys, −310,940 keys, 6,530 values changed | 46,831 |
| **Combined (deduplicated)** | | | | **47,873** (~4.59M characters) |

- 301,104 of the changed base values equal the v2.4 `_diff` (already translated), so the base starts at
  99.88% coverage. Nearly all new text sits in the new `_diff` (71.21%). On Steam that layer stays
  English until NetEase folds it into the base.
- With the `_diff` applied over the base, v2.5 has 189,587 keys that v2.4 did not have, so this is mostly
  **new content**, unlike the v2.4 rewrite ([[Update-3]]).
- Both files are container v2 ([[Format-Spec]] §8).

## Sub-blocks

| Block | idx range | Count | Output file |
| --- | --- | ---: | --- |
| [[Update-4A]] | 736,934–766,933 | 30,000 | `locale/update4a.jsonl` |
| [[Update-4B]] | 766,934–784,806 | 17,873 | `locale/update4b.jsonl` |
