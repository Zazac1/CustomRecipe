# Custom Recipe [Translations]

**1.4.0+Universal — one resource pack for Custom Recipe from Minecraft 1.16.5 through 26.3.**

[Download the release](https://github.com/Zazac1/CustomRecipe/releases/tag/1.4.0+Universal) · [Modrinth project](https://modrinth.com/project/xBrBqRwH) · [Included languages](LANGUAGES.md) · [Release notes](CHANGELOG_1.4.0.md)

## Pack directory

```text
pack.mcmeta
pack.png
assets/customrecipe/lang/
```

The root of this branch is the texture pack directory. The current pack contains **99 language files**, each with **294 entries**. Older incomplete and English-placeholder files remain available in the original ZIPs under `releases/` and in Git history. Newly completed entries are machine-assisted; native-speaker review is welcome.

## Build and validate

```text
python tools/build_pack.py
python tools/validate_current_pack.py
```

The installable result is **`build/CustomRecipe-Translations-1.4.0+Universal.zip`**. The ZIP contains only `assets/`, `pack.mcmeta`, and `pack.png`, with no enclosing directory or repository tooling.

To additionally compare format arguments and translation keys with all 18 local mod variants:

```text
python tools/validate_current_pack.py --mod-workspace /path/to/CustomRecipies
```

`python tools/verify_translation_packs.py` checks the immutable old releases and the current candidate separately. Historical warnings in that report do not describe the corrected 1.4.0 pack.

The source check includes [Fabric 26.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4). It checks the keys and formatting arguments used by the mod. The published 1.4.0 pack still lists Minecraft versions through **26.3**. A matching set of keys alone does not establish in-game pack compatibility with 26.4.

## Compatibility

Custom Recipe and its usual dependencies are required. Version **1.5.4 or later** exposes all current translatable interface text. The same ZIP covers the listed versions from **1.16.5 through 26.3**, including the 26.1.x branch, on Fabric, Forge, and NeoForge as supported by the mod.

Very old Minecraft clients can show a newer-pack warning because the shared legacy pack_format must be 15 for compatibility with modern clients. Accept it when enabling the JSON-only translation pack. Languages available in the language menu depend on Minecraft's own version. No recipes or saved configurations are changed.

## Publishing

See [PUBLISHING_1.4.0.md](PUBLISHING_1.4.0.md) for the ready-to-upload ZIP, changelog, exact Minecraft list, and metadata. Modrinth publication is handled by the project owner, Gamera75.

## Reports and credits

Report translation mistakes through [Custom Recipe issues](https://github.com/Zazac1/CustomRecipe/issues/new?title=%5BTranslation%20pack%5D%20) with the `[Translation pack]` prefix, language, and game/mod/pack versions.

- Translation pack: **Gamera75 and contributors**
- Original mod: **ZazacTTV (Zazac1)**
- License: **MIT**; see [LICENSE](LICENSE).
