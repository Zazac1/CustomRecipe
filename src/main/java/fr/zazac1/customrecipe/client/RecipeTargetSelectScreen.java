package fr.zazac1.customrecipe.client;

import net.minecraft.client.input.MouseButtonEvent;

import fr.zazac1.customrecipe.CustomRecipeMod;
import fr.zazac1.customrecipe.GlobalRecipeTarget;
import fr.zazac1.customrecipe.WorldRecipeAssignments;
import fr.zazac1.customrecipe.WorldRecipeTarget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.function.Function;
import java.util.function.Consumer;

/** Direct save-folder scan: no asynchronous vanilla world-list omissions. */
final class RecipeTargetSelectScreen extends Screen {
    // Vanilla world entries are compact: 32px thumbnail and three 12px text lines.
    private static final int ROW = 42;
    private static final DateTimeFormatter LAST_PLAYED_FORMAT =
            DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT).withZone(ZoneId.systemDefault());
    private final ConfigScreen parent;
    private final Function<ConfigScreen, Screen> selectedScreen;
    private final Screen settingsParent;
    private final Consumer<fr.zazac1.customrecipe.RecipeTarget> settingsSelection;
    private final List<LocalWorld> worlds = new ArrayList<>();
    private EditBox search;
    private int scroll;

    RecipeTargetSelectScreen(ConfigScreen parent) {
        this(parent, (Function<ConfigScreen, Screen>) null);
    }

    RecipeTargetSelectScreen(ConfigScreen parent, Function<ConfigScreen, Screen> selectedScreen) {
        super(Component.translatable("customrecipe.screen.select_target"));
        this.parent = parent;
        this.selectedScreen = selectedScreen;
        this.settingsParent = null;
        this.settingsSelection = null;
    }

    static RecipeTargetSelectScreen forSettings(Screen parent, Consumer<fr.zazac1.customrecipe.RecipeTarget> selection) {
        return new RecipeTargetSelectScreen(parent, selection);
    }

    private RecipeTargetSelectScreen(Screen parent, Consumer<fr.zazac1.customrecipe.RecipeTarget> selection) {
        super(Component.translatable("customrecipe.screen.select_target"));
        this.parent = null;
        this.selectedScreen = null;
        this.settingsParent = parent;
        this.settingsSelection = selection;
    }

    private void selectTarget(fr.zazac1.customrecipe.RecipeTarget target) {
        if (settingsSelection != null) { settingsSelection.accept(target); return; }
        ConfigScreen next = parent.createTargetScreen(target);
        minecraft.setScreen(selectedScreen == null ? next : selectedScreen.apply(next));
    }

    @Override
    protected void init() {
        scanWorlds();
        addRenderableWidget(Button.builder(Component.translatable("customrecipe.screen.global_library"),
                b -> selectTarget(GlobalRecipeTarget.INSTANCE))
                .bounds(width / 2 - 110, 26, 220, 20).build());
        search = new EditBox(font, width / 2 - 100, 52, 200, 18,
                Component.translatable("customrecipe.screen.search_worlds"));
        search.setHint(Component.translatable("customrecipe.screen.search"));
        search.setResponder(value -> scroll = 0);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.translatable("customrecipe.button.back"), b -> minecraft.setScreen(settingsParent != null ? settingsParent : parent))
                .bounds(width / 2 - 55, height - 28, 110, 20).build());
    }

    private void scanWorlds() {
        worlds.clear();
        try {
            Path saves = minecraft.getLevelSource().getBaseDir();
            if (saves == null || !Files.isDirectory(saves)) return;
            try (Stream<Path> entries = Files.list(saves)) {
                entries.filter(Files::isDirectory)
                        .filter(path -> Files.isRegularFile(path.resolve("level.dat")))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                        .forEach(path -> worlds.add(createWorld(path)));
            }
        } catch (IOException | RuntimeException ignored) {
            // A save can be in use; all other valid folders still remain visible.
        }
    }

    private LocalWorld createWorld(Path directory) {
        String id = WorldRecipeAssignments.worldId(directory);
        String folderName = directory.getFileName().toString();
        WorldDetails details = readWorldDetails(directory, folderName);
        String name = id.equals(WorldRecipeAssignments.activeWorldId())
                && !WorldRecipeAssignments.activeWorldName().isBlank()
                ? WorldRecipeAssignments.activeWorldName() : details.name;
        return new LocalWorld(id, name, details.lastPlayed, details.description, loadIcon(directory, id));
    }

    /** Reads only the save metadata, never opens or locks a world. */
    private WorldDetails readWorldDetails(Path directory, String fallbackName) {
        try {
            CompoundTag data = NbtIo.readCompressed(directory.resolve("level.dat"), NbtAccounter.unlimitedHeap())
                    .getCompound("Data").orElse(new CompoundTag());
            String name = data.getString("LevelName").orElse(fallbackName);
            long lastPlayed = data.getLong("LastPlayed").orElse(0L);
            int gameType = data.getInt("GameType").orElse(0);
            String mode = switch (gameType) {
                case 1 -> Component.translatable("customrecipe.world.creative").getString();
                case 2 -> Component.translatable("customrecipe.world.adventure").getString();
                case 3 -> Component.translatable("customrecipe.world.spectator").getString();
                default -> Component.translatable("customrecipe.world.survival").getString();
            };
            String commands = data.getBoolean("allowCommands").orElse(false) ? Component.translatable("customrecipe.world.commands").getString() : "";
            CompoundTag versionData = data.getCompound("Version").orElse(new CompoundTag());
            String version = versionData.getString("Name").orElse(Component.translatable("customrecipe.world.unknown_version").getString());
            String played = lastPlayed > 0 ? name + " (" + LAST_PLAYED_FORMAT.withLocale(UiText.locale()).format(Instant.ofEpochMilli(lastPlayed)) + ")" : name;
            return new WorldDetails(name, played, mode + commands + Component.translatable("customrecipe.world.version", version).getString());
        } catch (IOException | RuntimeException ignored) {
            return new WorldDetails(fallbackName, fallbackName, Component.translatable("customrecipe.world.local").getString());
        }
    }

    private WorldIcon loadIcon(Path directory, String id) {
        Path iconPath = directory.resolve("icon.png");
        if (!Files.isRegularFile(iconPath)) return null;
        try (InputStream input = Files.newInputStream(iconPath)) {
            NativeImage image = NativeImage.read(input);
            Identifier textureId = Identifier.fromNamespaceAndPath(CustomRecipeMod.MOD_ID,
                    "dynamic/target_worlds/" + id.replaceAll("[^a-z0-9_./-]", "_"));
            WorldIcon icon = new WorldIcon(textureId, image.getWidth(), image.getHeight());
            minecraft.getTextureManager().register(textureId,
                    new DynamicTexture(() -> "customrecipe_target_world", image));
            return icon;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private List<LocalWorld> visibleWorlds() {
        String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        return query.isEmpty() ? worlds : worlds.stream()
                .filter(world -> world.name.toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private int rowsAreaTop() { return 78; }
    private int rowsBottom() { return height - 36; }
    private int visibleRows() { return Math.max(1, (rowsBottom() - rowsAreaTop()) / ROW); }
    private int shownRows() { return Math.min(visibleRows(), visibleWorlds().size()); }
    private int rowsTop() { return rowsAreaTop(); }
    private int listX() { return width / 2 - 160; }
    private int listW() { return 320; }
    private int maxScroll() { return Math.max(0, visibleWorlds().size() - visibleRows()); }
    private boolean hasScrollBar() { return maxScroll() > 0; }
    private int scrollBarX() { return listX() + listW() + 4; }

    private void setScrollFromMouse(double mouseY) {
        int max = maxScroll();
        if (max == 0) return;
        int trackHeight = rowsBottom() - rowsTop();
        int thumbHeight = Math.max(12, trackHeight * visibleRows() / visibleWorlds().size());
        int travel = trackHeight - thumbHeight;
        scroll = Math.max(0, Math.min(max, (int) Math.round((mouseY - rowsTop() - thumbHeight / 2.0) * max / travel)));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean focused) {
        double mouseX = click.x(), mouseY = click.y();
        int button = click.button();
        if (hasScrollBar() && mouseX >= scrollBarX() - 2 && mouseX <= scrollBarX() + 8
                && mouseY >= rowsTop() && mouseY < rowsBottom()) {
            setScrollFromMouse(mouseY);
            return true;
        }
        List<LocalWorld> shown = visibleWorlds();
        for (int row = 0; row < shownRows(); row++) {
            int index = scroll + row;
            if (index >= shown.size()) break;
            int y = rowsTop() + row * ROW;
            if (mouseX >= listX() && mouseX < listX() + listW()
                    && mouseY >= y && mouseY < y + ROW) {
                LocalWorld world = shown.get(index);
                selectTarget(new WorldRecipeTarget(world.id, world.name));
                return true;
            }
        }
        return super.mouseClicked(click, focused);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseY < rowsTop() || mouseY >= rowsBottom())
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        scroll = Math.max(0, Math.min(scroll - (int) verticalAmount, maxScroll()));
        return true;
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        List<LocalWorld> shown = visibleWorlds();
        for (int row = 0; row < shownRows(); row++) {
            int index = scroll + row;
            if (index >= shown.size()) break;
            LocalWorld world = shown.get(index);
            int y = rowsTop() + row * ROW;
            boolean hovered = mouseX >= listX() && mouseX < listX() + listW()
                    && mouseY >= y && mouseY < y + ROW;
            context.fill(listX(), y, listX() + listW(), y + ROW - 1, hovered ? 0x77335A42 : 0x66101010);
            drawBox(context, listX(), y, listW(), ROW, hovered ? 0xFFFFFFFF : 0xFF505050);
            if (world.icon != null) {
                context.blit(RenderPipelines.GUI_TEXTURED, world.icon.id, listX() + 4, y + 5, 0, 0,
                        32, 32, world.icon.width, world.icon.height);
            } else {
                context.renderItem(new ItemStack(Items.GRASS_BLOCK), listX() + 12, y + 13);
            }
            context.drawString(font, world.name, listX() + 42, y + 4, 0xFFFFFFFF, true);
            context.drawString(font, world.lastPlayed, listX() + 42, y + 16, 0xFFAAAAAA, false);
            context.drawString(font, world.description, listX() + 42, y + 28, 0xFFAAAAAA, false);
        }
        if (hasScrollBar()) drawScrollBar(context);
        if (shown.isEmpty()) context.drawCenteredString(font,
                Component.translatable("customrecipe.screen.no_worlds"), width / 2, rowsTop() + 12, 0xAAAAAA);
    }

    private void drawScrollBar(GuiGraphics context) {
        int trackTop = rowsTop();
        int trackHeight = rowsBottom() - trackTop;
        int thumbHeight = Math.max(12, trackHeight * visibleRows() / visibleWorlds().size());
        int travel = trackHeight - thumbHeight;
        int thumbY = trackTop + (maxScroll() == 0 ? 0 : travel * scroll / maxScroll());
        context.fill(scrollBarX(), trackTop, scrollBarX() + 6, rowsBottom(), 0xFF5A5A5A);
        context.fill(scrollBarX(), thumbY, scrollBarX() + 6, thumbY + thumbHeight, 0xFFAAAAAA);
        drawBox(context, scrollBarX(), thumbY, 6, thumbHeight, 0xFFEEEEEE);
    }

    private void drawBox(GuiGraphics context, int x, int y, int w, int h, int color) {
        context.hLine(x, x + w - 1, y, color);
        context.hLine(x, x + w - 1, y + h - 1, color);
        context.vLine(x, y, y + h - 1, color);
        context.vLine(x + w - 1, y, y + h - 1, color);
    }

    @Override
    public boolean isPauseScreen() { return true; }

    @Override
    public void onClose() { minecraft.setScreen(settingsParent != null ? settingsParent : parent); }

    private record WorldIcon(Identifier id, int width, int height) {}
    private record WorldDetails(String name, String lastPlayed, String description) {}
    private record LocalWorld(String id, String name, String lastPlayed, String description, WorldIcon icon) {}
}
