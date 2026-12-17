# Translation pack review — 1 December 2026

## Scope and result

Both Modrinth releases have passed the technical archive/resource checks. The findings below remain warnings; neither release is certified as fully translated or functionally tested in-game.

Reference: Custom Recipe 1.5.4, **294 keys**, checked against all **17 mod source variants available at the time of this review**. The language-code registry comes from the official Minecraft 26.3 asset metadata.

## Release results

### 1.2.0

- Technical checks: **PASS**.
- Language files: **139**.
- Full current key coverage: **0 files**.
- Partial current key coverage: **139 files**.

- **WARN — partial_coverage:** 139 language files do not cover all 294 current keys
- **WARN — english_copies:** 16 non-English locales contain over 90% unchanged English values
- **WARN — modrinth_versions:** Modrinth omits supported mod game versions: 26.1, 26.1.1, 26.1.2, 26.2, 26.3
- **WARN — legacy_pack_warning:** Older Minecraft clients may show a newer-pack warning because the shared legacy pack_format is 15

### 1.3.0

- Technical checks: **PASS**.
- Language files: **139**.
- Full current key coverage: **5 files**.
- Partial current key coverage: **134 files**.

- **WARN — partial_coverage:** 134 language files do not cover all 294 current keys
- **WARN — english_copies:** 16 non-English locales contain over 90% unchanged English values
- **WARN — modrinth_versions:** Modrinth omits supported mod game versions: 26.1, 26.1.1, 26.1.2, 26.2, 26.3
- **WARN — legacy_pack_warning:** Older Minecraft clients may show a newer-pack warning because the shared legacy pack_format is 15
- **WARN — changelog_mismatch:** The changelog claims corrections in 57 languages, but only 5 files differ, with additions only

## Actual changes from 1.2.0 to 1.3.0

Only **en_us, en_gb, fr_fr, es_es and it_it** changed. Each gained **93 keys**. No previous value was modified, no key was removed, and the other 134 language files are unchanged. The published claim about corrections in 57 languages is therefore not supported by this archive diff.

## English placeholders

The 16 non-English locales below contain 200 English-identical values out of 201. This is a content warning, not a JSON or format-argument failure. Anglish (`enp`) and Shakespearean English (`enws`) have the same issue and are separately classified as English variants.

`brb`, `cv_cu`, `esan`, `go_fr`, `got_de`, `hal_ua`, `jbo_en`, `nah`, `ovd`, `pls`, `qcb_es`, `ry_ua`, `sah_sah`, `tzo_mx`, `vp_vl`, `vro`

## Compatibility evidence

The original pack.mcmeta files declare pack_format 15, supported_formats [6, 64], min_format 6 and max_format [97, 1]. The official [Minecraft metadata rules](https://www.minecraft.net/en-us/article/minecraft-snapshot-25w31a) require legacy fields for backwards-compatible packs and modern min/max fields. The local Minecraft 26.3 client version.json reports resource format 97.1.

Older clients may still show the legacy newer-pack warning. A shared JSON-only language pack can be accepted manually; this audit did not launch those clients. New languages absent from an old game's own language menu may not be selectable on that version.

## Reproducibility and limits

- Downloaded ZIPs and Modrinth metadata are archived unchanged under releases/.
- The editable pack files at the repository root (assets/, pack.mcmeta, pack.png) match the latest original archive byte for byte.
- No duplicate JSON keys, empty values, malformed UTF-8 or placeholder mismatches were found.
- No unknown language codes were found against the Minecraft 26.3 registry.
- No in-game test was performed. Linguistic accuracy across 139 locale files is not certified.
- No pack release, Modrinth compatibility selection or uploaded ZIP was modified.

See [pack-verification.json](pack-verification.json) for each locale's missing keys and exact release differences.
