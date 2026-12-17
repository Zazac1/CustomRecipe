package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.CustomRecipeMod;
import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.CustomItemEntry;
import fr.zazac1.customrecipe.CustomItemLibrary;
import fr.zazac1.customrecipe.ModConfig;
import fr.zazac1.customrecipe.RecipeVariantRule;
import fr.zazac1.customrecipe.RecipeTarget;
import fr.zazac1.customrecipe.GlobalRecipeTarget;
import fr.zazac1.customrecipe.WorldRecipeConfig;
import fr.zazac1.customrecipe.WorldRecipeTarget;
import fr.zazac1.customrecipe.WorldRecipeAssignments;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public class ConfigScreen extends Screen {

    private final Screen parent;
    private final ModConfig baseConfig;
    private final Consumer<ModConfig> saveAction;
    private final boolean serverManaged;
    /** Pause-menu entry points stay scoped to their currently loaded world. */
    private final boolean targetLocked;
    private final String editorWorldId;
    private final String editorWorldName;
    private final RecipeTarget target;
    private final WorldRecipeConfig targetConfig;
    private String initialConfigJson;
    private boolean serverSavePending;

    /** Shared state — modified by sub-screens, saved on Save. */
    final List<CustomRecipeEntry> recipes;
    final List<String> disabled;
    final List<String> knownByDefaultBuiltin;
    final List<String> disabledRecipes;
    final List<RecipeVariantRule> disabledRecipeVariants;
    final List<String> enabledRecipes;
    final List<RecipeVariantRule> enabledRecipeVariants;
    final List<String> hiddenQuickAddBuiltin;
    final List<CustomRecipeEntry> quickAddRecipes;
    final List<CustomItemEntry> customItems;

    public ConfigScreen(Screen parent) {
        this(parent, ConfigLoader.get(), "Custom Recipe", false, ConfigLoader::saveAndInvalidate, null, false);
    }

    public static ConfigScreen fromModMenu(Screen parent) {
        ModConfig config = ConfigLoader.get();
        if ("global".equals(config.default_editor_target_id)) return new ConfigScreen(parent);
        return new ConfigScreen(parent, config, "Custom Recipe", false, ConfigLoader::saveAndInvalidate,
                new WorldRecipeTarget(config.default_editor_target_id, config.default_editor_target_name), false);
    }

    public static ConfigScreen fromPauseMenu(Screen parent) {
        return new ConfigScreen(parent, ConfigLoader.get(), "Custom Recipe", false,
                ConfigLoader::saveAndInvalidate, null, true);
    }

    /** Creates the OP-only editor using a config received from a server. */
    public ConfigScreen(Screen parent, ModConfig config, String screenTitle,
                        boolean serverManaged, Consumer<ModConfig> saveAction) {
        this(parent, config, screenTitle, serverManaged, saveAction, null, false);
    }

    private ConfigScreen(Screen parent, ModConfig config, String screenTitle,
                         boolean serverManaged, Consumer<ModConfig> saveAction, RecipeTarget requestedTarget,
                         boolean targetLocked) {
        super(Component.literal(screenTitle));
        this.parent = parent;
        this.baseConfig = config;
        this.saveAction = saveAction;
        this.serverManaged = serverManaged;
        this.targetLocked = targetLocked;
        this.editorWorldId = serverManaged
                ? (config.editor_world_id == null ? "" : config.editor_world_id)
                : WorldRecipeAssignments.activeWorldId();
        this.editorWorldName = serverManaged
                ? (config.editor_world_name == null ? UiText.tr("customrecipe.world.current") : config.editor_world_name)
                : WorldRecipeAssignments.activeWorldName();
        this.target = requestedTarget == null ? defaultTarget() : requestedTarget;
        this.targetConfig = this.target.resolve(config);
        this.recipes  = new ArrayList<>(targetConfig.custom_recipes);
        this.disabled = new ArrayList<>(targetConfig.disabled_builtin);
        this.knownByDefaultBuiltin = new ArrayList<>(targetConfig.known_by_default_builtin);
        this.disabledRecipes = new ArrayList<>(target.isWorld()
                ? targetConfig.disabled_recipes : config.global_disabled_recipes);
        this.disabledRecipeVariants = new ArrayList<>(target.isWorld()
                ? targetConfig.disabled_recipe_variants : config.global_disabled_recipe_variants);
        this.enabledRecipes = new ArrayList<>(targetConfig.enabled_recipes);
        this.enabledRecipeVariants = new ArrayList<>(targetConfig.enabled_recipe_variants);
        this.hiddenQuickAddBuiltin = new ArrayList<>(targetConfig.hidden_quick_add_builtin);
        this.quickAddRecipes = new ArrayList<>(targetConfig.quick_add_recipes);
        this.customItems = new ArrayList<>(config.custom_items);
        this.initialConfigJson = ConfigLoader.toJson(baseConfig);
    }

    private RecipeTarget defaultTarget() {
        if (!editorWorldId.isBlank()) return new WorldRecipeTarget(editorWorldId,
                UiText.tr("customrecipe.world.current_named", editorWorldName));
        return GlobalRecipeTarget.INSTANCE;
    }

    @Override
    protected void init() {

        int buttonWidth = Math.min(260, width - 32);
        int buttonHeight = 28;
        int gap = 8;
        int x = width / 2 - buttonWidth / 2;
        int top = height / 2 - (buttonHeight * 6 + gap * 5) / 2;
        boolean hasWorldTarget = target.isWorld();

        addRenderableOnly((ctx, mouseX, mouseY, delta) ->
                ctx.centeredText(font, Component.translatable("customrecipe.home.title"), width / 2, top - 27, 0xFFFFFFFF));

        addRenderableWidget(Button.builder(Component.empty(), b -> minecraft.gui.setScreen(new ModSettingsScreen(this)))
                .bounds(width - 28, height - 28, 20, 20).build());
        addRenderableOnly((ctx, mouseX, mouseY, delta) -> CustomRecipeSprites.draw(ctx,
                Identifier.fromNamespaceAndPath(CustomRecipeMod.MOD_ID, "textures/gui/icons/settings.png"), width - 26, height - 26, 16, 16));

        Button selectWorld = Button.builder(Component.empty(),
                b -> minecraft.gui.setScreen(new RecipeTargetSelectScreen(this)))
                .bounds(x, top, buttonWidth, buttonHeight).build();
        selectWorld.active = !serverManaged && !targetLocked;
        if (targetLocked) selectWorld.setTooltip(Tooltip.create(
                Component.translatable("customrecipe.home.current_world_locked")));
        addRenderableWidget(selectWorld);
        addHomeButton(top, buttonWidth, Component.translatable("customrecipe.home.select_world").getString(),
                hasWorldTarget ? "(" + UiText.targetName(target) + ")" : Component.translatable("customrecipe.home.global").getString(), Items.MAP, selectWorld.active);

        int libraryY = top + buttonHeight + gap;
        addRenderableWidget(Button.builder(Component.empty(),
                // The library button always opens the recipes for the selected target.
                // On a dedicated server that target is the current server world.
                b -> minecraft.gui.setScreen(new CustomRecipesScreen(this)))
                .bounds(x, libraryY, buttonWidth, buttonHeight).build());
        addHomeButton(libraryY, buttonWidth, Component.translatable("customrecipe.home.library").getString(), null, Items.BOOKSHELF, true);

        int customItemsY = libraryY + buttonHeight + gap;
        addRenderableWidget(Button.builder(Component.empty(),
                b -> minecraft.gui.setScreen(new CustomItemsScreen(this)))
                .bounds(x, customItemsY, buttonWidth, buttonHeight).build());
        addHomeButton(customItemsY, buttonWidth, Component.translatable("customrecipe.home.custom_items").getString(),
                customItems.size() + "", Items.FISHING_ROD, true);

        int createY = customItemsY + buttonHeight + gap;
        addRenderableWidget(Button.builder(Component.empty(),
                b -> minecraft.gui.setScreen(new RecipeBuilderScreen(this)))
                .bounds(x, createY, buttonWidth, buttonHeight).build());
        addHomeButton(createY, buttonWidth, Component.translatable("customrecipe.home.create").getString(), null, Items.CRAFTING_TABLE, true);

        int vanillaY = createY + buttonHeight + gap;
        Button vanilla = Button.builder(Component.empty(),
                b -> minecraft.gui.setScreen(new VanillaRecipesScreen(this, !serverManaged)))
                .bounds(x, vanillaY, buttonWidth, buttonHeight).build();
        vanilla.active = true;
        vanilla.setTooltip(Tooltip.create(Component.translatable(
                hasWorldTarget || serverManaged
                        ? "customrecipe.home.vanilla.world_tooltip"
                        : "customrecipe.home.vanilla.global_tooltip")));
        addRenderableWidget(vanilla);
        addHomeButton(vanillaY, buttonWidth, Component.translatable("customrecipe.home.vanilla").getString(), null, Items.GRASS_BLOCK, vanilla.active);

        int saveY = vanillaY + buttonHeight + gap;
        addRenderableWidget(Button.builder(Component.empty(), b -> save())
                .bounds(x, saveY, buttonWidth, buttonHeight).build());
        addHomeSaveButton(saveY, buttonWidth);
        addRenderableWidget(Button.builder(Component.literal(UiText.tr("customrecipe.button.export")),
                b -> minecraft.gui.setScreen(new ExportFormatScreen(this)))
                .bounds(width / 2 - 104, saveY + 32, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiText.tr("customrecipe.button.import")), b -> importAll()).bounds(width / 2 + 4, saveY + 32, 100, 20).build());
    }

    /** Draws the large home entries while the normal ButtonWidget keeps hover/click behavior. */
    private void addHomeButton(int y, int buttonWidth, String label, String subtitle,
                               Item icon, boolean active) {
        int x = width / 2 - buttonWidth / 2;
        addRenderableOnly((ctx, mouseX, mouseY, delta) -> {
            // Text drawing uses the top of its 9 px glyph box, not its baseline.
            // Keep both one-line and two-line entries centered inside the 28 px button.
            int mainY = subtitle == null ? y + 10 : y + 4;
            int color = active ? 0xFFFFFFFF : 0xFF777777;
            ctx.centeredText(font, label, width / 2, mainY, color);
            if (subtitle != null) {
                ctx.centeredText(font, subtitle, width / 2, y + 15,
                        active ? 0xFFB8B8B8 : 0xFF666666);
            }

            int iconX = x + 10;
            int iconY = y + 6;
            if (label.equals(Component.translatable("customrecipe.home.select_world").getString())) {
                Identifier globe = Identifier.fromNamespaceAndPath(CustomRecipeMod.MOD_ID, "textures/gui/world_globe.png");
                ctx.blit(RenderPipelines.GUI_TEXTURED, globe, iconX + 1, y + 6,
                        0, 0, 16, 16, 16, 16);
            } else {
                ctx.item(ClientItemStacks.fromItem(icon), iconX + 2, iconY);
            }
        });
    }

    /** Save is explicit on the home screen for local, global and server-managed editors. */
    private void addHomeSaveButton(int y, int buttonWidth) {
        int x = width / 2 - buttonWidth / 2;
        String label = Component.translatable("customrecipe.button.save").getString();
        addRenderableOnly((ctx, mouseX, mouseY, delta) -> {
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.SAVE, x + 12, y + 6, 16, 16);
            ctx.centeredText(font, label, width / 2, y + 10, 0xFFFFFFFF);
        });
    }

    /** Previous compact menu retained while Vanilla Recipes is moved to its future location. */
    private void initLegacy() {

        int btnW = 200, btnH = 20;
        int cx = width / 2 - btnW / 2;
        int cy = height / 2 - 20;

        addRenderableOnly((ctx, mx, my, d) -> RecipeTargetBadge.draw(ctx, minecraft, target,
                target.isWorld() ? UiText.targetName(target) : UiText.tr("customrecipe.screen.global_library")));

        // Title
        int titleX = Math.max(8, (width - font.width(title.getString())) / 2);
        addRenderableWidget(new MultiLineTextWidget(titleX, cy - 52, title, font));

        boolean canChooseTarget = !serverManaged;
        Button targetButton = Button.builder(
                Component.literal(UiText.tr("customrecipe.home.target", UiText.targetName(target))),
                b -> {
                    if (canChooseTarget) minecraft.gui.setScreen(new RecipeTargetSelectScreen(this));
                }
        ).bounds(cx, cy - 26, btnW, btnH).build();
        targetButton.active = canChooseTarget;
        addRenderableWidget(targetButton);

        addRenderableWidget(Button.builder(
                Component.literal(UiText.tr("customrecipe.screen.my_recipes")),
                b -> minecraft.gui.setScreen(new CustomRecipesScreen(this))
        ).bounds(cx, cy, btnW, btnH).build());

        addRenderableWidget(Button.builder(
                Component.literal(UiText.tr("customrecipe.builder.create")),
                b -> minecraft.gui.setScreen(new RecipeBuilderScreen(this))
        ).bounds(cx, cy + 24, btnW, btnH).build());

        if (serverManaged) {
            addRenderableWidget(Button.builder(
                    Component.literal(UiText.tr("customrecipe.home.vanilla")),
                    // This editor changes server recipes, so it only browses the server catalog.
                    b -> minecraft.gui.setScreen(new VanillaRecipesScreen(this))
            ).bounds(cx, cy + 48, btnW, btnH).build());

            addRenderableWidget(Button.builder(
                    Component.literal(UiText.tr("customrecipe.home.manual_edit")),
                    b -> minecraft.gui.setScreen(new ServerJsonScreen(this, currentConfig()))
            ).bounds(cx, cy + 72, btnW, btnH).build());
        } else {
            boolean hasWorldTarget = target.isWorld();
            Button vanillaButton = Button.builder(
                    Component.literal(hasWorldTarget ? UiText.tr("customrecipe.home.vanilla") : UiText.tr("customrecipe.home.select_world_for_defaults"))
                            .withColor(hasWorldTarget ? 0xFFFFFF : 0x777777),
                    b -> minecraft.gui.setScreen(new VanillaRecipesScreen(this, true))
            ).bounds(cx, cy + 48, btnW, btnH).build();
            vanillaButton.active = hasWorldTarget;
            if (!hasWorldTarget) vanillaButton.setTooltip(Tooltip.create(
                    Component.literal(UiText.tr("customrecipe.home.select_world_hint"))));
            addRenderableWidget(vanillaButton);
        }

        addRenderableWidget(Button.builder(
                Component.literal(UiText.tr("customrecipe.builder.save")),
                b -> save()
        ).bounds(cx, cy + (serverManaged ? 104 : 80), btnW, btnH).build());
    }

    void exportShareFile() {
        WindowsFileDialogs.saveJson(exportFileName(), path -> {
            try {
                ConfigLoader.exportTo(currentConfig(), path);
            } catch (java.io.IOException error) {
                reportFileError("exporter", error);
            }
        }, this::reportFileDialogError);
    }

    private String exportFileName() {
        String targetName = target.isWorld()
                ? UiText.targetName(target).replaceFirst("^Current\\s+", "")
                : UiText.tr("customrecipe.screen.global_library");
        String safeName = targetName.replaceAll("[\\\\/:*?\"<>|]", "-").trim()
                .replaceAll("\\s+", "-").replaceAll("-+", "-");
        return (safeName.trim().isEmpty() ? "World" : safeName) + "-custom-recipes.json";
    }

    private void importAll() {
        WindowsFileDialogs.openJson(path -> {
            try {
                ModConfig imported = ConfigLoader.importFrom(path);
                WorldRecipeConfig importedTarget = target.resolve(imported);
                int recipeCount = importedTarget.custom_recipes.size();
                int vanillaCount = importedTarget.disabled_builtin.size()
                        + importedTarget.disabled_recipes.size()
                        + importedTarget.disabled_recipe_variants.size()
                        + importedTarget.known_by_default_builtin.size()
                        + importedTarget.hidden_quick_add_builtin.size();
                minecraft.gui.setScreen(new ImportConfigurationScreen(this, imported, recipeCount, vanillaCount));
            } catch (java.io.IOException error) {
                reportFileError("importer", error);
            }
        }, this::reportFileDialogError);
    }

    private void reportFileDialogError(String detail) {
        CustomRecipeMod.LOGGER.error("[Custom Recipe] File chooser error: {}", detail);
        if (minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.literal(UiText.tr("customrecipe.file_dialog.error", UiText.message(detail))));
        }
    }

    private void reportFileError(String action, Throwable error) {
        String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        reportFileError(action, detail, error);
    }

    private void reportFileError(String action, String detail, Throwable error) {
        if (error == null) {
            CustomRecipeMod.LOGGER.error("[Custom Recipe] Impossible d'{} une configuration : {}", action, detail);
        } else {
            CustomRecipeMod.LOGGER.error("[Custom Recipe] Impossible d'{} une configuration.", action, error);
        }
        if (minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.literal(
                    UiText.tr("importer".equals(action) ? "customrecipe.file.import_failed" : "customrecipe.file.export_failed", UiText.message(detail))));
        }
    }

    void confirmImportedConfiguration(ModConfig imported) {
        minecraft.gui.setScreen(new ConfigScreen(parent, imported, title.getString(), serverManaged, saveAction, target, targetLocked));
    }
    void save() {
        if (serverManaged) {
            saveServerAndReturn();
            return;
        }
        saveAndReturn(parent);
    }

    private void saveServerAndReturn() {
        if (serverSavePending) return;
        serverSavePending = true;
        boolean queued = ClientServerConfigNetworking.save(currentConfig(), (saved, message) -> {
            serverSavePending = false;
            if (saved) {
                initialConfigJson = ConfigLoader.toJson(currentConfig());
                if (minecraft.player != null) minecraft.player.sendSystemMessage(Component.literal("[Custom Recipe] " + UiText.message(message)));
                minecraft.gui.setScreen(parent);
            } else {
                if (minecraft.player != null) minecraft.player.sendSystemMessage(Component.literal(UiText.tr("customrecipe.server.save_failed", UiText.message(message))));
                minecraft.gui.setScreen(this);
            }
        });
        if (!queued) serverSavePending = false;
    }

    /** Saves without skipping the screen that opened a sub-menu. */
    void saveAndReturn(Screen returnTo) {
        ModConfig configToSave = currentConfig();
        saveAction.accept(configToSave);
        initialConfigJson = ConfigLoader.toJson(configToSave);
        if (!serverManaged && minecraft.getSingleplayerServer() != null) {
            if (minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.translatable("customrecipe.chat.applying"));
            }
            minecraft.getSingleplayerServer().execute(() -> minecraft.getSingleplayerServer().getCommands()
                    .performPrefixedCommand(minecraft.getSingleplayerServer().createCommandSourceStack().withSuppressedOutput(), "reload"));
        }
        minecraft.gui.setScreen(returnTo);
    }

    /** Local sub-menu saves persist immediately; server edits remain staged
     * until the authoritative server Save receives an acknowledgement. */
    void saveFromSubmenu() {
        if (serverManaged) {
            currentConfig();
            minecraft.gui.setScreen(this);
            return;
        }
        saveAndReturn(this);
    }

    @Override
    public void onClose() {
        if (hasUnsavedChanges()) {
            minecraft.gui.setScreen(new SaveChangesScreen(this, this::save, this::discardAndClose));
        } else {
            minecraft.gui.setScreen(parent);
        }
    }

    private boolean hasUnsavedChanges() {
        return !initialConfigJson.equals(ConfigLoader.toJson(currentConfig()));
    }

    private void discardAndClose() {
        ModConfig original = ConfigLoader.fromJson(initialConfigJson);
        if (original != null) restoreConfig(original);
        minecraft.gui.setScreen(parent);
    }

    private void restoreConfig(ModConfig original) {
        baseConfig.recipe_target_version = original.recipe_target_version;
        baseConfig.global_library = original.global_library;
        baseConfig.custom_items = original.custom_items;
        baseConfig.world_configs = original.world_configs;
        baseConfig.world_names = original.world_names;
        baseConfig.editor_world_id = original.editor_world_id;
        baseConfig.editor_world_name = original.editor_world_name;
        baseConfig.global_disabled_recipes = original.global_disabled_recipes;
        baseConfig.global_disabled_recipe_variants = original.global_disabled_recipe_variants;
        baseConfig.disabled_builtin = original.disabled_builtin;
        baseConfig.known_by_default_builtin = original.known_by_default_builtin;
        baseConfig.disabled_recipes = original.disabled_recipes;
        baseConfig.disabled_recipe_variants = original.disabled_recipe_variants;
        baseConfig.custom_recipes = original.custom_recipes;
        baseConfig.shown_world_editor_tips = original.shown_world_editor_tips;
    }

    boolean isServerManaged() {
        return serverManaged;
    }

    boolean isAddedToCurrentWorld(CustomRecipeEntry recipe) {
        return recipe != null && target.isWorld();
    }

    void addToCurrentWorld(CustomRecipeEntry recipe) {
        // Recipes are added directly to a WorldRecipeTarget by RecipeBuilder.
    }

    String currentWorldId() { return editorWorldId; }
    String currentWorldName() { return editorWorldName; }

    void removeFromWorld(CustomRecipeEntry recipe, String worldId) {
        if (recipe == null || recipe.world_ids == null || worldId == null) return;
        recipe.world_ids.remove(worldId);
        if (recipe.world_names != null) recipe.world_names.remove(worldId);
    }

    void setWorldAssigned(CustomRecipeEntry recipe, String worldId, String worldName, boolean assigned) {
        if (recipe == null || worldId == null || worldId.isBlank()) return;
        if (!assigned) {
            removeFromWorld(recipe, worldId);
            return;
        }
        if (recipe.world_ids == null) recipe.world_ids = new ArrayList<>();
        if (recipe.world_names == null) recipe.world_names = new java.util.LinkedHashMap<>();
        if (!recipe.world_ids.contains(worldId)) recipe.world_ids.add(worldId);
        recipe.world_names.put(worldId, worldName == null || worldName.isBlank() ? "World" : worldName);
    }

    void persistLocalWorldAssignments() {
        if (!serverManaged) ConfigLoader.saveAndInvalidate(currentConfig());
    }

    RecipeTarget target() { return target; }
    ModConfig rootConfig() { currentConfig(); return baseConfig; }

    void addFromLibrary(CustomRecipeEntry source) {
        if (!target.isWorld() || source == null) return;
        CustomRecipeEntry copy = ConfigLoader.copyRecipe(source);
        if (copy != null) {
            // The library is a reusable template catalog. Its legacy state
            // must not disable the independent copy created for this world.
            copy.enabled = null;
            copy.server_enabled = null;
            copy.global_auto_add = null;
            copy.global_library_source_id = null;
        }
        if (copy != null && recipes.stream().noneMatch(existing -> ConfigLoader.sameRecipe(existing, copy))) {
            recipes.add(copy);
        }
    }

    int globalLibraryImportableCount() {
        if (!target.isWorld()) return 0;
        return ConfigLoader.previewGlobalLibraryImport(baseConfig, recipes).added();
    }

    ConfigLoader.LibraryImportResult addAllFromGlobalLibrary() {
        if (!target.isWorld()) return new ConfigLoader.LibraryImportResult(0, 0);
        currentConfig();
        ConfigLoader.LibraryImportResult result = ConfigLoader.importGlobalLibraryToWorld(
                baseConfig, target.id(), UiText.targetName(target));
        recipes.clear();
        recipes.addAll(targetConfig.custom_recipes);
        return result;
    }

    void alsoSaveToLibrary(CustomRecipeEntry source) {
        if (!target.isWorld() || source == null) return;
        CustomRecipeEntry copy = ConfigLoader.copyRecipe(source);
        if (copy != null) {
            copy.global_auto_add = null;
            copy.global_library_source_id = null;
            baseConfig.global_library.custom_recipes.add(copy);
        }
    }

    ConfigScreen createTargetScreen(RecipeTarget nextTarget) {
        currentConfig();
        ConfigScreen next = new ConfigScreen(parent, baseConfig, title.getString(), serverManaged, saveAction,
                nextTarget, targetLocked);
        next.initialConfigJson = initialConfigJson;
        return next;
    }

    ConfigScreen createImportedConfigScreen(ModConfig imported) {
        currentConfig();
        ConfigScreen next = new ConfigScreen(parent, imported, title.getString(), serverManaged, saveAction,
                target, targetLocked);
        next.initialConfigJson = initialConfigJson;
        return next;
    }
    void selectTarget(RecipeTarget nextTarget) {
        if (targetLocked) return;
        currentConfig();
        ConfigScreen next = new ConfigScreen(parent, baseConfig, title.getString(), serverManaged, saveAction,
                nextTarget, targetLocked);
        next.initialConfigJson = initialConfigJson;
        minecraft.gui.setScreen(next);
    }

    boolean canUseCustomItemId(CustomItemEntry entry, String requestedId) {
        String candidateId = CustomItemLibrary.sanitizeId(requestedId);
        if (candidateId.isEmpty()) return false;
        for (CustomItemEntry candidate : customItems) {
            if (candidate != null && candidate != entry
                    && candidateId.equals(CustomItemLibrary.sanitizeId(candidate.id))) return false;
        }
        return true;
    }

    boolean renameCustomItem(CustomItemEntry entry, String requestedName, String requestedId) {
        if (entry == null || requestedName == null) return false;
        String name = requestedName.strip();
        String newId = CustomItemLibrary.sanitizeId(requestedId);
        if (name.isEmpty() || !canUseCustomItemId(entry, newId)) return false;

        String oldId = CustomItemLibrary.sanitizeId(entry.id);
        entry.name = name;
        if (!oldId.equals(newId)) {
            currentConfig();
            String oldReference = CustomItemLibrary.reference(oldId);
            String newReference = CustomItemLibrary.reference(newId);
            remapCustomItemReferences(baseConfig.global_library, oldReference, newReference);
            if (baseConfig.world_configs != null) {
                for (WorldRecipeConfig config : baseConfig.world_configs.values()) {
                    remapCustomItemReferences(config, oldReference, newReference);
                }
            }
            remapCustomItemReferences(baseConfig.custom_recipes, oldReference, newReference);
            entry.id = newId;
        }
        return true;
    }

    private static void remapCustomItemReferences(WorldRecipeConfig config, String oldReference, String newReference) {
        if (config == null) return;
        remapCustomItemReferences(config.custom_recipes, oldReference, newReference);
        remapCustomItemReferences(config.quick_add_recipes, oldReference, newReference);
    }

    private static void remapCustomItemReferences(List<CustomRecipeEntry> entries, String oldReference, String newReference) {
        if (entries == null) return;
        for (CustomRecipeEntry recipe : entries) {
            if (recipe == null) continue;
            if (recipe.ingredients != null) {
                recipe.ingredients.replaceAll(value -> oldReference.equals(value) ? newReference : value);
            }
            if (recipe.ingredient_alternatives != null) {
                recipe.ingredient_alternatives.forEach(values -> {
                    if (values != null) values.replaceAll(value -> oldReference.equals(value) ? newReference : value);
                });
            }
            if (recipe.keys != null) {
                recipe.keys.replaceAll((key, value) -> oldReference.equals(value) ? newReference : value);
            }
            if (recipe.key_alternatives != null) {
                recipe.key_alternatives.values().forEach(values -> {
                    if (values != null) values.replaceAll(value -> oldReference.equals(value) ? newReference : value);
                });
            }
            if (oldReference.equals(recipe.result)) recipe.result = newReference;
            if (recipe.missing_items != null) {
                recipe.missing_items.replaceAll(value -> oldReference.equals(value) ? newReference : value);
            }
        }
    }

    ModConfig currentConfig() {
        targetConfig.custom_recipes = new ArrayList<>(recipes);
        targetConfig.disabled_builtin = new ArrayList<>(disabled);
        targetConfig.known_by_default_builtin = new ArrayList<>(knownByDefaultBuiltin);
        if (target.isWorld()) {
            targetConfig.disabled_recipes = new ArrayList<>(disabledRecipes);
            targetConfig.disabled_recipe_variants = new ArrayList<>(disabledRecipeVariants);
            targetConfig.enabled_recipes = new ArrayList<>(enabledRecipes);
            targetConfig.enabled_recipe_variants = new ArrayList<>(enabledRecipeVariants);
        } else {
            baseConfig.global_disabled_recipes = new ArrayList<>(disabledRecipes);
            baseConfig.global_disabled_recipe_variants = new ArrayList<>(disabledRecipeVariants);
        }
        targetConfig.hidden_quick_add_builtin = new ArrayList<>(hiddenQuickAddBuiltin);
        targetConfig.quick_add_recipes = new ArrayList<>(quickAddRecipes);
        baseConfig.custom_items = new ArrayList<>(customItems);
        return baseConfig;
    }

    void replaceConfig(ModConfig config) {
        recipes.clear();
        WorldRecipeConfig replacement = target.resolve(config);
        recipes.addAll(replacement.custom_recipes);
        disabled.clear();
        disabled.addAll(replacement.disabled_builtin);
        knownByDefaultBuiltin.clear();
        knownByDefaultBuiltin.addAll(replacement.known_by_default_builtin);
        disabledRecipes.clear();
        disabledRecipes.addAll(target.isWorld() ? replacement.disabled_recipes : config.global_disabled_recipes);
        disabledRecipeVariants.clear();
        disabledRecipeVariants.addAll(target.isWorld()
                ? replacement.disabled_recipe_variants : config.global_disabled_recipe_variants);
        enabledRecipes.clear();
        enabledRecipes.addAll(replacement.enabled_recipes);
        enabledRecipeVariants.clear();
        enabledRecipeVariants.addAll(replacement.enabled_recipe_variants);
        hiddenQuickAddBuiltin.clear();
        hiddenQuickAddBuiltin.addAll(replacement.hidden_quick_add_builtin);
        quickAddRecipes.clear();
        quickAddRecipes.addAll(replacement.quick_add_recipes);
        customItems.clear();
        customItems.addAll(config.custom_items);
    }

    List<String> effectiveDisabledRecipes() {
        if (!target.isWorld()) return new ArrayList<>(disabledRecipes);
        java.util.LinkedHashSet<String> effective = new java.util.LinkedHashSet<>(baseConfig.global_disabled_recipes);
        effective.removeAll(enabledRecipes);
        effective.addAll(disabledRecipes);
        return new ArrayList<>(effective);
    }

    boolean isDefaultRecipeDisabled(String recipeId) {
        return effectiveDisabledRecipes().contains(recipeId);
    }

    void toggleDefaultRecipe(String recipeId) {
        if (!target.isWorld()) {
            if (!disabledRecipes.remove(recipeId)) disabledRecipes.add(recipeId);
            return;
        }
        boolean globallyDisabled = baseConfig.global_disabled_recipes.contains(recipeId);
        if (isDefaultRecipeDisabled(recipeId)) {
            disabledRecipes.remove(recipeId);
            if (globallyDisabled && !enabledRecipes.contains(recipeId)) enabledRecipes.add(recipeId);
            else if (!globallyDisabled) enabledRecipes.remove(recipeId);
        } else {
            enabledRecipes.remove(recipeId);
            if (!globallyDisabled && !disabledRecipes.contains(recipeId)) disabledRecipes.add(recipeId);
        }
    }

    boolean isDefaultRecipeVariantDisabled(String recipeId, String materialId) {
        if (hasVariant(disabledRecipeVariants, recipeId, materialId)) return true;
        if (!target.isWorld()) return false;
        return hasVariant(baseConfig.global_disabled_recipe_variants, recipeId, materialId)
                && !hasVariant(enabledRecipeVariants, recipeId, materialId);
    }

    void toggleDefaultRecipeVariant(String recipeId, String materialId) {
        if (!target.isWorld()) {
            if (!removeVariant(disabledRecipeVariants, recipeId, materialId)) {
                disabledRecipeVariants.add(new RecipeVariantRule(recipeId, materialId));
            }
            return;
        }
        boolean globallyDisabled = hasVariant(baseConfig.global_disabled_recipe_variants, recipeId, materialId);
        if (isDefaultRecipeVariantDisabled(recipeId, materialId)) {
            removeVariant(disabledRecipeVariants, recipeId, materialId);
            if (globallyDisabled && !hasVariant(enabledRecipeVariants, recipeId, materialId)) {
                enabledRecipeVariants.add(new RecipeVariantRule(recipeId, materialId));
            } else if (!globallyDisabled) {
                removeVariant(enabledRecipeVariants, recipeId, materialId);
            }
        } else {
            removeVariant(enabledRecipeVariants, recipeId, materialId);
            if (!globallyDisabled && !hasVariant(disabledRecipeVariants, recipeId, materialId)) {
                disabledRecipeVariants.add(new RecipeVariantRule(recipeId, materialId));
            }
        }
    }

    private static boolean hasVariant(List<RecipeVariantRule> rules, String recipeId, String materialId) {
        return rules.stream().anyMatch(rule -> rule != null
                && recipeId.equals(rule.recipe_id) && materialId.equals(rule.material_id));
    }

    private static boolean removeVariant(List<RecipeVariantRule> rules, String recipeId, String materialId) {
        return rules.removeIf(rule -> rule != null
                && recipeId.equals(rule.recipe_id) && materialId.equals(rule.material_id));
    }


    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() { return true; }
}
