package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.CustomItemEntry;
import fr.zazac1.customrecipe.CustomItemLibrary;
import fr.zazac1.customrecipe.RecipeIntegrity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

@Environment(EnvType.CLIENT)
public class RecipeBuilderScreen extends Screen {

    private static final int PAD   = 20;
    private static final int SLOT  = 18;
    private static final int OUTPUT_SLOT = 26;
    private static final int ITEM_BATCH_SIZE = 20;
    private static final int SUGG_H = 16; // suggestion row height
    private static final int SEARCH_H = 18;
    private static final int SEARCH_TEXT_Y_OFFSET = 6;
    /** Neutral grey, deliberately a shade darker than the standard button face. */
    private static final int SCROLLBAR_TRACK_COLOR = 0xFF5A5A5A;
    private static final int SHAPELESS_ROW_H = 26;
    private static final int MAX_SHAPELESS_INGREDIENTS = 9;
    private static final int VISIBLE_SHAPELESS_ROWS = 4;
    private static final int MAX_VISIBLE_PALETTE_ROWS = 2;
    // MouseButtonInfo is one-based in Minecraft 26.3 (left=1, middle=2,
    // right=3), unlike the zero-based GLFW values used by older releases.
    private static final int LEFT_MOUSE_BUTTON = 1;
    private static final int RIGHT_MOUSE_BUTTON = 3;

    private final ConfigScreen parent;
    /** Exact screen that opened this editor, retained for Cancel, Escape and Save. */
    private final Screen returnTo;
    /** Index replaced on confirmation, or -1 for a new/duplicated recipe. */
    private final int editingIndex;
    private final CustomRecipeEntry editingEntry;

    // ── persistent state (survives clearAndInit) ──────────────────────────
    private final String[] slotItems = new String[9]; // grid slots (0-8)
    private final int[] slotCounts = new int[9];
    private final List<List<String>> slotAlternatives = new ArrayList<>(9);
    private final boolean[] slotDistinct = new boolean[9];
    /** Ordered ingredient slots used only while the recipe is shapeless. */
    private final List<String> shapelessItems = new ArrayList<>();
    private final List<Integer> shapelessCounts = new ArrayList<>();
    private final List<List<String>> shapelessAlternatives = new ArrayList<>();
    private final List<Boolean> shapelessDistinct = new ArrayList<>();
    private String resultItemId   = "";
    private int    resultCount    = 1;
    private EditBox resultCountField;
    private EditBox ingredientCountField;
    private boolean shaped        = true;
    private boolean knownByDefault = false;
    /** Optional second destination when creating directly in a world. */
    private boolean alsoSaveToLibrary = true;
    /** State when this draft was opened, used to protect Escape from losing it. */
    private String initialDraft;
    /** -2 = nothing selected, -1 = result slot, 0-8 = grid slot */
    private int selectedSlot      = -2;
    /** Selected ingredient row in the shapeless list, or -1. */
    private int selectedShapelessSlot = -1;
    private int shapelessScroll;
    private boolean draggingShapelessScrollbar;
    private final Set<String> expandedPaletteGroups = new LinkedHashSet<>();
    private int paletteScroll;
    private boolean draggingPaletteScrollbar;
    /** null = no item picked; empty string = the permanent empty/erase item. */
    private String heldItemId;
    /** Alternative group carried with the palette's primary item. */
    private List<String> heldAlternatives = List.of();
    private boolean heldDistinct;

    // text field state
    private String         itemFieldText = "";
    /** Matching item IDs; stacks are only created for rows currently visible. */
    private List<String> itemMatches      = new ArrayList<>();
    private int            suggestionScroll;
    private int            loadedSuggestionLimit = ITEM_BATCH_SIZE;
    private boolean        draggingSuggestionScrollbar;
    private int            restoreFocus  = 0; // 1 = itemField
    private boolean focusIngredientCount;
    /** Avoid rebuilding the screen from the clear button's programmatic update. */
    private boolean        suppressItemFieldChange;

    // rebuilt each init
    private EditBox itemField;

    public RecipeBuilderScreen(ConfigScreen parent) {
        this(parent, parent, null, -1);
    }

    public RecipeBuilderScreen(ConfigScreen parent, CustomRecipeEntry source, int editingIndex) {
        this(parent, parent, source, editingIndex);
    }

    RecipeBuilderScreen(ConfigScreen parent, Screen returnTo, CustomRecipeEntry source, int editingIndex) {
        super(Component.translatable(editingIndex >= 0 ? "customrecipe.builder.edit" : "customrecipe.builder.create"));
        this.parent = parent;
        this.returnTo = returnTo;
        this.editingIndex = editingIndex;
        this.editingEntry = editingIndex >= 0 ? source : null;
        Arrays.fill(slotItems, "");
        Arrays.fill(slotCounts, 1);
        for (int i = 0; i < slotItems.length; i++) slotAlternatives.add(new ArrayList<>());
        if (source == null) {
            initialDraft = draftFingerprint();
            return;
        }

        shaped = "shaped".equalsIgnoreCase(source.type);
        knownByDefault = Boolean.TRUE.equals(source.known_by_default);
        resultItemId = source.result == null ? "" : source.result;
        resultCount = Math.max(1, Math.min(64, source.count));
        if (!shaped) {
            if (source.ingredients != null) {
                for (int i = 0; i < source.ingredients.size(); i++) {
                    String itemId = source.ingredients.get(i);
                    if (itemId != null && !itemId.isEmpty() && shapelessItems.size() < MAX_SHAPELESS_INGREDIENTS)
                    {
                        shapelessItems.add(itemId);
                        List<String> alternatives = alternativesOnly(source.ingredientOptions(i), itemId);
                        shapelessAlternatives.add(alternatives);
                        shapelessCounts.add(clampIngredientCount(itemId, alternatives, source.ingredientCount(i)));
                        shapelessDistinct.add(source.ingredientRequiresDistinct(i));
                    }
                }
            }
            initialDraft = draftFingerprint();
            return;
        }
        if (source.pattern == null || source.keys == null) return;
        for (int row = 0; row < 3 && row < source.pattern.size(); row++) {
            String patternRow = source.pattern.get(row);
            if (patternRow == null) continue;
            for (int column = 0; column < 3 && column < patternRow.length(); column++) {
                char key = patternRow.charAt(column);
                if (key != ' ') {
                    int slot = row * 3 + column;
                    String itemId = source.keys.getOrDefault(String.valueOf(key), "");
                    slotItems[slot] = itemId;
                    slotAlternatives.set(slot, alternativesOnly(source.keyOptions(String.valueOf(key)), itemId));
                    slotCounts[slot] = clampIngredientCount(itemId, slotAlternatives.get(slot),
                            source.keyCount(String.valueOf(key)));
                    slotDistinct[slot] = source.keyRequiresDistinct(String.valueOf(key));
                }
            }
        }
        initialDraft = draftFingerprint();
    }

    // ── layout helpers ────────────────────────────────────────────────────

    // Give item IDs enough room while shifting the preview into the unused right-hand space.
    private int leftW()  { return Math.min(300, Math.max(240, width * 2 / 5)); }
    private int leftX()  { return PAD; }
    private int rightX() { return leftX() + leftW() + PAD; }
    private int rightW() { return width - rightX() - PAD; }
    private int panelY() { return 32; }
    private int workspaceH() { return paletteY() + paletteH() - panelY() + 12; }

    /** X of the top-left slot in the 3×3 grid */
    private int craftingTableX() { return rightX() + 8; }
    private int craftingTableY() { return panelY() + 86; }
    private int gridX() { return shaped ? craftingTableX() + 29 : rightX() + (rightW() - 116) / 2; }
    private int gridY() { return shaped ? craftingTableY() + 16 : panelY() + 30; }
    private int resX()  { return shaped ? craftingTableX() + 119 : shapelessListX() + shapelessListW() + 36; }
    private int resY()     {
        if (shaped) return gridY() + 14;
        // Keep one clear control row above the output even when the recipe has
        // only one or two ingredients; with three or more rows it stays centred.
        return shapelessListY() + Math.max(SHAPELESS_ROW_H,
                (visibleShapelessRows() * SHAPELESS_ROW_H - OUTPUT_SLOT) / 2);
    }
    /**
     * Count controls sit beside the shaped preview, or around the shapeless
     * output slot. Keeping them out of the space below the recipe lets the
     * reusable-item palette begin substantially higher on the screen.
     */
    private int ingredientCountLabelX() { return shaped ? craftingTableX() + 184 : resX() + 36; }
    private int ingredientCountFieldX() { return shaped ? ingredientCountLabelX() + 88 : resX() - 4; }
    private int resultCountLabelX() { return shaped ? craftingTableX() + 184 : resX() + 36; }
    private int resultCountFieldX() { return shaped ? resultCountLabelX() + 70 : resX() - 4; }
    private int shapelessListW() { return 176; }
    // Reserve space at the left for the same 12 px scrollbar used by the item picker.
    private int shapelessListX() { return rightX() + 16; }
    private int shapelessHeaderY() { return panelY() + 62; }
    private int shapelessListY() { return panelY() + 86; }
    private int shapelessRowCount() { return Math.max(1, shapelessRows().size()); }
    private int visibleShapelessRows() { return Math.min(VISIBLE_SHAPELESS_ROWS, shapelessRowCount()); }
    private int maxShapelessScroll() { return Math.max(0, shapelessRowCount() - VISIBLE_SHAPELESS_ROWS); }
    private boolean hasShapelessScrollbar() { return shapelessRowCount() > VISIBLE_SHAPELESS_ROWS; }
    private int shapelessScrollbarX() { return shapelessListX() - 14; }
    private int shapelessScrollbarY() { return shapelessListY(); }
    private int shapelessScrollbarH() { return visibleShapelessRows() * SHAPELESS_ROW_H; }
    private boolean isOverShapelessScrollbar(double mouseX, double mouseY) {
        return hasShapelessScrollbar()
                && mouseX >= shapelessScrollbarX() && mouseX < shapelessScrollbarX() + 12
                && mouseY >= shapelessScrollbarY() && mouseY < shapelessScrollbarY() + shapelessScrollbarH();
    }
    private int shapelessIngredientCount() {
        return (int) shapelessItems.stream().filter(item -> item != null && !item.isEmpty()).count();
    }
    private int shapedIngredientCount() {
        return (int) Arrays.stream(slotItems).filter(item -> item != null && !item.isEmpty()).count();
    }
    private int ingredientCountY() {
        return shaped ? craftingTableY() + 18 : resY() - 22;
    }
    private int countY() {
        return shaped ? craftingTableY() + 46 : resY() + OUTPUT_SLOT + 8;
    }
    private int modeY() { return countY() + 18; }
    private int knownY() { return modeY() + 24; }

    // left panel y positions
    private int slotLabelY() { return panelY() + 8; }
    private int fieldY()     { return slotLabelY() + 14; }
    // Suggestions start directly below the search field: one continuous picker.
    private int suggY()      { return fieldY() + SEARCH_H; }
    private int paletteY() {
        int controlsBottom = countY() + 24;
        if (!shaped) {
            int listBottom = shapelessListY() + visibleShapelessRows() * SHAPELESS_ROW_H;
            // Preserve the add-row button below the four-row viewport when the
            // recipe can still accept more ingredients.
            if (shapelessItems.size() < MAX_SHAPELESS_INGREDIENTS) listBottom += 26;
            controlsBottom = Math.max(controlsBottom, listBottom + 4);
        }
        return Math.max(panelY() + 174, controlsBottom);
    }
    private int loadedSuggestions() { return Math.min(loadedSuggestionLimit, itemMatches.size()); }
    private int suggestionBottomLimit() {
        // Keep eight pixels above the first bottom action. World editors have
        // the additional "Also save" button one row above Cancel/Add recipe.
        return height - (parent.target().isWorld() ? 54 : 30);
    }
    private int maxVisibleSuggestions() {
        return Math.max(1, (suggestionBottomLimit() - suggestionRowsTop() - 2) / SUGG_H);
    }
    private int visibleSuggestions() {
        return Math.min(maxVisibleSuggestions(), Math.max(0, loadedSuggestions() - suggestionScroll));
    }
    private int clearSearchX() { return leftX() + leftW() - 18; }
    private int suggestionScrollbarX() { return leftX() + leftW() - 12; }
    /** Content is inset so neither item icons nor the thumb paint over the list border. */
    private int suggestionRowsTop() { return suggY() + 1; }
    private int suggestionRowsH() { return visibleSuggestions() * SUGG_H; }
    /** The scrollbar is an independent control, never an item-row hit area. */
    private boolean isOverSuggestionScrollbar(double mouseX, double mouseY) {
        return itemMatches.size() > visibleSuggestions()
                && mouseX >= suggestionScrollbarX() && mouseX < leftX() + leftW()
                && mouseY >= suggestionRowsTop() && mouseY < suggestionRowsTop() + suggestionRowsH();
    }
    private int paletteColumns() { return Math.max(1, Math.min(16, (paletteW() - 20) / 24)); }
    private int paletteRows() { return Math.max(1, (paletteEntries().size() + 1 + paletteColumns() - 1) / paletteColumns()); }
    private int visiblePaletteRows() { return Math.min(MAX_VISIBLE_PALETTE_ROWS, paletteRows()); }
    private int maxPaletteScroll() { return Math.max(0, paletteRows() - visiblePaletteRows()); }
    private boolean hasPaletteScrollbar() { return maxPaletteScroll() > 0; }
    private int paletteH()   { return visiblePaletteRows() * 24 + 8; }
    private int paletteW()   { return rightW() - 16; }
    private int paletteX()   { return rightX() + 8; }
    private int paletteScrollbarX() { return paletteX() + paletteW() - 12; }
    private int paletteScrollbarY() { return paletteY() + 4; }
    private int paletteScrollbarH() { return paletteH() - 8; }
    private boolean isOverPaletteScrollbar(double mouseX, double mouseY) {
        return hasPaletteScrollbar()
                && mouseX >= paletteScrollbarX() && mouseX < paletteScrollbarX() + 12
                && mouseY >= paletteScrollbarY() && mouseY < paletteScrollbarY() + paletteScrollbarH();
    }

    // ── init ─────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        ScreenRenderables.add(this, ctx -> RecipeTargetBadge.draw(ctx, minecraft, parent.target(),
                parent.target().isWorld() ? UiText.targetName(parent.target()) : UiText.tr("customrecipe.screen.global_library")));
        shapelessScroll = Math.max(0, Math.min(maxShapelessScroll(), shapelessScroll));
        paletteScroll = Math.max(0, Math.min(maxPaletteScroll(), paletteScroll));
        if (itemFieldText.isBlank() && itemMatches.isEmpty()) itemMatches = findItemMatches("");

        // Background fills + grid + result slot drawn via addDrawable
        ScreenRenderables.add(this, ctx -> renderFills(ctx, ctx.mouseX(), ctx.mouseY()));
        addRenderableWidget(makeRightLabel(rightX() + 8, panelY() + 8, UiText.tr("customrecipe.details.title"), 0xFFEECC77));
        if (shaped) {
            addRenderableWidget(makeRightLabel(rightX() + 8, shapelessHeaderY(),
                    UiText.tr("customrecipe.recipe.shaped_ingredients", shapedIngredientCount()), 0xFF8FC7E8));
        }

        // ── Left panel ───────────────────────────────────────────────────

        // Slot label
        String slotLabel = selectedShapelessSlot >= 0 ? UiText.tr("customrecipe.builder.selected_ingredient", selectedShapelessSlot + 1) : switch (selectedSlot) {
            case -2 -> UiText.tr("customrecipe.builder.click_slot");
            case -1 -> UiText.tr("customrecipe.builder.result_item");
            default -> UiText.tr("customrecipe.builder.selected_slot", selectedSlot + 1);
        };
        // Align this label with the search field's visible text, not its outer frame.
        addRenderableWidget(makeLabel(leftX() + 4, slotLabelY(), slotLabel, 0xCCCCCC));

        // Item search field
        itemField = addRenderableWidget(new EditBox(
                font, leftX() + 4, fieldY() + SEARCH_TEXT_Y_OFFSET,
                leftW() - 22, SEARCH_H, Component.literal(UiText.tr("customrecipe.builder.search_item"))));
        // The whole search-and-clear control already has one shared outline in render().
        // Do not render a second TextField border beside the × button.
        itemField.setBordered(false);
        itemField.setHint(Component.translatable("customrecipe.builder.search_item"));
        itemField.setMaxLength(100);
        itemField.setValue(itemFieldText);
        itemField.setResponder(s -> {
            itemFieldText = s;
            if (!suppressItemFieldChange) {
                restoreFocus = 1;
                onItemTyped(s);
            }
        });
        ScreenRenderables.add(this, ctx -> {
            int clearX = clearSearchX();
            boolean hovered = ctx.mouseX() >= clearX && ctx.mouseX() < clearX + 18
                    && ctx.mouseY() >= fieldY() && ctx.mouseY() < fieldY() + SEARCH_H;
            if (hovered) {
                ctx.fill(clearX, fieldY(), clearX + 18, fieldY() + 18, 0x443355BB);
            }
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.REJECT, clearX, fieldY(), 18, 18);
        });

        // Autocomplete suggestions (label widgets)
        for (int i = suggestionScroll; i < suggestionScroll + visibleSuggestions(); i++) {
            String id = itemMatches.get(i);
            int ry = suggestionRowsTop() + (i - suggestionScroll) * SUGG_H;
            MultiLineTextWidget suggestionLabel = makeLabel(leftX() + 22, ry + 4, alternativeDisplayName(id), 0xCCCCCC);
            suggestionLabel.setMaxWidth(leftW() - 30);
            addRenderableWidget(suggestionLabel);
        }

        // ── Right panel ──────────────────────────────────────────────────

        if (!shaped) {
            ScreenRenderables.add(this, ctx -> CustomRecipeSprites.draw(ctx,
                    CustomRecipeSprites.OUTPUT_ARROW,
                    resX() - 29, resY() + 5, 22, 15));
        }

        if (hasSelectedIngredient()) {
            int ingredientY = ingredientCountY();
            addRenderableWidget(makeRightLabel(ingredientCountLabelX(), ingredientY + 3,
                    Component.translatable("customrecipe.builder.ingredient_count").getString(), 0xCCCCCC));
            ingredientCountField = addRenderableWidget(new EditBox(font, ingredientCountFieldX(), ingredientY - 2,
                    34, 18, Component.translatable("customrecipe.builder.ingredient_count")));
            configureCountField(ingredientCountField, selectedIngredientCount(), selectedIngredientMaxCount(),
                    this::setSelectedIngredientCount);
            addRenderableWidget(Button.builder(
                    Component.translatable("customrecipe.builder.alternatives", selectedIngredientAlternatives().size()),
                    b -> minecraft.gui.setScreen(new IngredientAlternativesScreen(this, selectedIngredientItemId(),
                            selectedIngredientAlternatives()))
            ).bounds(leftX() + leftW() - 120, panelY() + 2, 116, 18).build());
        } else {
            ingredientCountField = null;
        }

        // Result count: type a stack size directly instead of clicking through 64 values.
        int countY = countY();
        addRenderableWidget(makeRightLabel(resultCountLabelX(), countY + 3,
                Component.translatable("customrecipe.builder.result_count").getString(), 0xCCCCCC));
        resultCountField = addRenderableWidget(new EditBox(font, resultCountFieldX(), countY - 2,
                34, 18, Component.translatable("customrecipe.builder.result_count")));
        // Permit a three-digit attempt so values above a stack are immediately
        // normalized to 64 instead of silently rejecting the latest key press.
        configureCountField(resultCountField, resultCount, 64, value -> resultCount = value);

        // Shaped / Shapeless toggle
        int modeX = rightX() + 8;
        int modeY = panelY() + 28;
        addRenderableWidget(Button.builder(Component.empty(),
                b -> { toggleShapeMode(); rebuildWidgets(); }
        ).bounds(modeX, modeY, 20, 20).build());
        ScreenRenderables.add(this, ctx -> CustomRecipeSprites.drawToggle(ctx,
                shaped ? CustomRecipeSprites.LOCKED_BUTTON : CustomRecipeSprites.UNLOCKED_BUTTON,
                modeX, modeY, 20, 20,
                ctx.mouseX() >= modeX && ctx.mouseX() < modeX + 20 && ctx.mouseY() >= modeY && ctx.mouseY() < modeY + 20));
        addRenderableWidget(makeRightLabel(modeX + 24, modeY + 6,
                shaped ? UiText.tr("customrecipe.recipe.shaped") : UiText.tr("customrecipe.recipe.shapeless"), shaped ? 0xFFD700 : 0x88FFFF));

        int knownX = modeX + 32 + font.width(UiText.tr("customrecipe.recipe.shapeless"));
        int knownY = modeY;
        addRenderableWidget(Button.builder(Component.empty(),
                b -> { knownByDefault = !knownByDefault; rebuildWidgets(); }
        ).bounds(knownX, knownY, 20, 20).build());
        ScreenRenderables.add(this, ctx -> CustomRecipeSprites.drawToggle(ctx,
                knownByDefault ? CustomRecipeSprites.KNOWN_BY_DEFAULT : CustomRecipeSprites.NOT_KNOWN_BY_DEFAULT,
                knownX, knownY, 20, 20,
                ctx.mouseX() >= knownX && ctx.mouseX() < knownX + 20 && ctx.mouseY() >= knownY && ctx.mouseY() < knownY + 20));
        addRenderableWidget(makeRightLabel(knownX + 24, knownY + 6,
                UiText.tr("customrecipe.recipe.known", UiText.tr(knownByDefault ? "customrecipe.recipe.on" : "customrecipe.recipe.off")),
                knownByDefault ? 0xFF55FF55 : 0xFFFF7777));

        if (!shaped) addShapelessListControls();

        if (parent.target().isWorld()) {
            addRenderableWidget(Button.builder(
                    Component.translatable("customrecipe.builder.also_library", Component.translatable(alsoSaveToLibrary ? "customrecipe.recipe.on" : "customrecipe.recipe.off")),
                    b -> { alsoSaveToLibrary = !alsoSaveToLibrary; rebuildWidgets(); }
            ).bounds(width / 2 - 110, height - 46, 220, 18).build());
        }

        // ── Bottom buttons ────────────────────────────────────────────────
        addRenderableWidget(Button.builder(Component.translatable("customrecipe.button.cancel"),
                b -> minecraft.gui.setScreen(returnTo)
        ).bounds(width / 2 - 102, height - 22, 98, 18).build());

        addRenderableWidget(Button.builder(Component.translatable(editingIndex >= 0
                        ? "customrecipe.builder.save" : "customrecipe.button.add_recipe"),
                b -> confirm()
        ).bounds(width / 2 + 4, height - 22, 98, 18).build());
        ScreenRenderables.add(this, ctx -> {
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.REJECT, width / 2 - 98, height - 22, 18, 18);
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.ACCEPT, width / 2 + 8, height - 22, 18, 18);
        });

        // Restore focus after clearAndInit
        if (restoreFocus == 1 && itemField != null) {
            setFocused(itemField);
            restoreFocus = 0;
        } else if (focusIngredientCount && ingredientCountField != null) {
            setFocused(ingredientCountField);
            ingredientCountField.setFocused(true);
            focusIngredientCount = false;
        }
    }

    private void configureCountField(EditBox field, int value, int maxValue,
                                     java.util.function.IntConsumer setter) {
        int[] current = {Math.max(1, Math.min(maxValue, value))};
        field.setMaxLength(3);
        field.addFormatter((text, cursor) -> FormattedCharSequence.forward(text.isEmpty() || text.matches("\\d{1,3}")
                ? text : "", Style.EMPTY));
        field.setValue(String.valueOf(current[0]));
        field.setResponder(text -> {
            if (text.isEmpty()) return;
            if (!text.matches("\\d{1,3}")) {
                field.setValue(String.valueOf(current[0]));
                return;
            }
            int normalized = Math.max(1, Math.min(maxValue, Integer.parseInt(text)));
            current[0] = normalized;
            setter.accept(normalized);
            if (!text.equals(String.valueOf(normalized))) field.setValue(String.valueOf(normalized));
        });
    }

    // ── autocomplete ──────────────────────────────────────────────────────

    private void onItemTyped(String q) {
        itemMatches = findItemMatches(q);
        suggestionScroll = 0;
        loadedSuggestionLimit = ITEM_BATCH_SIZE;
        rebuildWidgets();
    }

    /** Clears immediately on the first click, without selecting the old query. */
    private void clearItemSearch() {
        itemFieldText = "";
        itemMatches = findItemMatches("");
        suggestionScroll = 0;
        loadedSuggestionLimit = ITEM_BATCH_SIZE;
        restoreFocus = 0;
        suppressItemFieldChange = true;
        itemField.setValue("");
        suppressItemFieldChange = false;
        setFocused(null);
        rebuildWidgets();
    }

    private List<String> findItemMatches(String q) {
        String ql = q.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (CustomItemEntry custom : parent.customItems) {
            String reference = CustomItemLibrary.reference(custom.id);
            String searchable = custom.id + " " + custom.name + " " + custom.item_id;
            if (searchable.toLowerCase(Locale.ROOT).contains(ql)) matches.add(reference);
        }
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            if (entry.getValue() == Items.AIR) continue;
            String id = entry.getKey().identifier().toString();
            String path = entry.getKey().identifier().getPath();
            String displayName = ClientItemStacks.fromItem(entry.getValue()).getHoverName().getString().toLowerCase(Locale.ROOT);
            if (id.contains(ql) || path.contains(ql) || displayName.contains(ql)) {
                matches.add(id);
            }
        }
        matches.sort(String::compareTo);
        return matches;
    }

    private void selectItem(String itemId) {
        heldItemId = itemId;
        heldAlternatives = List.of();
        heldDistinct = false;
        itemFieldText = shortId(itemId);
        itemMatches   = new ArrayList<>();
        suggestionScroll = 0;
        restoreFocus = 0;
        setFocused(null);
        applyNewHeldItemToSelectedSlot();
        rebuildWidgets();
    }

    private void selectEmptyItem() {
        heldItemId = "";
        heldAlternatives = List.of();
        heldDistinct = false;
        itemFieldText = "";
        itemMatches = new ArrayList<>();
        suggestionScroll = 0;
        restoreFocus = 0;
        setFocused(null);
        applyNewHeldItemToSelectedSlot();
        rebuildWidgets();
    }

    /**
     * A search result may change the held item, but never silently replace the
     * item in the last slot used. Only an empty selected slot is filled here.
     */
    private void applyNewHeldItemToSelectedSlot() {
        if (selectedShapelessSlot >= 0) {
            if (selectedShapelessSlot < shapelessItems.size()
                    && shapelessItems.get(selectedShapelessSlot).isEmpty()) {
                applyHeldItemToSelectedSlot();
            } else {
                selectedShapelessSlot = -1;
            }
            return;
        }
        if (selectedSlot == -2) return;
        if (selectedSlotIsEmpty()) {
            applyHeldItemToSelectedSlot();
        } else {
            selectedSlot = -2;
        }
    }

    private boolean selectedSlotIsEmpty() {
        if (selectedShapelessSlot >= 0)
            return selectedShapelessSlot < shapelessItems.size() && shapelessItems.get(selectedShapelessSlot).isEmpty();
        if (selectedSlot == -1) return resultItemId.isEmpty();
        return selectedSlot >= 0 && selectedSlot < 9 && slotItems[selectedSlot].isEmpty();
    }

    private void applyHeldItemToSelectedSlot() {
        if (heldItemId == null) return;
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessItems.size()) {
            shapelessItems.set(selectedShapelessSlot, heldItemId);
            shapelessAlternatives.get(selectedShapelessSlot).clear();
            shapelessAlternatives.get(selectedShapelessSlot).addAll(heldAlternatives);
            shapelessDistinct.set(selectedShapelessSlot, heldDistinct && !heldAlternatives.isEmpty());
            shapelessCounts.set(selectedShapelessSlot, 1);
            // Shapeless rows are one-shot targets: after placing an item, the
            // row returns to its normal, non-selected state.
            selectedShapelessSlot = -1;
        } else if (selectedSlot == -1) {
            resultItemId = heldItemId;
        } else if (selectedSlot >= 0 && selectedSlot < 9) {
            slotItems[selectedSlot] = heldItemId;
            slotAlternatives.get(selectedSlot).clear();
            slotAlternatives.get(selectedSlot).addAll(heldAlternatives);
            slotDistinct[selectedSlot] = heldDistinct && !heldAlternatives.isEmpty();
            slotCounts[selectedSlot] = 1;
        }
    }

    private boolean hasSelectedIngredient() {
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessItems.size()) {
            return !shapelessItems.get(selectedShapelessSlot).isEmpty();
        }
        return selectedSlot >= 0 && selectedSlot < slotItems.length && !slotItems[selectedSlot].isEmpty();
    }

    private int selectedIngredientCount() {
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessCounts.size()) {
            return shapelessCounts.get(selectedShapelessSlot);
        }
        return selectedSlot >= 0 && selectedSlot < slotCounts.length ? slotCounts[selectedSlot] : 1;
    }

    private void setSelectedIngredientCount(int value) {
        int normalized = clampIngredientCount(selectedIngredientItemId(), selectedIngredientAlternatives(), value);
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessCounts.size()) {
            shapelessCounts.set(selectedShapelessSlot, normalized);
        } else if (selectedSlot >= 0 && selectedSlot < slotCounts.length) {
            slotCounts[selectedSlot] = normalized;
        }
    }

    private String selectedIngredientItemId() {
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessItems.size()) {
            return shapelessItems.get(selectedShapelessSlot);
        }
        return selectedSlot >= 0 && selectedSlot < slotItems.length ? slotItems[selectedSlot] : "";
    }

    private int selectedIngredientMaxCount() {
        return maxIngredientCount(selectedIngredientItemId(), selectedIngredientAlternatives());
    }

    private List<String> selectedIngredientAlternatives() {
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessAlternatives.size()) {
            return shapelessAlternatives.get(selectedShapelessSlot);
        }
        if (selectedSlot >= 0 && selectedSlot < slotAlternatives.size()) return slotAlternatives.get(selectedSlot);
        return new ArrayList<>();
    }

    boolean selectedIngredientRequiresDistinct() {
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessDistinct.size()) {
            return Boolean.TRUE.equals(shapelessDistinct.get(selectedShapelessSlot));
        }
        return selectedSlot >= 0 && selectedSlot < slotDistinct.length && slotDistinct[selectedSlot];
    }

    void setSelectedIngredientRequiresDistinct(boolean value) {
        boolean normalized = value && !selectedIngredientAlternatives().isEmpty();
        if (selectedShapelessSlot >= 0 && selectedShapelessSlot < shapelessDistinct.size()) {
            shapelessDistinct.set(selectedShapelessSlot, normalized);
        } else if (selectedSlot >= 0 && selectedSlot < slotDistinct.length) {
            slotDistinct[selectedSlot] = normalized;
        }
    }

    void alternativesChanged() {
        setSelectedIngredientRequiresDistinct(selectedIngredientRequiresDistinct());
        setSelectedIngredientCount(selectedIngredientCount());
    }

    private boolean heldItemDiffersFrom(String itemId) {
        return heldItemId != null && !Objects.equals(heldItemId, itemId);
    }

    private void editIngredientCount(int slot, boolean shapeless) {
        heldItemId = null;
        heldAlternatives = List.of();
        heldDistinct = false;
        selectedSlot = shapeless ? -2 : slot;
        selectedShapelessSlot = shapeless ? slot : -1;
        restoreFocus = 0;
        focusIngredientCount = true;
        rebuildWidgets();
    }

    private void selectSlot(int slot) {
        // The erase cursor clears the clicked slot, then returns to neutral.
        // Keeping it selected made the next picked item unexpectedly replace it.
        if (heldItemId != null && heldItemId.isEmpty()) {
            if (slot == -1) {
                resultItemId = "";
            } else if (slot >= 0 && slot < 9) {
                slotItems[slot] = "";
                slotAlternatives.get(slot).clear();
                slotDistinct[slot] = false;
                slotCounts[slot] = 1;
            }
            selectedSlot = -2;
            restoreFocus = 0;
            rebuildWidgets();
            return;
        }
        selectedSlot = slot;
        selectedShapelessSlot = -1;
        applyHeldItemToSelectedSlot();
        restoreFocus = 1;
        rebuildWidgets();
    }

    /** Palette groups preserve alternative sets instead of flattening every item into the strip. */
    private List<PaletteGroup> paletteGroups() {
        Map<String, LinkedHashSet<String>> grouped = new LinkedHashMap<>();
        Set<String> distinctGroups = new LinkedHashSet<>();
        addPaletteGroup(grouped, distinctGroups, resultItemId, List.of(), false);
        for (int i = 0; i < slotItems.length; i++) {
            addPaletteGroup(grouped, distinctGroups, slotItems[i], slotAlternatives.get(i), slotDistinct[i]);
        }
        for (int i = 0; i < shapelessItems.size(); i++) {
            addPaletteGroup(grouped, distinctGroups, shapelessItems.get(i),
                    i < shapelessAlternatives.size() ? shapelessAlternatives.get(i) : List.of(),
                    i < shapelessDistinct.size() && Boolean.TRUE.equals(shapelessDistinct.get(i)));
        }
        List<PaletteGroup> groups = new ArrayList<>();
        grouped.forEach((primary, alternatives) -> groups.add(new PaletteGroup(primary,
                new ArrayList<>(alternatives), distinctGroups.contains(primary))));
        return groups;
    }

    private void addPaletteGroup(Map<String, LinkedHashSet<String>> groups, Set<String> distinctGroups,
                                 String primary, List<String> alternatives, boolean distinct) {
        if (primary == null || primary.isBlank()) return;
        LinkedHashSet<String> values = groups.computeIfAbsent(primary, ignored -> new LinkedHashSet<>());
        if (alternatives != null) alternatives.stream()
                .filter(value -> value != null && !value.isBlank() && !value.equals(primary))
                .forEach(values::add);
        if (distinct) distinctGroups.add(primary);
    }

    private List<PaletteEntry> paletteEntries() {
        List<PaletteEntry> entries = new ArrayList<>();
        for (PaletteGroup group : paletteGroups()) {
            boolean expanded = !group.alternatives().isEmpty() && expandedPaletteGroups.contains(group.primary());
            entries.add(new PaletteEntry(group.primary(), group.primary(), group.alternatives().size(),
                    group.distinct(), true, expanded));
            if (expanded) {
                for (String alternative : group.alternatives()) {
                    entries.add(new PaletteEntry(alternative, group.primary(), 0, false, false, true));
                }
            }
        }
        return entries;
    }

    private PaletteEntry paletteEntryAtSlot(int slot) {
        if (slot <= 0) return null;
        List<PaletteEntry> entries = paletteEntries();
        int index = slot - 1;
        return index < entries.size() ? entries.get(index) : null;
    }

    private int paletteSlotAt(double mouseX, double mouseY) {
        if (mouseX < paletteX() + 8 || mouseX >= paletteX() + paletteW()
                || mouseY < paletteY() + 6 || mouseY >= paletteY() + paletteH()) return -1;
        int column = (int) (mouseX - paletteX() - 8) / 24;
        int row = (int) (mouseY - paletteY() - 6) / 24;
        if (column < 0 || column >= paletteColumns() || row < 0 || row >= visiblePaletteRows()) return -1;
        int cellX = paletteX() + 8 + column * 24;
        int cellY = paletteY() + 6 + row * 24;
        if (mouseX >= cellX + 20 || mouseY >= cellY + 20) return -1;
        int slot = paletteScroll * paletteColumns() + row * paletteColumns() + column;
        return slot < paletteEntries().size() + 1 ? slot : -1;
    }

    private void activatePaletteEntry(PaletteEntry entry) {
        if (entry.primary() && entry.alternativeCount() > 0) {
            selectPaletteGroup(entry.groupId());
            return;
        }
        selectUsedItem(entry.itemId());
    }

    private void selectPaletteGroup(String primary) {
        for (PaletteGroup group : paletteGroups()) {
            if (!Objects.equals(group.primary(), primary)) continue;
            heldItemId = group.primary();
            heldAlternatives = List.copyOf(group.alternatives());
            heldDistinct = group.distinct();
            itemFieldText = shortId(group.primary());
            itemMatches = new ArrayList<>();
            suggestionScroll = 0;
            restoreFocus = 0;
            setFocused(null);
            applyNewHeldItemToSelectedSlot();
            rebuildWidgets();
            return;
        }
    }

    private void togglePaletteGroup(String primary) {
        if (primary == null || primary.isBlank()) return;
        if (!expandedPaletteGroups.add(primary)) expandedPaletteGroups.remove(primary);
        paletteScroll = Math.min(paletteScroll, maxPaletteScroll());
        rebuildWidgets();
    }

    private void selectUsedItem(String itemId) {
        selectItem(itemId);
    }

    private void selectShapelessSlot(int slot) {
        if (heldItemId != null && heldItemId.isEmpty()) {
            shapelessItems.set(slot, "");
            shapelessAlternatives.get(slot).clear();
            shapelessDistinct.set(slot, false);
            shapelessCounts.set(slot, 1);
            selectedShapelessSlot = -1;
            selectedSlot = -2;
            rebuildWidgets();
            return;
        }
        selectedSlot = -2;
        selectedShapelessSlot = slot;
        applyHeldItemToSelectedSlot();
        restoreFocus = 1;
        rebuildWidgets();
    }

    private void addShapelessSlot() {
        if (shapelessItems.size() < MAX_SHAPELESS_INGREDIENTS) {
            shapelessItems.add("");
            shapelessAlternatives.add(new ArrayList<>());
            shapelessCounts.add(1);
            shapelessDistinct.add(false);
        }
        selectedShapelessSlot = -1;
        rebuildWidgets();
    }

    private void removeShapelessSlot(int slot) {
        if (shapelessItems.size() > 1) {
            shapelessItems.remove(slot);
            shapelessAlternatives.remove(slot);
            shapelessCounts.remove(slot);
            shapelessDistinct.remove(slot);
        } else {
            shapelessItems.set(0, "");
            shapelessAlternatives.get(0).clear();
            shapelessCounts.set(0, 1);
            shapelessDistinct.set(0, false);
        }
        selectedShapelessSlot = -1;
        rebuildWidgets();
    }

    private void clearFirstShapelessSlot() {
        shapelessItems.set(0, "");
        shapelessAlternatives.get(0).clear();
        shapelessCounts.set(0, 1);
        shapelessDistinct.set(0, false);
        selectedShapelessSlot = -1;
        rebuildWidgets();
    }

    private List<ShapelessRow> shapelessRows() {
        List<ShapelessRow> rows = new ArrayList<>();
        for (int i = 0; i < shapelessItems.size(); i++) {
            String itemId = shapelessItems.get(i);
            rows.add(new ShapelessRow(itemId == null ? "" : itemId, i,
                    i < shapelessCounts.size() ? shapelessCounts.get(i) : 1,
                    i < shapelessAlternatives.size() ? shapelessAlternatives.get(i).size() : 0));
        }
        return rows;
    }

    private record ShapelessRow(String itemId, int slotIndex, int count, int alternativeCount) {}
    private record PaletteGroup(String primary, List<String> alternatives, boolean distinct) {
        private PaletteGroup {
            alternatives = alternatives == null ? List.of() : List.copyOf(alternatives);
        }
    }
    private record PaletteEntry(String itemId, String groupId, int alternativeCount, boolean distinct,
                                boolean primary, boolean expanded) {}
    private record IngredientKey(String itemId, List<String> alternatives, int count, boolean distinct) {
        private IngredientKey {
            alternatives = alternatives == null ? List.of() : List.copyOf(alternatives);
        }
    }

    private void toggleShapeMode() {
        if (shaped) {
            shapelessItems.clear();
            shapelessCounts.clear();
            shapelessAlternatives.clear();
            shapelessDistinct.clear();
            for (int i = 0; i < slotItems.length; i++) {
                String itemId = slotItems[i];
                if (itemId != null && !itemId.isBlank()) {
                    shapelessItems.add(itemId);
                    shapelessCounts.add(slotCounts[i]);
                    shapelessAlternatives.add(new ArrayList<>(slotAlternatives.get(i)));
                    shapelessDistinct.add(slotDistinct[i]);
                }
            }
            if (shapelessItems.isEmpty()) {
                shapelessItems.add("");
                shapelessCounts.add(1);
                shapelessAlternatives.add(new ArrayList<>());
                shapelessDistinct.add(false);
            }
        } else {
            Arrays.fill(slotItems, "");
            Arrays.fill(slotCounts, 1);
            Arrays.fill(slotDistinct, false);
            slotAlternatives.forEach(List::clear);
            for (int i = 0; i < shapelessItems.size() && i < slotItems.length; i++) {
                slotItems[i] = shapelessItems.get(i);
                slotCounts[i] = shapelessCounts.get(i);
                slotAlternatives.set(i, new ArrayList<>(shapelessAlternatives.get(i)));
                slotDistinct[i] = i < shapelessDistinct.size() && Boolean.TRUE.equals(shapelessDistinct.get(i));
            }
        }
        shaped = !shaped;
        selectedSlot = -2;
        selectedShapelessSlot = -1;
        shapelessScroll = 0;
        heldItemId = null;
        heldAlternatives = List.of();
        heldDistinct = false;
    }

    private void addShapelessListControls() {
        int x = shapelessListX();
        int removeX = x + shapelessListW() - 22;
        List<ShapelessRow> rows = shapelessRows();
        for (int i = shapelessScroll; i < Math.min(rows.size(), shapelessScroll + VISIBLE_SHAPELESS_ROWS); i++) {
            final int rowIndex = i;
            ShapelessRow row = rows.get(i);
            int y = shapelessListY() + (i - shapelessScroll) * SHAPELESS_ROW_H;
            boolean canRemove = i > 0 || (!row.itemId().isEmpty() && rows.size() == 1);
            if (canRemove) {
                addRenderableWidget(Button.builder(Component.empty(), b -> {
                    if (rowIndex == 0 && rows.size() == 1) clearFirstShapelessSlot();
                    else removeShapelessSlot(row.slotIndex());
                }).bounds(removeX, y + 4, 18, 18).build());
                ScreenRenderables.add(this, ctx -> CustomRecipeSprites.draw(ctx,
                        CustomRecipeSprites.REJECT, removeX, y + 4, 18, 18));
            }
        }
        if (shapelessItems.size() < MAX_SHAPELESS_INGREDIENTS) {
            int addY = shapelessListY() + visibleShapelessRows() * SHAPELESS_ROW_H + 4;
            addRenderableWidget(Button.builder(Component.literal("+"), b -> addShapelessSlot())
                    .bounds(x + 4, addY, 18, 18).build());
        }
    }

    // ── rendering ─────────────────────────────────────────────────────────

    private void renderFills(GuiGraphicsExtractor ctx, int mx, int my) {
        // Keep the list border flush with the panel border; the old extra six
        // pixels left an empty strip below the final visible item.
        int suggestionsH = itemMatches.isEmpty() ? 0 : suggestionRowsH() + 2;
        int leftPanelH = Math.max(70, suggY() + suggestionsH - panelY());
        drawPanel(ctx, leftX(), panelY(), leftW(), leftPanelH, 0xAA141A24, 0xFF40506A);
        drawPanel(ctx, rightX(), panelY(), rightW(), workspaceH(), 0xAA141A24, 0xFF5B5A45);

        int gx = gridX(), gy = gridY();

        // 3×3 grid slots
        if (shaped) {
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.CRAFTING_TABLE,
                    craftingTableX(), craftingTableY(), 176, 86);
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    int slot = r * 3 + c;
                    int sx = gx + c * SLOT, sy = gy + r * SLOT;
                        if (selectedSlot == slot || (mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT))
                            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.SLOT_SELECTED, sx, sy, SLOT, SLOT);
                    String itemId = slotItems[slot];
                    if (itemId != null && !itemId.isEmpty()) {
                        ItemStack stack = stackFor(itemId);
                        if (!stack.isEmpty()) ctx.item(stack, sx + 1, sy + 1);
                        if (!stack.isEmpty()) {
                            ctx.itemDecorations(font, stack, sx + 1, sy + 1,
                                    slotAlternatives.get(slot).isEmpty()
                                            ? String.valueOf(slotCounts[slot])
                                            : "+" + slotAlternatives.get(slot).size());
                        }
                    }
                }
            }
        } else {
            renderShapelessIngredientList(ctx, mx, my);
        }

        // Result slot
        int rx = resX(), ry = resY();
        boolean outputSelected = selectedSlot == -1
                || (mx >= rx && mx < rx + OUTPUT_SLOT && my >= ry && my < ry + OUTPUT_SLOT);
        if (!shaped || outputSelected) {
            CustomRecipeSprites.draw(ctx,
                    outputSelected ? CustomRecipeSprites.OUTPUT_SELECTED : CustomRecipeSprites.OUTPUT,
                    rx, ry, OUTPUT_SLOT, OUTPUT_SLOT);
        }
        if (!resultItemId.isEmpty()) {
            ItemStack stack = stackFor(resultItemId);
            if (!stack.isEmpty()) ctx.item(stack, rx + 5, ry + 5);
            String amount = String.valueOf(resultCount);
            ctx.text(font, amount, rx + 20 - font.width(amount), ry + 13,
                    0xFFFFFFFF, true);
        }

        // Suggestion list background + icons
        if (!itemMatches.isEmpty()) {
            // One bottom padding pixel keeps the final 16×16 item icon above the border.
            int sy = suggY(), sh = suggestionRowsH() + 2;
            ctx.fill(leftX(), sy, leftX() + leftW(), sy + sh, 0xFF1A1C28);
            drawBox(ctx, leftX(), sy, leftW(), sh, 0xFF4A5578);
            for (int i = suggestionScroll; i < suggestionScroll + visibleSuggestions(); i++) {
                int ry2 = suggestionRowsTop() + (i - suggestionScroll) * SUGG_H;
                if (!isOverSuggestionScrollbar(mx, my)
                        && mx >= leftX() && mx < leftX() + leftW() && my >= ry2 && my < ry2 + SUGG_H)
                    ctx.fill(leftX() + 1, ry2, leftX() + leftW() - 1, ry2 + SUGG_H, 0x553355BB);
                ItemStack stack = stackFor(itemMatches.get(i));
                if (!stack.isEmpty()) ctx.item(stack, leftX() + 2, ry2);
            }
            if (itemMatches.size() > visibleSuggestions()) {
                int scrollbarX = suggestionScrollbarX();
                ctx.fill(scrollbarX, suggestionRowsTop(), leftX() + leftW() - 1,
                        suggestionRowsTop() + suggestionRowsH(), SCROLLBAR_TRACK_COLOR);
                int thumbH = 15;
                int maxScroll = Math.max(1, itemMatches.size() - visibleSuggestions());
                int thumbY = suggestionRowsTop() + (suggestionRowsH() - thumbH) * suggestionScroll / maxScroll;
                CustomRecipeSprites.draw(ctx,
                        draggingSuggestionScrollbar ? CustomRecipeSprites.SCROLLER_ACTIVE : CustomRecipeSprites.SCROLLER_IDLE,
                        scrollbarX, thumbY, 12, 15);
            }
        }

        int paletteY = paletteY();
        int paletteH = paletteH();
        int paletteX = paletteX();
        int paletteW = paletteW();
        ctx.fill(paletteX + 1, paletteY + 1, paletteX + paletteW - 1, paletteY + paletteH - 1, 0xEE25313A);
        drawBox(ctx, paletteX, paletteY, paletteW, paletteH, 0xFF3E6B84);
        // Reusable items only: alternative sets stay folded under their primary item.
        List<PaletteEntry> entries = paletteEntries();
        int columns = paletteColumns();
        int firstSlot = paletteScroll * columns;
        int lastSlot = Math.min(entries.size() + 1, firstSlot + visiblePaletteRows() * columns);
        for (int slot = firstSlot; slot < lastSlot; slot++) {
            int visibleIndex = slot - firstSlot;
            int x = paletteX + 8 + (visibleIndex % columns) * 24;
            int y = paletteY + 6 + (visibleIndex / columns) * 24;
            boolean hovered = mx >= x && mx < x + 20 && my >= y && my < y + 20;
            boolean empty = slot == 0;
            PaletteEntry entry = paletteEntryAtSlot(slot);
            ctx.fill(x + 1, y + 1, x + 19, y + 19,
                    hovered ? 0xFF315D7D : empty ? 0xFF242A30 : 0xFF303030);
            int border = entry != null && !entry.primary() ? 0xFF6B8E9E : 0xFF5C6D78;
            drawBox(ctx, x, y, 20, 20, hovered ? 0xFF78C8FF : empty ? 0xFF9A6670 : border);
            if (empty) {
                CustomRecipeSprites.draw(ctx, CustomRecipeSprites.REJECT, x + 1, y + 1, 18, 18);
            } else if (entry != null) {
                ItemStack stack = stackFor(entry.itemId());
                if (!stack.isEmpty()) {
                    ctx.item(stack, x + 2, y + 2);
                    if (entry.primary() && entry.alternativeCount() > 0) {
                        ctx.itemDecorations(font, stack, x + 2, y + 2,
                                entry.expanded() ? "−" : "+" + entry.alternativeCount());
                    }
                }
            }
        }
        if (hasPaletteScrollbar()) {
            int trackX = paletteScrollbarX();
            int trackY = paletteScrollbarY();
            int trackH = paletteScrollbarH();
            int thumbH = 15;
            int thumbY = trackY + (trackH - thumbH) * paletteScroll / maxPaletteScroll();
            ctx.fill(trackX, trackY, trackX + 12, trackY + trackH, SCROLLBAR_TRACK_COLOR);
            CustomRecipeSprites.draw(ctx,
                    draggingPaletteScrollbar ? CustomRecipeSprites.SCROLLER_ACTIVE : CustomRecipeSprites.SCROLLER_IDLE,
                    trackX, thumbY, 12, 15);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        int mouseX = ctx.mouseX();
        int mouseY = ctx.mouseY();
        float delta = ctx.partialTicks();
        ctx.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        super.extractRenderState(ctx);
        if (itemField != null)
            drawBox(ctx, leftX(), fieldY(), leftW(), SEARCH_H,
                    itemField.isFocused() ? 0xFF5577DD : 0xFF404050);

        // Show the held item under the cursor while positioning it in the recipe preview.
        if (heldItemId != null
                && mouseX >= rightX() && mouseX < rightX() + rightW()
                && mouseY >= panelY() && mouseY < panelY() + workspaceH()) {
            int ghostX = mouseX - 8;
            int ghostY = mouseY - 8;
            // A dedicated stratum keeps the carried item/erase icon above slot items and their decorations.
            ctx.nextStratum();
            if (heldItemId.isEmpty()) {
                CustomRecipeSprites.draw(ctx, CustomRecipeSprites.REJECT, ghostX - 1, ghostY - 1, 18, 18);
            } else {
                ItemStack heldItem = stackFor(heldItemId);
                if (!heldItem.isEmpty()) {
                    ctx.item(heldItem, ghostX, ghostY);
                    // The 1.21.11 GUI item pipeline has no alpha overload. Its
                    // translucent veil keeps the cursor item at 80% visual weight.
                    ctx.fill(ghostX, ghostY, ghostX + 16, ghostY + 16, 0x33000000);
                    if (!heldAlternatives.isEmpty()) {
                        ctx.itemDecorations(font, heldItem, ghostX, ghostY,
                                "+" + heldAlternatives.size());
                    }
                }
            }
        }

        // Tooltip de l'ID complet au survol d'une suggestion
        if (!itemMatches.isEmpty()) {
            int sy = suggestionRowsTop();
            for (int i = suggestionScroll; i < suggestionScroll + visibleSuggestions(); i++) {
                int ry = sy + (i - suggestionScroll) * SUGG_H;
                if (!isOverSuggestionScrollbar(mouseX, mouseY)
                        && mouseX >= leftX() && mouseX < leftX() + leftW()
                        && mouseY >= ry && mouseY < ry + SUGG_H) {
                    ctx.setTooltipForNextFrame(font, List.of(Component.literal(itemMatches.get(i)).getVisualOrderText()),
                            mouseX, mouseY);
                    break;
                }
            }
        }

        int paletteY = paletteY();
        int paletteX = paletteX();
        int columns = paletteColumns();
        int firstSlot = paletteScroll * columns;
        int lastSlot = Math.min(paletteEntries().size() + 1, firstSlot + visiblePaletteRows() * columns);
        for (int slot = firstSlot; slot < lastSlot; slot++) {
            int visibleIndex = slot - firstSlot;
            int x = paletteX + 8 + (visibleIndex % columns) * 24;
            int y = paletteY + 6 + (visibleIndex / columns) * 24;
            if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
                PaletteEntry entry = paletteEntryAtSlot(slot);
                List<FormattedCharSequence> tooltip = new ArrayList<>();
                if (slot == 0) {
                    tooltip.add(Component.translatable("customrecipe.builder.empty_remove").getVisualOrderText());
                } else if (entry != null) {
                    tooltip.add(Component.literal(entry.itemId()).getVisualOrderText());
                    if (entry.primary() && entry.alternativeCount() > 0) {
                        tooltip.add(Component.translatable("customrecipe.builder.group_use",
                                entry.alternativeCount()).getVisualOrderText());
                        tooltip.add(Component.translatable(entry.expanded()
                                        ? "customrecipe.builder.group_collapse" : "customrecipe.builder.group_expand",
                                entry.alternativeCount())
                                .getVisualOrderText());
                        if (entry.distinct()) tooltip.add(Component.translatable(
                                "customrecipe.builder.group_distinct").getVisualOrderText());
                    } else if (!entry.primary()) {
                        tooltip.add(Component.translatable("customrecipe.builder.group_alternative").getVisualOrderText());
                    }
                }
                ctx.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
                break;
            }
        }

    }

    // ── mouse events ──────────────────────────────────────────────────────

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean focused) {
        double mx = click.x(), my = click.y();
        // Keep Cancel/Save clickable even if the reusable-item palette reaches
        // the bottom action bar at a large GUI scale.
        if (click.button() == LEFT_MOUSE_BUTTON && mx >= width / 2.0 - 110 && mx < width / 2.0 + 110
                && my >= height - 48) {
            return super.mouseClicked(click, focused);
        }
        // A group itself is selected with left click. Right click is reserved
        // for unfolding/folding its individual alternatives.
        if (click.button() == RIGHT_MOUSE_BUTTON) {
            int paletteSlot = paletteSlotAt(mx, my);
            PaletteEntry entry = paletteEntryAtSlot(paletteSlot);
            if (entry != null && entry.primary() && entry.alternativeCount() > 0) {
                togglePaletteGroup(entry.groupId());
                return true;
            }
        }
        // Right-clicking the preview area cancels the item currently carried
        // by the cursor; it never edits a recipe slot.
        if (click.button() == RIGHT_MOUSE_BUTTON
                && mx >= rightX() && mx < rightX() + rightW()
                && my >= panelY() && my < panelY() + workspaceH()) {
            heldItemId = null;
        heldAlternatives = List.of();
        heldDistinct = false;
            selectedSlot = -2;
            selectedShapelessSlot = -1;
            rebuildWidgets();
            return true;
        }
        // Let vanilla widgets deal with every non-left click. In particular,
        // this keeps the custom hit areas from swallowing a click intended for
        // a control in the recipe panel.
        if (click.button() != LEFT_MOUSE_BUTTON) {
            return super.mouseClicked(click, focused);
        }

        int gx = gridX(), gy = gridY();

        // Click on a grid slot (shaped recipes only).
        if (shaped) {
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    int slot = r * 3 + c;
                    int sx = gx + c * SLOT, sy = gy + r * SLOT;
                    if (mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT) {
                        if (!slotItems[slot].isEmpty() && !heldItemDiffersFrom(slotItems[slot])) {
                            String amount = String.valueOf(slotCounts[slot]);
                            int amountX = sx + SLOT - font.width(amount) - 2;
                            if (mx >= amountX && my >= sy + SLOT - 9) {
                                editIngredientCount(slot, false);
                                return true;
                            }
                            if (heldItemId == null && selectedSlot == slot
                                    && !slotAlternatives.get(slot).isEmpty()) {
                                togglePaletteGroup(slotItems[slot]);
                                return true;
                            }
                        }
                        selectSlot(slot);
                        return true;
                    }
                }
            }
        }

        if (!shaped) {
            int listX = shapelessListX();
            List<ShapelessRow> rows = shapelessRows();
            if (isOverShapelessScrollbar(mx, my)) {
                draggingShapelessScrollbar = true;
                updateShapelessScrollbar(my);
                return true;
            }
            for (int i = shapelessScroll; i < Math.min(rows.size(), shapelessScroll + VISIBLE_SHAPELESS_ROWS); i++) {
                int slotY = shapelessListY() + (i - shapelessScroll) * SHAPELESS_ROW_H;
                ShapelessRow row = rows.get(i);
                if (!row.itemId().isEmpty()
                        && mx >= listX + shapelessListW() - 62 && mx < listX + shapelessListW() - 22
                        && my >= slotY + 4 && my < slotY + 22) {
                    if (heldItemDiffersFrom(row.itemId())) selectShapelessSlot(row.slotIndex());
                    else editIngredientCount(row.slotIndex(), true);
                    return true;
                }
                if (mx >= listX + 4 && mx < listX + 4 + SLOT
                        && my >= slotY + 4 && my < slotY + 4 + SLOT) {
                    if (heldItemId == null && selectedShapelessSlot == row.slotIndex()
                            && row.alternativeCount() > 0) {
                        togglePaletteGroup(row.itemId());
                        return true;
                    }
                    selectShapelessSlot(row.slotIndex());
                    return true;
                }
            }
        }

        // Click on result slot
        int rx = resX(), ry = resY();
        if (mx >= rx && mx < rx + OUTPUT_SLOT && my >= ry && my < ry + OUTPUT_SLOT) {
            selectSlot(-1);
            return true;
        }

        // Click on text field — laisser super.mouseClicked gérer
        // pour que la sélection par drag fonctionne nativement
        if (mx >= clearSearchX() && mx < clearSearchX() + 18
                && my >= fieldY() && my < fieldY() + SEARCH_H) {
            clearItemSearch();
            return true;
        }
        if (itemField != null
                && mx >= leftX() && mx < leftX() + leftW() - 18
                && my >= fieldY() && my < fieldY() + SEARCH_H) {
            // The first click after choosing an item rebuilds suggestions. Keep
            // focus through that rebuild so it also selects the field immediately.
            setFocused(itemField);
            if (itemMatches.isEmpty()) {
                restoreFocus = 1;
                onItemTyped(itemFieldText);
                return true;
            }
            // Dispatch directly: Screen's child traversal could miss this first
            // click after the search field was rebuilt.
            itemField.onClick(click, focused);
            return true;
        }

        // Click on a suggestion
        if (!itemMatches.isEmpty()) {
            int sy = suggestionRowsTop(), sw = leftW();
            if (isOverSuggestionScrollbar(mx, my)) {
                draggingSuggestionScrollbar = true;
                updateSuggestionScrollbar(my);
                return true;
            }
            if (mx >= leftX() && mx < leftX() + sw
                    && my >= sy && my < sy + suggestionRowsH()) {
                int idx = suggestionScroll + (int)(my - sy) / SUGG_H;
                if (idx >= 0 && idx < loadedSuggestions()) {
                    selectItem(itemMatches.get(idx));
                    return true;
                }
            }
        }

        {
            int paletteY = paletteY();
            int paletteX = paletteX();
            if (isOverPaletteScrollbar(mx, my)) {
                draggingPaletteScrollbar = true;
                updatePaletteScrollbar(my);
                return true;
            }
            int columns = paletteColumns();
            int firstSlot = paletteScroll * columns;
            int lastSlot = Math.min(paletteEntries().size() + 1,
                    firstSlot + visiblePaletteRows() * columns);
            for (int slot = firstSlot; slot < lastSlot; slot++) {
                int visibleIndex = slot - firstSlot;
                int x = paletteX + 8 + (visibleIndex % columns) * 24;
                int y = paletteY + 6 + (visibleIndex / columns) * 24;
                if (mx >= x && mx < x + 20 && my >= y && my < y + 20) {
                    if (slot == 0) selectEmptyItem();
                    else {
                        PaletteEntry entry = paletteEntryAtSlot(slot);
                        if (entry != null) activatePaletteEntry(entry);
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(click, focused);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontalAmount, double verticalAmount) {
        int countDelta = (int) Math.signum(verticalAmount);
        if (countDelta != 0 && ingredientCountField != null && ingredientCountField.isMouseOver(mx, my)) {
            int next = Math.max(1, Math.min(selectedIngredientMaxCount(), selectedIngredientCount() + countDelta));
            setSelectedIngredientCount(next);
            ingredientCountField.setValue(String.valueOf(next));
            return true;
        }
        if (countDelta != 0 && resultCountField != null && resultCountField.isMouseOver(mx, my)) {
            resultCount = Math.max(1, Math.min(64, resultCount + countDelta));
            resultCountField.setValue(String.valueOf(resultCount));
            return true;
        }
        if (!shaped && hasShapelessScrollbar()
                && mx >= shapelessScrollbarX() && mx < shapelessListX() + shapelessListW()
                && my >= shapelessListY() && my < shapelessListY() + visibleShapelessRows() * SHAPELESS_ROW_H) {
            int direction = -(int) Math.signum(verticalAmount);
            int next = Math.max(0, Math.min(maxShapelessScroll(), shapelessScroll + direction));
            if (next != shapelessScroll) {
                shapelessScroll = next;
                rebuildWidgets();
            }
            return true;
        }
        if (mx >= paletteX() && mx < paletteX() + paletteW()
                && my >= paletteY() && my < paletteY() + paletteH()) {
            int direction = -(int) Math.signum(verticalAmount);
            int next = Math.max(0, Math.min(maxPaletteScroll(), paletteScroll + direction));
            if (next != paletteScroll) paletteScroll = next;
            return true;
        }
        int sy = suggestionRowsTop();
        if (itemMatches.size() > visibleSuggestions()
                && mx >= leftX() && mx < leftX() + leftW()
                && my >= sy && my < sy + suggestionRowsH()) {
            int direction = -(int) Math.signum(verticalAmount);
            if (direction > 0 && suggestionScroll + visibleSuggestions() >= loadedSuggestions()
                    && loadedSuggestions() < itemMatches.size()) {
                loadedSuggestionLimit += ITEM_BATCH_SIZE;
            }
            int maxScroll = loadedSuggestions() - visibleSuggestions();
            int next = Math.max(0, Math.min(maxScroll, suggestionScroll + direction));
            if (next != suggestionScroll) {
                suggestionScroll = next;
                restoreFocus = 1;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseScrolled(mx, my, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        double my = click.y();
        if (draggingShapelessScrollbar) {
            updateShapelessScrollbar(my);
            return true;
        }
        if (draggingSuggestionScrollbar) {
            updateSuggestionScrollbar(my);
            return true;
        }
        if (draggingPaletteScrollbar) {
            updatePaletteScrollbar(my);
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        draggingShapelessScrollbar = false;
        draggingSuggestionScrollbar = false;
        draggingPaletteScrollbar = false;
        return super.mouseReleased(click);
    }

    private void updateShapelessScrollbar(double mouseY) {
        int maxScroll = maxShapelessScroll();
        if (maxScroll <= 0) return;
        double progress = Math.max(0.0, Math.min(1.0,
                (mouseY - shapelessScrollbarY()) / Math.max(1, shapelessScrollbarH() - 1)));
        int next = (int) Math.round(progress * maxScroll);
        if (next != shapelessScroll) {
            shapelessScroll = next;
            rebuildWidgets();
        }
    }

    private void updateSuggestionScrollbar(double mouseY) {
        int visible = visibleSuggestions();
        int maxScroll = itemMatches.size() - visible;
        if (maxScroll <= 0) return;
        int sy = suggestionRowsTop();
        int sh = visible * SUGG_H;
        double progress = Math.max(0.0, Math.min(1.0, (mouseY - sy) / Math.max(1, sh - 1)));
        int next = (int) Math.round(progress * maxScroll);
        int required = next + visible;
        if (required > loadedSuggestions()) {
            loadedSuggestionLimit = Math.min(itemMatches.size(),
                    ((required + ITEM_BATCH_SIZE - 1) / ITEM_BATCH_SIZE) * ITEM_BATCH_SIZE);
        }
        if (next != suggestionScroll) {
            suggestionScroll = next;
            restoreFocus = 1;
            rebuildWidgets();
        }
    }

    private void updatePaletteScrollbar(double mouseY) {
        int maxScroll = maxPaletteScroll();
        if (maxScroll <= 0) return;
        double progress = Math.max(0.0, Math.min(1.0,
                (mouseY - paletteScrollbarY()) / Math.max(1, paletteScrollbarH() - 1)));
        paletteScroll = (int) Math.round(progress * maxScroll);
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (key.key() == 256) { // Escape
            onClose();
            return true;
        }
        return super.keyPressed(key);
    }

    // ── save ──────────────────────────────────────────────────────────────

    private void confirm() {
        if (resultItemId.isEmpty()) return;

        boolean hasIngredient = shaped
                ? Arrays.stream(slotItems).anyMatch(s -> s != null && !s.isEmpty())
                : shapelessItems.stream().anyMatch(s -> s != null && !s.isEmpty());
        if (!hasIngredient) return;

        CustomRecipeEntry entry = new CustomRecipeEntry();
        entry.id = editingEntry == null ? UUID.randomUUID().toString() : editingEntry.id;
        // A ModMenu recipe is a local draft. Recipes created from the OP editor
        // are explicitly added to that server immediately.
        entry.world_ids = editingEntry == null ? new ArrayList<>()
                : (editingEntry.world_ids == null ? null : new ArrayList<>(editingEntry.world_ids));
        entry.world_names = editingEntry == null ? new LinkedHashMap<>()
                : (editingEntry.world_names == null ? null : new LinkedHashMap<>(editingEntry.world_names));
        entry.server_enabled = editingEntry == null ? null : editingEntry.server_enabled;
        entry.enabled = editingEntry == null ? null : editingEntry.enabled;
        entry.quick_add = editingEntry == null ? null : editingEntry.quick_add;
        entry.global_auto_add = editingEntry == null || parent.target().isWorld()
                ? null : editingEntry.global_auto_add;
        // Editing an automatically added world copy makes it an independent local recipe.
        entry.global_library_source_id = null;
        entry.known_by_default = knownByDefault;
        entry.result = resultItemId;
        entry.count  = Math.max(1, resultCount);

        if (shaped) {
            entry.type = "shaped";
            // A repeated item may intentionally require a different amount in each slot.
            Map<IngredientKey, Character> itemToChar = new LinkedHashMap<>();
            char next = 'A';
            String[] rows = new String[3];
            for (int r = 0; r < 3; r++) {
                StringBuilder row = new StringBuilder();
                for (int c = 0; c < 3; c++) {
                    String id = slotItems[r * 3 + c];
                    if (id == null || id.isEmpty()) {
                        row.append(' ');
                    } else {
                        IngredientKey ingredient = new IngredientKey(id,
                                slotAlternatives.get(r * 3 + c),
                                clampIngredientCount(id, slotAlternatives.get(r * 3 + c), slotCounts[r * 3 + c]),
                                slotDistinct[r * 3 + c]);
                        if (!itemToChar.containsKey(ingredient)) itemToChar.put(ingredient, next++);
                        row.append(itemToChar.get(ingredient));
                    }
                }
                rows[r] = row.toString();
            }
            entry.pattern = Arrays.asList(rows);
            for (Map.Entry<IngredientKey, Character> kv : itemToChar.entrySet()) {
                String symbol = String.valueOf(kv.getValue());
                entry.keys.put(symbol, kv.getKey().itemId());
                entry.key_alternatives.put(symbol, new ArrayList<>(kv.getKey().alternatives()));
                entry.key_counts.put(symbol, kv.getKey().count());
                entry.key_distinct.put(symbol, kv.getKey().distinct());
            }
        } else {
            entry.type = "shapeless";
            for (int i = 0; i < shapelessItems.size(); i++) {
                String itemId = shapelessItems.get(i);
                if (itemId != null && !itemId.isEmpty()) {
                    entry.ingredients.add(itemId);
                    entry.ingredient_alternatives.add(new ArrayList<>(shapelessAlternatives.get(i)));
                    entry.ingredient_counts.add(clampIngredientCount(itemId, shapelessAlternatives.get(i),
                            shapelessCounts.get(i)));
                    entry.ingredient_distinct.add(i < shapelessDistinct.size()
                            && Boolean.TRUE.equals(shapelessDistinct.get(i)));
                }
            }
        }

        RecipeIntegrity.rememberRequiredMods(entry);

        if (editingIndex >= 0) parent.recipes.set(editingIndex, entry);
        else parent.recipes.add(entry);
        if (alsoSaveToLibrary && editingIndex < 0) parent.alsoSaveToLibrary(entry);
        minecraft.gui.setScreen(returnTo);
    }

    // ── helpers ───────────────────────────────────────────────────────────

    private String itemIdToFieldText(String id) {
        if (id == null || id.isEmpty()) return "";
        return toDisplayName(id).toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private String toDisplayName(String id) {
        CustomItemEntry custom = CustomItemLibrary.isReference(id) ? CustomItemLibrary.find(parent.customItems, id) : null;
        if (custom != null) return custom.name;
        String path = id.contains(":") ? id.split(":")[1] : id;
        String[] words = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String w : words) if (!w.isEmpty()) sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return sb.toString().trim();
    }

    private String shortId(String id) {
        CustomItemEntry custom = CustomItemLibrary.isReference(id) ? CustomItemLibrary.find(parent.customItems, id) : null;
        if (custom != null) return custom.name;
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    private ItemStack stackFor(String value) {
        return ClientItemStacks.fromReference(value, parent.rootConfig());
    }

    private int maxIngredientCount(String itemId) {
        if (itemId == null || itemId.isBlank()) return 1;
        ItemStack stack = stackFor(itemId);
        return stack.isEmpty() ? 1 : Math.max(1, Math.min(64, stack.getMaxStackSize()));
    }

    private int maxIngredientCount(String itemId, List<String> alternatives) {
        int max = maxIngredientCount(itemId);
        if (alternatives != null) {
            for (String alternative : alternatives) max = Math.min(max, maxIngredientCount(alternative));
        }
        return max;
    }

    private int clampIngredientCount(String itemId, int value) {
        return Math.max(1, Math.min(maxIngredientCount(itemId), value));
    }

    private int clampIngredientCount(String itemId, List<String> alternatives, int value) {
        return Math.max(1, Math.min(maxIngredientCount(itemId, alternatives), value));
    }

    private static List<String> alternativesOnly(List<String> options, String primary) {
        List<String> alternatives = new ArrayList<>();
        if (options != null) {
            for (String option : options) {
                if (option != null && !option.isBlank() && !Objects.equals(option, primary)
                        && !alternatives.contains(option)) alternatives.add(option);
            }
        }
        return alternatives;
    }

    List<String> alternativeMatches(String query) { return findItemMatches(query); }
    String alternativeDisplayName(String itemId) {
        // Custom items use their configured display name; the full reference
        // remains available in the hover tooltip for diagnostics.
        return toDisplayName(itemId);
    }
    ItemStack alternativeStack(String itemId) { return stackFor(itemId); }

    @Override
    public void onClose() {
        if (!draftFingerprint().equals(initialDraft)) {
            minecraft.gui.setScreen(new SaveChangesScreen(this, this::confirm, () -> minecraft.gui.setScreen(returnTo)));
        } else {
            minecraft.gui.setScreen(returnTo);
        }
    }

    private String draftFingerprint() {
        return shaped + "|" + resultItemId + "|" + resultCount + "|" + knownByDefault + "|" + alsoSaveToLibrary
                + "|" + Arrays.toString(slotItems) + "|" + Arrays.toString(slotCounts)
                + "|" + slotAlternatives + "|" + Arrays.toString(slotDistinct)
                + "|" + String.join("\\u001F", shapelessItems) + "|" + shapelessCounts
                + "|" + shapelessAlternatives + "|" + shapelessDistinct;
    }

    private void renderShapelessIngredientList(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        int x = shapelessListX();
        int y = shapelessListY();
        int w = shapelessListW();
        ctx.text(font, Component.translatable("customrecipe.builder.shapeless_ingredients", shapelessIngredientCount()), x, shapelessHeaderY(), 0xFF8FC7E8, false);
        int removeX = x + w - 22;
        int countX = removeX - 38;
        List<ShapelessRow> rows = shapelessRows();
        for (int i = shapelessScroll; i < Math.min(rows.size(), shapelessScroll + VISIBLE_SHAPELESS_ROWS); i++) {
            ShapelessRow row = rows.get(i);
            String itemId = row.itemId();
            int rowY = y + (i - shapelessScroll) * SHAPELESS_ROW_H;
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.SHAPELESS_BG, x, rowY, 176, 26);
            CustomRecipeSprites.draw(ctx,
                    selectedShapelessSlot == row.slotIndex()
                            || (mouseX >= x + 4 && mouseX < x + 4 + SLOT
                            && mouseY >= rowY + 4 && mouseY < rowY + 4 + SLOT)
                            ? CustomRecipeSprites.SLOT_SELECTED : CustomRecipeSprites.SLOT,
                    x + 4, rowY + 4, SLOT, SLOT);
            ctx.text(font, (i + 1) + ")", x + 26, rowY + 8, 0xFF3F3F3F, false);
            if (itemId != null && !itemId.isEmpty()) {
                ItemStack stack = stackFor(itemId);
                if (!stack.isEmpty()) {
                    ctx.item(stack, x + 5, rowY + 5);
                    if (row.alternativeCount() > 0) {
                        ctx.itemDecorations(font, stack, x + 5, rowY + 5, "+" + row.alternativeCount());
                    }
                }
                String name = font.plainSubstrByWidth(toDisplayName(itemId), Math.max(20, countX - x - 46));
                int nameY = row.alternativeCount() > 0 ? rowY + 3 : rowY + 8;
                ctx.text(font, name, x + 42, nameY, 0xFFDDDDDD, false);
                if (row.alternativeCount() > 0) {
                    ctx.text(font, UiText.tr("customrecipe.builder.alternative_count", row.alternativeCount()), x + 42, rowY + 14, 0xFF8FC7E8, false);
                }
                ctx.text(font, "×" + row.count(), countX, rowY + 7,
                        selectedShapelessSlot == row.slotIndex() ? 0xFFFFFFFF : 0xFFEECC77, false);
            }
        }
        if (hasShapelessScrollbar()) {
            int trackX = shapelessScrollbarX();
            int trackY = shapelessScrollbarY();
            int trackH = shapelessScrollbarH();
            int thumbH = 15;
            int thumbY = trackY + (trackH - thumbH) * shapelessScroll / maxShapelessScroll();
            ctx.fill(trackX, trackY, trackX + 12, trackY + trackH, SCROLLBAR_TRACK_COLOR);
            CustomRecipeSprites.draw(ctx,
                    draggingShapelessScrollbar ? CustomRecipeSprites.SCROLLER_ACTIVE : CustomRecipeSprites.SCROLLER_IDLE,
                    trackX, thumbY, 12, 15);
        }
    }

    /** Closed lock: fixed shaped layout. Open lock: free shapeless ingredient order. */
    private void drawShapeLockIcon(GuiGraphicsExtractor ctx, int x, int y, boolean locked) {
        int metal = locked ? 0xFFD6D6D6 : 0xFFAAAAAA;
        int shadow = 0xFF303030;
        ctx.fill(x + 1, y + 4, x + 11, y + 12, shadow);
        ctx.fill(x + 2, y + 5, x + 10, y + 11, metal);
        ctx.fill(x + 5, y + 7, x + 7, y + 10, shadow);
        // The open lock has its right shackle lifted.
        ctx.fill(x + 3, y + 1, x + 9, y + 3, metal);
        ctx.fill(x + 2, y + 2, x + 4, y + 5, metal);
        if (locked) ctx.fill(x + 8, y + 2, x + 10, y + 5, metal);
        else ctx.fill(x + 8, y, x + 10, y + 3, metal);
        ctx.fill(x + 4, y + 2, x + 8, y + 4, 0xFF555555);
    }

    private MultiLineTextWidget makeLabel(int x, int y, String text, int color) {
        MultiLineTextWidget w = new MultiLineTextWidget(x, y, Component.literal(text).withColor(color), font);
        w.setMaxWidth(leftW());
        w.setMaxRows(1);
        return w;
    }

    private MultiLineTextWidget makeRightLabel(int x, int y, String text, int color) {
        MultiLineTextWidget w = new MultiLineTextWidget(x, y, Component.literal(text).withColor(color), font);
        w.setMaxWidth(width - x - PAD);
        w.setMaxRows(1);
        return w;
    }

    private void drawBox(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int c) {
        ctx.horizontalLine(x, x + w - 1, y, c);
        ctx.horizontalLine(x, x + w - 1, y + h - 1, c);
        ctx.verticalLine(x, y, y + h - 1, c);
        ctx.verticalLine(x + w - 1, y, y + h - 1, c);
    }

    private void drawPanel(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int fill, int border) {
        ctx.fill(x, y, x + w, y + h, fill);
        drawBox(ctx, x, y, w, h, border);
    }

    @Override public boolean isPauseScreen() { return true; }
}
