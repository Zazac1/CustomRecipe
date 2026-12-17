# Validation — Fabric 1.20.1 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **23 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `fabric/1.20.1` into `Fabric_1.20.1` and use `-Version Fabric_1.20.1` from the parent workspace.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/Zni9BfvV) · SHA-256 `3395518d4a5939176b6a7bb56b8d61f5e6bd48fad0189a29a64a4b0548c7c59a`
