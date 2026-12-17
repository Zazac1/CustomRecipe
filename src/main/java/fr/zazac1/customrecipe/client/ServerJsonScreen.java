package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.ModConfig;
import fr.zazac1.customrecipe.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customrecipe.client.compat.Button;
import fr.zazac1.customrecipe.client.compat.MultiLineTextWidget;
import fr.zazac1.customrecipe.client.compat.EditBox;
import net.minecraft.util.text.ITextComponent;

/** Advanced raw server JSON editor. */
public class ServerJsonScreen extends fr.zazac1.customrecipe.client.compat.LegacyScreen {
   private static final int MAX_JSON_CHARS = 1_000_000;

    private final ConfigScreen parent;
    private final String initialJson;
    private EditBox jsonField;
    private String error = "";

    public ServerJsonScreen(ConfigScreen parent, ModConfig config) {
        super(fr.zazac1.customrecipe.Texts.literal(UiText.tr("customrecipe.home.manual_edit")));
        this.parent = parent;
        this.initialJson = ConfigLoader.toJson(config).replaceAll("\\s+", " ");
    }

    @Override
    protected void init() {
        int margin = 14;
        addRenderableWidget(new MultiLineTextWidget(margin, 34,
                fr.zazac1.customrecipe.Texts.literal(UiText.tr("customrecipe.json.warning")),
                font).setMaxWidth(Math.max(100, width - margin * 2)));

        jsonField = addRenderableWidget(new EditBox(font, margin, 74,
                width - margin * 2, 20, fr.zazac1.customrecipe.Texts.literal(UiText.tr("customrecipe.json.field"))));
        jsonField.setMaxLength(MAX_JSON_CHARS);
        jsonField.setValue(initialJson);
        setFocused(jsonField);

        addRenderableWidget(Button.builder(fr.zazac1.customrecipe.Texts.literal(UiText.tr("customrecipe.json.apply")), b -> apply())
                .bounds(width / 2 - 102, height - 28, 98, 20).build());
        addRenderableWidget(Button.builder(fr.zazac1.customrecipe.Texts.literal(UiText.tr("customrecipe.button.cancel")), b -> minecraft.setScreen(parent))
                .bounds(width / 2 + 4, height - 28, 98, 20).build());
    }

    private void apply() {
        ModConfig config = ConfigLoader.fromJson(jsonField.getValue());
        if (config == null) {
            error = UiText.tr("customrecipe.json.invalid");
            return;
        }
        parent.replaceConfig(config);
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx);
        super.render(ctx, mouseX, mouseY, delta);
        if (!error.isEmpty()) ctx.drawString(font, error, 14, 66, 0xFF5555, false);
    }

    @Override public boolean isPauseScreen() { return false; }
}
