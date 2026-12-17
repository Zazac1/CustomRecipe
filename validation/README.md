# Validation — Fabric 26.4 / Custom Recipe 1.5.7

Full run on 2026-12-17 · **26 passed, 0 failed, 0 warnings**.

- Verified project structure, resource JSON, mixin declarations, all four bundled locales and 294 translation keys.
- Built the mod and checked JAR contents, version and bytecode.
- Opened the title shortcut, rendered all 18 menus and saved a screenshot of each in an isolated Minecraft client (`en_us`).
- Passed 25 assertions on a real game server with a simulated player, including crafting, ingredient consumption and configuration persistence.
- Checked additional screenshots from the French editor workflow.

## Original release checks

The published artifact passed these checks on 16 December 2026:

- Full suite: **26 PASS, 0 FAIL, 0 WARN** for this variant.
- **25 assertions in a real Fabric server**: crafting, quantities, alternative groups, custom components, normal/Shift crafting, recipe-book placement, default-recipe rules, world/library isolation, import/export and item codecs. Operator/non-operator command visibility and the native command-tree packet codec were also checked.
- A generated **26.4 datapack ZIP** was loaded by Minecraft and its recipe crafted with the expected ingredients and result.
- Eighteen menus opened and captured without Mod Menu, plus eight French visual scenarios at 1920×1080. The visual journey covers the file-backed world icon, carried groups, four-row shapeless viewport, modal hover isolation and default 26.4 datapack target.
- A real client connected to an integrated single-player world. The pause-menu shortcut opened the correct world editor and recipe builder; three 1920×1080 screenshots were checked.
- Mod Menu **22.0.0-rc.1** loaded in a separate profile. Its integration, hidden duplicate title shortcut, eighteen menus and clean shutdown passed.
- Four bundled languages contain **294 aligned translation keys**.

Runtime versions: Minecraft 26.4, Fabric Loader 0.20.1, Fabric API 0.169.4+26.4, Java 25. Mod Menu is optional and its tested version is an RC.

## Test sources and harness

`src/main/java/.../BasicValidation.java` is the development-only server driver. `src/client/java` contains the visual, integrated-world and shutdown helpers. Normal release builds exclude validation classes and do not activate these drivers.

Follow the [workspace setup instructions](../tools/workspace/README.md) for the shared menu, recipe synchronization and Full tests. The standalone Gradle build runs the datapack export smoke tests. Additional integrated-world and Mod Menu probes use separate maintainer scripts.

These checks do not claim testing of every modpack, an external vanilla client without the mod, third-party colour providers or native Windows file dialogs. The dedicated-server craft assertions use a simulated player; the integrated-world complement uses a real client connection.

Published JAR SHA-256: `5458d8124e9590dadfa55229b6ac701f375bdcab0d80d262a12fbbcbf3499b54`.