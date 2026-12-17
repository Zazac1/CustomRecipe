# Validation — Fabric 1.21.11 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **25 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_gb`).
- Checked the recipe synchronization path used by JEI on a Fabric test server. This check simulates the serializer call.

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `fabric/1.21.11` into `Fabric_1.21.11` and use `-Version Fabric_1.21.11` from the parent workspace.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/rMzHskZT) · SHA-256 `5494d29b6aaf8ba296fbf3e5b9f48e6acb49d3383b3d756465fa1d5d5b9dda54`
