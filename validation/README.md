# Validation — Fabric 1.21.10 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **24 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `fabric/1.21.10` into `Fabric_1.21.10` and use `-Version Fabric_1.21.10` from the parent workspace.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/RI0rZLuC) · SHA-256 `b55e3a423c78e3ce63069d87be9e523891816e4b56ce0f9b710094c617fbc537`
