package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.VanillaRecipePage;
import fr.zazac1.customrecipe.VanillaRecipeDetails;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Read-only crafting preview before enabling or disabling a recipe. */
@Environment(EnvType.CLIENT)
public final class VanillaRecipeDetailsScreen extends Screen {
    private static final int VARIANT_COLUMNS = 6;
    private static final int VARIANT_CELL = 24;
    private final VanillaRecipesScreen parent;
    private final VanillaRecipePage.VanillaRecipeInfo recipe;
    private VanillaRecipeDetails details;
    private VanillaRecipeDetails.VariantPreview selectedVariant;

    VanillaRecipeDetailsScreen(VanillaRecipesScreen parent, VanillaRecipePage.VanillaRecipeInfo recipe) {
        super(Component.translatable("customrecipe.details.title"));
        this.parent = parent;
        this.recipe = recipe;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void init() {
        ConfigScreen config = parent.configScreen();
        ScreenRenderables.add(this, ctx -> RecipeTargetBadge.draw(ctx, minecraft, config.target(),
                config.target().isWorld() ? UiText.targetName(config.target()) : UiText.tr("customrecipe.screen.global_library")));
        if (details == null) parent.requestDetails(this, recipe.id());
        addRenderableWidget(Button.builder(Component.translatable("customrecipe.button.back"), b -> minecraft.gui.setScreen(parent))
                .bounds(width / 2 - 50, height - 28, 100, 20).build());

        if (details != null) {
            int x = variantGridX();
            for (VanillaRecipeDetails.VariantPreview variant : details.variants().stream().limit(48).toList()) {
                int index = details.variants().indexOf(variant);
                int buttonX = x + (index % VARIANT_COLUMNS) * VARIANT_CELL;
                int buttonY = 44 + (index / VARIANT_COLUMNS) * VARIANT_CELL;
                Button button = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    selectedVariant = variant;
                    rebuildWidgets();
                }).bounds(buttonX, buttonY, 20, 20).build());
                button.setTooltip(Tooltip.create(Component.literal(itemName(variant.materialId()))));
            }
            if (!details.variants().isEmpty()) {
                String material = selectedVariant == null ? details.variants().getFirst().materialId() : selectedVariant.materialId();
                boolean blocked = parent.isVariantDisabled(recipe.id(), material);
                int actionsY = variantActionsY();
                addRenderableWidget(Button.builder(blocked ? Component.translatable("customrecipe.details.variant_disabled").withColor(0xFF5555)
                                : Component.translatable("customrecipe.details.disable_variant").withColor(0xFF5555), b -> {
                            parent.toggleVariant(recipe.id(), material);
                            rebuildWidgets();
                        }).bounds(x, actionsY, 142, 20).build());
            }
        }
        if (details != null && !details.variants().isEmpty()) {
            boolean allDisabled = parent.isRecipeDisabled(recipe.id());
            addRenderableWidget(Button.builder(allDisabled ? Component.translatable("customrecipe.details.variants_disabled").withColor(0xFF5555)
                            : Component.translatable("customrecipe.details.disable_variants").withColor(0xFF5555), b -> {
                        parent.toggleAllVariants(recipe.id());
                        rebuildWidgets();
                    }).bounds(variantGridX(), variantActionsY() + 24, 142, 20).build());
        }
    }

    void applyDetails(VanillaRecipeDetails details) {
        if (!recipe.id().equals(details.recipeId())) return;
        this.details = details;
        if (!details.variants().isEmpty() && selectedVariant == null) selectedVariant = details.variants().getFirst();
        rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        int mouseX = ctx.mouseX();
        int mouseY = ctx.mouseY();
        float delta = ctx.partialTicks();
        ctx.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        super.extractRenderState(ctx);

        int left = width / 2 - 86;
        int top = height / 2 - 74;
        ctx.centeredText(font, Component.translatable("customrecipe.details.title"), width / 2, top - 30, 0xFFFFFFFF);
        ctx.centeredText(font, Component.literal(recipe.id()), width / 2, top - 16, 0xFFAAAAAA);

        for (int slot = 0; slot < 9; slot++) {
            int column = slot % 3;
            int row = slot / 3;
            int x = left + column * 24;
            int y = top + row * 24;
            ctx.fill(x, y, x + 20, y + 20, 0xFF303030);
            List<String> slots = selectedVariant == null ? recipe.slots() : selectedVariant.slots();
            if (slot < slots.size()) {
                drawItem(ctx, slots.get(slot), x + 2, y + 2);
            }
        }
        ctx.text(font, "->", left + 82, top + 27, 0xFFFFFFFF, true);
        ctx.fill(left + 108, top + 24, left + 132, top + 48, 0xFF303030);
        drawItem(ctx, recipe.result(), left + 112, top + 28);
        ctx.centeredText(font, Component.literal(itemName(recipe.result())), width / 2, top + 82, 0xFFFFFFFF);
        String layout = recipe.shapeless() ? UiText.tr("customrecipe.details.shapeless_layout") : UiText.tr("customrecipe.details.shaped_layout", recipe.gridWidth(), recipe.gridHeight());
        ctx.centeredText(font, Component.literal(layout), width / 2, top + 98, 0xFFAAAAAA);
        if (details != null && !details.variants().isEmpty()) {
            ctx.text(font, UiText.tr("customrecipe.details.material_variants"), variantGridX(), 26, 0xFFFFFFFF, true);
            for (int index = 0; index < details.variants().size() && index < 48; index++) {
                VanillaRecipeDetails.VariantPreview variant = details.variants().get(index);
                int x = variantGridX() + (index % VARIANT_COLUMNS) * VARIANT_CELL;
                int y = 44 + (index / VARIANT_COLUMNS) * VARIANT_CELL;
                // A full recipe disable applies visually to every selectable material too.
                boolean disabled = parent.isRecipeDisabled(recipe.id())
                        || parent.isVariantDisabled(recipe.id(), variant.materialId());
                int border = disabled ? 0xFFFF3333 : 0xFF22DD55;
                int background = disabled ? 0xAA4A0000 : 0xAA004A18;
                ctx.fill(x, y, x + 20, y + 20, background);
                drawBorder(ctx, x, y, border, true);
                if (selectedVariant != null && selectedVariant.materialId().equals(variant.materialId())) {
                    drawSelectionCorners(ctx, x, y);
                }
                drawItem(ctx, variant.materialId(), x + 2, y + 2);
            }
        } else if (details != null) {
            ctx.text(font, UiText.tr("customrecipe.details.no_variants"), width - 180, 26, 0xFFAAAAAA, true);
        }
    }

    private void drawItem(GuiGraphicsExtractor ctx, String id, int x, int y) {
        if (id == null || id.isBlank() || id.startsWith("#")) return;
        var item = BuiltInRegistries.ITEM.getValue(Identifier.tryParse(id));
        if (item != null && item != Items.AIR) ctx.item(ClientItemStacks.fromItem(item), x, y);
    }

    private String itemName(String id) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.tryParse(id));
        return item == null || item == Items.AIR ? id : ClientItemStacks.fromItem(item).getHoverName().getString();
    }

    private int variantGridX() { return width - 150; }

    private int variantActionsY() {
        if (details == null) return 44;
        int rows = (Math.min(48, details.variants().size()) + VARIANT_COLUMNS - 1) / VARIANT_COLUMNS;
        return 44 + rows * VARIANT_CELL + 6;
    }

    private void drawBorder(GuiGraphicsExtractor ctx, int x, int y, int color, boolean selected) {
        int thickness = selected ? 2 : 1;
        ctx.fill(x - thickness, y - thickness, x + 20 + thickness, y, color);
        ctx.fill(x - thickness, y + 20, x + 20 + thickness, y + 20 + thickness, color);
        ctx.fill(x - thickness, y, x, y + 20, color);
        ctx.fill(x + 20, y, x + 20 + thickness, y + 20, color);
    }

    /** Selection is white only; red/green always means the saved server state. */
    private void drawSelectionCorners(GuiGraphicsExtractor ctx, int x, int y) {
        int color = 0xFFFFFFFF;
        ctx.fill(x - 3, y - 3, x + 5, y - 1, color);
        ctx.fill(x - 3, y - 3, x - 1, y + 5, color);
        ctx.fill(x + 15, y - 3, x + 23, y - 1, color);
        ctx.fill(x + 21, y - 3, x + 23, y + 5, color);
        ctx.fill(x - 3, y + 21, x + 5, y + 23, color);
        ctx.fill(x - 3, y + 15, x - 1, y + 23, color);
        ctx.fill(x + 15, y + 21, x + 23, y + 23, color);
        ctx.fill(x + 21, y + 15, x + 23, y + 23, color);
    }

    @Override public boolean isPauseScreen() { return true; }
}
