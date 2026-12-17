# Validation — NeoForge 1.21.1 / Custom Recipe 1.5.6

Full run on 2026-12-17 · **23 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `neoforge/1.21.1` into `NeoForge_1.21.1` and use `-Version NeoForge_1.21.1` from the parent workspace.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/iUgUrox0) · SHA-256 `cdf28cc45e948744a1f2a1ab6dccc92a90e6b3a61c9b6c7cc0db300093d0e2bc`
