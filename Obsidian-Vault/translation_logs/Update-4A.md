# Update-4A Translation Log (idx 736,934–766,933)

Strings new in **game v2.5 [Blossoms in Bloom]** (2026-12-10), documented in [[Update-4]]. Output:
`locale/update4a.jsonl` (created by the first translation session). 30,000 strings. Standard
[[Quick-Reference]] conventions apply; Update-3 conventions (see [[Update-3G]], [[Update-3H]]) carry over.

## Batches

- **idx 736,934–766,933** (30,000 rows, whole block) — 2026-12-13, session 161, not committed yet.
  Translated by subagents (owner's request) in 68 chunks, merged and checked per chunk, then on the
  whole file: QA 0 findings (30,000 and all 766,934 locale rows). 25,000+ rows changed; the rest are
  names, titles and developer labels kept verbatim.

## Decisions & notes

- Lunisolar dates: "Nth day of the Xth Month" → "Hari ke-N Bulan <ordinal word>" (e.g. "Hari ke-9
  Bulan Kesembilan"; leap month adds "Kabisat").
- Autochess-style mode: Piece → Bidak, round → Ronde, tile → petak; Synergy, Emblem, Little
  Tactician, Finished Gear stay English.
- Special Skill → Skill Spesial, but `<Special Skill: …>` stays as is: QA treats `<…>` as a markup
  token. The same rule keeps `<…>` monologue lines (e.g. idx 741,844, 755,633, 757,750) in English.
- Tide God and Mystic Skill stay English; Good Karma → Karma Baik.
- Parallel chunks still differ in small wording (e.g. "Senior Sister"/"Kakak Seperguruan",
  "Companion"/"Pendamping", phrasing of repeated stat lines); not unified beyond the items above.
