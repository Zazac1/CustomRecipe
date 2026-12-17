package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.WorldRecipeAssignments;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Manage every available custom recipe from the perspective of one local world. */
final class WorldRecipesScreen extends Screen {
    private final ConfigScreen config;
    private final RecipeWorldsScreen parent;
    private final String worldId;
    private final String worldName;
    private int scroll;

    WorldRecipesScreen(ConfigScreen config, RecipeWorldsScreen parent, String worldId, String worldName) {
        super(Component.translatable("customrecipe.world.recipes_in", worldName == null || worldName.isBlank()
                ? Component.translatable("customrecipe.world.default_name") : worldName));
        this.config = config;
        this.parent = parent;
        this.worldId = worldId;
        this.worldName = worldName;
    }

    @Override
    protected void init() {
        int x = width / 2 - 170;
        int y = 46;
        List<CustomRecipeEntry> recipes = orderedRecipes();
        int visible = Math.max(1, (height - 98) / 22);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, recipes.size() - visible)));

        // Keep these bulk actions in the header so the list retains its full
        // vertical space and they remain available when the list is scrolled.
        addRenderableWidget(Button.builder(Component.translatable("customrecipe.button.enable_all"), b -> {
            for (CustomRecipeEntry recipe : recipes) {
                if (!isEnabled(recipe)) config.setWorldAssigned(recipe, worldId, worldName, true);
            }
            config.persistLocalWorldAssignments();
            clearWidgets(); init();
        }).bounds(x, 22, 164, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("customrecipe.button.disable_all"), b -> {
            for (CustomRecipeEntry recipe : recipes) {
                if (isEnabled(recipe)) config.setWorldAssigned(recipe, worldId, worldName, false);
            }
            config.persistLocalWorldAssignments();
            clearWidgets(); init();
        }).bounds(x + 176, 22, 164, 18).build());

        boolean wroteEnabledHeader = false;
        boolean wroteDisabledHeader = false;
        for (int i = scroll; i < Math.min(recipes.size(), scroll + visible); i++) {
            CustomRecipeEntry recipe = recipes.get(i);
            boolean enabled = isEnabled(recipe);
            if (enabled && !wroteEnabledHeader) {
                addRenderableWidget(new net.minecraft.client.gui.components.MultiLineTextWidget(x, y,
                        Component.translatable("customrecipe.world.enabled_recipes").withColor(0x55FF55), font));
                y += 16;
                wroteEnabledHeader = true;
            }
            if (!enabled && !wroteDisabledHeader) {
                addRenderableWidget(new net.minecraft.client.gui.components.MultiLineTextWidget(x, y,
                        Component.translatable("customrecipe.world.available_recipes").withColor(0xAAAAAA), font));
                y += 16;
                wroteDisabledHeader = true;
            }
            final CustomRecipeEntry target = recipe;
            final int rowY = y;
            addRenderableWidget(Button.builder(Component.literal(recipeName(recipe)), b -> {
                toggle(target);
                clearWidgets(); init();
            }).bounds(x + 24, rowY, 316, 18).build());
            addRenderableOnly((ctx, mouseX, mouseY, delta) -> CustomRecipeSprites.draw(ctx,
                    isEnabled(target) ? CustomRecipeSprites.ACCEPT : CustomRecipeSprites.REJECT,
                    x, rowY, 18, 18));
            y += 22;
        }

        addRenderableWidget(Button.builder(Component.translatable("customrecipe.button.back"), b -> minecraft.setScreen(parent))
                .bounds(width / 2 - 55, height - 28, 110, 20).build());
    }

    private List<CustomRecipeEntry> orderedRecipes() {
        List<CustomRecipeEntry> recipes = new ArrayList<>();
        for (CustomRecipeEntry recipe : config.recipes) {
            if (recipe != null && !Boolean.TRUE.equals(recipe.corrupted)) recipes.add(recipe);
        }
        recipes.sort(Comparator.comparing(this::isEnabled).reversed().thenComparing(this::recipeName, String.CASE_INSENSITIVE_ORDER));
        return recipes;
    }

    private boolean isEnabled(CustomRecipeEntry recipe) {
        return worldId != null && recipe.world_ids != null && recipe.world_ids.contains(worldId);
    }

    private void toggle(CustomRecipeEntry recipe) {
        if (worldId == null) return;
        config.setWorldAssigned(recipe, worldId, worldName, !isEnabled(recipe));
        config.persistLocalWorldAssignments();
    }

    private String recipeName(CustomRecipeEntry recipe) {
        String id = recipe.result == null || recipe.result.isBlank() ? recipe.id : recipe.result;
        if (id == null || id.isBlank()) return UiText.tr("customrecipe.recipe.unnamed");
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder name = new StringBuilder();
        for (String word : path.split("_")) {
            if (!word.isEmpty()) name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
        }
        return name.toString().trim();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, orderedRecipes().size() - Math.max(1, (height - 98) / 22));
        int next = Math.max(0, Math.min(max, scroll - (int) verticalAmount));
        if (next != scroll) {
            scroll = next;
            clearWidgets(); init();
        }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return true; }

    @Override
    public void onClose() { minecraft.setScreen(parent); }
}
