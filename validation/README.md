# Validation — Forge 1.20.1 / Custom Recipe 1.5.7

Full run on 2026-12-17 · **23 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`fr_fr`).

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `forge/1.20.1` into `Forge_1.20.1` and use `-Version Forge_1.20.1` from the parent workspace.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/Dl3P9WqE) · SHA-256 `585b5c073ca417b2094f007a19414c6d27dc8cfa3d5de1989aa8aeab6f60f8f0`
