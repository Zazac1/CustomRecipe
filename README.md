# Custom Recipe — NeoForge 1.21.1

Create and manage crafting recipes in Minecraft. This branch (`neoforge/1.21.1`) builds **Custom Recipe 1.5.6** for **Minecraft 1.21.1** on **NeoForge**.

[Download 1.5.6](https://modrinth.com/mod/custom-recipes-mod/version/iUgUrox0) · [Changelog](CHANGELOG.md) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/custom-recipes-mod) · [Report an issue](https://github.com/Zazac1/CustomRecipe/issues) · [Other versions and loaders](https://github.com/Zazac1/CustomRecipe#source-branches)

## Installation

- Use Java **21** with NeoForge **21.1.235 or newer** for Minecraft 1.21.1. No additional library mod is required.
- Put `customrecipe-1.5.6+1.21.1.jar` in the `mods` folder. Use the **CR** button on the title screen or the configuration button in NeoForge’s mod list.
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

Run `./gradlew build` on Linux or macOS, or `.\gradlew.bat build` on Windows, with JDK **21**. The mod JAR is `build/libs/customrecipe-1.5.6+1.21.1.jar`.

The maintainer’s full game tests use a shared workspace outside this checkout. See [validation notes](validation/README.md) for the scope of the checks.
