# Validation — NeoForge 1.21.11 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **24 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`fr_fr`).

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `neoforge/1.21.11` into `NeoForge_1.21.11` and use `-Version NeoForge_1.21.11` from the parent workspace.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/wMekBmzh) · SHA-256 `c7837152a06d7330e14141e550dcc7a9c058291b3838173ca6a6b22c676d68e2`
