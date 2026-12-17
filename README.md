# Custom Recipe — Fabric 1.21.1

Create and manage crafting recipes in Minecraft. This branch (`fabric/1.21.1`) builds **Custom Recipe 1.5.4** for **Minecraft 1.21.1** on **Fabric**.

[Download 1.5.4](https://modrinth.com/mod/custom-recipes-mod/version/7DmHVmxP) · [Changelog](CHANGELOG.md) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/custom-recipes-mod) · [Report an issue](https://github.com/Zazac1/CustomRecipe/issues) · [Other versions and loaders](https://github.com/Zazac1/CustomRecipe#source-branches)

## Installation

- Use Java **21** with Fabric Loader **0.17.3 or newer** and **Fabric API** for your Minecraft version. This branch builds with Fabric API `0.104.0+1.21.1`.
- Put `customrecipe-1.5.4+1.21.1.jar` in the `mods` folder. **Mod Menu is optional.** With it installed, open Custom Recipe from the mod list. Otherwise, use the **CR** button on the title screen.
- In singleplayer, the pause-menu shortcut opens the editor for the current world.
- On a dedicated server, install Custom Recipe on the server. Players can use configured server recipes without the client mod. Operators who want the graphical editor also install it on their client and run `/customrecipe_server`.

## Working with recipes

- Search vanilla and modded items to build shaped or shapeless recipes. Set ingredient quantities and output counts separately.
- Save alternative ingredients as reusable groups. Require different choices across repeated slots when needed.
- Use `/customrecipe_item` to manage custom items with their saved data.
- Keep recipes specific to one world, copy them through the Global Library or apply them to all worlds. Quick Add templates only take effect after you add them.
- Use **Known by default** for recipe-book access. Browse existing recipes and disable a recipe or a specific material variant.
- Export a Custom Recipe share file for a complete backup. For a vanilla datapack, select the target version and check the report for recipes Minecraft cannot represent.
- The editor includes US and UK English, French and Spanish. The [translation pack](https://github.com/Zazac1/CustomRecipe/tree/translations) provides additional languages.

## Building this branch

Run `./gradlew build` on Linux or macOS, or `.\gradlew.bat build` on Windows, with JDK **21**. The mod JAR is `build/libs/customrecipe-1.5.4+1.21.1.jar`.

The development drivers in [validation/src](validation/src) are excluded from the release JAR.

The maintainer’s full game tests use a shared workspace outside this checkout. See [validation notes](validation/README.md) for the scope of the checks.
