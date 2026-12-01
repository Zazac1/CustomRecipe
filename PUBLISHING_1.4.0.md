# Publish 1.4.0+Universal on Modrinth

The ZIP and source release are prepared for Gamera75 to publish on project **xBrBqRwH**. ZazacTTV's current Modrinth team role only permits project detail/body edits, not version uploads or edits.

1. Download **CustomRecipe-Translations-1.4.0+Universal.zip** from the [GitHub release](https://github.com/Zazac1/CustomRecipe/releases/tag/1.4.0+Universal).
2. Add a version to [Custom Recipe Translations](https://modrinth.com/project/xBrBqRwH).
3. Set both the version number and version title to **1.4.0+Universal**, release channel **Release**, and platform **Minecraft** (resource pack).
4. Copy [CHANGELOG_1.4.0.md](CHANGELOG_1.4.0.md) as the changelog.
5. Select exactly these Minecraft versions: **1.16.5, 1.18.2, 1.19.2, 1.20.1, 1.21.1, 1.21.10, 1.21.11, 1.21.8, 26.1, 26.1.1, 26.1.2, 26.2, 26.3**.
6. Add **Custom Recipe** (`nGLLzNcJ`) as a required dependency. The pack is client-only.
7. Upload the ZIP, publish it, and replace the project body with [modrinth/description-1.4.0.md](modrinth/description-1.4.0.md) so the displayed languages match the new file.
8. The proposed factual corrections to the two old changelogs are in [modrinth/historical-changelog-corrections.json](modrinth/historical-changelog-corrections.json). Their original archives and metadata snapshots remain unchanged in Git.

API-ready version fields are in [modrinth/1.4.0+Universal.json](modrinth/1.4.0+Universal.json); attach the ZIP as multipart field `file`.

## What changed

- 99 retained language files, each covering all 294 current entries.
- 8742 entries added across the retained files; 30 existing values corrected.
- 18 English-placeholder locales and 22 other incomplete locales omitted from the ZIP. Their earlier files remain archived.
- Current 26.x compatibility included, corrected version display, and factual changelog.
- Machine-assisted completions are disclosed; no native-speaker accuracy certification is claimed.
- Very old Minecraft pack-version warnings are an unavoidable limitation of the shared legacy metadata and are documented.
