# Session History

A chronological, append-only log of what happened each session: which phase
was worked, what idx range was completed, batch-size changes, and process
notes (sub-batch counts, mismatches found and fixed). Terminology decisions
made during these sessions are **not** repeated here — see the matching
`translation_logs/Phase-N` file for those. For the current resting state,
see [[Current-Status]].



## 2026-12-25 — Session 164: Update-5 (idx 784,807–792,813)

Translated the whole Update-5 block (8,007 rows) with 10 parallel subagents (owner's request), merged in idx order into `locale/update5.jsonl` and unified a few terms. `qa --locale "locale/*.jsonl"` clean (0 PROMPT_LEAK / MARKUP / EMPTY on 792,814 rows). Overall: 792,814 / 792,814 unique strings (100.00%), in-game coverage 100.00% (base) / 100.00% (`_diff`). Details: [[Update-5]].

## 2026-11-26 — Session 159: Update-3H (idx 733,662–736,933)

Translated the whole Update-3H block (3,272 rows): 63 number-only variants filled automatically from existing translations, 3,209 by 6 parallel subagents (user-authorized). Merged in idx order into `locale/update3h.jsonl`; gear labels and recurring terms harmonised across chunks. `qa --locale "locale/*.jsonl"` clean (0 PROMPT_LEAK / MARKUP / EMPTY / IDX). Overall: 736,934 / 736,934 unique strings (100.00%), in-game coverage 100.00% (base) / 100.00% (`_diff`). Details: [[Update-3H]].

## 2026-11-26 — Session 158: additional v2.4 update → Update-3H setup

No translation — migration only. The additional v2.4 update left `translate_words_map_en` byte-identical and changed only `translate_words_map_en_diff` (341,784 parsed entries, 1,783 tombstones, +6,917 / −15 keys, 3,972 values changed). `rebuild-unique` appended 3,272 strings as idx 733,662–736,933 → **Update-3H** (`tools/profiles.json`, region Hutuo "Phase 8"); `release-patch.yml` text updated. The first base file handed in was an already-patched copy from the game folder and was replaced with the pristine one. Overall: 733,662 / 736,934 unique strings (99.56%), in-game coverage 100.00% (base) / 97.62% (`_diff`). See [[Update-3H]].

## 2026-11-22 — Session 157: Update-3E (idx 655,919–685,918)

Translated the whole Update-3E block (30,000 rows) with 30 subagents of 1,000 rows each (user-authorized; resumed after two usage-limit interruptions), merged in idx order into `locale/update3e.jsonl` (contiguous, 30,000 lines). A newline-count check against the source caught 521 rows with literal backslash-n; fixed before QA. `qa_check.py --locale "locale/*.jsonl"` clean (0 PROMPT_LEAK / MARKUP / EMPTY / IDX). Overall: 733,662 / 733,662 unique strings (100.00%), in-game coverage 100.00% (base) / 100.00% (`_diff`). Update-3 (v2.4) is now fully translated. Details: [[Update-3E]].

## 2026-11-16 — Session 156: Update-3F (idx 685,919–715,918)

Translated the whole Update-3F block (30,000 rows) with 30 subagents of 1,000 rows each (user-authorized; ~20 were resumed after two usage-limit interruptions), merged in idx order into `locale/update3f.jsonl` (idx contiguous, 30,000 lines). `qa_check.py --locale "locale/*.jsonl"` clean (0 PROMPT_LEAK / MARKUP / EMPTY / IDX). Overall: 703,662 / 733,662 unique strings (95.91%), in-game coverage 97.31% (base) / 100.00% (`_diff`). Only Update-3E (655,919–685,918) remains. Details: [[Update-3F]].

## 2026-11-16 — Session 155: Update-3G (idx 715,919–733,661)

Translated the whole Update-3G block (17,743 rows) with 18 subagents (user-authorized; some resumed after a usage limit), merged in idx order into `locale/update3g.jsonl`. `qa_check.py --locale "locale/*.jsonl"` clean (0 PROMPT_LEAK / MARKUP / EMPTY). Overall: 673,662 / 733,662 unique strings (91.82%), in-game coverage 94.63% (base) / 100.00% (`_diff`). Details: [[Update-3G]].

## 2026-10-09 — Session 119: Phase 13 — 1,000-row iteration (idx 304,000–304,999)

Per the user's request the iteration size was reduced to **1,000 rows** (from 3,000 requested earlier in the session, 4,000 before that). Appended **idx 304,000–304,999**; Phase 13 now contains **25,000/30,000 rows (83.33%)**. Next idx: **305,000**. No commit was created.

Primary agent only, no subagents. Source read in two 500-row chunks, translated into scratch JSONL outside the repo, merged (exactly 1,000 lines, idx sequential) and validated: merged-batch and whole-phase `qa_check.py --locale` 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. The first QA run flagged two rows, fixed: idx 304037 (stray `#After` — the `#A` must stay, so written `(#After pertempuran, ...)`) and idx 304087 (plain `<...>` stage-direction tag kept 100% English). Names, `Name丶` player names, test/dev labels kept verbatim; hour names → "Jam Yin/Mao"; no new terminology rule.

Overall: 445,704 / 461,704 unique strings (96.53%), in-game coverage 98.53%.

See [[idx-304000-304999]] and [[Phase-13]].

## 2026-10-09 — Session 118: Phase 13 — 4,000-row iteration (idx 300,000–303,999)

This iteration translated and appended **4,000 rows, idx 300,000–303,999**, the requested 4,000-row cadence for Phase 13. Phase 13 now contains **24,000/30,000 rows (80.00%)**. Next idx: **304,000**. No commit was created by this session.

The batch contains 3,204 changed translations and 796 retained names, poetic titles, developer/location labels, stat labels and opaque cases under standing conventions. Dialogue uses gue/lo; UI and narrative remain neutral. Long prose was translated in full, including the Cloud-Fan/Ember-of-East candle story, Unfated Tian and Han Xiangxun's clinic scene, Shen Yu's mirror, the Nightfall forest legend, Mo Xiaoyun and Xini's New Year story, Feng Ruzhi and Zheng E's Ever-Normal Granary scene, Zhen Gui's Bureau of Relief story, the Zou Yizhou / Yang Qianyan "Together in One Boat" tale, and the Xiao Ping'an / Zheng E letters. No new terminology rule was introduced.

Method: no subagents were used (repo rule; the user did not ask for them). The primary agent read the source in nine 350–500-row chunks, translated each into a scratch JSONL outside the repository, merged them (exactly 4,000 lines, idx strictly sequential) and validated. Rules re-applied: plain `<...>` stage-direction/emote tags kept in English (idx 300562, 303328, 303630, 303742 — the first QA run flagged these four and they were restored); `<LINK ...>`, `<IMAGE ...>` and `<Name|id|#C|n>` tags kept character-for-character with only the surrounding text translated; stray Chinese developer labels (300109, 301203, 301992, 302561, 302661) and `Name丶`-style player names kept verbatim; the repeated "Loading outfit description…" placeholder (303044) translated structurally; `s`→`d` duration shorthand applied (`60s`→`60d`, `{diff_hour:d}h`→`{diff_hour:d}j`); "Old X" without "Man" and "Senior/Junior Sister/Brother" left as-is (open questions).

Merged-batch and whole-dictionary `qa_check.py --locale` passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings (444,704 entries checked). `python tools/progress.py --write` regenerated the progress tables (the plain form crashes on the cp1252 console; use `PYTHONIOENCODING=utf-8`).

Overall: 444,704 / 461,704 unique strings (96.32%), in-game coverage 98.44%.

See [[idx-300000-303999]] and [[Phase-13]].


## 2026-10-09 — Session 117: Phase 12 — 4,000-row iteration (idx 265,000–268,999)

This iteration translated and appended **4,000 rows, idx 265,000–268,999**, the requested 4,000-row cadence for Phase 12. Phase 12 now contains **19,000/30,000 rows (63.33%)**. Next idx: **269,000**. No commit was created by this session.

The batch contains 3,037 changed translations and 963 retained names, poetic titles, developer/location labels, internal area labels, stat labels and opaque cases under standing conventions. Dialogue uses gue/lo; UI and system text remain neutral. Long prose was translated in full, including the Mohist-city weaving diary, Zhao Dali's letter, the Gu Wenqiu five-colored-cake story, Qianye and Han Xiangxun's Blissful Retreat scene, Xue Chou's backstory, Jiang Wei's ghost-marriage story, Wei Zhixi's Wolf Mountain story, Yu Xiaoyao's love-study story, the Qinghe Northern Alliance inscription and the Wang Qing / Mohist diary. No new terminology rule was introduced.

Method: no subagents were used (repo rule; the user did not ask for them). The primary agent read the source as a compact `idx<TAB>text` view with newlines escaped, translated only the rows that needed translation into nine TSV scratch files (outside the repository), and a merge script filled the retained rows from `unique_strings.jsonl`, so every idx 265,000–268,999 is present exactly once. After every chunk a check script compared the `TOKEN` multiset and newline count against the source for each translated row, so label drift or dropped tokens were caught immediately (0 findings at the end). Rules re-applied: `<...>` tags, `<LINK ...>` blocks, `<TEXT ...>` and `<IMAGE ...>` tags kept character-for-character (only the text outside them translated); `@T[...]`, `$T(...)`, `{...}`, `%s`/`%d` preserved; literal backslash-n sequences kept (idx 268330); `s`→`d` and `d`→`h` duration shorthand applied (e.g. `1s`→`1d`, `3d`→`3h`, `30d`→`30h`, `{total_day:d} d {diff_hour:d} h`→`{total_day:d} h {diff_hour:d} j`); stray Chinese developer labels and `{区域N}` placeholders kept verbatim; "Old X" without "Man" kept English (Old Jin, Old Zhang, Old Yao); "Senior/Junior Brother" and "Brother X" names left as-is.

Batch and whole-dictionary `qa_check.py --locale` passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings (440,704 entries checked). Additional checks confirmed all 4,000 sequential idx, matching literal backslash-n counts and no Cyrillic characters. `python tools/progress.py --write` regenerated the progress tables.

Overall: 440,704 / 461,704 unique strings (95.45%), in-game coverage 98.07%.

See [[idx-265000-268999]] and [[Phase-12]].

## 2026-10-09 — Session 116: Phase 12 — 4,000-row iteration (idx 261,000–264,999)

This iteration translated and appended **4,000 rows, idx 261,000–264,999**, the requested 4,000-row cadence for Phase 12. Phase 12 now contains **15,000/30,000 rows (50.00%)** — the phase is at its halfway point. Next idx: **265,000**. No commit was created by this session.

The batch contains 3,003 changed translations and 997 retained names, poetic titles, developer/location labels, stat labels and opaque tag cases under standing conventions. Dialogue uses gue/lo; UI and system text remain neutral. Long prose was translated in full, including Yingying's palace-escape storybook, the Mohist City elders' paper critiques, the Sogdian caravan/princess poem story, Niu Mang's Forsaken Quarter story, the Twin Lions' backstory, Ye Wanshan's Pagoda of Karma lore, the Boneling cat tale, and the Wang Qing / Hutuo River cutscene script. No new terminology rule was introduced.

Method: no subagents were used (repo rule; the user did not ask for them this time). The primary agent read eight 500-row chunks, wrote only the changed translations per chunk to scratch files, and a merge script filled the retained rows from `unique_strings.jsonl`, so every idx 261,000–264,999 is present exactly once. Because off-by-one idx labelling is easy in long chunks, each chunk was checked with `qa_check.py --locale` plus a heuristic (length ratio, number set and `?`/`!` ending versus source); this caught and fixed label drift in chunks 1–3, 5 and 6 before appending. Rules re-applied: a `<...>` tag wrapping a whole sentence stays 100% identical (idx 262002, 262820, 264328, 264746 kept as source; idx 262592 keeps the tag content and translates only the outside text); a stray Chinese developer label (idx 264212, 264920) is kept verbatim; `#H`/`#Y` colour tokens are preserved exactly (a `#H`→`#Y` slip at idx 264903 was caught by QA and fixed); `s`→`d` and `d`→`h` duration shorthand applied (e.g. `5#Es`→`5#Ed`, `90d`→`90h`).

Batch and whole-dictionary `qa_check.py --locale` passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings (436,704 entries checked). `python tools/progress.py --write` regenerated the progress tables.

Overall: 436,704 / 461,704 unique strings (94.59%), in-game coverage 97.71%.

See [[idx-261000-264999]] and [[Phase-12]].

## 2026-10-09 — Session 114: Phase 12 — 4,000-row target completed (idx 257,000–260,999)

This continuation translated and appended the remaining **3,000 rows, idx 258,000–260,999**. Together with the previously saved 1,000 rows (idx 257,000–257,999), the user's requested **4,000-row iteration is complete**. Phase 12 now contains **11,000/30,000 rows (36.67%)**. Next idx: **261,000**. No commit was created by this session.

The new 3,000-row batch contains 2,297 changed translations and 703 unchanged names, poetic titles, stat labels and opaque tag cases. The full iteration has 3,065 changed rows and 935 retained rows. All long prose was translated in full. Content includes Xiaobai, Maomao, Xixi, Han Tong and Shouliang, Li Zhenzhen, the Palace of Annals origin, Brant's Mohist research, letters, music-class notices, game-system instructions and combat effects. Dialogue follows gue/lo; UI stays neutral. No new terminology rule was introduced.

The user explicitly authorized multiple agents during this continuation. The primary agent translated idx 258,000–259,499; three agents independently translated disjoint 500-row ranges 259,500–259,999, 260,000–260,499 and 260,500–260,999 into scratch files outside the repository. The primary agent merged and checked the full batch before appending.

Batch and whole-dictionary `qa_check.py --locale` passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional checks confirmed all 3,000 sequential idx, opaque dollar/date placeholders, paragraph counts, literal backslash-n counts and no Cyrillic characters. Long-text length checks found no suspicious shortening; sampled lore and LINK markup were reviewed. All locale rows use LF endings. `python tools/progress.py --write` regenerated the status tables.

Overall: 430,704 / 461,704 unique strings (93.29%), in-game coverage 97.15%.

See [[idx-258000-260999]], [[idx-257000-257999]] and [[Phase-12]].

## 2026-10-09 — Session 113: Phase 13 iteration completed (idx 295,000–297,999, 3,000 remaining rows)

Completed the remaining 3,000 rows (idx 295,000–297,999) from the requested 4,000-row iteration. Combined with session 111's 1,000 rows (idx 294,000–294,999), **the full iteration is now complete: idx 294,000–297,999**. Phase 13 is now 18,000/30,000 (60.00%). Next idx: **298,000**. No commit was created.

The user explicitly authorized translator subagents for this continuation, overriding the repository's default prohibition. The primary agent translated 1,500 rows and three subagents translated 500 rows each; only the primary agent merged the results and updated the vault. 2,271 rows differ from source, and 729 retain names, poetic short titles, stat/developer labels and opaque tags under standing rules. Dialogue uses gue/lo; UI/narrative stay neutral. Long letters, lore and tournament rules were translated in full.

The merged 3,000-row batch and full locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK, MARKUP and EMPTY findings and no idx gaps or duplicates. Additional checks preserved runtime variables and newline counts. No new terminology was locked. `python -X utf8 tools/progress.py --write` refreshed the generated tables.

Overall: 427,704 / 461,704 unique strings (92.64%), in-game coverage 96.88%.

See [[idx-295000-297999]] and [[Phase-13]].

## 2026-10-09 — Session 112: Phase 12 continuation checkpoint (idx 257,000–257,999, 1,000 rows)

The user requested 4,000 rows per iteration. This session saved 1,000 rows (idx 257,000–257,999); the requested 4,000-row target remains incomplete, with 3,000 rows still required (idx 258,000–260,999). The earlier partial iteration (idx 256,000–259,999) now has 2,000 rows completed and 2,000 remaining. Phase 12 contains 8,000/30,000 rows (26.67%). Next idx: **258,000**. No commit was created.

768 rows differ from source; 232 retain names, short poetic titles, stat labels and other established verbatim cases. Content includes Xiao Yu and Wang Xun'er's long escape story, Halcyon's training incident, Shi Zhen's family shame, the Mohist City study rules, Lucky Seventeen's backstory, and Zong Qi's naming story. Long text is translated in full. Dialogue follows gue/lo; UI is neutral. No new terminology rules.

The batch and full 424,704-entry locale dictionary passed `qa_check.py --locale`: 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional validation confirmed contiguous idx, opaque placeholders, paragraph breaks, literal backslash-n sequences and no Cyrillic characters. Nonstandard `#D` and `$O` markers in idx 257429 were preserved. Locale output uses LF endings. `python tools/progress.py --write` regenerated the status tables.

Overall: 424,704 / 461,704 unique strings (91.99%), in-game coverage 96.61%.

See [[idx-257000-257999]] and [[Phase-12]].

## 2026-10-09 — Session 111: Phase 13 partial iteration (idx 294,000–294,999, 1,000 of 4,000 rows)

The user requested 4,000 rows per iteration. This session saved only the first 1,000 rows (idx 294,000–294,999); the requested iteration is **incomplete**, with 3,000 rows remaining (idx 295,000–297,999). Phase 13 is now 15,000/30,000 (50.00%). Next idx: **295,000**. No commit was created.

The batch was translated in four 250-row passes: 785 rows differ from source; 215 retain proper names, short poetic titles and other standing verbatim cases. Dialogue uses gue/lo; UI and narrative stay neutral. Long lore and letters were translated without shortening, including Ye Fashan's Lantern Festival journey, the prisoners' farewell letter, and the origin of Oblivion Crossing. Existing terminology rules were applied; no new terminology was locked.

The merged 1,000-row batch and full 423,704-row locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK, MARKUP and EMPTY findings, and no idx gaps or duplicates. A source-equality check found no unchanged rows longer than 80 characters. `python -X utf8 tools/progress.py --write` regenerated the progress tables.

Overall: 423,704 / 461,704 unique strings (91.77%), in-game coverage 96.52%.

See [[idx-294000-294999]] and [[Phase-13]].

## 2026-10-09 — Session 110: Phase 11 completion (idx 246,000–249,999, 4,000 rows)

4,000 rows translated in eight 500-row passes, QA clean (0 mismatches), appended to `locale/phase11.jsonl` (now 30,000/30,000 — **Phase 11 complete**). QA caught two `<...>` rows with translated tag text (246552, 246626); restored before append. See [[idx-246000-249999]].

Overall: 422,704 / 461,704 unique strings (91.55%), in-game coverage 96.42%.

## 2026-10-09 — Session 109: Phase 11 continuation (idx 242,000–245,999, 4,000 rows)

4,000 rows translated in eight 500-row passes (3,453 by hand; 547 names/dev labels/poetic titles/whole-sentence tag rows carried over verbatim via a default-to-source merge script), QA clean (0 mismatches), appended to `locale/phase11.jsonl` (now 26,000/30,000; next idx 246,000). QA caught five `<...>` rows with translated tag text and one split colour-span row; fixed before append. See [[idx-242000-245999]].

Overall: 418,704 / 461,704 unique strings (90.69%), in-game coverage 96.06%.

## 2026-10-09 — Session 108: Phase 13 continuation (idx 290,000–293,999, 4,000 rows)

4,000 rows translated in sixteen 250–500-row passes (2,723 by hand; 1,277 names/dev labels/whole-sentence tag rows carried over verbatim), QA clean (0 mismatches), appended to `locale/phase13.jsonl` (now 14,000/30,000; next idx 294,000). A systematic +1 idx-label slip around idx 293,005–293,018 (plus three stray spots in passes 1 and 6) was caught by QA and by a heuristic alignment/verbatim-copy/digit check and fixed before append; passes 7–8 used a per-row source-prefix anchor that fails the merge on a mislabeled idx. See [[idx-290000-293999]].

Overall: 414,704 / 461,704 unique strings (89.82%), in-game coverage 95.69%.

## 2026-10-09 — Session 107: Phase 11 continuation (idx 238,000–241,999, 4,000 rows)

Phase 11 continued with the complete 4,000-row iteration (idx 238,000–241,999), bringing the phase to **22,000/30,000 (73.33%)**. Next idx: **242,000**. Commit pending.

The batch contains 2,960 manually translated rows and 1,040 rows retaining names, poetic titles, developer labels, stat labels and opaque tags under standing conventions. NPC dialogue uses gue/lo; UI and narrative use neutral Indonesian. Long descriptions, letters and event mail were translated along with quest and system text.

The batch and complete 410,704-entry locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK, MARKUP and EMPTY findings and no idx gaps or duplicates. Additional checks confirmed engine placeholders, newline/carriage-return/backslash counts and absence of Cyrillic characters. A source-equality sweep checked long unchanged rows before append. `python -X utf8 tools/progress.py --write` regenerated the progress tables. See [[Phase-11]] and [[idx-238000-241999]].

Overall: 410,704 / 461,704 unique strings (88.95%), in-game coverage 95.32%.

## 2026-10-09 — Session 106: Phase 13 continuation (idx 286,000–289,999, 4,000 rows)

4,000 rows translated in eight 500-row passes (3,414 by hand; 586 names/dev labels/whole-sentence tag rows carried over verbatim), QA clean (0 mismatches), appended to `locale/phase13.jsonl` (now 10,000/30,000; next idx 290,000). A +1 idx label slip in idx 288595–288664 was found by an anchor-based alignment check and fixed before append. See [[idx-286000-289999]].

Overall: 406,704 / 461,704 unique strings (88.09%), in-game coverage 94.96%.

## 2026-10-09 — Session 105: Phase 12 partial iteration (idx 256,000–256,999, 1,000 rows)

The requested 4,000-row iteration (idx 256,000–259,999) is **not complete**. Only the first 1,000 rows (idx 256,000–256,999) have been finished, validated, and appended. The remaining 3,000 rows (idx 257,000–259,999) are still outstanding; the requested cadence remains 4,000 per iteration.

Phase 12 now contains 7,000/30,000 rows (23.33%). Next idx: **257,000**. The partial batch has 722 manually translated rows and 278 rows preserving names, poetic titles, developer labels, and stat labels under standing conventions. Content includes Content and Li Xiaogou's lore, the dialect lesson, Fu Luwa's letter, the village-school letter, and Feng's debate encounter. Dialogue follows gue/lo; UI remains neutral. No new terminology decisions.

The 1,000-row batch and complete 402,704-entry locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK, MARKUP, EMPTY, or IDX findings. Additional checks confirmed sequential idx, opaque placeholders, paragraph breaks, literal backslash-n sequences, and no Cyrillic characters. Image tags were retained byte-for-byte from the source. The appended batch uses LF line endings. `python tools/progress.py --write` regenerated the progress tables.

See [[Phase-12]] and [[idx-256000-256999]].

Overall: 402,704 / 461,704 unique strings (87.22%), in-game coverage 94.60%.

## 2026-10-09 — Session 104: Phase 13 continuation (idx 282,000–285,999, 4,000 rows)

4,000 rows translated in eight 500-row passes, QA clean (0 mismatches), appended to `locale/phase13.jsonl` (now 6,000/30,000; next idx 286,000). Commit `ce7fcc9`. See [[idx-282000-285999]]. Progress block regenerated with `tools/progress.py --write`.

## 2026-10-09 — Session 103: Phase 12 continuation (idx 252,000–255,999, 4,000 rows)

Phase 12 continued with 4,000 rows (idx 252,000–255,999), bringing the phase from 2,000/30,000 (6.67%) to **6,000/30,000 (20.00%)**. Next idx: **256,000**.

The batch contains 2,971 manually translated rows and 1,029 rows retaining proper names, poetic titles, developer labels, stat labels and opaque tags under the standing conventions. Dialogue uses gue/lo; UI text uses neutral Indonesian. Content includes quest instructions, system notices, skill descriptions, mail and long character lore (Zhang Huaishen, Su Wan and Long Yuntian, Wen Wuque and Yingying, Niu Mang, Oghuz, Woody and Big Smart).

The 4,000-row batch, complete 6,000-row Phase 12 and whole 401,704-entry locale dictionary passed QA with 0 PROMPT_LEAK, MARKUP or EMPTY findings and no idx gaps or duplicates. Additional checks confirmed opaque placeholders and literal backslash-n sequences were preserved, and found no Cyrillic characters. One skipped dialogue line was corrected before append; placeholder order was preserved in idx 254123. The locale file retains LF line endings.

No new core terminology decisions. See [[Phase-12]] and [[idx-252000-255999]]. `python tools/progress.py --write` regenerated the progress tables.

Overall: 401,704 / 461,704 unique strings (87.00%), in-game coverage 94.51%.

## 2026-10-09 — Session 102: Phase 11 continuation (idx 234,000–237,999, 4,000 rows)

Phase 11 continued with 4,000 rows (idx 234,000–237,999), bringing the phase from 14,000/30,000 (46.67%) to **18,000/30,000 (60.00%)**. Next idx: **238,000**.

Eight 500-row source passes produced 3,046 manually translated rows; the other 954 rows retained names, poetic titles, developer labels, stat labels and whole-tag text verbatim under the standing conventions. The merged 4,000-row batch and the complete 393,704-entry locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK, MARKUP or EMPTY findings and no idx gaps or duplicates. Escape counts (newlines, carriage returns and backslashes) matched the source for every batch row. Four missed dialogue lines and three prose slips were corrected before append.

Content includes dialogue and quest instructions, UI/system text, gear and skill descriptions, promotion/compensation mails, contest rules, and long character lore (Wei Zhixi, Di Juan, Kuang Anshi, Gu Le, Xiuxiu and Granny Turtle). No new core terminology decisions; see [[Phase-11]] and [[idx-234000-237999]]. `python -X utf8 tools/progress.py --write` regenerated the progress tables.

Overall: 393,704 / 461,704 unique strings (85.27%), in-game coverage 93.78%.

## 2026-10-09 — Session 101: Phase 11 continuation (idx 230,000–233,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 11 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 11 advanced from 10,000/30,000 to **14,000/30,000 (46.67%)**, resuming at idx 230,000.
Eight 500-row passes (3,381 rows by hand; names/dev labels/titles/tags carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase11.jsonl` and the whole dictionary. Only prose typos were fixed before append (no token slips); the post-merge sweep found no skipped sentences and 0 Cyrillic characters. No new terminology decisions.
Overall: 389,704 / 461,704 unique strings (84.41%), in-game coverage 93.42%. Details in [[Current-Status]] and [[Phase-11]].

## 2026-10-09 — Session 100: Phase 11 continuation (idx 226,000–229,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 11 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 11 advanced from 6,000/30,000 to **10,000/30,000 (33.33%)**, resuming at idx 226,000.
Eight 500-row passes (3,309 rows by hand; names/dev labels/titles/tags carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of seven passes (pass 3 flagged two whole-sentence `<…>` rows, restored verbatim), then 0 mismatches for the merged batch, `locale/phase11.jsonl` (10,000 lines) and the whole dictionary. Slips fixed before append: formal `Anda` in three developer mails (→ `kamu`), `Haver` → `Oat` (226956).
Overall: 385,704 / 461,704 unique strings (83.54%), in-game coverage 93.05%. Details in [[Current-Status]] and [[Phase-11]].

## 2026-10-09 — Session 99: Phase 11 continuation (idx 222,000–225,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 11 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 11 advanced from 2,000/30,000 to **6,000/30,000 (20.00%)**, resuming at idx 222,000.
Eight 500-row passes (about 2,961 rows by hand; names/dev labels/card names/titles carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of all eight passes, the merged batch, `locale/phase11.jsonl` (6,000 lines) and the whole dictionary. One slip caught before append by the post-merge sweep: the translation of 224385 had been labelled 224384 (overridden through `f1.txt`).
Overall: 381,704 / 461,704 unique strings (82.67%), in-game coverage 92.69%. Details in [[Current-Status]] and [[Phase-11]].

## 2026-10-09 — Session 98: Phase 14 completed (idx 336,000–339,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" (resumed after an interruption with "lanjutkan progress yang terhenti") — Phase 14 advanced from 26,000/30,000 to **30,000/30,000 (100.00%) — complete**, resuming at idx 336,000.
Eight 500-row passes (about 3,060 rows by hand; names/dev labels/card names/titles carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of all eight passes, the merged batch, `locale/phase14.jsonl` (30,000 lines) and the whole dictionary. Slips caught before append: one untranslated prefix outside a `<…>` tag (336759) and three skipped sentences (337453, 339178, 339289). The session was interrupted after pass 6 and resumed from the scratch pass files without loss.
Overall: 377,704 / 461,704 unique strings (81.81%), in-game coverage 92.31%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-08 — Session 97: Phase 14 continuation (idx 332,000–335,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 14 advanced from 22,000/30,000 to **26,000/30,000 (86.67%)**, resuming at idx 332,000.
Eight 500-row passes (about 3,000 rows by hand; names/dev labels/whole-sentence `<...>` rows carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of seven passes (one `#Y`→`#E` slip in pass 4, 333583, fixed before appending), the merged batch, `locale/phase14.jsonl` (26,000 lines) and the whole dictionary. Slips fixed before appending: a real line break instead of `\n` (332966) and the `#Y`/`#E` slip (333583).
Overall: 373,704 / 461,704 unique strings (80.94%), in-game coverage 91.95%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-08 — Session 96: Phase 14 continuation (idx 328,000–331,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 14 advanced from 18,000/30,000 to **22,000/30,000 (73.33%)**, resuming at idx 328,000.
Eight 500-row passes (3,329 rows by hand; names/dev labels/whole-sentence `<...>` rows carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass (one broken override line in pass 3 fixed), the merged batch, `locale/phase14.jsonl` (22,000 lines) and the whole dictionary. Slips fixed before appending: a decimal comma inside a colour span (329123), a garbled pun (329044) and two skipped sentences (329456, 331221).
Overall: 369,704 / 461,704 unique strings (80.07%), in-game coverage 91.57%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-08 — Session 95: Phase 14 continuation (idx 324,000–327,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 14 advanced from 14,000/30,000 to **18,000/30,000 (60.00%)**, resuming at idx 324,000.
Eight 500-row passes (about 3,500 rows by hand; names/dev labels/whole-sentence `<...>` rows carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase14.jsonl` (18,000 lines) and the whole dictionary. Slips fixed before appending: a dropped `#Y` (324503), a typo (327787), two skipped sentences (326529, 327442) and a formal `Anda` in a system line (327008).
Overall: 365,704 / 461,704 unique strings (79.21%), in-game coverage 91.21%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-08 — Session 94: Phase 14 continuation (idx 320,000–323,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 14 advanced from 10,000/30,000 to **14,000/30,000 (46.67%)**, resuming at idx 320,000.
Eight 500-row passes (3,355 rows by hand; 645 names/dev labels/raw Chinese labels/whole-sentence `<...>` rows carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches for every pass except pass 4 (two MARKUP slips fixed before appending), the merged batch, `locale/phase14.jsonl` (14,000 lines) and the whole dictionary. Two decimal-comma slips inside colour spans and three skipped sentences fixed before appending.
Overall: 361,704 / 461,704 unique strings (78.34%), in-game coverage 90.84%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-07 — Session 93: Phase 14 continuation (idx 316,000–319,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 14 advanced from 6,000/30,000 to **10,000/30,000 (33.33%)**, resuming at idx 316,000.
Eight 500-row passes (3,397 rows by hand; 603 names/dev labels/raw Chinese labels/card names carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` **0 mismatches on the first run** for every pass, the merged batch, `locale/phase14.jsonl` (10,000 lines) and the whole dictionary. Two slips fixed before appending (a duplicated idx label 316160→316159, and `4 of Clubs` restored verbatim per precedent); one MALFORMED merge line (318746) re-supplied through an override file.
Overall: 357,704 / 461,704 unique strings (77.47%), in-game coverage 90.48%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-07 — Session 92: Phase 14 continuation (idx 312,000–315,999, 4,000 rows)

Request: "Aku ingin melanjutkan phase 14 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — Phase 14 advanced from 2,000/30,000 to **6,000/30,000 (20.00%)**, resuming at idx 312,000 (the first 4,000-row iteration of this phase).
Eight 500-row passes (3,375 rows by hand; ~625 names/dev labels/raw Chinese-Japanese labels carried over verbatim) merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches for the merged batch, `locale/phase14.jsonl` and the whole dictionary. Three whole-sentence `<...>` rows (313188, 313931, 313969) were translated by mistake, flagged by the per-pass QA run and restored verbatim before appending.
Overall: 353,704 / 461,704 unique strings (76.61%), in-game coverage 90.13%. Details in [[Current-Status]] and [[Phase-14]].

## 2026-10-06 — Session 91: Phase 10 completed (idx 218,000–219,999, 2,000 rows)

Final iteration of Phase 10 (request: "Aku ingin melanjutkan phase 10 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya" — only 2,000 rows remained, so the batch was cut at the phase boundary instead of spilling into Phase 11's file). Four 500-row passes (about 1,600 rows by hand; ~400 Pinyin names, dev/scene labels, gear labels, `丶`/`丨` name rows, whole-sentence `<...>` rows carried over verbatim), merged (2,000 lines, idx strictly sequential), `tools/qa_check.py --locale` 0 mismatches on the first run for every pass, the merged batch, `locale/phase10.jsonl` (30,000 lines, idx 190,000–219,999, no gaps/duplicates) and the whole 349,704-entry dictionary; appended LF (0 CR). Four `Anda` slips in NPC speech and two typos were fixed through override files before the merge. Phase 10 moved from 28,000/30,000 to **30,000/30,000 (100.00%) — complete**. Overall: 349,704 / 461,704 unique strings (75.74%), in-game coverage 89.76%. Details: [[idx-218000-219999]].

## 2026-10-06 — Session 90: Phase 10 batch (idx 214,000–217,999, 4,000 rows)

Fifth 4,000-row iteration of Phase 10 (same cadence as sessions 87–89; request: "Aku ingin melanjutkan phase 10 dengan 4000 per iterasi. Jangan lupa update obsidian vaultnya"). Eight 500-row passes (2,879 rows written by hand; the other 1,121 — Pinyin names, dev/scene labels, gear labels, raw Chinese labels, whole-sentence `<...>` rows 214856/216847, `[Placeholder for sentence 19]` 217943, poetic titles — left verbatim by the merge script), merged and validated with `qa_check.py --locale` (**0 mismatches on the first run** for every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary). Phase 10 moved from 24,000/30,000 (80.00%) to **28,000/30,000 (93.33%)**; idx 218,000–219,999 remain. One wording slip (`Thunderous Bloom: Tome` → verbatim, per precedent) was fixed before the QA run; the post-merge sweep (364 rows still equal to source, ≥4 words) found only names/labels/tags. No new core terminology decisions.
Overall: 347,704 / 461,704 unique strings (75.31%), in-game coverage 89.57%. Details in [[Current-Status]] and [[Phase-10]].

## 2026-10-06 — Session 89: Phase 10 batch (idx 210,000–213,999, 4,000 rows)

Fourth 4,000-row iteration of Phase 10 (same cadence as sessions 87–88; request: "Aku ingin melanjutkan phase 10 dengan 4000 per iterasi"). Eight 500-row passes (3,261 rows written by hand; the other 739 — Pinyin names, dev/scene labels, `Tier N X Piece`/`Common|Supreme: Tier N X` gear labels, raw Chinese labels, whole-sentence `<...>` rows, poetic titles — carried over verbatim by the merge script), merged and validated with `qa_check.py --locale` (5 MARKUP slips caught by the per-pass check and fixed before appending; 0 mismatches for the merged batch, `locale/phase10.jsonl` and the whole 343,704-entry dictionary), appended to `locale/phase10.jsonl` → 24,000/30,000 (80.00%). Process notes: scripts rewritten with the Write tool (empty scratchpad); each pass merged and QA-checked right after writing; post-merge sweep of rows still equal to source (343 rows with ≥4 words) found only names, dev/scene labels, gear labels and stat lines, 0 Cyrillic; file stayed LF; `python tools/progress.py --write` was used. Overall: 343,704 / 461,704 unique strings (74.44%), in-game coverage 89.21%. Details: [[Phase-10]]. Next: Phase 10 from idx 214,000.

## 2026-10-06 — Session 88: Phase 10 batch (idx 206,000–209,999, 4,000 rows)

Third 4,000-row iteration of Phase 10 (same cadence as session 87). Eight 500-row passes (1,032 of the 4,000 rows left verbatim: names, dev/scene labels, gear labels, raw Chinese labels, whole-sentence `<...>` row 206023, poetic titles), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass for every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary), appended to `locale/phase10.jsonl` → 20,000/30,000 (66.67%). Process notes: scripts written via the Write tool; a typed `#F` (207229) and an ambiguous `Ambil tahu` (209006) fixed through override files before merging; post-merge sweep found two skipped sentences (206028, 206128) fixed before appending; file stayed LF. Overall: 339,704 / 461,704 unique strings (73.58%), in-game coverage 88.84%. Details: [[Phase-10]]. Next: Phase 10 from idx 210,000.

## 2026-10-05 — Session 87: Phase 10 batch (idx 202,000–205,999, 4,000 rows)

Second 4,000-row iteration of Phase 10 after the 2,000-row cadence of sessions 84–86. Eight 500-row passes (586 of the 4,000 rows left verbatim: names, dev/scene labels, gear labels, raw Chinese labels, whole-sentence `<...>` rows), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass for every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary), appended to `locale/phase10.jsonl` → 16,000/30,000 (53.33%). Process notes: scripts written via the Write tool; one typo (idx 202497) fixed through an override file; post-merge sweep found no skipped sentence; file stayed LF. Overall: 335,704 / 461,704 unique strings (72.71%), in-game coverage 88.48%. Details: [[Phase-10]]. Next: Phase 10 from idx 206,000.

## 2026-10-03 — Session 75: Phase 15 completed (idx 366,000–369,999, 4,000 rows)

Seventh and last 4,000-row iteration of Phase 15. Eight 500-row passes (about 3,390 rows written by hand, 610 left verbatim: names, `Common: Tier N X` gear labels, dev/test-scene/region labels, raw Chinese labels, poetic item titles, whole-sentence `<...>` rows), merged (4,000 lines, idx strictly sequential 366,000–369,999) and validated with `qa_check.py --locale` (one markup slip at idx 366248 — a whole-sentence `<...>` tag had been translated — fixed in the scratch file before appending; 0 mismatches afterwards for the merged batch and the 293,704-entry dictionary), appended to `locale/phase15.jsonl` → 30,000/30,000 (100.00%), **Phase 15 complete**. Scratch scripts rewritten with the Write tool (the first bash-heredoc `dump.py` lost its backslashes and was caught at once); no realignment needed; the post-merge sweep found only names/dev labels/titles/stat strings, 0 Cyrillic. No new terminology decisions — see [[Phase-15]] / [[idx-366000-369999]]. Overall: 293,704 / 461,704 unique strings (63.61%), in-game coverage 84.63%. Next: Phase 9 from idx 162,000 (phases 9–14 each stand at 2,000/30,000).

## 2026-10-03 — Session 74: Phase 15 batch (idx 362,000–365,999, 4,000 rows)

Sixth 4,000-row iteration of Phase 15. Eight 500-row passes (about 1,057 of the 4,000 rows still equal to source after the merge — names, `Tier N X: Piece` gear labels, dev/test-scene labels, pinyin-with-tones labels, poetic item titles, whole-sentence `<...>` rows, stat-only strings), merged (4,000 lines, idx strictly sequential 362,000–365,999) and validated with `qa_check.py --locale` (one markup slip at idx 362624 — a plain `<…>` tag had been translated — fixed in the scratch file before appending; 0 mismatches afterwards for all eight passes, the merged batch, and the 289,704-entry dictionary), appended to `locale/phase15.jsonl` → 26,000/30,000 (86.67%). The merge script now normalises literal `
` in the guard prefix (a prefix typed `
Insole` never matched a source starting with a real newline and had silently left idx 362527 untranslated); a skipped long sentence (idx 365937) was caught by the post-merge sweep. No new terminology decisions — see [[Phase-15]] / [[idx-362000-365999]]. Overall: 289,704 / 461,704 unique strings (62.75%), in-game coverage 84.27%.

## 2026-10-03 — Session 73: Phase 15 batch (idx 358,000–361,999, 4,000 rows)

Fifth 4,000-row iteration of Phase 15. Eight 500-row passes (582 of the 4,000 rows left verbatim: names, `Tier N X: Piece` gear labels, dev/test-scene/region labels, raw Chinese dev labels, poetic item titles, whole-sentence `<...>` rows), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass for every pass, the merged batch and the whole dictionary), appended to `locale/phase15.jsonl` → 22,000/30,000 (73.33%). Process notes: scratch scripts rewritten with the Write tool; each pass dumped to a UTF-8 file and read with `Read` (console output hit cp1252/truncation limits); no realignment needed; rows copied instead of translated (idx 358813, 358877, 361626) were caught by the post-merge sweep and patched through override files before appending; file stayed LF. Overall: 285,704 / 461,704 unique strings (61.88%), in-game coverage 83.91%. Details: [[Phase-15]]. Next: Phase 15 from idx 362,000.

## 2026-10-03 — Session 72: Phase 15 batch (idx 354,000–357,999, 4,000 rows)

Fourth 4,000-row iteration of Phase 15. Eight 500-row passes (992 of the 4,000 rows left verbatim: names, `Tier N X: Piece` gear labels, dev/test-scene/region labels, raw Chinese/Japanese dev labels, poetic item titles, whole-sentence `<...>` rows), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass for every pass, the merged batch and the whole dictionary), appended to `locale/phase15.jsonl` → 18,000/30,000 (60.00%). Process notes: pass 1 drifted +1 from idx 354097 and the ±4-idx prefix guard auto-realigned 313 rows; the post-merge sweep caught three skipped sentences (idx 355760, 356726, 357586) which were translated before appending; a heredoc again turned `\n` into real line breaks (idx 356726) and was fixed via the Edit tool; `merge.py` now prints a realign count instead of one line per row; file stayed LF. Overall: 281,704 / 461,704 unique strings (61.01%), in-game coverage 83.54%. Details: [[Phase-15]]. Next: Phase 15 from idx 358,000.

## 2026-10-03 — Session 71: Phase 15 batch (idx 350,000–353,999, 4,000 rows)

Third 4,000-row iteration of Phase 15. Eight 500-row passes (576 of the 4,000 rows left verbatim: names, `Tier N X: Piece` gear labels, dev/test-scene labels, raw Chinese dev labels, poetic item titles), merged and validated with `qa_check.py --locale`, appended to `locale/phase15.jsonl` → 14,000/30,000 (46.67%). QA found two markup slips (idx 350795: `#The…`/`#Previously…` are `#T`/`#P` format-code tokens and must keep their letters; idx 352415: plain `<muttering>` tag translated) — fixed before appending. Process notes: scratch scripts rewritten with the Write tool, no realignment needed, heredoc-drops-backslashes bug avoided by using Edit for scratch changes; file stayed LF. Overall: 277,704 / 461,704 unique strings (60.15%), in-game coverage 83.18%. Details: [[Phase-15]]. Next: Phase 15 from idx 354,000.

## 2026-10-02 — Session 70: Phase 15 batch (idx 346,000–349,999, 4,000 rows)

Second 4,000-row iteration of Phase 15. Eight 500-row passes (565 of the 4,000 rows left verbatim: names, `Tier N X: Piece` gear labels, dev/test-scene labels, raw Chinese dev labels, whole-sentence `<...>` rows), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass throughout), appended to `locale/phase15.jsonl` → 10,000/30,000 (33.33%). Process notes: dump/merge scratch scripts rewritten with the Write tool; one 3-row realignment (idx 346495–346497) auto-corrected by the prefix guard, two harmless prefix typos; no skipped rows in the post-merge sweep; file stayed LF. Overall: 273,704 / 461,704 unique strings (59.28%), in-game coverage 82.82%. Details: [[Phase-15]]. Next: Phase 15 from idx 350,000.

## 2026-10-02 — Session 69: Phase 15 batch (idx 342,000–345,999, 4,000 rows)

First 4,000-row iteration of Phase 15 (the phase previously held only its 2,000-row starter batch). Eight 500-row passes (575 of the 4,000 rows left verbatim: names, `Tier N X: Piece` gear labels, dev/test-scene labels, whole-sentence `<...>` rows), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass throughout), appended to `locale/phase15.jsonl` → 6,000/30,000 (20.00%). Process notes: dump/merge scratch scripts rewritten with the Write tool (new scratchpad); a mistyped `#a66829` colour tag (idx 345156) fixed before the QA run; post-merge sweep found only intentional carry-overs. Overall: 269,704 / 461,704 unique strings (58.41%), in-game coverage 82.45%. Details: [[Phase-15]]. Next: Phase 15 from idx 346,000.

## 2026-10-02 — Session 68: Phase 8 completed (idx 156,000–159,999, 4,000 rows)

Sixth and final 4,000-row iteration of Phase 8. Eight 500-row passes, merged and validated with `qa_check.py --locale` (one MARKUP mismatch in pass 1 — a `#Y…#E` tag mistyped as `#M` at idx 156332 — fixed before appending), appended to `locale/phase8.jsonl` → **30,000/30,000 (100.00%)**; Phase 8 is done. Process notes: dump script prints one escaped line per row so each pass fits one `Read`; warn-only prefix guard tolerated a Cyrillic homoglyph in one prefix; post-merge sweep caught one skipped dev note (idx 156440). Overall: 265,704 / 461,704 unique strings (57.55%), in-game coverage 82.08%. Details: [[Phase-8]]. Next: Phase 9 from idx 162,000.

## 2026-10-02 — Session 67: Phase 8 batch (idx 152,000–155,999, 4,000 rows)

Fifth 4,000-row iteration of Phase 8. Eight 500-row passes (967 of the 4,000 rows left verbatim: names, usernames, dev/gear/location labels, whole-sentence `<...>` rows), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass), appended to `locale/phase8.jsonl` → 26,000/30,000 (86.67%). Process notes: scripts written via the Write tool (bash heredocs drop backslashes); merge script warns instead of aborting on unresolved prefixes; one skipped row (idx 154321) caught by the post-merge sweep and patched. Overall: 261,704 / 461,704 unique strings (56.68%), in-game coverage 81.71%. Details: [[Phase-8]].

## 2026-10-01 — Session 66: Phase 8 batch (idx 148,000–151,999, 4,000 rows)

Fourth 4,000-row iteration of Phase 8. Eight 500-row passes (843 of the 4,000 rows left verbatim: names, usernames, dev/gear labels), merged and validated with `qa_check.py --locale` (0 mismatches), appended to `locale/phase8.jsonl` → 22,000/30,000 (73.33%). Process notes: a literal-`
` bug in the scratch merge script was caught after pass 4 (idx 149558) and fixed with passes 1–4 re-merged; `#EAffects` tokenizes as the colour `#EAffec` (kept glued); three prefix typos stopped by the guard. Overall: 257,704 / 461,704 unique strings (55.82%), in-game coverage 81.35%. Details: [[Phase-8]].

## 2026-10-01 — Session 65: Phase 8 batch (idx 144,000–147,999, 4,000 rows)

Third 4,000-row iteration of Phase 8. Eight 500-row passes (941 of the 4,000 rows left verbatim: names, usernames, dev/gear labels), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass throughout), appended to `locale/phase8.jsonl` → 18,000/30,000 (60.00%). Only process hiccups: two source-prefix typos in the scratch files (guard aborted the row, fixed by retyping). Overall: 253,704 / 461,704 unique strings (54.95%), in-game coverage 80.79%. Details: [[Phase-8]].

## 2026-09-30 — Session 64: Phase 8 batch (idx 140,000–143,999, 4,000 rows)

Second 4,000-row iteration. Eight 500-row passes (1,484 of the 4,000 rows left verbatim: names, usernames, dev/gear labels), merged and validated with `qa_check.py --locale` (0 mismatches on the first pass throughout), appended to `locale/phase8.jsonl` → 14,000/30,000 (46.67%). Merge script gained `
` decoding; appended file normalised to LF. Overall: 249,704 / 461,704 unique strings (54.08%), in-game coverage 80.09%. Details: [[Phase-8]].

## 2026-09-30 — Session 63: Phase 8 batch (idx 136,000–139,999, 4,000 rows)

Cadence raised to 4,000 rows per iteration. Eight 500-row passes, merged and validated (0 mismatches; one stray
`#E` at idx 137224 fixed on the way), appended to `locale/phase8.jsonl` → 10,000/30,000 (33.33%). Pass 1 used
bare idx labels and drifted; passes 2–8 used source-prefix guards with auto-correct in the merge script. Overall:
245,704 / 461,704 unique strings (53.22%), in-game coverage 79.41%. (Sessions 51–62 were logged only in
[[Current-Status]] and the per-phase logs.) Details: [[Phase-8]].

## 2026-09-27 — Session 50: Phase 16 completed (idx 391,000–399,999, 9,000 rows)

Phase 16 finished in full: the remaining 9,000 rows (idx 391,000–399,999,
thirty-six 250-row scratch passes, each validated with `tools/qa_check.py
--locale` before appending) written to `locale/phase16.jsonl`, taking Phase
16 from 70.00% to **100.00% (30,000/30,000)** — user requested finishing
the phase in full this session ("Aku ingin menyelesaikan phase 16"), in one
sitting (spanning a context-compaction boundary and a usage-limit pause,
both resumed cleanly from the last-appended idx). Five `MARKUP` mismatches
across the 36 passes, all `<...>`-wrapped stage directions/asides
translated instead of kept verbatim per Quick-Reference §6 rules 1/3 (idx
396555, 396635, 396662, 397496, 399972), each corrected and re-validated at
0 mismatches before appending. One non-QA issue also caught: an unescaped
`"` inside a JSON string value in the idx 397721 batch file, found by a
`json.loads` sanity pass before `qa_check.py` ran, fixed by escaping it.
Full-dictionary check (217,704 entries) came back clean. Overall:
217,704/461,704 (47.15%), in-game coverage 74.54%.

## 2026-09-26 — Session 41: Phase 17 completed (idx 424,000–429,886, 5,887 rows)

Phase 17 finished in full: the remaining 5,887 rows (idx 424,000–429,886,
thirteen ~250–500-row scratch passes merged into four batches) appended to
`locale/phase17.jsonl`, taking Phase 17 from 80.30% to **100.00%
(29,887/29,887)** — user requested finishing the phase in full this
session, in one sitting. One `MARKUP` mismatch across all thirteen passes
(idx 429562, a plain `<Crying out in despair>` stage-direction tag
translated instead of kept verbatim per Quick-Reference §6 rule 1),
corrected and re-validated at 0 mismatches before appending. Full-dictionary
check (182,704 entries) came back clean. Overall: 182,704/461,704 (39.57%),
in-game coverage 70.75%.

## 2026-09-26 — Session 39: Phase 17 batch (idx 420,000–421,999, 2,000 rows)

Phase 17, one 2,000-row batch (idx 420,000–421,999, four ~500-row scratch
passes, merged and validated as one batch) appended to `locale/phase17.jsonl`,
taking Phase 17 from 66.92% to 73.61% (22,000/29,887) — user requested 2,000
rows/session and an Obsidian vault update regardless of size. Two `MARKUP`
mismatches on the first pass (idx 420159 and idx 421491, both `<...>` tags
translated instead of kept verbatim per Quick-Reference §6 rules 1/3),
corrected and re-validated at 0 mismatches before appending. Full-dictionary
check (174,817 entries) came back clean. Overall: 174,817/461,704 (37.86%),
in-game coverage 70.03%.

## 2026-09-26 — Session 36: Phase 15 started (idx 340,000–341,999, 2,000 rows)

Phase 15, first batch: idx 340,000–341,999 (2,000 rows, four ~500-row
scratch passes, merged and validated as one batch) written to new file
`locale/phase15.jsonl`, taking Phase 15 from 0% to 2,000/30,000 (6.67%) —
user requested 2,000 rows/session and an Obsidian vault update every
iteration, no matter what. One token mismatch found and fixed (idx 341885,
a `<...>` full-sentence tag translated instead of kept verbatim). Overall:
166,817/461,704 unique strings (36.13%), in-game coverage 69.30%. See
[[Current-Status]] for full details.

## 2026-09-25 — Session 35: Phase 14 started (idx 310,000–311,999, 2,000 rows)

Phase 14, first batch: idx 310,000–311,999 (2,000 rows, nine ~250-row
scratch passes, merged and validated as one batch) written to new file
`locale/phase14.jsonl`, taking Phase 14 from 0% to 2,000/30,000 (6.67%) —
user requested 2,000 rows/session and an Obsidian vault update every
iteration, no matter what. 5 token/placeholder mismatches on the first
pass (three plain `<...>` tags and one long war-letter `<...>` tag
translated instead of kept verbatim per Quick-Reference §6 rule 3, and one
stray unclosed `#Y` tag dropped in a skill description) — all corrected,
re-validated at 0 mismatches. Overall: 164,817/461,704 (35.70%), in-game
coverage 69.12%.

## 2026-09-25 — Session 33: Phase 12 started (idx 250,000–251,999, 2,000 rows)

Phase 12, first batch: idx 250,000–251,999 (2,000 rows, nineteen
~100–300-row scratch passes, merged and validated as one batch) written to
new file `locale/phase12.jsonl`, taking Phase 12 from 0% to 2,000/30,000
(6.67%) — user requested 2,000 rows/session and an Obsidian vault update
every iteration, no matter what, continuing the batch size from prior
sessions. 0 token/placeholder mismatches on the first pass. Overall:
160,817/461,704 (34.83%), in-game coverage 68.76%.

## 2026-09-25 — Session 32: Phase 11 started (idx 220,000–221,999, 2,000 rows)

Phase 11, first batch: idx 220,000–221,999 (2,000 rows, seven ~300-row
scratch passes, merged and validated as one batch) written to new file
`locale/phase11.jsonl`, taking Phase 11 from 0% to 2,000/30,000 (6.67%) —
user requested 2,000 rows/session and an Obsidian vault update every
iteration, no matter what. Found and fixed 4 plain `<...>` tag mismatches
(idx 220718, 220744, 220840, 221600 — translated instead of kept verbatim
per Quick-Reference §6 rule 1/3). Kept two non-source-text dev artifacts
verbatim (idx 220244 "佛光顶路牌区域4", idx 221469 "郑鄂红色路牌区域2"), consistent
with the idx 411158 precedent. No new terminology decisions — every case
matched an existing [[Quick-Reference]] entry. Full cross-file
`qa_check.py --locale "locale/*.jsonl"` (158,817 entries) came back clean.

Overall: 158,817/461,704 unique strings (34.40%), in-game coverage 68.58%.
Phase 17 was not touched this session.

## 2026-09-25 — Session 31: Phase 10 started (idx 190,000–191,999, 2,000 rows)

Phase 10, first batch: idx 190,000–191,999 (2,000 rows, six ~300-row
scratch passes, merged and validated as one batch) written to new file
`locale/phase10.jsonl`, taking Phase 10 from 0% to 2,000/30,000 (6.67%) —
user requested 2,000 rows/session and an Obsidian vault update every
iteration, no matter what. Found and fixed 7 plain `<...>` tag mismatches
(idx 190245, 190721, 190767, 190797, 191235, 191285, 191820 — translated
instead of kept verbatim per Quick-Reference §6 rule 1/3). No new
terminology decisions — every case matched an existing [[Quick-Reference]]
entry. Full cross-file `qa_check.py --locale "locale/*.jsonl"` (156,817
entries) came back clean.

Overall: 156,817/461,704 unique strings (33.96%), in-game coverage 68.39%.
Phase 17 was not touched this session.

## 2026-09-25 — Session 29: Phase 17 batch (idx 412,000–413,999, 2,000 rows)

Phase 17: idx 412,000–413,999 (2,000 rows, seven ~300-row scratch passes,
merged and validated as one batch) appended to `locale/phase17.jsonl`,
taking Phase 17 from 12,000/29,887 (40.15%) to 14,000/29,887 (46.84%) —
user requested 2,000 rows/session, continuing the
batch size set in prior sessions. Found and fixed 3 plain `<...>` tag
mismatches (idx 412355, 412645, 412773 — translated instead of kept
verbatim per Quick-Reference §6). Kept two non-source-text dev artifacts
verbatim (idx 412715 Chinese location label, idx 412716 leaked SSE/API log
line) and one leaked QA/dev string (idx 413051), consistent with the
idx 411158/411753 precedent from session 28. Overall: 152,817/461,704
(33.10%), in-game coverage 68.02%.

## 2026-09-25 — Session 27: Phase 9 started (idx 160,000–161,999, 2,000 rows)

Phase 9, first batch: idx 160,000–161,999 (2,000 rows, delivered in one
session as four 500-row scratch passes, merged and validated as one batch
before writing) translated and written to new file `locale/phase9.jsonl`,
taking Phase 9 from 0/30,000 to 2,000/30,000 (6.67%) — user requested
2,000-row/session batches going forward, continuing the pace set in session
26, plus updating the Obsidian vault every iteration. 2 token/placeholder
mismatches found and fixed in the merged batch: idx 160369 and idx 161975,
both plain `<...>` tags wrapping a full sentence, translated instead of
kept verbatim per Quick-Reference §6 rule 3. Both corrected; re-validated
at 0 mismatches before writing. Full-file and cross-file validation both
came back clean (148,817 entries). No new terminology decisions.

## 2026-09-25 — Session 26: Phase 8 started (idx 130,000–131,999, 2,000 rows)

Phase 8, first batch: idx 130,000–131,999 (2,000 rows, delivered in one
session as four 500-row scratch passes, merged and validated as one batch
before writing) translated and written to new file `locale/phase8.jsonl`,
taking Phase 8 from 0/30,000 to 2,000/30,000 (6.67%) — user requested
2,000-row/session batches going forward starting with this phase. 4 token/
placeholder mismatches found and fixed in the merged batch: idx 130440 (a
`#Y...#E` tag mistyped as `#D...#E`), idx 130627 and idx 131540 (two plain
`<...>` tags — `<yawn>`, `<labored breathing>` — translated instead of kept
verbatim per Quick-Reference §6 rule 1), and idx 130966 (a non-standard
`#guild members#E` tag tokenized as bare `#g`, rewritten with a `#Y` prefix
instead of preserving the source's exact `#g`). All four corrected;
re-validated at 0 mismatches before writing. Full-file and cross-file
validation both came back clean (146,817 entries). No new terminology
decisions.

## 2026-09-25 — Session 25: Phase 7 started (idx 100,000–102,999, 3,000 rows)

Phase 7, first batch: idx 100,000–102,999 (3,000 rows, delivered in one
session as ten ~300-row sub-batches, merged and validated as one batch
before writing) translated and written to new file `locale/phase7.jsonl`,
taking Phase 7 from 0/30,000 to 3,000/30,000 (10.00%) — user requested
3,000-row/session batches going forward for this phase too. 1 token/
placeholder mismatch found and fixed in the merged batch (idx 102208 — a
`#N` tag mistyped as `#Y`). Corrected; re-validated at 0 mismatches before
writing. Full-file and cross-file validation both came back clean (144,817
entries). No new terminology decisions.

## 2026-09-25 — Session 24: Phase 17, batch (idx 407,000–409,999, 3,000 rows)

Phase 17, idx 407,000–409,999 (3,000 rows, delivered in one session as ten
~300-row sub-batches, merged and validated as one batch before appending)
translated and appended to `locale/phase17.jsonl`, taking Phase 17 from
7,000/29,887 (23.42%) to 10,000/29,887 (33.46%). 2 token/placeholder
mismatches found and fixed in the merged batch (idx 408822 and idx 409239
— plain `<...>` tags wrapping a full sentence, translated instead of kept
verbatim per Quick-Reference §6 rule 3). Both corrected; re-validated at 0
mismatches before appending. Full-file and cross-file validation both came
back clean (141,817 entries). No new terminology decisions.

## 2026-09-24 — Session 22: Phase 6 completed (idx 94,000–99,999, 6,000 rows)

Phase 6, idx 94,000–99,999 (6,000 rows, the entire remaining tail of the
phase) translated and appended to `locale/phase6.jsonl` across six
1,000-row sub-batches within one continuous session, taking Phase 6 from
44,000/50,000 (88.00%) to **50,000/50,000 (100%) — Phase 6 is now fully
complete.** Each sub-batch was translated, validated, and appended
progressively rather than in one giant pass. 3 token/placeholder
mismatches found and fixed across the six sub-batches (idx 95432 — a
dangling unclosed source `#Y` tag mistakenly closed during translation,
adding a token not in the source; idx 96006 and idx 96060 — hex-color tag
values mistyped, `#ffc89c` instead of source's `#ffc89a`, and an extra
`#E`) — 0 mismatches on final validation. Full-file check:
`locale/phase6.jsonl` 50,000 lines, idx 50,000–99,999, no gaps/duplicates.
Cross-file check across all `locale/*.jsonl` (135,817 lines): 0 leaks, 0
markup mismatches, 0 empty translations. Overall: 135,817/461,704 unique
strings (29.42%), in-game coverage 66.06%. See [[Current-Status]] for full
content summary. Phase 17 (13.38%, 4,000/29,887) is now the only active
phase remaining.

## 2026-09-24 — Session 21: Phase 6, batch 34 (full 3,000 rows)

Phase 6, idx 91,000–93,999 (3,000 rows) translated and appended to
`locale/phase6.jsonl`, taking Phase 6 to 44,000/50,000 (88.00%). User
requested 3,000 rows/iteration up front ("tiap iterasi 3000 string ...
langsung 3000 baris apapun yang terjadi"); delivered as one continuous
session in six 500-row scratch passes, merged into a single batch file,
merge-integrity-checked (3,000 unique sequential idx, no gaps/duplicates),
then validated as a whole before appending. 1 token/placeholder mismatch
found and fixed (idx 91400, a plain `<...>` tag translated instead of kept
verbatim) — 0 mismatches on final validation. Overall: 129,817/461,704
unique strings (28.12%), in-game coverage 65.00%. See [[Current-Status]]
for full content summary.

## 2026-09-24 — Session 19: Phase 6, batch 33 (full 3,000 rows)

Phase 6, idx 88,000–90,999 (3,000 rows) translated and appended to
`locale/phase6.jsonl`, taking Phase 6 to 41,000/50,000 (82.00%). User
requested 3,000 rows/iteration up front ("tiap iterasi 3000 string ...
langsung 3000 baris apapun yang terjadi"); delivered as one continuous
session in ten 300-row scratch passes, merged into a single batch file,
merge-integrity-checked (3,000 unique sequential idx, no gaps/duplicates),
then validated as a whole before appending. 2 token/placeholder mismatches
found and fixed (idx 88610, a plain `<...>` tag translated instead of kept
verbatim; idx 90077, a non-standard color-tag hex mistyped and a word
dropped) — 0 mismatches on final validation. See [[Current-Status]] for
full content summary.

## 2026-09-24 — Session 18: Phase 6, batch 32 (full 3,000 rows)

Phase 6, idx 85,000–87,999 (3,000 rows) translated and appended to
`locale/phase6.jsonl`, taking Phase 6 to 38,000/50,000 (76.00%). User
requested 3,000 rows/iteration ("tiap iterasi 3000 string"); delivered in
four progressive sub-passes (900+900+900+300), each validated before
appending, after an initial 900-row partial was banked per
[[Resume-Procedure]] step 9 and the user then asked to continue to the
full 3,000. 1 token/placeholder mismatch found and fixed (idx 87265,
dropped `<...>` tag slot-id suffix) — 0 mismatches on final validation.
See [[Current-Status]] for full content summary.

## 2026-09-24 — Session 17: Phase 6, batch 31 (full 3,000 rows)

Phase 6, idx 82,000–84,999 (3,000 rows) translated and appended to
`locale/phase6.jsonl`, taking Phase 6 to 35,000/50,000 (70.00%). User
requested 3,000 rows/iteration. First banked 1,199 rows (validated at 0
mismatches) per [[Resume-Procedure]] step 9 rather than rushing the full
ask; user then asked explicitly for the full 3,000 ("aku ingin 3000
baris"), so the session continued and delivered the remaining 1,801 rows
in the same sitting (3 tag/token mismatches found and fixed before that
sub-batch was appended). See [[Current-Status]] for full content summary.

## Before 2026-09-15

Phases 0–3 completed (idx 0–9,999). No session dates were recorded for this
period in the original working notes.

## 2026-09-15 — Phase 4 continuation

Batch size fixed at **1,000 strings/session** at the user's request — the
default until further notice.

## 2026-09-16 — Game update: new file variants discovered

The user updated the game client and found two new locale files:
`translate_words_map_en__small` and `__small_diff`, alongside the existing
`translate_words_map_en`/`_diff`. This triggered a tooling pass:

- Confirmed the binary format is unchanged (byte-identical dump→patch→parse
  round trip on all four files) — no changes needed to `wwm_locmap.py`. See
  [[Format-Spec]] §4.6 for the technical findings (98% key overlap between
  `__small` and the main file, but 193 values differ and 27 keys are
  `__small`-exclusive).
- The main file shrank from 963,050 → 826,388 entries (138,445 keys
  removed, 1,783 added, 32,397 changed) and was re-sharded (3,762 → 3,229
  shards) — no impact on the tool, since the parser never recomputes shard
  placement itself.
- Fixed a bug in `tools/expand_locale.py`: it crashed with `KeyError: 'v'`
  when run against a dump containing tombstones (`"deleted": true`, from
  `_diff` files) — now skipped, same as `qa_check.py` already did.
- Added two new scripts: `tools/rebuild_unique_strings.py` (appends newly
  observed strings after a game update to `unique_strings.jsonl` **without
  touching old idx values** — this is how Update-1 was created) and
  `tools/patch_all.py` (applies the existing translation dictionary to all
  known `translate_words_map_*` variants in one pass).
- Re-dumped `strings.jsonl` from the updated main file. Expanded
  `unique_strings.jsonl` to idx 461,703 (+31,817 new strings — this became
  Update-1). Applied the existing dictionary (Phases 0–4, 20,000 translated
  strings) to all four file variants via `patch_all.py`:

  | file                                  | entries | matched (already translated) |
  | -------------------------------------- | ------- | ------------------------------ |
  | `translate_words_map_en`               | 826,388 | 358,162 (43.34%)               |
  | `translate_words_map_en_diff`          | 212,117 | 38,094 (17.96%)                |
  | `translate_words_map_en__small`        | 4,009   | 2,148 (53.58%)                 |
  | `translate_words_map_en__small_diff`   | 0       | 0                               |

  All patched output passed `qa_check.py` with 0 findings.
- Translating the 31,817 new Update-1 strings was deferred to later sessions
  (out of scope for this tooling-focused session).

## 2026-09-17 — Update-1 opened; `_diff` deployment limitation found; Phase 5 continues

- **Update-1 opened.** At the user's explicit request, the session jumped to
  Update-1 first (batch 1, idx 429,887–431,886) even though Phase 5 was still
  unfinished (stopped at idx 37,000). From this point, **Phase 5 and Update-1
  run in parallel** — a session must ask the user which phase to continue if
  not stated explicitly. Processed in 4 sub-batches of 500, validated
  together; 2 token mismatches found and fixed before appending.
- **Update-1 batch 2** (idx 431,887–433,886): processed in 8 sub-batches of
  250, validated together; 4 token mismatches found and fixed.
- **Update-1 batch 3** (idx 433,887–435,886): processed in 8 sub-batches of
  250; 5 token mismatches found via validation, plus 2 non-token
  inconsistencies ("steward") found via a separate manual audit.
- User then explicitly asked to switch back to **Phase 5** instead of Phase
  9. Batch size **re-confirmed at 2,000 strings/session** (doubled from the
  1,000/session default set on 2026-09-15) — this becomes the new default
  until further notice.
- **Phase 5** idx 37,000–38,999 completed. Next idx Phase 5 = 39,000; Phase
  9 unaffected this batch (next idx 435,887).
- **Phase 5** idx 39,000–40,999 completed (batch 5). Next idx Phase 5 =
  41,000.
- **Phase 5** idx 41,000–42,999 completed (batch 6). Next idx Phase 5 =
  43,000. Processed in 4 sub-batches of 500; 0 mismatches on the first
  validation pass.
- **Finding: the installed `_diff` file cannot be patched permanently.**
  *(Corrected 2026-09-27: this only applies to the Steam client — see the
  2026-09-27 entry below. The official WWM launcher keeps the patched
  `_diff`.)*
  Investigating the game's install folder and `LocalData\patch_log\`
  revealed that the game keeps **two separate copies** of
  `translate_words_map_en_diff` — the one under `Package\HD\oversea\locale\`
  that this repo's tools read/write (stable), and a second one under
  `LocalData\Patch\HD\oversea\locale\` that the running game actually loads
  for the `_diff` layer. The second copy is **checksum-verified and silently
  restored from NetEase's CDN on every game launch**
  (`StagePatchList`/`StageCheck`/`StageDownload` in the launcher log) —
  confirmed directly: a patched copy reverted to the pristine file within
  minutes. Full technical detail is kept in `CLAUDE.md` ("Deployment gotcha:
  the installed `_diff` file gets re-verified by the game's own CDN
  patcher"), since that file remains the technical source of truth for this
  gotcha. **Practical implication**: only the base
  `translate_words_map_en` and `__small` files hold permanently — focus
  translation effort there; `_diff` content (~213k entries, ~26% of the
  2026-09 update's total entries) will read as English in-game until
  NetEase eventually merges `_diff` back into the base package, at which
  point whatever fraction is already translated becomes permanent
  automatically.

## 2026-09-18 — Alternating Phase 5 and Update-1 batches (dense session day)

A high-throughput day covering both active phases:

1. **Phase 5** idx 43,000–44,999 completed (batch 7). Next idx Phase 5 =
   45,000.
2. **Update-1** idx 435,887–437,136 completed (batch 4, 1,250 of a planned
   2,000 rows) — translation was delegated to a background subagent; the
   user asked to stop it early after 1,250/2,000 strings ("looks like
   enough"), so this batch is smaller than the usual 2,000. Validated (token
   check + manual fixes) before appending. Next idx Update-1 = 437,137.
3. **Update-1** idx 437,137–439,136 completed (batch 5, full 2,000 rows, done
   directly by the main session rather than delegated). Next idx Update-1 =
   439,137.
4. **Phase 5** idx 45,000–46,999 completed (batch 8). Next idx Phase 5 =
   47,000 (12.5 of the original 15 sessions-at-2,000 estimate for Phase 5
   now done).
5. **Phase 5** idx 47,000–48,999 completed (batch 9). Next idx Phase 5 =
   49,000 (only 1,000 rows of Phase 5 remained after this).
6. **Phase 5 closes; Phase 6 opens.** idx 49,000–49,999 (1,000 rows)
   completed Phase 5 in full (idx 20,000–49,999, 30,000/30,000 rows) —
   `locale/phase5.jsonl` is now final. The remaining 1,000 rows of the
   2,000/session target rolled over into Phase 6 per the standard
   "cut the batch at the phase boundary" procedure (see
   [[Resume-Procedure]]), opening `locale/phase6.jsonl` for the first time
   (1,000/50,000 rows of this phase done). Next idx Phase 6 = 51,000.
7. **Phase 6** idx 51,000–52,999 completed (batch 2, 2,000 rows;
   3,000/50,000 rows of Phase 6 done). Next idx Phase 6 = 53,000.
8. **Update-1** idx 439,137–441,136 completed (batch 6, 2,000 rows;
   11,250/31,817 rows of Update-1 done, ~35.36%). Next idx Update-1 =
   441,137.

## 2026-09-19 — Update-1 continues, batch size lowered

**Update-1** idx 441,137–442,136 completed (batch 7, 1,000 rows;
12,250/31,817 rows of Update-1 done, ~38.50%). The user **lowered the batch
size to 1,000 strings/session** (down from 2,000) — this becomes the new
default until further notice, superseding the 2026-09-17 preference. Next
idx Update-1 = 442,137. Phase 6 untouched this session (still at next idx
53,000).

## 2026-09-20 — Update-1 continues, batch size raised again

**Update-1** idx 442,137–444,136 completed (batch 8, 2,000 rows). The user
**raised the batch size back to 2,000 strings/session** (reconfirmed at the
start of the session) — current default. Processed in 8 sub-batches of 250,
merged and validated together: 0 token mismatches across all 2,000 rows
after merging, including a full re-validation of the combined
`update1.jsonl` (14,250 rows at the time) and a cross-check for 0
duplicate/gap idx across every `locale/phase*.jsonl` file (67,250 total
rows/idx recorded with no collisions). Next idx Update-1 = 444,137
(14,250/31,817 rows of Update-1 done, ~44.78%). Phase 6 untouched this
session (still at next idx 53,000).

## 2026-09-20 (continued) — Update-1 batch 9, session paused mid-batch then resumed

**Update-1** idx 444,137–445,736 completed (batch 9, 1,600 rows — a shortened
batch: the user asked to stop after 1,400 rows/7 sub-batches, then, since
sub-batch 8 (200 rows) had already been drafted and validated, asked to
include it anyway rather than discard it). Translated and validated in 8
sub-batches of 200 each (0 token mismatches per sub-batch), then combined
and re-validated as one file before appending: 0 mismatches across all
1,600 rows, idx sequential with no gaps/duplicates, and a full re-validation
of the resulting `update1.jsonl` (15,850 rows) confirmed clean. Next idx
Update-1 = 445,737 (15,850/31,817 rows done, ~49.81%). Phase 6 untouched
this session (still at next idx 53,000).

## 2026-09-21 — Phase 6 batch 3

**Phase 6** idx 53,000–54,999 completed (batch 3, 2,000 rows), at the
user's requested 2,000-strings/iteration size — reconfirming the 2,000
default. Translated and validated in 4 sub-batches of 500 each (0 token
mismatches per sub-batch), then re-validated the full merged
`locale/phase6.jsonl` (5,000 rows): 0 mismatches, idx sequential
50,000–54,999, no duplicates. No new terminology decisions — see
[[Phase-6]] for the one process note (internal mechanic/animation
debug-style labels left untranslated, not yet promoted to a locked
[[Glossary]] rule). Next idx Phase 6 = 55,000 (5,000/50,000 rows done, 10%).
Update-1 untouched this session (still at next idx 445,737).

## 2026-09-21 — Phase 6 batch 4

**Phase 6** idx 55,000–56,999 completed (batch 4, 2,000 rows), at the
user's requested 2,000-strings/iteration size. Translated and validated
directly against `unique_strings.jsonl` for the full 2,000-row batch: 0
token mismatches, 0 EMPTY hits, then appended and re-validated the full
merged `locale/phase6.jsonl` (7,000 rows): idx sequential 50,000–56,999, no
duplicates. No new terminology decisions — every case matched an existing
[[Glossary]] entry; see [[Phase-6]] for the one flagged-but-unresolved
ambiguous case ("Master Qi"/"Master Pu" as a non-teacher, non-org-leader
honorific, kept English pending a clearer rule if it recurs). Next idx
Phase 6 = 57,000 (7,000/50,000 rows done, 14%). Update-1 untouched this
session (still at next idx 445,737).

## 2026-09-21 — Phase 6 batch 5

**Phase 6** idx 57,000–58,999 completed (batch 5, 2,000 rows), at the
user's requested 2,000-strings/iteration size. Translated and validated
directly against `unique_strings.jsonl` for the full 2,000-row batch: found
and fixed 1 token mismatch (idx 57636, `<Light Attacks|...>` accidentally
singularized to `<Light Attack|...>` inside a stat-formatted tag), then 0
mismatches, 0 EMPTY hits, and 0 mismatches on a separate untagged-
placeholder check (`$VAR$`, `@T[...]`, `$link<...>^ID^$`). Appended and
re-validated the full merged `locale/phase6.jsonl` (9,000 rows): idx
sequential 50,000–58,999, no duplicates. No new terminology decisions —
every case matched an existing [[Glossary]] entry; see [[Phase-6]] for
the full batch notes. Next idx Phase 6 = 59,000 (9,000/50,000 rows done,
18%). Update-1 untouched this session (still at next idx 445,737).

## 2026-09-21 — Phase 6 batch 6

**Phase 6** idx 59,000–60,999 completed (batch 6, 2,000 rows), at the
user's requested 2,000-strings/iteration size. Translated and validated
directly against `unique_strings.jsonl` for the full 2,000-row batch:
found and fixed 2 issues (idx 60957, a `<...>`-tag long-sentence violation
where the bracketed English content had been translated by mistake; idx
60068, a garbled-number typo introduced while restructuring a sentence
around a `#e9a358`-style color tag), then 0 mismatches, 0 EMPTY hits. Also
caught and fixed a drafting error mid-batch: one source line (idx 59441)
was skipped while translating, which shifted ~17 subsequent idx labels
down by one and produced one fabricated line — found by re-reading the
exact source range and comparing line-by-line, fixed before merging. No
new terminology decisions — every case matched an existing [[Glossary]]
entry; see [[Phase-6]] for the full batch notes. Appended and re-validated
the full merged `locale/phase6.jsonl` (11,000 rows): idx sequential
50,000–60,999, no duplicates. Next idx Phase 6 = 61,000 (11,000/50,000
rows done, 22%). Update-1 untouched this session (still at next idx
445,737).

## 2026-09-21 — Phase 6 batch 7

**Phase 6** idx 61,000–62,999 completed (batch 7, 2,000 rows), at the
user's requested 2,000-strings/iteration size. Translated and validated
directly against `unique_strings.jsonl` for the full 2,000-row batch:
found and fixed 1 issue (idx 62806, a source-side malformed tag —
`#YFledgling Appearance Chests#` is missing its closing `E`, i.e. it's
`#` not `#E` — the draft translation had "fixed" it to a proper `#E`,
which broke the token-count match; corrected to reproduce the source's
typo exactly rather than fixing it), then 0 mismatches, 0 EMPTY hits. No
new terminology decisions — every case matched an existing [[Glossary]]
entry; see [[Phase-6]] for the full batch notes. Appended and
re-validated the full merged `locale/phase6.jsonl` (13,000 rows): idx
sequential 50,000–62,999, no duplicates. Next idx Phase 6 = 63,000
(13,000/50,000 rows done, 26%). Update-1 untouched this session (still at
next idx 445,737).

## 2026-09-21 — Phase 6 batch 8

**Phase 6** idx 63,000–64,999 completed (batch 8, 2,000 rows), at the
user's requested 2,000-strings/iteration size. Translated and validated
directly against `unique_strings.jsonl` for the full 2,000-row batch:
found and fixed 2 token mismatches (idx 63835 and 64825, both a
`<Name|id|#C|...>` stat-tag's apostrophe/plural dropped while
restructuring the surrounding sentence), then 0 mismatches, 0 EMPTY hits,
and 0 real hits on a separate untagged-placeholder check (`$VAR$`,
`@T[...]`/`@t[...]`, `$link<...>^ID^$`, `$S...$E`). A manual
honorific-consistency grep across the full batch also caught 6
mistranslations before merging — "Master Moonstream", "Young Master"
(×3), and "Granny" (×3, one NPC name appears twice) had been left
kept-English by over-generalizing from other "Master"/proper-noun
patterns instead of applying the [[Honorifics-And-Titles]] table
directly; all fixed to Guru/Tuan Muda/Nenek. See [[Phase-6]] for the
full batch notes, including the mid-batch bash-heredoc issue (very long
single `cat >> file <<EOF` commands were silently truncated by the tool
at very large sizes, producing a 10-line idx gap that was caught and
refilled by a completeness check rather than lost — kept batches to
~50 lines per shell call afterward). Appended and re-validated the full
merged `locale/phase6.jsonl` (15,000 rows): idx sequential 50,000–64,999,
no duplicates. Next idx Phase 6 = 65,000 (15,000/50,000 rows done, 30%).
Update-1 untouched this session (still at next idx 445,737).

## 2026-09-22 — Phase 6 continuation, batch size dropped to 1,000

User requested the per-iteration batch size be reduced from 2,000 to
**1,000 strings/session** going forward — the new default until further
notice (see [[Current-Status]] Batch size).

**Phase 6** idx 65,000–65,999 completed (batch 9, 1,000 rows) at this new
size. Read the full [[Glossary]] topic-file set before translating (all
nine topic files under `knowladge/glossary/`), then translated the batch
in ten internal sub-batches of ~100 rows each (written to scratch files
and concatenated) to keep each `Write` call a manageable size, rather than
one very long inline block. Same content mix as prior Phase 6 batches:
heavy `freq: 2` random player-username entries with irregular internal
capitalization (kept verbatim), Chinese-style NPC pinyin names, gear/skill/
stat UI labels kept English per [[Kept-In-English-Terms]], casual gue/lo
dialogue, plus several longer narrative/lore pieces — see [[Phase-6]] for
the content list.

One inline consistency catch during drafting: idx 65450 ("Auto Track"
Complete 4 Sect Commands) was initially left with "Sect" untranslated,
corrected to "Command Sekte" to match the locked Sect→Sekte rule (see
[[Wuxia-And-Cultural-Terms]]) before merging — caught by comparing against
the "Sect Rule"→"Aturan Sekte" translation used earlier in the same batch,
not by the automated grep.

Validation after merging the ten sub-batches: 0 token/placeholder
mismatches via the standard `TOKEN` regex script, 0 mismatches on a
separate untagged `$...$`/`@T[...]` placeholder check, 0 EMPTY values, and
a grep sweep for stray untranslated honorifics (Master, Young Master,
Granny, Grandpa, Aunt, Uncle, Elder, Lord, Mr., Sect, Doctor, Wanderer,
Wayfarer) found nothing left un-converted after the one fix above. Full
merged `locale/phase6.jsonl` (16,000 rows) re-validated: idx sequential
50,000–65,999, no duplicates. Next idx Phase 6 = 66,000 (16,000/50,000
rows done, 32%). Update-1 untouched this session (still at next idx
445,737).

## 2026-09-22 — Phase 6 batch 10

**Phase 6** idx 66,000–66,999 completed (batch 10, 1,000 rows) at the
current 1,000-strings/iteration size. Translated in two ~500-row
sub-batches (scratch files via the `Write` tool, no shell heredoc). Same
content mix as prior Phase 6 batches: heavy `freq: 2` random
player-username entries with irregular internal capitalization (kept
verbatim), Chinese-style NPC pinyin names, gear/skill/stat UI labels kept
English per [[Kept-In-English-Terms]], casual gue/lo dialogue, plus several
longer narrative/lore pieces — see [[Phase-6/idx-66000-66999|the batch
note]] for the content list. No new terminology decisions.

Token/placeholder validation via the standard `TOKEN` regex script found
**3 mismatches** on the first pass: idx 66159 (a plain, non-stat `<...>`
tag mistakenly translated instead of kept verbatim), idx 66626 (an
apostrophe-s dropped from inside a stat tag's content, changing the tag
text), and idx 66897 (the second of two `#Yresonance#E` occurrences left
as untagged plain text). All three fixed and re-validated: 0 mismatches, 0
EMPTY values. Full merged `locale/phase6.jsonl` (17,000 rows) re-validated:
idx sequential 50,000–66,999, no duplicates. Next idx Phase 6 = 67,000
(17,000/50,000 rows done, 34%). Update-1 untouched this session (still at
next idx 445,737).

## 2026-09-22 — Phase 6 batch 11, batch size restored to 2,000

Batch size changed back up to **2,000 strings/session** at the user's
request (was reduced to 1,000 for the previous session only) — the default
until further notice.

**Phase 6** idx 67,000–68,999 completed (batch 11, 2,000 rows) at the new
2,000-strings/iteration size. Translated in four 500-row sub-batches
(scratch files via the `Write` tool). Same content mix as prior Phase 6
batches: heavy `freq: 2` random player-username entries with irregular
internal capitalization (kept verbatim), Chinese-style NPC pinyin names,
gear/skill/stat UI labels kept English per [[Kept-In-English-Terms]],
casual gue/lo dialogue, plus several longer narrative/lore pieces (the
Wingfall/Rampage/Argent Oath spear-reserve history note, the Liu Xiaomei
Dragonbend Mountain ode, the Grand Historian's burnt-book fragment on the
benefits/harms of water, the astronomer "Lord of Clouds" star-observation
legend, and the "Righteous and Elusive Red Heroine" letter). No new
terminology decisions — every case matched an existing [[Glossary]] entry.

Token/placeholder validation via the standard `TOKEN` regex script: **0
mismatches** on the first pass across all 2,000 rows. Full merged
`locale/phase6.jsonl` (19,000 rows) re-validated: idx sequential
50,000–68,999, no duplicates. Next idx Phase 6 = 69,000 (19,000/50,000
rows done, 38%). Update-1 untouched this session (still at next idx
445,737).

## 2026-09-22 — Phase 6, batch 12 (2,000-strings/iteration continued)

Phase 6: idx 69,000–70,999 (2,000 rows) translated in one pass and appended
to `locale/phase6.jsonl`. Same content mix as prior batches: heavy `freq: 2`
random player-username entries with irregular internal capitalization (kept
verbatim), Chinese-style NPC pinyin names, gear/skill/stat UI labels kept
English per [[Kept-In-English-Terms]], casual gue/lo dialogue, plus several
longer narrative/lore pieces (the Li Tiegu/Khitan-raider vignette, the Gold
Leaf Case murder-mystery excerpt, the Celestial Spring Station ghost-station
legend, the vajra/Zhang Yichao reflection, the "Ten Sages' Collection" last
testament, the Layla and Majnun folklore note, and the Poet's Soul rhapsody
ghost story). No new terminology decisions — every case matched an existing
[[Glossary]] entry.

Token/placeholder validation via the standard `TOKEN` regex script: **0
mismatches** on the first pass across all 2,000 rows. Full merged
`locale/phase6.jsonl` (21,000 rows) re-validated: idx sequential
50,000–70,999, no duplicates. Next idx Phase 6 = 71,000 (21,000/50,000
rows done, 42%). Update-1 untouched this session (still at next idx
445,737).

## 2026-09-22 — Phase 6, batch 13 (2,000-strings/iteration continued)

Phase 6: idx 71,000–72,999 (2,000 rows) translated in one pass and appended
to `locale/phase6.jsonl`. Same content mix as prior batches: heavy `freq: 2`
random player-username entries with irregular internal capitalization (kept
verbatim), Chinese-style NPC pinyin names, gear/skill/stat UI labels kept
English per [[Kept-In-English-Terms]], casual gue/lo dialogue, plus several
longer narrative/lore pieces (the Well of Heaven/Guo Xie founding legend,
the Sogdian merchant Kang's "homeland" monologue about Chang'an, the Star
Stealer/Zhao Pu assassination legend, the Erguotou ledger-keeping vignette,
and the River Master's Four Seas verse). No new terminology decisions —
every case matched an existing [[Glossary]] entry.

Token/placeholder validation via the standard `TOKEN` regex script: 3
mismatches on the first pass — idx 71099 (dropped a `#Y...#E` wrap around
"puzzle chests"), idx 71923 (a `<shakes head>` stage direction got
translated to `<menggeleng>` instead of being kept literal per the §6.1
plain-tag rule), idx 72432 (typo'd the stat-tag name, dropping the source's
apostrophe-s: `<Nameless Sword|...>` vs. the correct `<Nameless Sword's|...>`).
All three fixed and re-validated to **0 mismatches**. Full merged
`locale/phase6.jsonl` (23,000 rows) re-validated: idx sequential
50,000–72,999, no duplicates. Next idx Phase 6 = 73,000 (23,000/50,000
rows done, 46%). Update-1 untouched this session (still at next idx
445,737).

## 2026-09-22 — Session 4: Phase 6 batch 14, batch size back to 1,000

Batch size changed back down to **1,000 strings/session** at the user's
request this session (was 2,000 as of session 3).

Phase 6, batch 14: idx 73,000–73,999 (1,000 rows) translated and appended
to `locale/phase6.jsonl`. Same recurring mix: `freq: 2` random
player-username strings (kept verbatim), Chinese-style pinyin NPC names,
gear/skill/stat UI labels kept English, casual dialogue register, plus a
handful of longer lore/narrative entries (Surangama Sutra history, the
Fu/Lu/Shou siblings' dictated letter, the Mahjong God Challenge vignette,
the nameless prodigy's swallow elegy, the Shiye wolf-pack Inner Way origin
story). No new terminology decisions — everything matched existing
[[Glossary]] entries.

Token/placeholder validation via the standard `TOKEN` regex script: 2
mismatches on the first pass — idx 73220 (an extra `#E` closed right after
"Komponen Pribadi" instead of only at the string's end, per the source's
single `#Y...#E` span covering both `{}` placeholders), idx 73924 (translated
text inside a stat tag, `<Pertahanan Fisik|780|#C|17>`, instead of keeping
`<Physical Defense|780|#C|17>` literal per the standard stat-tag rule). Both
fixed and re-validated to **0 mismatches**. Full merged `locale/phase6.jsonl`
(24,000 rows) re-validated: idx sequential 50,000–73,999, no duplicates.
Next idx Phase 6 = 74,000 (24,000/50,000 rows done, 48%). Update-1 untouched
this session (still at next idx 445,737).

## 2026-09-22 — Session 5: Phase 6 batch 15 (1,000 strings/iteration)

Phase 6, batch 15: idx 74,000–74,999 (1,000 rows) translated and appended
to `locale/phase6.jsonl`. Total now 25,000/50,000 rows done for Phase 6
(50.00% milestone reached). Mix of content: random player usernames
(kept verbatim, e.g. `cAlmPath`, `AtlasminotauR`, `speCtralachilles`), Chinese-style pinyin NPC names (kept verbatim, e.g. `Lin Xiansheng`, `Wang Qing`, `Dongfang Yangyue`), gear/skill/stat UI labels kept English per [[Kept-In-English-Terms]] (`Battle Will`, `Tenacity`, `Nameless Sword`, `Breaking Army`, `Jade Fish`), casual gue/lo dialogue register, plus several longer narrative/lore entries (spear exile legend after Later Liang fall, Zhang Yichao/Guiyi Army liberation of Hexi lore, Han Dynasty Celestial Spring Station Dunhuang artifact description, Lucky Turtle/Lucky Bag event rules, and Zhao Pu/Wei Zhixi gossip). No new terminology decisions — everything matched existing [[Glossary]] entries.

Token/placeholder validation via standard `TOKEN` regex script: passed with **0 mismatches** after adjusting plain tag `<Beast Tongue>` and stat tag `<Herbal Resonance's|...>` apostrophe precision. Full merged `locale/phase6.jsonl` (25,000 rows) re-validated: idx sequential 50,000–74,999, no duplicates. Next idx Phase 6 = 75,000 (25,000/50,000 rows done, 50.00%). Update-1 untouched this session (still at next idx 445,737).

## 2026-09-22 — Session 6: Update-1 batch 16 (1,000 strings/iteration)

Update-1, batch 16: idx 445,737–446,736 (1,000 rows) translated and
appended to `locale/update1.jsonl`. Total now 16,850/31,817 rows done for
Update-1 (~52.96%, past halfway). Mix of content: many gear/skill tooltip
strings (Bamboocut/Stonesplit Attack scaling formulas, Inebriate/Deepdaze
state effects, Martial Art Mastery objectives), several long narrative/lore
entries (Chi Qingqian's backstory among the Mohist "Five Wonders" disciples,
the Gao Siji wine-gourd legend from Crossblade Manor, Raging Tides' formal
letter to General Wang Qing about supplies during the Hutuo standoff, the
Luancheng invasion/Zhao Tie account), event/UI strings, and casual gue/lo
dialogue. No new terminology decisions — everything matched existing
[[Glossary]] entries.

Token/placeholder validation via standard `TOKEN` regex script: 2
mismatches on the first pass, both idx where the entire source string is
wrapped in a plain `<...>` tag with nothing outside it (§6 case 3 in
[[Quick-Reference]]) — idx 446278 (`<Stops short, then recognizes you>`)
and idx 446732 (`<Sharpens wits, they say...>`) had been translated inside
the tag instead of kept literal. Both fixed and re-validated to **0
mismatches**. Full batch re-validated: idx sequential 445,737–446,736, no
duplicates; `locale/update1.jsonl` now 16,850 lines. Next idx Update-1 =
446,737. Phase 6 untouched this session (still at next idx 75,000).

## Undated note

At some point before this history was consolidated, `strings.jsonl` and
`translate_words_map_en` were already staged in git; at the user's request
("leave it as is") that staged state wasn't touched. `translation_work/` and
`strings.jsonl` were added to `.gitignore` going forward so they won't be
committed again, but the pre-existing staged files were left alone.

## 2026-09-22 — Update-1, batch 17

idx 446,737–447,736 (1,000 rows) translated and appended to
`locale/update1.jsonl`. Total now 17,850/31,817 rows done for Update-1
(~56.11%). Mix of content: extensive gear/skill tooltip strings (Stonesplit
Attack scaling, Cleftpeak/Cognition/Might/Dust/Splendor/Deluge stack
mechanics, Inebriate-Clash-toast, Zenith Sword), several long narrative
pieces (Fu Qianli's thousand-li journey to Well of Heaven, Xiuxiu's river
song leading refugees north, Gao Siji/Crossblade Manor origin, Qiu
Yuehai/Lie Yan campfire duel, the Lord of Clouds star-chart legend), event/UI
strings, and casual gue/lo dialogue. One case caught by validation: idx
447100, `<He considered himself ordinary...>` — a `<...>` wrapping one
entire sentence with no text outside it (Quick-Reference §6.3 case 3),
initially translated in error and corrected back to 100% English. Token/
placeholder validation via the standard `TOKEN` regex script passed with
**0 mismatches** after that fix. Full batch re-validated: idx sequential
446,737–447,736, no duplicates; `locale/update1.jsonl` now 17,850 lines.

Phase 6 was not touched this session (still at next idx 75,000).

## 2026-09-22 — Update-1, batch 18

idx 447,737–448,736 (1,000 rows) translated and appended to
`locale/update1.jsonl`. Total now 18,850/31,817 rows done for Update-1
(~59.24%). Mix of content: the Lord of Clouds origin myth, Mohist Hill/
Qiongqi lore (Golden Colossi history, election process, Elder Toad
backstory), gear/skill tooltips (Inebriate - Tipsy/Deepdaze/Bone Corrosion,
Boundvessel, Starweave), NPC dialogue and letters (Wan Wuyou, Zhao Tie to
General Wang, Reflection Temple plague letter), event/UI strings, casual
gue/lo dialogue. No new terminology decisions.

Process incident: while merging the four 250-row read chunks into one
scratch file before appending, one entry got duplicated into the wrong
chunk and two adjacent entries were translated in reversed order relative
to source, desyncing every subsequent `idx` label in that chunk by one
(translated text itself was unaffected and stayed in correct source order
throughout). Caught by the merged-file line count (1001, not the expected
1000) rather than by token validation, since token validation looks up by
`idx` and the mismatched idx labels initially still resolved to plausible
(wrong) source entries without tripping the regex check. Fixed by removing
the spurious duplicate row, restoring source order for the reversed pair,
then reassigning `idx` by strict sequential position across the full
1000-row batch (valid here because translation proceeded linearly through
`unique_strings.jsonl` with no skips). Re-validated by `idx` lookup against
source afterward: 0 token mismatches. Full-file check after appending:
`locale/update1.jsonl` now 18,850 lines, idx all unique, 0 duplicates, 0
token mismatches file-wide.

**Process note added to [[Resume-Procedure]] workflow going forward**: when
assembling a batch from multiple read chunks, verify the merged line count
equals the expected batch size before running token validation — that catch
is cheaper than relying on token validation alone to surface an idx/order
desync.

Phase 6 was not touched this session (still at next idx 75,000).

## 2026-09-23 — Phase 6, batch 26

idx 75,000–75,999 (1,000 rows) translated and appended to
`locale/phase6.jsonl`. Total now 26,000/50,000 rows done for Phase 6
(52.00%). Mix of content: Mohist Hill/Golden Colossus lore, Sealed Treasury
heist-event flavor text, Zheng E's tragic backstory, Song-dynasty
historical exposition (Zhao Kuangyin/Zhao Guangyi's southern-conquest
strategy, gunpowder-arrow siegecraft), TCM injury/qi descriptions,
gear/skill tooltips (Bellstrike/Bamboocut/Silkbind scaling, Mystic Skill
Vitality mechanics, Flower Burial skill text), casual gue/lo NPC dialogue,
and a large share of gamertag-style random-username strings left
untranslated. No new terminology decisions; a few judgment calls
(Swordsman→Pendekar, Brother \<Name\>→Kak \<Name\>, quack doctor→tabib
gadungan) applied by analogy to already-locked patterns.

Process incident (different from session 8's): idx 75,100 and 75,101 had
their translated `v` values swapped in the scratch batch file — a plain
manual transcription slip while typing the batch out, not a chunk-merge
desync (the merged file's line count matched the expected 1,000 exactly,
so that check passed). Caught directly by the token/placeholder validation
script: idx 75,100's translation had none of the `#Y`/`{prop}` tokens
present in that idx's actual source text (they'd been typed under 75,101
instead), and vice versa — token validation working exactly as intended
here, unlike the batch-18 case where it couldn't catch a coherent
idx-label desync. Fixed by swapping the two `v` values back so each
matched its correct idx, then re-ran validation for 0 mismatches.

Token/placeholder validation via the standard `TOKEN` regex script passed
with 0 mismatches after the fix. Full-file check after appending:
`locale/phase6.jsonl` now 26,000 lines, idx sequential and contiguous
50,000–75,999, 0 duplicates, 0 token mismatches file-wide.

## 2026-09-23 — Update-1, batch 19

idx 448,737–449,736 (1,000 rows) translated and appended to
`locale/update1.jsonl`, run in parallel with session 9's Phase 6 work.
Total now 19,850/31,817 rows done for Update-1 (~62.39%). Read in four
250-row chunks (tool output limits); merged line count verified at exactly
1,000 before running token validation, per the lesson recorded in session
8's entry above. Content mix: Mohist City/Hidden Mountain lore (Yi Xieyu's
death scene, Master Jian's Night-of-Falling-Sky backstory, the Mozi/Mohist
Hill founding legend), several long emotional letters (An Ya's torn letter,
the Qiang prison letter, the wife's "home safe" diary, Chunhe's mother's
farewell letter), Tang-dynasty museum-piece flavor text, gear/skill
tooltips (Stonesplit/Spring Sorrow/Infernal Twinblades Sin-Karma
mechanics), casual gue/lo NPC dialogue, and Jiazhong/Huangzhong
season-transition patch notes. No new terminology decisions — every case
matched an existing [[Glossary]] entry, so no [[Update-1]] translation-log
entry was needed this batch.

Token/placeholder validation via the standard `TOKEN` regex script passed
with 0 mismatches, checked against `unique_strings.jsonl` by idx. Full-file
re-validation: `locale/update1.jsonl` now 19,850 lines, all idx unique, 0
duplicates, 0 token mismatches across the entire file.

Update-1 was not touched this session (still at next idx 448,737).

## 2026-09-24 — Update-1 batch 20, batch size raised to 3,000

**Update-1** idx 449,737–452,736 completed (batch 20, 3,000 rows), at the
user's requested **3,000-strings/iteration** size — raised from 1,000, the
new default until further notice (see [[Current-Status]] for the
process-overhead note this raise implies). Read from `unique_strings.jsonl`
in 10 sequential 300-line chunks (the `Read` tool's ~25k-token cap forces
smaller reads than usual for this densely-packed idx range) and translated
directly into 10 scratch files, one per chunk, to keep per-call context
manageable; merged into one 3,000-line file and verified the merge landed
on exactly 3,000 lines with idx sequential 449,737–452,736 before running
validation.

Token/placeholder validation found **3 mismatches on the first pass**:
idx 451246 and 452491 each had translated text bleed into the interior of
a `<Name|id|#C|slot>`-style tag (a possessive skill-name label and an
"Inebriate-enhanced skills" label respectively) — both fixed by restoring
the tag to byte-identical English and moving the translation entirely
outside it, per the existing §6 Quick-Reference rule. idx 450595 had one
`#Y`/`#E` wrap pair dropped while restructuring a multi-clause sentence
around its four separate tags — fixed by rebuilding the sentence with all
four pairs preserved. Re-ran validation after fixes: 0 mismatches across
the full 3,000-row batch. Appended to `locale/update1.jsonl` and
re-validated the full file: 22,850 lines, idx unique, 0 duplicates, 0 token
mismatches. No new terminology decisions — every case matched an existing
[[Glossary]] entry. Next idx Update-1 = 452,737 (22,850/31,817 rows done,
~71.82%). Phase 6 untouched this session.

## 2026-09-24 — Phase 6, batch 27 (session 12)

User asked for **1,000 strings/session** for this session specifically,
overriding the 3,000 default set earlier the same day in session 11 — batch
size is decided per-session, not carried over automatically. Read idx
76,000–76,999 from `unique_strings.jsonl` in four sequential 250-line reads,
translated each chunk to its own scratch file, merged into one 1,000-line
file and confirmed the line count before validating.

Token/placeholder validation found **1 mismatch on the first pass**: idx
76248 dropped the `#Y`/`#E` color-tag pair that should wrap `[Frigid Fall]`
when the bracketed skill name was moved next to "Sun Sisi's" in the
Indonesian word order — fixed by restoring the `#Y...#E` wrap around the
moved phrase. Re-ran validation after the fix: 0 mismatches across the full
1,000-row batch. Appended to `locale/phase6.jsonl` and re-validated the full
file: 27,000 lines, idx unique, 0 duplicates, 0 token mismatches. No new
terminology decisions — every case matched an existing [[Glossary]] entry.
Next idx Phase 6 = 77,000 (27,000/50,000 rows done, 54.00%). Update-1
untouched this session.

## 2026-09-24 — Phase 6, batch 28 (session 13)

User again asked for **1,000 strings/session** for this session. Read idx
77,000–77,999 from `unique_strings.jsonl` in three sequential ~300-line
reads, translated the full batch in one pass into a single scratch file,
then validated before appending.

Token/placeholder validation found **2 mismatches on the first pass**: idx
77161 had the plain tag `<yawn>` (no `|id|#C|n>` stat format — §6 case 1)
mistakenly translated to `<menguap>` instead of being left untouched in
English; idx 77774 had the internal space in the stat tag
`<Direct Affinity Rate |780|#C|150>` dropped (became `<Direct Affinity
Rate|780|#C|150>`), which the tag-content regex treats as a different
token since it captures the tag's exact text. Both fixed in place —
restored `<yawn>` verbatim and restored the space before `|780|`. Re-ran
validation after the fixes: 0 mismatches across the full 1,000-row batch.
Appended to `locale/phase6.jsonl` and re-validated the full file: 28,000
lines, idx unique, 0 duplicates, 0 token mismatches. No new terminology
decisions — every case matched an existing [[Glossary]] entry. Next idx
Phase 6 = 78,000 (28,000/50,000 rows done, 56.00%). Update-1 untouched this
session.

## 2026-09-24 — Update-1, batch 21 (session 13)

User asked to continue Update-1 with a **3,000 strings/iteration** batch
size going forward. Read idx 452,737–455,736 from `unique_strings.jsonl` in
ten sequential 300-line reads, translating each chunk to its own scratch
file (batches 21–30), then merged all ten into one 3,000-line file before
validating.

Token/placeholder validation found **9 mismatches on the first pass**:
5 were `<...>`-wrapped inner-thought/dialogue lines (idx 453656, 453754,
453776, 453884, 455027 — e.g. `<I wonder when Dai will ever be free...>`)
that had been translated into Indonesian instead of kept byte-identical in
English, per Quick-Reference §6 rule 1 (a plain `<...>` tag without
`|id|#C|n>` format must stay untouched) — reverted to the source text
verbatim. The other 4 (idx 454095, 454164, 454252, 455165) were `#Y...#E`
color-tag wraps dropped or corrupted while restructuring sentences into
Indonesian word order: a missing wrap around "Enhancement"/"Enhancements"
in two nearly-identical Inebriate-buff tooltips, a missing wrap around
"Max-tuned" in a gear-filter tooltip, and a typo (`#Ditumpuk#E` instead of
`#Ytumpuk#E`) in a Tile-combine tutorial string — all fixed by restoring or
correcting the `#Y...#E` pairs. Re-ran validation after fixes: 0 mismatches
across the full 3,000-row batch. Appended to `locale/update1.jsonl` and
re-validated the full file: 25,850 lines, idx unique, 0 duplicates, 0 token
mismatches. No new terminology decisions — every case matched an existing
[[Glossary]] entry. Next idx Update-1 = 455,737 (25,850/31,817 rows done,
~81.25%). Phase 6 untouched this session.

## 2026-09-24 — Phase 6, batch 29 (session 14)

User asked to continue Phase 6 with a **2,000 strings/iteration** batch
size for this session, and to keep the Obsidian vault updated. Read idx
78,000–79,999 from `unique_strings.jsonl` in seven sequential ~300-line
reads, translating each chunk to its own scratch file, then merged all
seven into one 2,000-line file before validating.

Token/placeholder validation found **3 mismatches on the first pass**:
idx 78577 (a `#Y...#E` tag incorrectly split across "Boss" and "menggunakan
Energy" instead of wrapping only the phrase matching the source's single
tag), idx 78715 (a stray `# ` with a space in place of a proper `#Y...#E`
wrap around "combined"), and idx 78740 (the `#Ydeflection#E` tag was
dropped when the sentence was reordered into Indonesian word order). All
three fixed by restoring correct `#Y...#E` placement. Re-ran validation
after fixes: 0 mismatches across the full 2,000-row batch. Appended to
`locale/phase6.jsonl` and re-validated the full file: 30,000 lines, idx
unique, 0 duplicates, 0 token mismatches. No new terminology decisions —
every case matched an existing [[Glossary]] entry. Next idx Phase 6 =
80,000 (30,000/50,000 rows done, 60.00%). Update-1 untouched this session.

## 2026-09-24 — Phase 6, batch 30 (session 15)

User asked to continue Phase 6 with a **2,000 strings/iteration** batch
size again this session, and to keep the Obsidian vault updated. Read idx
80,000–81,999 from `unique_strings.jsonl` in seven sequential ~300-line
reads, translating each chunk to its own scratch file, then merged all
seven into one 2,000-line file before validating.

Token/placeholder validation found **0 mismatches on the first pass** —
the entire 2,000-row batch validated clean. Appended to
`locale/phase6.jsonl` and re-validated the full file: 32,000 lines, idx
unique, 0 duplicates, 0 token mismatches. No new terminology decisions —
every case matched an existing [[Quick-Reference]] entry. Next idx Phase 6
= 82,000 (32,000/50,000 rows done, 64.00%). Update-1 untouched this
session.

## 2026-09-24 — Update-1 completed (session 14)

User asked to finish Update-1 completely and update the Obsidian vault.
Continued from idx 455,737 in ~350-row batches (batches 35–38), reading
each chunk from `unique_strings.jsonl`, translating to a scratch file,
validating with the standard `TOKEN` regex script, and appending to
`locale/update1.jsonl` before moving to the next chunk. Covered idx
455,737–461,703 (5,967 rows) across this session:

- Batch 35 (idx 460,287–460,636, 350 rows, translated in the prior/
  interrupted part of this session): validated clean, 0 mismatches,
  appended.
- Batch 36 (idx 460,637–460,986, 350 rows): 1 mismatch on first pass — idx
  460,865 had a `#Y` color-tag prefix dropped while translating "can be
  #Ycombined#E" (written as `# Digabungkan#E` instead of
  `#YDigabungkan#E`). Fixed with a targeted string replace, re-validated at
  0 mismatches, appended.
- Batch 37 (idx 460,987–461,336, 350 rows): validated clean, 0 mismatches,
  appended. Contains several long lore blocks (Dragonbend Academy founding
  register/roster, Grand Artisan Gull's "raising Xiaoxiao" story, the
  "Ying Ning" wildfire-child origin myth).
- Batch 38 (idx 461,337–461,703, 367 rows — the final batch, sized to
  reach exactly idx 461,703): validated clean, 0 mismatches, appended.
  Contains the Ma Pingshan revenge-to-redemption story, the Fang Bai/
  Qiniang Golden-Peach war letter, and Tang Wenyao's father's
  marriage-pressure letter.

No new terminology decisions across any of these batches — every case
matched an existing [[Glossary]] entry.

After the final append, ran a full-file re-validation of
`locale/update1.jsonl`: **31,817 total rows, all idx unique, range
429,887–461,703 with zero gaps, 0 duplicate idx, 0 token/placeholder
mismatches, 0 empty translations.** Update-1 is now **100% complete** (was
25,850/31,817, ~81.25%, at the start of this session). Updated
[[Current-Status]] to mark Update-1 "done" and recorded this session's
work. Phase 6 was not touched this session.

## 2026-09-24 — Phase 17 started

At the user's request, started Phase 17 (idx 400,000–429,886) ahead of
Phase 6, which remains active/incomplete. Batch 1: idx 400,000–400,400 (401
rows — user asked for 3,000 rows, but the batch was cut short partway
through translation because a single-session 3,000-row batch could not be
translated and validated carefully within the session; the user chose to
bank the completed portion rather than push through the rest at lower
quality) translated and written to new file `locale/phase17.jsonl`. Mix of
content: NPC dialogue and lore blurbs around Kaifeng/Apricot
Village/Mirkvale (Elder Harrier's letter to the Master of Haven, Xiaoba's
Vale water-track repairs, Mohist artisan flavor text), several classical-
style poems, gear/skill tooltips (Etherwrath stacking, Petalwhirl
Immobilize mechanic), and many Pinyin NPC name entries (kept verbatim per
convention). No new terminology decisions — every case matched an existing
[[Quick-Reference]] entry.

Token/placeholder validation via the standard `TOKEN` regex script found
**1 mismatch on the first pass**: idx 400199 had a non-standard token
`# evaded sandstorms$hunt#` (space after the leading `#`, not a real tag)
that was translated as `#menghindari...` without preserving the leading
space — corrected to keep the source's exact odd spacing character-for-
character. Re-validated at **0 mismatches** before saving. Phase 6 was not
touched this session.

Later the same session, the user asked to continue to a round 1,000-row
milestone. Batch 2: idx 400,401–400,999 (599 rows) translated and appended
in-session (merged into `locale/phase17.jsonl` directly, no separate
sub-file kept). Mix of content: more Kaifeng/Mirkvale NPC dialogue and
lore (Wang Fen's lost-daughter story, the Crow Brew lore entry, Doudou the
palace cat's vignette), gear/skill tooltips (Thundercry Blade defensive
riposte mechanic), and many Pinyin NPC name entries. Token/placeholder
validation found **2 mismatches**: idx 400754 and idx 400861, both §6
rule violations where a `<...>` tag (one wrapping a full sentence, one
wrapping a short stage direction `<shakes head>`) had been translated
instead of kept verbatim — corrected to restore the original English tag
content. Re-validated at 0 mismatches. After merging batch 1 + batch 2,
`locale/phase17.jsonl` was re-checked as a whole: **1,000 total rows, idx
400,000–400,999, no gaps, no duplicate idx.** Phase 17 is now 1,000/29,887
rows done (~3.35%); remaining idx 401,000–429,886 to be continued in a
follow-up session. Phase 6 was not touched this session.

## 2026-09-24, session 23 — Phase 17 batch (idx 404,000–406,999, 3,000 rows)

At the user's explicit request, this session and all future Phase 17
sessions batch 3,000 rows per iteration (up from the 1,000-row default used
earlier). Resumed at the prior session's stopping point, idx 404,000 (4,000/29,887
rows done), and translated straight through to idx 406,999 in six
~500-row sub-batches, each translated, token-validated with
`tools/qa_check.py --locale`, and appended progressively to
`locale/phase17.jsonl`. Mix of content: the Northern Vow/Wang Qing main
narrative arc (He Ran's devotion backstory, the 772 Anxi Army edict, the
white-haired-demon Mohist-disciple cliffhanger, the Jiang Yi/Han Wei/Ling
Yuming "Dream of Mountains and Seas" music novella, the Liu Zhuang
bell-ringer short story), a very large volume of Homestead/crafting/gear
and skill-tooltip strings, Guandan/card-game rules text, and a long run of
Pinyin NPC names and quest/location labels (kept verbatim per convention).
No new terminology decisions — every case matched an existing
[[Quick-Reference]] entry.

Token/placeholder validation found **7 mismatches** across the seven
sub-batches, all corrected before appending: idx 404233 (a
`<Strategic Sword's|...>` stat tag — dropped the apostrophe-s; tag content
must match source byte-for-byte, not just token count), idx 404267,
404502, 406669, and 406903 (plain `<...>` tags — `<sobs>`, `<in unison>`,
`<thinking>`, `<On it!>` — mistakenly translated instead of left in English
per [[Placeholders-And-Formatting]] rule 1), idx 404319 (bare `#h`/`#w`
stray-hash tokens from "#here"/"#wanderer" translated along with the words
around them instead of preserving the exact letter after `#`), and idx
406432 (a `<Max Physical Attack|...>` stat-tag name translated instead of
kept in English). Every sub-batch was re-validated at 0 mismatches before
appending, and a final `qa_check.py --locale "locale/*.jsonl"` across the
whole dictionary (138,817 entries) also came back clean.

Phase 17 is now 7,000/29,887 rows done (23.42%). Overall: 138,817/461,704
unique strings (30.07%), in-game coverage 66.33%. Phase 6 was not touched
this session.

## 2026-09-26 — Session 42: Phase 7 continuation (idx 103,000–104,999, 2,000 rows), batch size set to 5,000/session

At the user's explicit request ("Mulai phase 7, aku ingin tiap iterasi
5000 string"), the per-iteration batch size for Phase 7 onward is now
**5,000 strings/session** (up from no fixed default previously used on
Phase 7). Resumed at the prior session's Phase 7 stopping point, idx
103,000 (3,000/30,000 rows already done from an earlier session), and
translated straight through to idx 104,999 in seven ~300-row scratch
passes, merged into one batch, and appended to `locale/phase7.jsonl`.
Combined with the pre-existing 3,000 rows, Phase 7 now stands at
**5,000/30,000 (16.67%)** — a full 5,000-row iteration as requested. Mix
of content: many Pinyin NPC/place names, gear/skill tooltip strings
(Silkbind/Stonesplit/Bellstrike stat templates, Skygrasp Rope Dart and
Infernal Twinblades Martial Art descriptions, retuning/re-attuning system
text, Guild War League/Ranked Matches rules), casual gue/lo NPC dialogue
(tavern banter, Homestead/fishing/cat-related flavor text), and several
narrative/lore blurbs (Guan Zizai vajra-phurba story at idx 103120, Monk
Liaowu Buddhist-persecution lore at idx 103594, Fate Incense Burner
flavor text at idx 103833, Xiaoxiao/Evil Shade diary letters at idx
104464). No new terminology decisions — every case matched an existing
[[Quick-Reference]] entry.

Token/placeholder validation found **1 mismatch**: idx 104661, where the
source string itself has a truncated `#Y{} minute(s)` tag with no closing
`#E` (a literal source-side typo), but the translation had added a
closing `#E` not present in the source. Corrected to match the source
exactly, then re-validated at 0 mismatches before appending. Full-file
re-validation after append: `locale/phase7.jsonl` now 5,000 lines, 0
duplicate idx, 0 gaps, 0 QA findings.

Phase 7 is now 5,000/30,000 rows done (16.67%). Overall: 184,704/461,704
unique strings (40.00%), in-game coverage 71.09%. No other phases were
touched this session.

## 2026-09-26 — Session 43: Phase 7 continuation (idx 105,000–109,999, 5,000 rows)

Continuing the 5,000-strings/session batch size set last session, resumed
at Phase 7's stopping point, idx 105,000, and translated straight through
to idx 109,999 in seventeen ~300-row scratch passes, merged into one
batch, and appended to `locale/phase7.jsonl`. Phase 7 moved from
5,000/30,000 (16.67%) to **10,000/30,000 (33.33%)**. Mix of content: a
very large volume of gear/skill tooltip strings (Bellstrike/Nameless
Spear/Strategic Sword/Infernal Twinblades Martial Art descriptions,
retuning system text, Guild War Tournament rules), many Pinyin NPC/place
names, casual gue/lo NPC dialogue, and several narrative/lore blurbs (the
Bulwark-collapse "Uncle Zhang" short story at idx 106551, the Imperial
Palace chef vignette at idx 109674, the Xie Qian's Journal Khitan-invasion
diary at idx 107340, the Anxi Army courier "list of names" story at idx
109102). No new terminology decisions — every case matched an existing
[[Quick-Reference]] entry.

Token/placeholder validation found **7 mismatches**, all corrected before
appending: idx 107643 (stray `# ` instead of `#Y`), idx 107716 and 108899
(plain `<...>`-wrapped single sentences mistakenly translated instead of
kept verbatim per rule 3), idx 108171 (extra `#E` inserted mid-string),
idx 108345 and 109051 (the literal `%ds`→`%dd` duration-suffix conversion
mistakenly typed as `%sd`, corrupting the `%d` token itself into `%s`),
and idx 108518 (`Light Attacks` in a stat tag mistakenly singularized,
breaking the tag-content-must-match-byte-for-byte rule). Re-validated at
0 mismatches, and a final `qa_check.py --locale` on the whole
`locale/phase7.jsonl` file (10,000 entries) also came back clean.

Phase 7 is now 10,000/30,000 rows done (33.33%). Overall: 189,704/461,704
unique strings (41.09%), in-game coverage 71.96%. No other phases were
touched this session.

## 2026-09-27 — Correction: `_diff` CDN restore is Steam-only

The 2026-09-18 finding that the `LocalData\Patch\HD\oversea\locale\`
copy of `translate_words_map_en_diff` is always restored from NetEase's
CDN on launch turned out to be client-specific. All earlier testing had
been done on the **Steam** client only. Retesting with NetEase's own
standalone launcher (the official WWM launcher) showed the patched `_diff`
file is **not** reverted — it stays patched across launches, so the whole
patch (base, `_diff`, `__small`, `__small_diff`) is effective there. Why
the two clients differ hasn't been investigated.

Updated `CLAUDE.md` ("Deployment gotcha"), `README.md` (Steam /
official-launcher install steps and Known Limitations §1) and
[[Format-Spec]] §7 accordingly. Practical implication: translating
`_diff`-only strings is fully worthwhile for official-launcher players;
on Steam they still read as English until NetEase folds `_diff` into the
base package. No translation data touched this session.

## 2026-09-29 — Session 59: Phase 7 continuation (idx 126,000–127,999, 2,000 rows)

Phase 7 advanced from 26,000/30,000 to 28,000/30,000 (93.33%); 0 QA mismatches on the first pass.
No new terminology decisions. Overall: 235,704 / 461,704 unique strings (51.05%), in-game coverage
77.65%. Details in [[Current-Status]] and [[Phase-7]].

## 2026-09-29 — Session 60: Phase 7 completed (idx 128,000–129,999, 2,000 rows)

Phase 7 finished: 28,000/30,000 to **30,000/30,000 (100.00%)**. Four 500-row passes merged into one
batch; `qa_check.py --locale` 0 mismatches on the merged file. Two idx-labelling slips (a skipped row
shifting ~22 labels at idx 128366 and ~12 at idx 129376) were caught by an alignment check against the
source and fixed before appending — token validation alone did not flag most of them. No new
terminology decisions. Overall: 237,704 / 461,704 unique strings (51.48%), in-game coverage 78.02%.
Details in [[Current-Status]] and [[Phase-7]].

## 2026-09-29 — Session 61: Phase 8 continuation (idx 132,000–133,999, 2,000 rows)

Phase 8 advanced from 2,000/30,000 to **4,000/30,000 (13.33%)**. Four 500-row passes merged into one batch
(2,000 lines, idx verified sequential); `qa_check.py --locale` 0 mismatches on the first pass for every pass
and the merged file (one initial MARKUP hit at idx 132353 — a `#handsome#or#beautiful#` gender switch whose
words had been translated — fixed before the merge was accepted). Untranslated-by-convention rows (names,
usernames) were auto-filled from the source by the merge script rather than retyped. Overall: 239,704 /
461,704 unique strings (51.92%), in-game coverage 78.37%. Details in [[Current-Status]] and [[Phase-8]].

## 2026-09-30 — Session 62: Phase 8 continuation (idx 134,000–135,999, 2,000 rows)

Phase 8 advanced from 4,000/30,000 to **6,000/30,000 (20.00%)**. Four 500-row passes merged into one batch
(2,000 lines, idx verified sequential); `qa_check.py --locale` 0 mismatches on the first pass for every pass and
the merged file. Each hand-written row carried its idx plus a source-text prefix, checked by the merge script
(one wrong idx at 135391→135392 was caught that way). Overall: 241,704 / 461,704 unique strings (52.35%),
in-game coverage 78.71%. Details in [[Current-Status]] and [[Phase-8]].

## 2026-10-03 — Session 76: Phase 9 continuation (idx 162,000–165,999, 4,000 rows)

Phase 9 advanced from 2,000/30,000 to **6,000/30,000 (20.00%)** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches after four fixes (an `#A` format-code prefix and three translated plain `<...>` tags).
Overall: 297,704 / 461,704 unique strings (64.48%), in-game coverage 85.00%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-03 — Session 77: Phase 9 continuation (idx 166,000–169,999, 4,000 rows)

Phase 9 advanced from 6,000/30,000 to **10,000/30,000 (33.33%)** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches after one fix (a composite `<Skill|id|#C|a|b>` tag that lost a segment).
Overall: 301,704 / 461,704 unique strings (65.35%), in-game coverage 85.36%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-04 — Session 78: Phase 9 continuation (idx 170,000–173,999, 4,000 rows)

Phase 9 advanced from 10,000/30,000 to **14,000/30,000 (46.67%)** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass (one mistyped `#M…#E` tag at idx 173021 was caught by eye before the run).
Overall: 305,704 / 461,704 unique strings (66.21%), in-game coverage 85.73%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-04 — Session 79: Phase 9 continuation (idx 174,000–177,999, 4,000 rows)

Phase 9 advanced from 14,000/30,000 to **18,000/30,000 (60.00%)** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch and the whole dictionary (pass 1 had a +1 label drift from idx 174186 that the prefix guard auto-realigned).
Overall: 309,704 / 461,704 unique strings (67.08%), in-game coverage 86.09%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-04 — Session 80: Phase 9 continuation (idx 178,000–181,999, 4,000 rows)

Phase 9 advanced from 18,000/30,000 to **22,000/30,000 (73.33%)** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch and the whole dictionary (no realignment or QA fix needed).
Overall: 313,704 / 461,704 unique strings (67.94%), in-game coverage 86.46%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-04 — Session 81: Phase 9 continuation (idx 182,000–185,999, 4,000 rows)

Phase 9 advanced from 22,000/30,000 to **26,000/30,000 (86.67%)** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch and the whole dictionary (one dropped `#E` at idx 184385 caught by eye beforehand).
Overall: 317,704 / 461,704 unique strings (68.81%), in-game coverage 86.82%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-04 — Session 82: Phase 9 completed (idx 186,000–189,999, 4,000 rows)

Phase 9 advanced from 26,000/30,000 to **30,000/30,000 (100.00%) — complete** at the 4,000-rows-per-iteration cadence. Eight 500-row passes merged into one batch
(4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase9.jsonl` and the whole dictionary (one stray `#P` at idx 187956 caught by eye beforehand).
Overall: 321,704 / 461,704 unique strings (69.68%), in-game coverage 87.19%. Details in [[Current-Status]] and [[Phase-9]].

## 2026-10-04 — Session 83: Phase 10 continuation (idx 192,000–195,999, 4,000 rows)

Requested as "continue phase 9", but Phase 9 was already complete (session 82); the owner chose Phase 10 instead. Phase 10 advanced from 2,000/30,000 to **6,000/30,000 (20.00%)** at the 4,000-rows-per-iteration cadence.
Eight 500-row passes merged into one batch (4,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary.
Overall: 325,704 / 461,704 unique strings (70.54%), in-game coverage 87.56%. Details in [[Current-Status]] and [[Phase-10]].

## 2026-10-05 — Session 84: Phase 10 continuation (idx 196,000–197,999, 2,000 rows)

Requested as "Aku ingin melanjutkan phase 10 dengan 2000 per iterasi" — Phase 10 advanced from 6,000/30,000 to **8,000/30,000 (26.67%)** at the 2,000-rows-per-iteration cadence.
Four 500-row passes merged into one batch (2,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary.
Overall: 327,704 / 461,704 unique strings (70.98%), in-game coverage 87.75%. Details in [[Current-Status]] and [[Phase-10]].

## 2026-10-05 — Session 85: Phase 10 continuation (idx 198,000–199,999, 2,000 rows)

Requested as "Aku ingin melanjutkan phase 10 dengan 2000 per iterasi" — Phase 10 advanced from 8,000/30,000 to **10,000/30,000 (33.33%)** at the 2,000-rows-per-iteration cadence.
Four 500-row passes merged into one batch (2,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary.
Overall: 329,704 / 461,704 unique strings (71.41%), in-game coverage 87.93%. Details in [[Current-Status]] and [[Phase-10]].

## 2026-10-05 — Session 86: Phase 10 continuation (idx 200,000–201,999, 2,000 rows)

Requested as "Aku ingin melanjutkan phase 10 dengan 2000 per iterasi" — Phase 10 advanced from 10,000/30,000 to **12,000/30,000 (40.00%)** at the 2,000-rows-per-iteration cadence.
Four 500-row passes merged into one batch (2,000 lines, idx strictly sequential); `qa_check.py --locale` 0 mismatches on the first run of every pass, the merged batch, `locale/phase10.jsonl` and the whole dictionary. One slip caught by the post-merge sweep before append: the Awaken Mountain Bell inscription (idx 201304) had been labelled 201305 (a name row); fixed in the pass file and re-merged.
Overall: 331,704 / 461,704 unique strings (71.84%), in-game coverage 88.11%. Details in [[Current-Status]] and [[Phase-10]].


## 2026-10-09 — Session 115: Phase 13 continuation (idx 298,000–299,999, 2,000 rows)

Completed the full requested 2,000-row iteration. Phase 13 advanced from 18,000/30,000 to **20,000/30,000 (66.67%)**. Next idx: **300,000**. No commit was created.

The primary agent translated idx 298,000–298,499; three explicitly authorized subagents translated idx 298,500–298,999, 299,000–299,499 and 299,500–299,999. Scratch files stayed outside the repository. The primary agent reviewed the combined batch before appending to `locale/phase13.jsonl`.

1,565 rows differ from source; 435 retain names, short poetic titles, stat/developer labels and opaque cases under standing rules. Dialogue uses gue/lo; UI and narrative use neutral Indonesian. Long prose was translated in full: the mysterious cloth sack, Lady Zhou's Tang Coin tragedy, cat letters and lore, the Mohist travel diary, Crane's letter, and Zhang Yichao's promise to a farmer. Retainer and Physiotherapy stay English; Confucius remains the source proper name. No new terminology rule was introduced.

Merged-batch and whole-dictionary `qa_check.py --locale` passed: 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional checks confirmed exactly 2,000 sequential idx, opaque dollar/date placeholders, newline and literal backslash-n counts, and no Cyrillic characters. No unchanged long prose or suspiciously shortened long text was found; sampled letters and lore were reviewed. `python tools/progress.py --write` regenerated the progress block.

Overall: 432,704 / 461,704 unique strings (93.72%), in-game coverage 97.34%.

See [[idx-298000-299999]] and [[Phase-13]].


## 2026-10-09 — Session 120: Phase 13 continuation (idx 305,000–305,999)

Added 1,000 rows, bringing Phase 13 to **26,000/30,000 (86.67%)**. Next idx: **306,000**. The user's request to finish Phase 13 remains outstanding: **4,000 rows remain**. No commit created; primary agent only.

Long narrative and combat guides translated in full; established names, stat labels and opaque tokens preserved. No new terminology rule. Each scratch batch passed QA before append. Full-dictionary QA passed with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Additional checks confirmed 1,000 sequential idx, opaque dollar/date placeholders and source newline counts. `python tools/progress.py --write` refreshed the generated block. See [[idx-305000-305999]] and [[Phase-13]].

Overall: 446,704 / 461,704 unique strings (96.75%), in-game coverage 98.62%.

## 2026-10-09 — Session 121: Phase 12 continuation (idx 269,000–272,999, 4,000 rows)

Completed the requested 4,000-row iteration. Phase 12 advanced from 19,000/30,000 to **23,000/30,000 (76.67%)**. Next idx: **273,000**. No commit created; primary agent only. Scratch files stayed outside the repository.

3,034 rows differ from source; 966 retain established names, short poetic titles, stat/developer labels and opaque cases. Dialogue uses gue/lo; narrative and UI use neutral Indonesian. Long letters, diaries and stories were translated in full. Markup, opaque dollar/date/link placeholders, newline counts and literal backslash-n counts were preserved. No new terminology rule was introduced.

Merged-batch and whole-dictionary QA passed with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Additional review confirmed exactly 4,000 sequential idx, no Cyrillic characters, no unchanged long prose and no suspiciously shortened long text. `python tools/progress.py --write` regenerated the progress block. Phase 12 log, batch note and Current Status were updated. See [[idx-269000-272999]] and [[Phase-12]].

Overall: 450,704 / 461,704 unique strings (97.62%), in-game coverage 98.99%.


## 2026-10-09 — Session 122: Phase 13 completed (idx 306,000–309,999, 4,000 rows)

Finished the user's request to complete Phase 13. Appended all 4,000 remaining rows; **Phase 13 is now 30,000/30,000 (100.00%)**, covering idx 280,000–309,999 without gaps or duplicates. No commit created.

Primary agent translated 306,000–306,999; three user-authorized translator subagents handled the remaining three 1,000-row batches. Primary review and integration followed. All scratch files stayed outside the repository. 3,217 rows differ from source; 783 retain established names, short poetic titles, stat/gear labels, opaque tags, technical or unreadable text. No new terminology rule.

Long lore and full Arena rules were translated without abridgment; both player-name lists in 309676 remain identical. Merged-batch and whole-dictionary QA: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Additional checks confirmed complete phase coverage, dollar/date markers, newline and literal backslash-n counts, long-text completeness, and player-name preservation. `python tools/progress.py --write` refreshed the generated tables. Updated Current Status, Phase 13 log, batch note and the Phase 13 roadmap row. The only remaining phase is Phase 12, next idx 273,000 (7,000 rows remain).

Overall: 454,704 / 461,704 unique strings (98.48%), in-game coverage 99.36%.

See [[idx-306000-309999]] and [[Phase-13]].

## 2026-10-09 — Session 123: Phase 12 partial checkpoint (idx 273,000–273,499)

The requested 4,000-row iteration (idx 273,000–276,999) is not complete. Saved 500 validated rows, idx 273,000–273,499; 3,500 rows remain in this iteration (idx 273,500–276,999). Phase 12 now contains 23,500/30,000 rows (78.33%). Next idx: 273,500. No commit was created.

Primary agent only. 378 rows translated; 122 retained names, poetic titles, stat labels, internal labels and opaque tags under standing conventions. Dialogue uses gue/lo; UI remains neutral. Long prose includes Ji Zha's promised sword, displaced people's Haven, Xiuyan Jade and the Prosperity Soup recipe. No new terminology rule. Scratch files remained outside the repository.

The scratch batch and full 455,204-entry locale dictionary passed QA with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. The second chunk was not saved because its write command exceeded the Windows process command-length limit; none of that chunk was appended. The 4,000-row cadence remains the user's target. `python tools/progress.py --write` regenerated the tables.

Overall: 455,204 / 461,704 unique strings (98.59%), in-game coverage **99.41%**.

See [[idx-273000-273499]] and [[Phase-12]].

## 2026-10-10 — Session 124: Phase 12 — 4,000-row iteration completed (idx 273,000–276,999)

Completed the outstanding **3,500 rows, idx 273,500–276,999**. Together with the prior 500-row checkpoint, the requested **4,000-row iteration, idx 273,000–276,999, is complete**. Phase 12 now contains **27,000/30,000 rows (90.00%)**. Next idx: **277,000**; the phase has 3,000 rows remaining. No commit was created.

The 3,500 new rows contain 2,739 changed translations and 761 retained names, short poetic titles, stat labels, internal labels and opaque tags. Review also corrected one missed dialogue in the prior checkpoint (idx 273453, “Feeling any better?”). Across the completed 4,000-row iteration, 3,116 rows differ from source and 884 remain verbatim under existing conventions. Dialogue follows gue/lo; UI uses neutral Indonesian. No new glossary rule was introduced.

The user explicitly authorized subagents. The primary agent translated 273,500–273,999; three subagents handled separate 1,000-row ranges 274,000–274,999, 275,000–275,999 and 276,000–276,999. Their saved files were recovered after the usage-limit interruption, reviewed and merged by the primary agent. Scratch files stayed outside the repository. Twelve rows with encoding-damaged punctuation were repaired, including the proper-name apostrophe in Cheng’en Town (274196).

Long prose was translated in full, including Tianyou's chess training, Shi Zhen and Murong Yuan, Brother Qiang's letter, the golden-bird painter, Zhang Huaishen's childhood, Old Snow, Jiang Wei's reunion, Swallow's flight experiments, the Mohist identification handbook, Arena rules and the complete Lucky Turtle reward probabilities. Plain angle tags remain unchanged, including idx 275391.

The merged **4,000-row iteration**, the **3,500-row remainder**, and the full **458,704-entry locale dictionary** passed `qa_check.py --locale`: 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional checks confirmed exact sequential idx, dollar/date placeholders, actual newlines, literal backslash-n and backslash-v markers, no introduced Cyrillic or replacement characters, and no suspiciously shortened or untranslated long prose. Numeric-review differences were harmless formatting (1,000 to 1.000) and spelling out a repeated count of three. `python tools/progress.py --write` refreshed the generated tables.

Overall: 458,704 / 461,704 unique strings (99.35%), in-game coverage 99.73%.

See [[idx-273500-276999]], [[idx-273000-273499]] and [[Phase-12]].

## 2026-10-10 — Session 125: Phase 12 completed (idx 277,000–279,999)

Completed all remaining **3,000 rows, idx 277,000–279,999**. Phase 12 now contains **30,000/30,000 rows (100.00%)**, covering idx 250,000–279,999 without gaps or duplicates. All original phases and Update-1 are complete. No commit was created.

The user explicitly authorized subagents. Three translators each handled a disjoint 1,000-row range in temporary files outside the repository; the primary agent reviewed and merged their output before appending. This batch contains 2,327 changed translations and 673 retained names, short poetic titles, stat labels, internal labels and opaque tags under standing conventions. Dialogue follows gue/lo; UI remains neutral. No new glossary rule was introduced.

Long prose was translated in full, including Hui at Skybrim Market, the village-school letters, Xi Huai's letter accompanying Yuelu, Qi Yitang and Gu Pan's wedding, Huiyao's backstory and Lie Yan's battle. Plain angle tags and opaque placeholders remain intact.

Merged-batch and whole-dictionary `qa_check.py --locale` passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional review checked exact sequential idx, dollar/date placeholders, actual newlines, literal backslash-n and backslash-v markers, introduced replacement/Cyrillic characters, retained rows and long-text completeness. `python tools/progress.py --write` regenerated the progress tables.

Overall: 461,704 / 461,704 unique strings (100.00%), in-game coverage 100.00%.

See [[idx-277000-279999]] and [[Phase-12]].

## 2026-10-15 — Session 126: game update v2.3 → Update-2 setup

Migration session, no translation. The repo-root `translate_words_map_en` and `translate_words_map_en_diff` were replaced with the **v2.3** files (v2.2 copies kept locally as untracked `*.before`, now in `.gitignore`). v2.3 base: 1,122,784 entries (was 826,388); v2.3 `_diff`: 8,422 entries incl. 1,647 tombstones (was ~213k — NetEase merged most of it into the base). `__small` / `__small_diff` are no longer shipped (verified by the user on Steam and the official launcher) and were removed from the repo, `tools/patch_all.py`, `tools/rebuild_unique_strings.py`, `tools/progress.py`, the release workflow and player docs.

Re-dumped `strings.jsonl` and ran `rebuild_unique_strings.py --extra strings_diff.jsonl`: **72,553** new strings appended as idx 461,704–534,256, old idx untouched. 29,022 old strings no longer occur in v2.3 and stay in the dictionary. At the user's request the new block is split per ~30,000 strings: **Update-2A** (461,704–491,703), **Update-2B** (491,704–521,703), **Update-2C** (521,704–534,256), added to `PHASES`. `release-patch.yml` now publishes only base + `_diff` and labels the release v2.3. The v2.3 `strings.jsonl` (114 MB) exceeds GitHub's 100 MB limit, so it is no longer tracked; both workflows regenerate it with `wwm_locmap.py dump` before `progress.py`.

Overall: 461,704 / 534,257 unique strings (86.42%), in-game coverage 90.65%.

See [[Update-2]] and [[Current-Status]].

## 2026-10-15 — Session 127: Update-2A partial checkpoint (idx 461,704–462,703)

Saved **1,000 validated rows**, idx **461,704–462,703**, to `locale/update2a.jsonl`. The requested **4,000-row iteration (461,704–465,703) is not complete**: **3,000 rows remain, idx 462,704–465,703**. Resume this remainder before starting a new 4,000-row iteration. Update-2A is 1,000/30,000 (3.33%). No commit was created. Primary agent only.

709 rows differ from source; 291 retain names, short poetic titles, skill/stat labels and technical labels under existing conventions. This checkpoint includes Qingzhou/Jiangnan introductions, the Chen family journey, Homestead recruitment, Guild Battle assistance, Six Arts trials, seafood lore, and the new fan/drum/blade skill effects. Dialogue uses gue/lo; UI remains neutral. No new glossary rule was introduced. Full prose was translated without shortening; opaque angle tags, dollar variables and newline markers were preserved. Temporary files stayed outside the repository. The first temporary batch was lost when the execution sandbox's TEMP directory changed between calls; both translation chunks were recovered from this chat's own tool-call records and validated before saving.

Scratch-batch and full-dictionary QA passed: 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. The saved file contains exactly 1,000 consecutive idx. Actual newline and literal backslash-n counts were checked against source. `python tools/progress.py --write` refreshed the generated tables.

Overall: 462,704 / 534,257 unique strings (86.61%), in-game coverage 91.98%.

See [[Update-2]] and [[Current-Status]].

## 2026-10-15 — Session 128: Update-2B partial checkpoint (idx 491,704–492,203)

Saved **500 validated rows**, idx **491,704–492,203**, to `locale/update2b.jsonl`. The requested **4,000-row iteration (491,704–495,703) remains incomplete**: **3,500 rows remain, idx 492,204–495,703**. Continue this remainder before starting another iteration. Update-2B is 500/30,000 (1.67%). No commit was created. Primary agent only.

453 rows differ from source; 47 retain names, short poetic titles, stat/gear labels or opaque tags under existing conventions. Dialogue uses gue/lo; UI remains neutral. This checkpoint includes the full supplied Gongsun Chou, Part I excerpt (idx 491708), Silver Needle's summer-illness treatise (491796), the Mount Tai dialogue, the privy-wall account (491896), Boat of Paper history (492121), and Cheng Huaijin's biography (492133). The supplied excerpt's final ellipsis remains; no missing continuation was invented. No new glossary rule was introduced.

The temporary batch passed QA before saving; full-dictionary QA also passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional checks confirmed 500 consecutive idx, dollar/date placeholders, actual newline counts and no replacement characters. Scratch files stayed outside the repository. `python tools/progress.py --write` refreshed the generated tables, including the independently saved Update-2A checkpoint.

Overall: 463,204 / 534,257 unique strings (86.70%), in-game coverage 92.02%.

See [[Update-2]] and [[Update-2B]].

## 2026-10-15 — Session 129: Update-2A — 4,000-row iteration completed (idx 461,704–465,703)

Completed the remaining **3,000 rows, idx 462,704–465,703**. Together with session 127's 1,000-row checkpoint, the requested **4,000-row iteration (461,704–465,703) is complete**. `locale/update2a.jsonl` now has **4,000/30,000 rows (13.33%)**, strictly consecutive without gaps or duplicates. Next idx: **465,704**. No commit was created.

The user explicitly authorized subagents. Three translators handled disjoint 1,000-row ranges 462,704–463,703, 463,704–464,703, and 464,704–465,703 in stable temporary files outside the repository. The primary agent reviewed retained entries and long prose, corrected four encoding-damaged characters and common animal/plant labels, validated the merged output, and appended it while preserving the original 1,000-row checkpoint byte-for-byte. This session added 2,145 changed translations and 855 retained names, poetic titles, Skill/stat labels and opaque cases. Across the complete 4,000-row iteration, 2,854 rows differ from source and 1,146 remain verbatim under existing conventions. Dialogue uses gue/lo; UI stays neutral. No new glossary rule was introduced.

Long text was translated in full, including the octopus/mudskipper lore, birthday letter with longevity noodles, Inkbound Order horror-stage introduction, Everbloom Bazaar description, Jian Xingzhi's Mount Tai investigation, the Jiaqu Houguan sick-leave artifact and the Analects excerpt on virtue and friendship (465621). The book title Analects remains consistent; ordinary animal/plant labels include Monyet Emas, Kucing Lynx, Ivi, Klivia and Hiasint. Plain angle tags, stat tags, dollar/date variables and both actual and literal newline markers are preserved.

The merged 3,000-row remainder, full 4,000-row iteration and full 466,204-entry locale dictionary passed QA: 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Extra checks confirmed exact sequential idx, dollar/date placeholders, actual/literal newlines, no introduced replacement/Cyrillic characters and no suspiciously shortened long prose. Numeric differences were reviewed and only reflect Indonesian decimal/thousands separators or spelling out a count of four. `python tools/progress.py --write` regenerated the status tables, including Update-2B's independently saved 500-row checkpoint.

Overall: 466,204 / 534,257 unique strings (87.26%), in-game coverage 93.10%.

See [[Update-2]] and [[Current-Status]].

## 2026-10-15 — Session 130: Update-2C — 4,000-row iteration completed (idx 521,704–525,703)

- Created `locale/update2c.jsonl` with 4,000 rows (idx 521,704–525,703). Update-2C 4,000/12,553 (31.86%); next idx **525,704**. No commit created. Primary agent only; ten 400-row chunks.
- 3,535 changed / 465 retained (names, poetic titles, Skill/set labels, `$T()` variables). No new terminology rule. Details: [[Update-2C]].
- Chunk and whole-batch QA, plus the full 470,204-entry dictionary: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.
- Overall: 470,204 / 534,257 unique strings (88.01%), in-game coverage 93.46%.

## 2026-10-15 — Session 131: Update-2B — 4,000-row iteration completed (idx 491,704–495,703)

Completed the remaining **3,500 rows, idx 492,204–495,703**. Together with session 128's 500-row checkpoint, the requested **4,000-row iteration (491,704–495,703) is complete**. `locale/update2b.jsonl` now contains **4,000/30,000 rows (13.33%)**, strictly consecutive without gaps or duplicates. Next idx: **495,704**. No commit was created.

The user explicitly authorized subagents. Three translators handled disjoint 1,000-row ranges 492,204–493,203, 493,204–494,203 and 494,204–495,203; the primary agent translated 495,204–495,703, reviewed the results and appended one merged batch. All temporary files stayed outside the repository. The new 3,500 rows contain **3,269 changed translations and 231 retained names, short poetic titles, Skill/stat labels and opaque tags**. Across the full 4,000-row iteration, 3,722 rows differ from source and 278 remain verbatim under standing conventions. Dialogue uses gue/lo; UI is neutral. No new glossary rule was introduced. Terminal Pivot Tower stays English, following existing precedent at idx 36264.

Long prose was translated in full, including the Duke Yin years 3–5 classic (493967), the ritual and poetry excerpts, Qian Duoduo's debt to Wang Qing (495301), Qi Yitang and Gu Pan (495441), Mourning Rites (495488), and Teng Wen Gong, Chapter II (495637). Independent subagent review of ten long entries found no omissions or actionable semantic issues. Complete angle tags at 492372 and 493715 remain verbatim under the formatting convention.

Each translator's output and the merged 3,500-row batch passed QA before append; the full 473,704-entry locale dictionary passed with 0 PROMPT_LEAK, MARKUP, EMPTY and IDX findings. Additional checks confirmed the full iteration's 4,000 sequential idx, dollar/date/link placeholders (including formatted dollar variables), actual and literal newline markers, no introduced replacement/Cyrillic characters, and no suspiciously shortened long texts. Numeric differences were reviewed and only reflect 5:00→05:00 and 4:59→04:59 formatting. `python tools/progress.py --write` refreshed the generated tables, including Update-2A/2C's independently completed iterations.

Overall: 473,704 / 534,257 unique strings (88.67%), in-game coverage 93.77%.

See [[Update-2B]] and [[Update-2]].

## 2026-10-15 — Session 132: Update-2C — second 4,000-row iteration completed (idx 525,704–529,703)

- Appended 4,000 rows (idx 525,704–529,703) to `locale/update2c.jsonl` in ten 400-row chunks, each QA-checked before append. Update-2C 8,000/12,553 (63.73%); next idx **529,704**. No commit created. Primary agent only.
- 3,180 changed / 820 retained (names, poetic titles, Skill/stat labels, `$T()` variables, plain angle tags). No new terminology rule. Details: [[Update-2C]].
- Chunk QA and the full 477,704-entry dictionary: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.
- Overall: 477,704 / 534,257 unique strings (89.41%), in-game coverage 94.13%.

## 2026-10-15 — Session 133: Update-2C — third 4,000-row iteration completed (idx 529,704–533,703)

- Appended 4,000 rows (idx 529,704–533,703) to `locale/update2c.jsonl` in ten 400-row chunks, each QA-checked before append. Update-2C 12,000/12,553 (95.59%); next idx **533,704** (553 rows left for a final short batch). No commit created. Primary agent only.
- 3,739 changed / 261 retained (names, poetic titles, Skill/stat labels, `$T()` variables, debug labels, plain angle tags). No new terminology rule. Details: [[Update-2C]].
- Chunk QA, the 12,000-row file and the full 484,504-entry dictionary: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.
- Overall: 484,504 / 534,257 unique strings (90.69%), in-game coverage 94.93%. (Total includes Update-2A rows added by a separate session in parallel.)

## 2026-10-15 — Session 134: Update-2A — second 4,000-row iteration completed (idx 465,704–469,703)

- Appended 4,000 rows (idx 465,704–469,703) to `locale/update2a.jsonl` in ten 400-row chunks, each QA-checked before append. Update-2A 8,000/30,000 (26.67%); next idx **469,704**. No commit created. Primary agent only.
- 2,758 changed / 1,242 retained (names, poetic titles, Skill/stat labels, developer labels, opaque tags, plain angle tags). No new terminology rule. Details: [[Update-2A]].
- Chunk QA and the full 485,704-entry dictionary: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.
- Overall: 485,704 / 534,257 unique strings (90.91%), in-game coverage 95.14%.

## 2026-10-15 — Session 135: Update-2C — final batch, block completed (idx 533,704–534,256)

- Appended the last 553 rows to `locale/update2c.jsonl`; **Update-2C is complete, 12,553/12,553 (100.00%)**. No commit created. Primary agent only. Details: [[Update-2C]].
- 462 changed / 91 retained (names, Inner Way/Skill/set/stat labels, opaque tags). No new terminology rule.
- Batch and full 486,257-entry dictionary: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.
- Overall: 486,257 / 534,257 unique strings (91.02%), in-game coverage 95.14%.

## 2026-10-15 — Session 136: Update-2A third 4,000-row iteration completed (idx 469,704–473,703)

Completed **4,000 sequential rows, idx 469,704–473,703**, appended to `locale/update2a.jsonl` after scratch QA. Update-2A is **12,000/30,000 (40.00%)**, next idx **473,704**; 18,000 rows remain. The original 8,000 rows were preserved byte-for-byte. No commit created.

Three user-authorized subagents translated disjoint 1,300/1,300/1,400-row ranges; the primary reviewed retained entries, corrected generic UI labels and free text outside TEXT tags, and merged the result. **3,281 changed / 719 retained** under existing name, poetic-title, material, Skill/stat and opaque-tag conventions. Dialogue gue/lo; UI neutral. No new glossary rule. All scratch files stayed outside the repository.

All 18 entries longer than 1,100 source characters were translated fully. Independent review covered the long classics and poetry: Great Oath (469716), Thousand Character Classic III (469901), Canon of Yao (470014), Duke Xi (470617), Analects Yong (470745) and Learning (471545), Gongyang history (470950), Rites of Zhou (471617), Astronomy poems (472039), Great Appendix (472277), Mohist primer (472292), ritual history (472372), seasonal poems (472690), and Lord Xi (473628). Review restored the source unit miles, Confucius and named places/stars in the Canon of Yao.

The merged batch and full locale dictionary passed `qa_check.py --locale`: 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Extra checks confirmed exact sequential idx, dollar/date/formatted-percent placeholders, actual and literal newline markers, no introduced replacement/Cyrillic characters, and no shortened long prose. `python tools/progress.py --write` regenerated the tables.

Overall: 490,257 / 534,257 unique strings (91.76%), in-game coverage 95.85%.

See [[Update-2A]] and [[Update-2]].

## 2026-10-15 — Session 137: Update-2B second 4,000-row iteration completed (idx 495,704–499,703)

Translated and appended **4,000 consecutive rows, idx 495,704–499,703**, to `locale/update2b.jsonl`. **Update-2B is 8,000/30,000 (26.67%)**; next idx **499,704**. No commit created.

Three user-authorized subagents translated separate ranges; the primary translated the long Duke Yin excerpt at 499547, reviewed, merged and validated. Scratch files remained outside the repository. **3,741 changed / 259 retained** under existing names, poetic titles, Skill/stat and opaque-tag rules. Dialogue gue/lo, UI neutral; no new glossary rule.

Long ritual, classical, poetry and lore prose translated in full, including Sang Da Ji (496288), Zhejiang history (496298), palace poetry (496970), village archery ceremony (497078), Azhi confession (497707), Yuzhen letter (498081), sea goddess notes (498320), classical prose (498374, 498409, 498600, 498682), and Duke Yin year one (499547). Cross-review corrected minor word choices; a replacement character at 495713 was restored to its source em dash.

Individual and merged batch QA, then the complete locale dictionary, passed with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Extra checks confirmed exactly 4,000 sequential idx, dollar/date/printf placeholders, per-row newline counts and no introduced replacement characters. `python tools/progress.py --write` refreshed generated tables.

Overall: 494,257 / 534,257 unique strings (92.51%), in-game coverage 96.21%.

See [[Update-2B]] and [[Update-2]].

## 2026-10-15 — Session 138: Update-2A fourth 4,000-row iteration completed (idx 473,704–477,703)

Translated and appended **4,000 sequential rows, idx 473,704–477,703**, to `locale/update2a.jsonl` in ten 400-row chunks by the primary agent only (no subagents, per the repo rule; the user did not ask for them). Each chunk was written to a scratch file outside the repository, checked with `qa_check.py --locale` and an extra script (exact sequential idx, newline count and leading/trailing-newline match per row, `$VAR$`/`@t[...]`/printf token multisets, no replacement or Cyrillic characters) and only then appended. **Update-2A is 16,000/30,000 (53.33%)**; next idx **477,704**; 14,000 rows remain. The existing 12,000 rows were preserved byte-for-byte. No commit created.

**3,280 changed / 720 retained** under standing conventions (character, place and sect names, short poetic titles, Skill/set/stat/Inner Way labels, Tier-gear labels, opaque tags, plain angle tags such as `<The cat will do as you say!>` and the whole-sentence tag at 475360). Dialogue gue/lo; UI/system text neutral. No new glossary rule. Established precedents were reused: Crafter / Homestead / Gift of Gab / Sound Jade / Harmonic Core stay English; "Wanderer" → Pengembara; "Master" (teacher) → Guru; seconds `s` → `d`, days `d` → `h`; decimals in prize-pool tables → comma (5,05%).

Long prose was translated in full, including the Rites of Zhou office list (474013), the Tang geography and music anthologies (474124, 476147), the "Inscription on a Humble Abode" (474023), Analects ch. 4 (474840) and Book 15 (476817), the Mencius Lilou II excerpt (477360), the Zuo Zhuan, Book of Changes and Book of Songs blurbs (475894, 474399, 475778), the Odes of Qin (476086) and Tang (477203), the woodblock-printing steps, the Xingwang secret report (474879), the six-part White Plume short story (476567) and the weapon/ink/brush/paper poem anthology (477524). Source defects: a stray Chinese title at 477628 was rendered as "Shenyi, Bagian ke-39"; the dangling trailing `
` at 477045 and the leading `
` at 477654 were kept; the literal `	` at 475078 and the `./w` marker at 475876 were preserved.

Process slips caught before release: idx 475992 first gained a trailing newline that the source lacks (removed in place after append; the check script now compares trailing newlines per row), and a typo "levelkartu-kartumu" at 477307 was fixed. The batch passed per-chunk QA and the full 501,407-entry locale dictionary with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.

Overall: 501,407 / 534,257 unique strings (93.85%), in-game coverage 97.07% (this total also includes a parallel Update-2B session's progress, 11,150/30,000 at the time of the run).

See [[Update-2A]] and [[Update-2]].

## 2026-10-16 — Session 141: Update-2B fourth 4,000-row iteration completed (idx 503,704–507,703)

Translated and appended **4,000 sequential rows, idx 503,704–507,703**, to `locale/update2b.jsonl` in eight 500-row chunks by the primary agent only (no subagents). **Update-2B is 16,000/30,000 (53.33%)**; next idx **507,704**; 14,000 rows remain. Interrupted by a usage limit after 1,500 rows and resumed the next day. Every chunk and the merged 4,000-row batch passed `qa_check.py --locale`, as did the full 510,257-entry dictionary (0 PROMPT_LEAK / MARKUP / EMPTY / IDX). Whole-sentence angle tags kept verbatim; no new glossary rule. `python tools/progress.py --write` refreshed the generated tables. No commit created.

Overall: 510,257 / 534,257 unique strings (95.51%), in-game coverage 97.86%.

See [[Update-2B]] and [[Update-2]].

## 2026-10-15 — Session 139: Update-2B third 4,000-row iteration completed (idx 499,704–503,703)

Translated and appended **4,000 sequential rows, idx 499,704–503,703**, to `locale/update2b.jsonl` in twelve chunks by the primary agent only (no subagents). **Update-2B is 12,000/30,000 (40.00%)**; next idx **503,704**. **3,768 changed / 232 retained** under standing conventions; dialogue gue/lo, UI neutral; no new glossary rule. Long classical, ritual, poetry and lore prose translated in full (Analects, Gongyang/Zuo, Mencius, Zhou Li, Tang poems, Inkbound Order history and the Seaward Gate essay). QA caught an idx off-by-one in one chunk and one whole-sentence angle tag before append; both fixed. Every chunk and the full 502,257-entry locale dictionary passed with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings; 4,000 sequential idx confirmed.

Overall: 502,257 / 534,257 unique strings (94.01%), in-game coverage 97.15% (includes the parallel Update-2A session's 16,000/30,000).

See [[Update-2B]] and [[Update-2]].

## 2026-10-16 — Session 142: Update-2B fifth 4,000-row iteration completed (idx 507,704–511,703)

Translated and appended **4,000 sequential rows, idx 507,704–511,703**, to `locale/update2b.jsonl`. **Update-2B is 20,000/30,000 (66.67%)**; next idx **511,704**; 10,000 rows remain. The existing 16,000 rows were preserved byte-for-byte. No commit created.

Three user-authorized subagents translated separate ranges; the primary handled 334 additional rows and six long entries, reviewed and merged. The session resumed after a usage limit. Temporary files stayed outside the repository; transient sandbox temp loss was recovered from this session's own tool-call history or rewritten into stable system temp. **3,729 changed / 271 retained** under existing name, poetic-title, Skill/stat/set, developer placement and opaque-tag conventions. Dialogue gue/lo; UI neutral. No new glossary rule.

Long prose translated in full, including ritual texts (507856, 509202, 510039, 510108), lore and stories (508028, 508389, 508575, 509933, 510600, 511025), the Analects Yan Yuan (509002), the Tribute of Yu (509231), classical poetry (510489), the long classical passage at 510941, and King Hui of Liang (511657). Independent review checked the longest passages and poem line completeness. Review corrected square territory side lengths in 511657, an awkward poetry phrase in 510489, and the ordinary developer note at 509030; internal placement labels remain under existing conventions. Two introduced replacement characters were corrected before append.

The merged 4,000-row batch and the full 514,257-entry locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Extra checks confirmed exact sequential idx, dollar/date/printf/literal-marker multisets, per-row newline counts and leading/trailing newline preservation, and no introduced replacement or Cyrillic characters. `python tools/progress.py --write` regenerated the tables.

Overall: 514,257 / 534,257 unique strings (96.26%), in-game coverage 98.22%.

See [[Update-2B]] and [[Update-2]].

## 2026-10-16 — Session 143: Update-2A sixth 4,000-row iteration completed (idx 481,704–485,703)

Translated and appended **4,000 sequential rows, idx 481,704–485,703**, to `locale/update2a.jsonl`. **Update-2A is 24,000/30,000 (80.00%)**; next idx **485,704**; 6,000 rows remain. The existing 20,000 rows were preserved byte-for-byte (SHA-256 prefix verified). No commit created.

Three user-authorized subagents translated separate ranges; the primary translated 300 rows, reviewed and merged. The session resumed after a usage limit. All scratch files stayed outside the repository; transient sandbox temp loss was recovered from the session's own tool-call history and outputs were saved to stable shared system temp. **3,672 changed / 328 retained** under existing name, poetic-title, Skill/stat/set, developer placement and opaque-tag conventions. Dialogue gue/lo; UI neutral. No new glossary rule.

Long prose translated in full, including mourning garments (481747), Lin Xiaoyu (481857), Lu Zundu's record (482181), Taoist poems (482286), Gongsun Chou Part B (482521), Zhao Xiaogang (482616), Bright Hall positions (483109), Wang Zhi (483137), music and geography anthologies (483200, 483454), the medicinal treatise (483287), sacrifice ceremony (483969), Eight Immortals (484158), Bei Airs (484170), Huang Zhishui (484546), Zhou Qiang (484654), Chen Zixi (484683), Tan Gong I (485146), Monthly Ordinance VI (485592), and Li Yuzhi (485608). Independent review of nine long passages found no omitted paragraphs or stanzas. Review corrected sleeve versus arm (482286), the youth-age hierarchy in funeral rites (485146), and ordinary labels such as Waterlogged Notes and Stone Lock Toss. The literal backslash-n at 484901 was restored exactly before append.

The merged 4,000-row batch and the full 518,257-entry locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. Extra checks confirmed exact sequential idx, dollar/date/printf/literal-marker multisets, per-row newline counts and leading/trailing newline preservation, and no introduced replacement or Cyrillic characters. `python tools/progress.py --write` regenerated the tables.

Overall: 518,257 / 534,257 unique strings (97.01%), in-game coverage 98.57%.

See [[Update-2A]] and [[Update-2]].

## 2026-10-16 — Session 144: Update-2B sixth 4,000-row iteration completed (idx 511,704–515,703)

Translated and appended **4,000 sequential rows, idx 511,704–515,703**, to `locale/update2b.jsonl` in eleven chunks of 340–400 rows by the primary agent only (no subagents, per the repo rule; the user did not ask for them). Each chunk was written to a scratch file outside the repository and checked with `qa_check.py --locale`; the merged batch was then checked with an extra script (exact sequential idx 511,704–515,703, per-row newline counts and leading/trailing newline match, `$VAR$`/`$T(n)`/`@t[...]`/printf/`{...}` multisets, no replacement or Cyrillic characters) before appending. **Update-2B is 24,000/30,000 (80.00%)**; next idx **515,704**; 6,000 rows remain. The existing 20,000 rows were preserved byte-for-byte (the file uses CRLF line endings; the new rows were appended with CRLF to match). No commit created.

**3,374 changed / 626 retained** under standing conventions (character, place and sect names, short poetic titles, Skill/set/stat/Tier labels, developer placement labels such as "Hangzhou Resident N" / "Placeholder Artisan N", opaque tags, whole-sentence angle tags at 515433 and 515525). Dialogue gue/lo; UI/system text neutral. No new glossary rule. Precedents reused: "Kini Menampilkan [X]"; "Membuka Emote …"; Wanderer → Pengembara; Senior/Junior Sister/Brother stay English; Crafter/Homestead/Gift of Gab stay English; seconds `s` → `d` (including `%02dm%02ds` → `%02dm%02dd`); English dates → Indonesian inside colour tags ("9 Feb", "10 Jun"); decimals → comma (`#Y15,00%#E`, `0,5 detik`); `<Limited` truncated titles keep the stray `<`.

Long prose translated in full, including Gongyang Duke Xuan (511736), Airs of Zheng (511778), Duke Ai Zuo/Gongyang (512076), the Xian and Dun hexagrams (512562, 512791), the Qian hexagram with its commentaries (512759), the Rockspire Street essay (512582), the Qi Xiaozhou and Wei Yidu story (513626), the Moth Immortal journal (513741), the Wellspring Town essay (513803), the Yueji (514080, Chinese source rendered in Indonesian), Interpretation of the Classics No. 26 (514359), Mencius King Hui of Liang Part II (514871), the Erudition Hall essay (514888), the Rite of Sacrifices (513056), the Odes of Wei (515473) and the Shan'er cat, Elder Hu pancake, Good the temple cat and reed-shadow short stories. Source defects kept: leading-comma and trailing-comma fragments (511891, 512251, 514602, 515596), unterminated `<` at 513171, 514109, 514807, 515306; the `<LINK ...>`/`<IMAGE ...>` markup at 514055 and 514433 kept intact with only text outside the tags translated (shop names inside the link left in English).

Process notes: one chunk-8 typo ("berretorika") and awkward wording at 514359 were fixed before append; idx 515576 had its two `#Y…#E` pairs merged and was restored to the source structure after the QA flagged a MARKUP mismatch. A parallel Update-2A session (143) finished its sixth iteration while this one ran, so the overall line below also includes Update-2A's 24,000 rows. `python tools/progress.py --write` regenerated the tables.

Overall: 522,257 / 534,257 unique strings (97.75%), in-game coverage 98.93%.

See [[Update-2B]] and [[Update-2]].

## 2026-10-16 — Session 145: Update-2B seventh 4,000-row iteration completed (idx 515,704–519,703)

Translated and appended **4,000 sequential rows, idx 515,704–519,703**, to `locale/update2b.jsonl`. **Update-2B is 28,000/30,000 (93.33%)**; next idx **519,704**; 2,000 rows remain. Three user-authorized subagents translated disjoint ranges; the primary completed 334 rows and three long passages, reviewed, merged and validated. The earlier 24,000 rows were preserved byte-for-byte (SHA-256 prefix verified); new rows use the existing CRLF line endings. No commit created.

**3,709 changed / 291 retained** under the established names, short poetic titles, Skill/stat/set/Tier labels, developer placement labels and opaque-tag conventions. Dialogue gue/lo; UI neutral. No new glossary rule. Nearby precedents were checked and reused for Laureate Lin, Twin Laureates, Ten Sages and Sage Tang; Shengle Sect remains a faction name. Truncated source fragments remain truncated, including 519537 and the stray `<` at 519650.

Long prose translated fully, including mourning rituals (515805), the birds and beasts anthology (515967), Miscellaneous Records II (516047), Kun and its commentaries (516313), the classical allusion anthology (516370), Minor Odes (516375), Duke Yin first/second-year chronicle (516508), the six-part Li Zhaoxue story (516703), Tai Bo (516772), the ritual inheritance text (516785), the allusion anthology (517137), Hundred Flowers II (517656), the Silkworm Mother treatise (517989), Shan Fu's story (518325), the hexagram sequence (518832), the market instructions (519107), Po's letter (519212), Great Declaration II (519648), and the Bin poems (519689). Independent review found no omissions in 516703/516508; review preserved noble-rank distinctions in 516508. A poem typo at 515967 was corrected before merge.

All scratch files stayed outside the repository. The merged 4,000-row batch and full locale dictionary passed `qa_check.py --locale` with **0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings**. Extra checks confirmed exact sequential idx, dollar/date/printf/literal-marker multisets, per-row newline counts and leading/trailing newlines, and no introduced replacement or Cyrillic characters. `python tools/progress.py --write` regenerated the tables. The overall snapshot also includes a parallel Update-2A session's work (27,300 rows at this run).

Overall: 529,557 / 534,257 unique strings (99.12%), in-game coverage 99.58%.

See [[Update-2B]] and [[Update-2]].

## 2026-10-16 — Session 146: Update-2A completed (idx 485,704–491,703)

Translated and appended the **final 6,000 rows of Update-2A, idx 485,704–491,703**, to `locale/update2a.jsonl` in twenty 300-row chunks by the primary agent only (no subagents, per the repo rule; the user did not ask for them). Each chunk was written to a scratch file outside the repository, merged by a helper that fills untouched rows with the source text and checks newline counts, leading/trailing newlines, `$VAR$`/`@t[...]`/`{...}`/printf multisets and replacement characters, then passed `qa_check.py --locale` before being appended (CRLF, matching the file). **Update-2A is now complete: 30,000/30,000 (100.00%)**, strictly consecutive 461,704–491,703 with no gaps or duplicates. No commit was created.

**5,508 changed / 492 retained** under standing conventions (character, place and sect names, short poetic titles, Skill/set/stat/Tier labels, developer placement labels such as "Hangzhou Resident N" / "Placeholder Artisan N", opaque tags, whole-sentence angle tags such as the one at 488716). Dialogue gue/lo; UI/system text neutral. No new glossary rule. Precedents reused: "Kini Menampilkan [X]"; "Membuka Emote …"; Wanderer → Pengembara; Senior/Junior Sister/Brother stay English; Crafter/Homestead/Gift of Gab stay English; seconds `s` → `d`, decimals → comma, English dates → Indonesian inside colour tags ("22 Okt.", "18 Des.").

Long prose translated in full, including Confucius at Leisure (486355), the Leek-cat essay (486469), the Biaoji (488633), the Sacrificial System (487444), the Xici Part 2 (489319), Duke Huan and Duke Min Gongyang commentaries (489108, 489831), the Zhao Xiaogang cooking story (490583), Sun Qi and the Tree of Eternal Life (491342), the Verdant Tavern essays (491533) and Gaozi Part B (491472). Source defects kept: stray CJK characters in 489108 rendered as "bersumpah"; unterminated `<` at 486408 and 487119 (`<Limited` titles) kept literal; the 486167 poetic title and similar short titles left in English.

The full 532,257-entry locale dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables. The overall figure also includes a parallel Update-2B session's work (28,000/30,000).

Overall: 532,257 / 534,257 unique strings (99.63%), in-game coverage 99.82%.

See [[Update-2A]] and [[Update-2]].

## 2026-10-18 — Session 148: v2.3 hotfix → Update-2D setup

No translation — migration only. The v2.3 hotfix left `translate_words_map_en` byte-identical and grew `translate_words_map_en_diff` from 8,422 to 12,934 entries (1,919 tombstones). `rebuild_unique_strings.py` appended **1,662** new strings as idx 534,257–535,918, registered as **Update-2D** in `tools/progress.py`. `progress.py` now also reports `_diff` coverage (tracked dump `strings_diff.jsonl`); `translation-qa.yml` and `release-patch.yml` dump it before running, and the rolling release is renamed "WWM v2.3 Hotfix". (Session 147 — Update-2B completed, idx 519,704–521,703 — is recorded in [[Current-Status]] and [[Update-2B]].)

Overall: 534,257 / 535,919 unique strings (99.69%), in-game coverage 100.00% (base) / 73.01% (`_diff`).

See [[Update-2]] and [[Update-2D]].

## 2026-10-18 — Session 149: Update-2D completed (idx 534,257–535,918)

Translated all **1,662 rows of Update-2D, idx 534,257–535,918**, to a new `locale/update2d.jsonl` in seven chunks of 199–250 rows by the primary agent only (no subagents, per the repo rule). Each chunk was written to a scratch file outside the repository (only the changed rows), merged by a helper that fills untouched rows with the source text and checks newline counts, leading/trailing newlines, `$VAR$`/`@t[...]`/printf/`{...}`/`<...>`/colour-token multisets and replacement/Cyrillic characters, then passed `qa_check.py --locale` before being appended (CRLF, matching the other files). **Update-2D is now 1,662/1,662 (100.00%)**, strictly consecutive 534,257–535,918. No commit was created.

**1,407 changed / 255 retained** under standing conventions (names, places, Skill/set/stat/Tier labels, `<LTD>` emote-line tags, `Intelleektual:`/`Lv.N` labels, Tier-N affix chests, `#testN#` debug labels, opaque tags). Dialogue gue/lo; UI neutral. No new glossary rule. Precedents reused: seconds `s` → `d` (including `{}s` and `3s`), decimals → comma, English dates → Indonesian, "Red Packet" → Angpao, Senior Sister stays English, Hit Stagger / Gift of Gab / Hidden Channel / Gab-Quip-Maxim-Fluff Cards stay English, Wanderer → Pengembara, `Mode Channels`-style channel names stay English.

Long prose translated in full: Zhao Xiaogang's stories (534535, 534825), Yang Fan's notebook and posting (534728, 535826), Fan Xiangxiang (535289, 535739), the Mencius King Hui of Liang I and II excerpts (535442, 535464), the Odes of Zhou South I and II (534831, 535871), the dormitory/Study Token/Guild War League rule texts (535804, 535383, 535112) and the Phantom Bubble skill descriptions. Source defects kept: the lone truncated `...` at the end of 535464, the `tota` typo at 535830 normalised to "total", `May 2st`/`3st` quest labels rewritten as "Tanggal 2/3 Mei", and the `Skill: X>` fragments with a stray closing `>` (e.g. 534687, 534873) left as in the source.

Process slips caught by QA before append: 534818 lost one `#E` (restored), 535462 lost the space in `# Chang'an$ …#` (restored), 535804 dropped one `#Hadditional#E` pair (restored). The full 535,919-entry dictionary passed `qa_check.py --locale` with 0 PROMPT_LEAK / MARKUP / EMPTY / IDX findings. `python tools/progress.py --write` regenerated the tables.

Overall: 535,919 / 535,919 unique strings (100.00%), in-game coverage 100.00% (base) / 100.00% (`_diff`).

All of Update-1, Update-2A/2B/2C/2D and Phases 0–17 are now complete: nothing remains for the v2.3 hotfix. A patched `_diff` only sticks on the official NetEase launcher (see `CLAUDE.md`).

See [[Update-2D]] and [[Update-2]].

## 2026-11-13 — Session 150: game v2.4 [Across Autumn Waters] → Update-3 setup

No translation — migration only. v2.4 shrank `translate_words_map_en` to 1,116,561 entries (4,363 blocks; +1,332 / −7,555 keys) but **rewrote the English of 305,768 entries**, and grew `translate_words_map_en_diff` from 12,934 to 334,882 entries (1,772 tombstones). `rebuild_unique_strings.py` appended **197,743** new strings as idx 535,919–733,661, registered as **Update-3A … 3G** (30,000 each, 3G = 17,743) in `tools/profiles.py`. The rolling release is renamed "WWM v2.4 Across Autumn Waters". Coverage before any Update-3 work: 76.86% (base) / 95.35% (`_diff`).

Overall: 535,919 / 733,662 unique strings (73.05%), in-game coverage 76.86% (base) / 95.35% (`_diff`).

See [[Update-3]].

## 2026-11-14 (session 152) — Update-3B

Translated idx 565,919–595,918 (30,000 rows) via 15 subagents; QA clean. Overall: 595,919 / 733,662 unique strings (81.23%), in-game coverage 88.49% (base) / 95.38% (`_diff`). Update-3B done; next Update-3C (idx 595,919). See [[Update-3B]].

## 2026-11-15 (session 153) — Update-3C

Translated idx 595,919–625,918 (30,000 rows) via 6 subagents (5,000 each, parallel; resumed twice after usage limits); merged QA clean (0 PROMPT_LEAK / MARKUP / EMPTY / IDX). Update-3C done; next Update-3D (idx 625,919). See [[Update-3]].

## 2026-11-15 (session 154) — Update-3D

Translated idx 625,919–655,918 (30,000 rows) via 30 subagents (1,000 each; resumed after two usage limits); merged QA clean (0 PROMPT_LEAK / MARKUP / EMPTY / IDX). Update-3D done; next Update-3E (idx 655,919). Overall: 655,919 / 733,662 unique strings (89.40%), in-game coverage 93.87% (base) / 95.39% (`_diff`). See [[Update-3D]].

## 2026-11-22 — Tooling: Rust port of the toolkit (Python kept as failsafe)

No translation — tooling only. Every script now also exists in Rust: the `wwm` binary in the new
`rust/` workspace (`wwm-locmap` codec, `wwm-tools` with one module per script, `wwm-cli`), with the
same arguments, output and exit codes. `sh tools/wwm.sh <subcommand>` (or `tools\wwm.cmd` from
PowerShell) runs Rust when it is built and the Python script otherwise; `WWM_TOOLCHAIN=python`
forces Python. Profile data moved to `tools/profiles.json`, read by both — **new phases / Update-N
blocks are added there now**, not in `tools/profiles.py`. CI uses the composite action
`.github/actions/wwm-toolchain` (dispatch input → repo variable `WWM_TOOLCHAIN` → `rust`, cached
binary, automatic Python fallback when the Rust build fails); `rust-ci.yml` runs fmt/clippy/tests
on Linux + Windows and `tools/parity_check.sh` (Rust vs Python on the real data). The pre-commit
and Claude Stop hooks go through the dispatcher.

Parity on the real data: dump, qa, progress, expand, rebuild-unique, compare-update, term-lookup
and name-check (incl. `--fix`) identical; `patch-all --level 19` writes byte-identical files in
2.8 s instead of 22.8 s. Timings and the switch-back procedure: `docs/Rust-Toolchain.md`.

Overall (unchanged): 733,662 / 733,662 unique strings (100.00%), in-game coverage 100.00% (base) / 100.00% (`_diff`).

## 2026-12-10 — Session 160: game v2.5 [Blossoms in Bloom] → Update-4 setup

No translation — migration only. Both global files switched to container v2 (CN keystream works unchanged) and the official launcher moved them to `HD\oversea\v2\locale\`. Base: 1,031,315 entries (+16,551 / −101,797 keys, 308,365 values changed, mostly the v2.4 `_diff` folded in); `_diff`: 325,123 entries, 2,387 tombstones. `rebuild-unique` appended **47,873** strings as idx 736,934–784,806 = **Update-4A/4B**. CI and the release job now decrypt the keystream. A small test patch worked in game and survived a relaunch.

Overall: 736,934 / 784,807 unique strings (93.90%), in-game coverage 99.88% (base) / 71.21% (`_diff`).

See [[Update-4]].


## 2026-12-13 — Session 161: Update-4A

Update-4A complete (idx 736,934–766,933, 30,000 rows, `locale/update4a.jsonl`), translated with
subagents at the owner's request. QA 0 findings. Next: Update-4B, idx 766,934.

Overall: 766,934 / 784,807 unique strings (97.72%), in-game coverage 100.00% (base) / 94.03% (`_diff`).

See [[Update-4A]].


## 2026-12-13 — Session 162: Update-4B

Update-4B complete (idx 766,934–784,806, 17,873 rows, `locale/update4b.jsonl`), translated with
subagents at the owner's request. QA 0 findings. Every block of the dictionary is now translated.

Overall: 784,807 / 784,807 unique strings (100.00%), in-game coverage 100.00% (base) / 100.00% (`_diff`).

See [[Update-4B]].


## 2026-12-25 — Session 163: game v2.5.2 [Blossoms in Bloom] → Update-5 setup

No translation — migration only. The base grew to 1,335,865 entries (+306,981 / −2,431 keys, 23,086 values changed) by absorbing the v2.5 `_diff`; the new `_diff` has 8,212 entries, 678 tombstones. Same keystream, same file variants. `rebuild-unique` appended **8,007** strings as idx 784,807–792,813 = **Update-5** (region Jiangnan).

Overall: 784,807 / 792,814 unique strings (98.99%), in-game coverage 99.50% (base) / 18.04% (`_diff`).

See [[Update-5]].
