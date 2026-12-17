# Custom Recipe — Fabric 26.4

Create and manage crafting recipes in Minecraft. This is the source for **Custom Recipe 1.5.7** on **Fabric 26.4**. For other game versions and loaders, [choose a source branch](#source-branches).

[Download 1.5.7](https://modrinth.com/mod/custom-recipes-mod/version/Ni9IRlj3) · [Changelog](CHANGELOG.md) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/custom-recipes-mod) · [Report an issue](https://github.com/Zazac1/CustomRecipe/issues)

## Installation and access

- Requires Minecraft **26.4**, Java **25**, Fabric Loader **0.20.1 or newer**, and **Fabric API** for 26.4. Tested with Fabric API **0.169.4+26.4**.
- **Mod Menu is optional.** Without it, open the editor using the CR button on the title screen. The single-player pause-menu button remains available.
- With Mod Menu, use Custom Recipe's configuration entry. Its integration was tested with **22.0.0-rc.1**.
- On a dedicated server, operators with the client mod can open the graphical editor using `/customrecipe_server`.
- Players can use configured server recipes without installing Custom Recipe. The graphical editor requires the client mod.

## Features

- Create shaped and shapeless recipes with ingredient quantities and output counts.
- Reuse alternative groups, optionally requiring different items in repeated slots.
- Preserve custom item components, names and damage in recipe ingredients and results.
- Manage world-specific recipes and the reusable Global Library.
- Browse and control vanilla/modded recipes and material variants.
- Configure recipe-book availability and counted recipe placement/crafting.
- Export complete Custom Recipe share files or compatible vanilla datapacks, including Minecraft **26.4** exports with format **129.0**, credits and licence information.
- Use the translated editor in English (US/UK), French or Spanish. Translation packs can override its language keys.

## Source branches

Game branches follow the `loader/minecraft-version` naming convention, for example `forge/1.20.1`. The default branch tracks the latest supported stable Minecraft release. Select the branch for your installation before building or contributing.

| Minecraft | Fabric | Forge | NeoForge |
| --- | --- | --- | --- |
| 26.4 | [1.5.7](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.4) | — | — |
| 26.3 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.3) | — | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/neoforge/26.3) |
| 26.2 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.2) | — | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/neoforge/26.2) |
| 26.1.x | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/26.1.x) | — | [1.5.4 (26.1.2 only)](https://github.com/Zazac1/CustomRecipe/tree/neoforge/26.1.2) |
| 1.21.11 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/1.21.11) | — | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/neoforge/1.21.11) |
| 1.21.10 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/1.21.10) | — | — |
| 1.21.8 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/1.21.8) | — | — |
| 1.21.1 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/1.21.1) | — | [1.5.6](https://github.com/Zazac1/CustomRecipe/tree/neoforge/1.21.1) |
| 1.20.1 | [1.5.4](https://github.com/Zazac1/CustomRecipe/tree/fabric/1.20.1) | [1.5.7](https://github.com/Zazac1/CustomRecipe/tree/forge/1.20.1) | — |
| 1.19.2 | — | [1.5.7](https://github.com/Zazac1/CustomRecipe/tree/forge/1.19.2) | — |
| 1.18.2 | — | [1.5.7](https://github.com/Zazac1/CustomRecipe/tree/forge/1.18.2) | — |
| 1.16.5 | — | [1.5.7](https://github.com/Zazac1/CustomRecipe/tree/forge/1.16.5) | — |

The [translations branch](https://github.com/Zazac1/CustomRecipe/tree/translations) contains the separate resource pack and its language checks. Its release targets are listed in the pack README.

## Build and validation

Build with JDK 25. On Windows, use `.\gradlew.bat build`.

```sh
./gradlew build
```

The mod JAR is `build/libs/customrecipe-1.5.7+26.4.jar`. The build includes the datapack-export smoke tests. Development-only server and client drivers are kept under `validation/src`. The [shared test runner](tools/workspace/README.md) includes setup instructions for a fresh checkout.

The published port passed the Full suite (**26 PASS, 0 FAIL, 0 WARN**), including **25 server assertions**, eighteen menus, and the French visual journey. Additional clients verified a real integrated world and the optional Mod Menu integration. See [validation notes](validation/README.md) and [port details](PORT_26.4.md).
