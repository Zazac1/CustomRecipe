# Validation — Forge 1.18.2 / Custom Recipe 1.5.7

Full run on 2026-12-17 · **24 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).
- Passed 21 assertions on a real game server with a simulated player, including crafting, ingredient consumption and configuration persistence.

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `forge/1.18.2` into `Forge_1.18.2` and use `-Version Forge_1.18.2` from the parent workspace.

The branch includes [development-only test sources](src). These are excluded from the distributed mod.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Archived 1.4.7 validation report](../VALIDATION.md)

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/uNA4PSu6) · SHA-256 `c161c951d7893b61c8e42ee930a168372082c00a7ef7e2c197a9b866ee4d306e`
