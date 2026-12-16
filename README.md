# Custom Recipe — Fabric 26.4

This branch contains **Custom Recipe 1.5.7** for **Minecraft 26.4 (Fabric)**, ported from the current Fabric 26.3 feature set.

[Download on Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/Ni9IRlj3) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/custom-recipes-mod) · [Report an issue](https://github.com/Zazac1/CustomRecipe/issues)

## Installation and access

- Requires Minecraft **26.4**, Java **25**, Fabric Loader **0.20.1 or newer**, and **Fabric API** for 26.4. Tested with Fabric API **0.169.4+26.4**.
- **Mod Menu is optional.** Without it, open the editor using the CR button on the title screen. The single-player pause-menu button remains available.
- With Mod Menu, use Custom Recipe's configuration entry. Its integration was tested with **22.0.0-rc.1**.
- On a dedicated server, operators with the client mod can open the graphical editor using `/customrecipe_server`.
- The mod runs on dedicated servers without loading its client screens. The graphical editor requires the client mod.

## Features

- Create shaped and shapeless recipes with ingredient quantities and output counts.
- Reuse alternative groups, optionally requiring different items in repeated slots.
- Preserve custom item components, names and damage in recipe ingredients and results.
- Manage world-specific recipes and the reusable Global Library.
- Browse and control vanilla/modded recipes and material variants.
- Configure recipe-book availability and counted recipe placement/crafting.
- Export complete Custom Recipe share files or compatible vanilla datapacks, including Minecraft **26.4** exports with format **129.0**, credits and licence information.
- Use the translated editor in English (US/UK), French or Spanish; translation packs can override its language keys.

## Build and validation

Use JDK 25:

```sh
./gradlew build
```

The build includes the datapack-export smoke tests. Development-only server and client drivers are kept under `validation/src`; the maintainer's full validation harness also uses shared files in the surrounding workspace.

The published port passed the Full suite (**26 PASS, 0 FAIL, 0 WARN**), including **25 server assertions**, eighteen menus, and the French visual journey. Additional clients verified a real integrated world and the optional Mod Menu integration. See [validation notes](validation/README.md) and [port details](PORT_26.4.md).
