# Custom Recipe [Translations]

**Translation resource pack by Gamera75 for Custom Recipe by ZazacTTV (Zazac1).**

[Modrinth project](https://modrinth.com/project/xBrBqRwH) · [Report a translation pack issue](https://github.com/Zazac1/CustomRecipe/issues/new?title=%5BTranslation%20pack%5D%20&body=%23%23%20Translation%20pack%20problem%0A%0APack%3A%20Custom%20Recipe%20%5BTranslations%5D%0ASource%20branch%3A%20translations%0A%0A-%20Language%3A%0A-%20Minecraft%20version%3A%0A-%20Mod%20loader%3A%0A-%20Custom%20Recipe%20version%3A%0A-%20Translation%20pack%20version%3A%0A%0A%23%23%20Incorrect%20or%20missing%20text%0A%0A%0A%23%23%20Suggested%20correction%0A%0A%0A%23%23%20Steps%20to%20reproduce%20or%20screenshot%0A%0A) · [Language coverage](LANGUAGES.md) · [Verification report](validation/PACK_REVIEW.md)

## Imported releases

| Pack version | Original ZIP | Language files | Coverage against Custom Recipe 1.5.4 |
| --- | --- | --- | --- |
| 1.2.0 | [Original archive](releases/1.2.0/CustomRecipe_Gamera75_v1.2.0_all_langages.zip) | 139 | 201/294 entries in every file |
| 1.3.0 | [Original archive](releases/1.3.0/CustomRecipe_Gamera75_v1.3.0_all_langages.zip) | 139 | 294/294 in en_us, en_gb, fr_fr, es_es and it_it; 201/294 in the other 134 |

The original archives are preserved byte for byte with their Modrinth metadata. Their SHA-1 and SHA-512 hashes have been verified.

The repository root is the resource pack source directory. [`pack.mcmeta`](pack.mcmeta), [`pack.png`](pack.png), and [`assets/`](assets) are extracted from **1.3.0** and match its archive exactly. The inherited Java and Gradle mod project has been removed from this branch. No translation text or published release was changed.

## Pack directory and ZIP export

```text
pack.mcmeta
pack.png
assets/
  customrecipe/
    lang/
      en_us.json
      ...
```

Edit the language files directly under `assets/customrecipe/lang/`.

To create an installable resource pack ZIP from this directory:

```text
python tools/build_pack.py
```

The result is `build/CustomRecipe-Translations.zip`. Its root contains `pack.mcmeta`, `pack.png`, and `assets/`, without an extra enclosing directory. Repository documentation, old release archives, references, and verification tools are excluded. You can also zip those three root entries manually.

## Compatibility

**One resource pack for all Custom Recipe versions.** Both archives contain hybrid resource pack metadata covering formats **6 through 97.1**, which covers the current mod's Minecraft versions through **26.3**. Older clients may show a newer-pack warning because the shared legacy pack_format is 15. The languages available in Minecraft's language menu depend on the game version.

Custom Recipe **1.5.4 or later** makes more interface text available for translation. Missing translations fall back to the mod's built-in text. A language file with all keys is not proof of translation quality.

The Modrinth releases currently omit **26.1, 26.1.1, 26.1.2, 26.2 and 26.3** from their compatibility lists despite the metadata range. See the [review](validation/PACK_REVIEW.md) for all warnings.

## Verify the import

Run with Python 3 and the standard library:

```text
python tools/verify_translation_packs.py
```

To additionally compare the reference key set and format arguments with all 17 local mod variants:

```text
python tools/verify_translation_packs.py --mod-workspace /path/to/CustomRecipies
```

The script checks hashes, ZIP safety and integrity, UTF-8/JSON, duplicate keys, empty values, format placeholders, coverage, pack metadata, PNG checksums, release differences, and equality of editable sources with the latest original archive. It writes [`validation/pack-verification.json`](validation/pack-verification.json) and exits with a nonzero status on a technical failure.

These are file and metadata checks. No in-game launch or comprehensive linguistic review is claimed.

## Contributing and reporting

Translations belong in `assets/customrecipe/lang/<language_code>.json`. Preserve identifiers, `%s` format arguments, and escape sequences. `customrecipe.language_tag` is a BCP 47 locale tag.

[Report a pack problem](https://github.com/Zazac1/CustomRecipe/issues/new?title=%5BTranslation%20pack%5D%20&body=%23%23%20Translation%20pack%20problem%0A%0APack%3A%20Custom%20Recipe%20%5BTranslations%5D%0ASource%20branch%3A%20translations%0A%0A-%20Language%3A%0A-%20Minecraft%20version%3A%0A-%20Mod%20loader%3A%0A-%20Custom%20Recipe%20version%3A%0A-%20Translation%20pack%20version%3A%0A%0A%23%23%20Incorrect%20or%20missing%20text%0A%0A%0A%23%23%20Suggested%20correction%0A%0A%0A%23%23%20Steps%20to%20reproduce%20or%20screenshot%0A%0A) with your selected language, incorrect text, suggested correction, and game, mod and pack versions. Issues are shared across branches; **[Translation pack]** identifies pack reports. The source branch is `translations`.

## Credits and license

- Translation pack: **Gamera75**
- Original mod: **ZazacTTV (Zazac1)**
- License: **MIT**; see [LICENSE](LICENSE).
