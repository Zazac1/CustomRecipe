# Validation — NeoForge 26.3 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **25 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).
- Passed 27 assertions on a real game server with a simulated player, including crafting, ingredient consumption and configuration persistence.

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `neoforge/26.3` into `NeoForge_26.3` and use `-Version NeoForge_26.3` from the parent workspace.

The branch includes [development-only test sources](src). These are excluded from the distributed mod.

## Server scenarios

- Shaped, mirrored and shifted patterns, shapeless recipes, required quantities and multiple outputs.
- Normal and Shift crafting, stale results, custom components, damage and recipe-book placement.
- Recipe priority, material rules, world overrides, the Global Library and import/export.
- Permission checks, malformed JSON, size limits and simulated write failures.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Archived 1.4.7 validation report](../VALIDATION.md)

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/8JFElUz9) · SHA-256 `049388beeec10fce15e1a7d1b42b1db76cd8c512f47f5329a6e0ec9f0076a11c`
