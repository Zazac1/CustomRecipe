# Validation — Fabric 1.21.1 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **24 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`es_es`).
- Passed 10 assertions on a real game server with a simulated player, including crafting, ingredient consumption and configuration persistence.

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `fabric/1.21.1` into `Fabric_1.21.1` and use `-Version Fabric_1.21.1` from the parent workspace.

The branch includes [development-only test sources](src). These are excluded from the distributed mod.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/7DmHVmxP) · SHA-256 `92b194af035c0c11df00990c1d9dd832510a1dd88851c9ff4ec97afaf1f2563c`
