package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.CustomItemEntry;
import fr.zazac1.customrecipe.CustomItemLibrary;
import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.CustomRecipeMod;
import fr.zazac1.customrecipe.ModConfig;
import fr.zazac1.customrecipe.WorldRecipeAssignments;
import fr.zazac1.customrecipe.WorldRecipeConfig;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.client.Minecraft;
import fr.zazac1.customrecipe.client.compat.Button;
import fr.zazac1.customrecipe.client.compat.Tooltip;
import net.minecraft.client.gui.screen.IngameMenuScreen;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.command.Commands;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.util.text.Style;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.FolderName;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.event.TickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/** Forge client lifecycle setup. Network endpoints live in {@link ClientPacketHandler}. */
public final class ClientInit {
    private static String activeClientWorldId = "";
    /** Defers command-originated GUI opening until the following client tick. */
    private static int pendingSoloEditorTicks;
    /** Original GUI scale saved for the complete lifetime of a Custom Recipe screen flow. */
    private static Integer guiScaleBeforeCustomRecipe;
    private static final ResourceLocation PAUSE_BUTTON_ICON = new ResourceLocation(CustomRecipeMod.MOD_ID,
            "textures/gui/pause_button.png");

    public static void initialize() {
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::registerClientCommands);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onPauseScreenInit);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onPauseScreenRender);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onScreenOpening);
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(net.minecraftforge.fml.ExtensionPoint.CONFIGGUIFACTORY, () -> (client, parent) -> ClothConfigIntegration.createScreen(parent));
    }

    /** Registers the local-only command used by the clickable new-world hint. */
    private static void registerClientCommands(ClientChatEvent event) {
        if ("/customrecipe_solo".equals(event.getMessage()) && Minecraft.getInstance().getSingleplayerServer() != null) {
            event.setCanceled(true);
            pendingSoloEditorTicks = 1;
        }
    }
    /** Forge-native pause-menu hook; reliably runs after the 1.20.1 menu is built. */
    private static void onPauseScreenInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!showRecipeButton(event.getGui())) return;
        int x = event.getGui().width - 28;
        int y = event.getGui().height - (event.getGui() instanceof MainMenuScreen ? 40 : 28);
        event.addWidget(Button.builder(fr.zazac1.customrecipe.Texts.empty(), button ->
                        Minecraft.getInstance().setScreen(event.getGui() instanceof MainMenuScreen
                                ? ConfigScreen.fromModMenu(event.getGui()) : ConfigScreen.fromPauseMenu(event.getGui())))
                .tooltip(Tooltip.create(fr.zazac1.customrecipe.Texts.translatable("customrecipe.tooltip.open")))
                .bounds(x, y, 20, 20).build());
    }

    private static void onPauseScreenRender(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!showRecipeButton(event.getGui())) return;
        int x = event.getGui().width - 28;
        int y = event.getGui().height - (event.getGui() instanceof MainMenuScreen ? 40 : 28);
        new fr.zazac1.customrecipe.client.compat.GuiGraphics(event.getMatrixStack()).blit(PAUSE_BUTTON_ICON, x + 2, y + 2, 0, 0, 16, 16, 16, 16);
    }

    private static boolean showRecipeButton(Screen screen) {
        return screen instanceof MainMenuScreen
                ? !net.minecraftforge.fml.ModList.get().isLoaded("modmenu")
                : screen instanceof IngameMenuScreen && Minecraft.getInstance().getSingleplayerServer() != null;
    }

    /**
     * The editor was designed around the vanilla GUI scale of 3. Keep that scale
     * for every Custom Recipe sub-screen, then put the player's exact setting
     * back as soon as they leave the editor.
     */
    private static void onScreenOpening(net.minecraftforge.client.event.GuiOpenEvent event) {
        updateGuiScaleForScreen(Minecraft.getInstance(), event.getGui());
    }

    /** Re-check on tick too: some Forge configuration entry points bypass the opening event. */
    private static void updateGuiScaleForScreen(Minecraft client, Screen screen) {
        if (isCustomRecipeScreen(screen)) {
            if (!ConfigLoader.get().automatic_gui_scale) {
                restoreGuiScale(client);
                return;
            }
            if (guiScaleBeforeCustomRecipe == null) {
                guiScaleBeforeCustomRecipe = client.options.guiScale;
            }
            setGuiScale(client, 3);
            return;
        }

        restoreGuiScale(client);
    }

    private static void restoreGuiScale(Minecraft client) {
        if (guiScaleBeforeCustomRecipe != null) {
            int originalScale = guiScaleBeforeCustomRecipe;
            guiScaleBeforeCustomRecipe = null;
            setGuiScale(client, originalScale);
        }
    }

    private static void setGuiScale(Minecraft client, int scale) {
        if (client.options.guiScale == scale) return;
        client.options.guiScale = scale;
        // OptionInstance updates the stored value. Resize explicitly so the
        // currently open editor is immediately rebuilt at its new scale.
        client.resizeDisplay();
    }

    private static boolean isCustomRecipeScreen(Screen screen) {
        return screen != null && screen.getClass().getPackage().getName().startsWith("fr.zazac1.customrecipe.client");
    }

    /** Same END tick used on Fabric: checks a local world once and sends its editor hint. */
    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getInstance();
        if (pendingSoloEditorTicks > 0 && --pendingSoloEditorTicks == 0
                && client.getSingleplayerServer() != null) {
            client.setScreen(ConfigScreen.fromPauseMenu(new IngameMenuScreen(true)));
        }
        updateGuiScaleForScreen(client, client.screen);
        if (ConfigLoader.get().preload_recipes_on_startup) VanillaRecipesScreen.preloadAtStartup(client);
        var server = client.getSingleplayerServer();
        if (server == null) {
            activeClientWorldId = "";
            return;
        }
        if (client.player == null) return;
        Path worldDirectory = server.getWorldPath(FolderName.ROOT);
        String worldId = WorldRecipeAssignments.worldId(worldDirectory);
        if (worldId.equals(activeClientWorldId)) return;
        activeClientWorldId = worldId;
        String levelName = server.getWorldData().getLevelName();
        long day = server.overworld().getDayTime() / 24000L;
        String worldInstanceId = worldInstanceId(worldDirectory, server.overworld().getSeed());
        WorldRecipeConfig config = ConfigLoader.get().findWorldConfig(worldId);
        boolean alreadyShown = config != null && config.shown_editor_tip
                && worldInstanceId.equals(config.editor_tip_world_instance);
        if (day != 0L || alreadyShown || !WorldRecipeAssignments.markEditorTipShown(worldId, levelName, worldInstanceId)) return;
        ITextComponent link = fr.zazac1.customrecipe.Texts.translatable("customrecipe.chat.world_tip.link").setStyle(
                Style.EMPTY.withColor(TextFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/customrecipe_solo"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                fr.zazac1.customrecipe.Texts.translatable("customrecipe.chat.world_tip.hover"))));
        fr.zazac1.customrecipe.Texts.send(client.player, fr.zazac1.customrecipe.Texts.translatable("customrecipe.chat.world_tip", link));
        CustomRecipeMod.LOGGER.info("[Custom Recipe] Editor tip sent for world '{}'.", levelName);
    }

    private static String worldInstanceId(Path directory, long seed) {
        try { return "created-" + Files.readAttributes(directory, BasicFileAttributes.class).creationTime().toMillis(); }
        catch (Exception ignored) { return "seed-" + seed; }
    }

    static final class LocalMergeResult {
        private final int recipes;
        private final int customItems;
        public LocalMergeResult(int recipes, int customItems) { this.recipes=recipes; this.customItems=customItems; }
        public int recipes() { return recipes; }
        public int customItems() { return customItems; }
        @Override public boolean equals(Object obj) { if (this==obj) return true; if (obj==null || obj.getClass()!=getClass()) return false; LocalMergeResult other=(LocalMergeResult)obj; return java.util.Objects.equals(recipes, other.recipes) && java.util.Objects.equals(customItems, other.customItems); }
        @Override public int hashCode() { return java.util.Objects.hash(recipes, customItems); }
}

    /** Stages only an administrator's local recipes and full-stack items in the server editor. */
    static LocalMergeResult mergeLocalContent(ModConfig serverConfig) {
        ModConfig localConfig = ConfigLoader.get();
        java.util.Map<String, String> referenceRemap = new java.util.LinkedHashMap<>();
        int addedItems = 0;
        for (CustomItemEntry localItem : localConfig.custom_items) {
            if (localItem == null) continue;
            String oldReference = CustomItemLibrary.reference(localItem.id);
            CustomItemEntry serverItem = CustomItemLibrary.find(serverConfig.custom_items, localItem.id);
            if (serverItem != null && java.util.Objects.equals(serverItem.stack_data, localItem.stack_data)) {
                referenceRemap.put(oldReference, CustomItemLibrary.reference(serverItem.id));
                continue;
            }
            String importedId = serverItem == null ? localItem.id
                    : CustomItemLibrary.uniqueId(serverConfig.custom_items, localItem.id + "_local");
            serverConfig.custom_items.add(copyLocalCustomItem(localItem, importedId));
            referenceRemap.put(oldReference, CustomItemLibrary.reference(importedId));
            addedItems++;
        }

        int addedRecipes = mergeDraftRecipes(localConfig.global_library.custom_recipes,
                serverConfig.global_library.custom_recipes, referenceRemap);
        if (localConfig.custom_recipes != null && !localConfig.custom_recipes.isEmpty()) {
            WorldRecipeConfig activeTarget = serverConfig.getOrCreateWorldConfig(
                    serverConfig.editor_world_id, serverConfig.editor_world_name);
            addedRecipes += mergeDraftRecipes(localConfig.custom_recipes, activeTarget.custom_recipes, referenceRemap);
        }
        return new LocalMergeResult(addedRecipes, addedItems);
    }

    private static int mergeDraftRecipes(java.util.List<CustomRecipeEntry> source,
                                         java.util.List<CustomRecipeEntry> destination,
                                         java.util.Map<String, String> referenceRemap) {
        if (source == null || destination == null) return 0;
        int added = 0;
        for (CustomRecipeEntry localRecipe : source) {
            if (localRecipe == null) continue;
            CustomRecipeEntry draft = copyLocalRecipeAsDraft(localRecipe, referenceRemap);
            if (destination.stream().anyMatch(serverRecipe -> ConfigLoader.sameRecipe(draft, serverRecipe))) continue;
            destination.add(draft);
            added++;
        }
        return added;
    }

    private static CustomItemEntry copyLocalCustomItem(CustomItemEntry source, String id) {
        CustomItemEntry copy = new CustomItemEntry();
        copy.id = id;
        copy.name = source.name;
        copy.item_id = source.item_id;
        copy.stack_data = source.stack_data;
        return copy;
    }

    private static CustomRecipeEntry copyLocalRecipeAsDraft(
            CustomRecipeEntry source, java.util.Map<String, String> referenceRemap) {
        CustomRecipeEntry copy = new CustomRecipeEntry();
        copy.id = source.id;
        copy.type = source.type;
        copy.ingredients = source.ingredients == null ? new java.util.ArrayList<>()
                : source.ingredients.stream().map(value -> remap(value, referenceRemap))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        copy.ingredient_alternatives = new java.util.ArrayList<>();
        if (source.ingredient_alternatives != null) {
            source.ingredient_alternatives.forEach(values -> copy.ingredient_alternatives.add(values == null
                    ? new java.util.ArrayList<>()
                    : values.stream().map(value -> remap(value, referenceRemap))
                    .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new))));
        }
        copy.ingredient_counts = source.ingredient_counts == null ? new java.util.ArrayList<>()
                : new java.util.ArrayList<>(source.ingredient_counts);
        copy.ingredient_distinct = source.ingredient_distinct == null ? new java.util.ArrayList<>()
                : new java.util.ArrayList<>(source.ingredient_distinct);
        copy.pattern = source.pattern == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(source.pattern);
        copy.keys = new java.util.LinkedHashMap<>();
        if (source.keys != null) source.keys.forEach((key, value) -> copy.keys.put(key, remap(value, referenceRemap)));
        copy.key_alternatives = new java.util.LinkedHashMap<>();
        if (source.key_alternatives != null) source.key_alternatives.forEach((key, values) ->
                copy.key_alternatives.put(key, values == null ? new java.util.ArrayList<>()
                        : values.stream().map(value -> remap(value, referenceRemap))
                        .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new))));
        copy.key_counts = source.key_counts == null ? new java.util.LinkedHashMap<>()
                : new java.util.LinkedHashMap<>(source.key_counts);
        copy.key_distinct = source.key_distinct == null ? new java.util.LinkedHashMap<>()
                : new java.util.LinkedHashMap<>(source.key_distinct);
        copy.result = remap(source.result, referenceRemap);
        copy.count = source.count;
        copy.enabled = null;
        copy.server_enabled = null;
        copy.world_ids = null;
        copy.world_names = null;
        copy.known_by_default = source.known_by_default;
        return copy;
    }

    private static String remap(String value, java.util.Map<String, String> referenceRemap) {
        return value == null ? null : referenceRemap.getOrDefault(value, value);
    }
    private ClientInit() {}
}
