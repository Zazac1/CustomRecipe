# 1.4.7-1.21.1-(NeoForge)

## Custom Recipe — Minecraft 1.21.1 (NeoForge)

This update lets you automatically add selected Global Library recipes to every existing and newly created world.

## Added

- **All Worlds recipes** — click a recipe's state in the Global Library to switch it from `Library` to `All Worlds` and automatically add it to every world.
- **Automatic setup for new worlds** — recipes marked `All Worlds` are added when a world is opened or created for the first time.

## Improved

- Switching a recipe back to `Library` removes only the copies that were added automatically.
- Recipes added manually remain independent and are never removed by the global toggle.
- A world-specific edit remains local instead of being overwritten or removed with the Global Library copy.

## Fixed

- Enabled and disabled recipes now show their green or red tint across the full row in the Default Recipes screen.

## Compatibility / servers

- Roughly Enough Items (REI) remains optional.
- No additional installation steps are required after updating.

## Before updating

- Existing recipes and configurations remain compatible.
- Existing Global Library recipes remain in `Library` mode until you explicitly switch them to `All Worlds`.
