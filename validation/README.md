# Validation — Fabric 26.3 / Custom Recipe 1.5.4

Full run on 2026-12-17 · **26 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).
- Checked the recipe synchronization path used by JEI on a Fabric test server. This check simulates the serializer call.
- Checked additional screenshots from the French editor workflow.

## Reproducing the checks

Follow the [shared Windows runner instructions](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4/tools/workspace). Clone `fabric/26.3` into `Fabric_26.3` and use `-Version Fabric_26.3` from the parent workspace.

The branch includes [development-only test sources](src). These are excluded from the distributed mod.

The menu checks confirm that screens open and render. They do not cover every interaction or third-party modpack. A standalone Gradle build does not run the in-game suite.

[Published JAR on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/kAp8Fl7C) · SHA-256 `f147abefeea34d39d1adb70d902cb2d7b7ab98f7728f271f729bff87d6ac89bf`
