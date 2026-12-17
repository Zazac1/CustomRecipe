# Validation — NeoForge 26.1.2 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **25 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).
- Passed 27 assertions on a real game server with a simulated player, including crafting, ingredient consumption and configuration persistence.

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `neoforge/26.1.2` into `NeoForge_26.1.2` and use `-Version NeoForge_26.1.2` from the parent workspace.

The branch includes [development-only test sources](src). These are excluded from the distributed mod.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Archived 1.4.7 validation report](../VALIDATION.md)

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/PwLNfA4u) · SHA-256 `08ebb1193e4d119205a28ebf777f1dc5995e03e3a1cf5a6df493740b25187cbf`
