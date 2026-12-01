# Custom Recipe [Translations]

**Additional interface translations for Custom Recipe.**

This branch is reserved for the translation resource pack by **Gamera75**, in collaboration with **ZazacTTV (Zazac1)**.

[Modrinth project](https://modrinth.com/project/xBrBqRwH) · [Report a translation pack issue](https://github.com/Zazac1/CustomRecipe/issues/new?title=%5BTranslation%20pack%5D%20&body=%23%23%20Translation%20pack%20problem%0A%0APack%3A%20Custom%20Recipe%20%5BTranslations%5D%0ASource%20branch%3A%20translations%0A%0A-%20Language%3A%0A-%20Minecraft%20version%3A%0A-%20Mod%20loader%3A%0A-%20Custom%20Recipe%20version%3A%0A-%20Translation%20pack%20version%3A%0A%0A%23%23%20Incorrect%20or%20missing%20text%0A%0A%0A%23%23%20Suggested%20correction%0A%0A%0A%23%23%20Steps%20to%20reproduce%20or%20screenshot%0A%0A) · [Original mod](https://modrinth.com/mod/custom-recipes-mod)

## Project status

The translation pack release files have not been added yet. Files inherited from the mod's base branch are not a translation pack release. Language counts, translation completeness, and pack compatibility will be documented after the pack files are available.

## Compatibility and releases

**One resource pack for all Custom Recipe versions.** The same ZIP is intended for all Minecraft versions and loaders supported by the mod. Older mod versions may leave hard-coded text in English; Custom Recipe 1.5.4 or later exposes more interface text for translation.

When the first pack release is uploaded, inspect its language files and document the exact included languages and any incomplete translations. Do not infer the language count from earlier descriptions.

## Translation files

Resource pack translations belong in:

```text
assets/customrecipe/lang/<language_code>.json
```

Translate the values while preserving translation keys, format placeholders such as `%s`, and escape sequences. The `customrecipe.language_tag` value must be the appropriate BCP 47 language tag, rather than a translated sentence.

Use the Custom Recipe **1.5.4** language files as the reference for the newly translatable interface text. A resource pack cannot translate text that remains hard-coded in an older mod version.

## Reporting problems

[Open a translation pack issue](https://github.com/Zazac1/CustomRecipe/issues/new?title=%5BTranslation%20pack%5D%20&body=%23%23%20Translation%20pack%20problem%0A%0APack%3A%20Custom%20Recipe%20%5BTranslations%5D%0ASource%20branch%3A%20translations%0A%0A-%20Language%3A%0A-%20Minecraft%20version%3A%0A-%20Mod%20loader%3A%0A-%20Custom%20Recipe%20version%3A%0A-%20Translation%20pack%20version%3A%0A%0A%23%23%20Incorrect%20or%20missing%20text%0A%0A%0A%23%23%20Suggested%20correction%0A%0A%0A%23%23%20Steps%20to%20reproduce%20or%20screenshot%0A%0A) and include the selected language, incorrect or missing text, suggested correction, and Minecraft, mod, and pack versions.

GitHub issues are shared across the repository's branches. The **[Translation pack]** title prefix identifies reports for this resource pack. Use the regular [mod issue form](https://github.com/Zazac1/CustomRecipe/issues/new) for mod gameplay bugs.

## Credits and license

- Original mod: **ZazacTTV (Zazac1)**
- Translation pack: **Gamera75**, in collaboration with ZazacTTV
- License: **MIT**; see [LICENSE](LICENSE).
