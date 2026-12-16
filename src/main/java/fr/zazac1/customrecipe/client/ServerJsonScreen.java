package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.ModConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Advanced raw server JSON editor. */
@Environment(EnvType.CLIENT)
public class ServerJsonScreen extends Screen {
    private static final int MAX_JSON_CHARS = 1_000_000;

    private final ConfigScreen parent;
    private final String initialJson;
    private MultiLineEditBox jsonField;
    private String error = "";

    public ServerJsonScreen(ConfigScreen parent, ModConfig config) {
        super(Component.literal(UiText.tr("customrecipe.home.manual_edit")));
        this.parent = parent;
        // Keep Gson's pretty-printed layout: this is an editor, not a single-line field.
        this.initialJson = ConfigLoader.toJson(config);
    }

    @Override
    protected void init() {
        ScreenRenderables.add(this, ctx -> RecipeTargetBadge.draw(ctx, minecraft, parent.target(),
                parent.target().isWorld() ? UiText.targetName(parent.target()) : UiText.tr("customrecipe.screen.global_library")));
        int margin = 14;
        addRenderableWidget(new MultiLineTextWidget(margin, 34,
                Component.literal(UiText.tr("customrecipe.json.warning")),
                font).setMaxWidth(Math.max(100, width - margin * 2)));

        int editorTop = 74;
        int editorHeight = Math.max(70, height - editorTop - 52);
        jsonField = addRenderableWidget(MultiLineEditBox.builder()
                .setX(margin)
                .setY(editorTop)
                .setPlaceholder(Component.literal("{\n  \"custom_recipes\": []\n}"))
                .build(font, width - margin * 2, editorHeight, Component.literal(UiText.tr("customrecipe.json.field"))));
        jsonField.setCharacterLimit(MAX_JSON_CHARS);
        jsonField.setValue(initialJson);
        setFocused(jsonField);

        addRenderableWidget(Button.builder(Component.literal("    " + UiText.tr("customrecipe.json.apply")), b -> apply())
                .bounds(width / 2 - 102, height - 28, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("   " + UiText.tr("customrecipe.button.cancel")), b -> minecraft.gui.setScreen(parent))
                .bounds(width / 2 + 4, height - 28, 98, 20).build());
        ScreenRenderables.add(this, ctx -> {
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.ACCEPT, width / 2 - 98, height - 27, 18, 18);
            CustomRecipeSprites.draw(ctx, CustomRecipeSprites.REJECT, width / 2 + 8, height - 27, 18, 18);
        });
    }

    private void apply() {
        ModConfig config = ConfigLoader.fromJson(jsonField.getValue());
        if (config == null) {
            error = UiText.tr("customrecipe.json.invalid");
            return;
        }
        parent.replaceConfig(config);
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void onClose() {
        if (!initialJson.equals(jsonField.getValue())) {
            minecraft.gui.setScreen(new SaveChangesScreen(this, this::apply, () -> minecraft.gui.setScreen(parent)));
        } else {
            minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        int mouseX = ctx.mouseX();
        int mouseY = ctx.mouseY();
        float delta = ctx.partialTicks();
        ctx.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        super.extractRenderState(ctx);
        if (!error.isEmpty()) ctx.text(font, error, 14, height - 44, 0xFF5555, false);
    }

    @Override public boolean isPauseScreen() { return true; }
}
