package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.ModConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.widget.MultilineTextWidget;
import net.minecraft.text.Text;

@Environment(EnvType.CLIENT)
public class ServerJsonScreen extends Screen {
   private static final int MAX_JSON_CHARS = 1_000_000;
   private final ConfigScreen parent;
   private final String initialJson;
   private EditBoxWidget jsonField;
   private String error = "";

   public ServerJsonScreen(ConfigScreen parent, ModConfig config) {
      super(Text.literal(UiText.tr("customrecipe.home.manual_edit")));
      this.parent = parent;
      this.initialJson = ConfigLoader.toJson(config);
   }

   protected void init() {
      this.addDrawable(
         (ctx, mx, my, d) -> RecipeTargetBadge.draw(
            ctx, this.client, this.parent.target(), this.parent.target().isWorld() ? UiText.targetName(this.parent.target()) : UiText.tr("customrecipe.screen.global_library")
         )
      );
      int margin = 14;
      this.addDrawableChild(
         new MultilineTextWidget(margin, 34,
            Text.literal(UiText.tr("customrecipe.json.warning")),
            this.textRenderer
         ).setMaxWidth(Math.max(100, width - margin * 2))
      );
      int editorTop = 74;
      int editorHeight = Math.max(70, this.height - editorTop - 52);
      this.jsonField = (EditBoxWidget)this.addDrawableChild(
         new EditBoxWidget(
            this.textRenderer,
            margin,
            editorTop,
            this.width - margin * 2,
            editorHeight,
            Text.literal(UiText.tr("customrecipe.json.field")),
            Text.literal("{\n  \"custom_recipes\": []\n}")
         )
      );
      this.jsonField.setMaxLength(MAX_JSON_CHARS);
      this.jsonField.setText(this.initialJson);
      this.setFocused(this.jsonField);
      this.addDrawableChild(
         ButtonWidget.builder(Text.literal("    " + UiText.tr("customrecipe.json.apply")), b -> this.apply()).dimensions(this.width / 2 - 102, this.height - 28, 98, 20).build()
      );
      this.addDrawableChild(
         ButtonWidget.builder(Text.literal("   " + UiText.tr("customrecipe.button.cancel")), b -> this.client.setScreen(this.parent))
            .dimensions(this.width / 2 + 4, this.height - 28, 98, 20)
            .build()
      );
      this.addDrawable((ctx, mx, my, d) -> {
         CustomRecipeSprites.draw(ctx, CustomRecipeSprites.ACCEPT, this.width / 2 - 98, this.height - 27, 18, 18);
         CustomRecipeSprites.draw(ctx, CustomRecipeSprites.REJECT, this.width / 2 + 8, this.height - 27, 18, 18);
      });
   }

   private void apply() {
      ModConfig config = ConfigLoader.fromJson(this.jsonField.getText());
      if (config == null) {
         this.error = UiText.tr("customrecipe.json.invalid");
      } else {
         this.parent.replaceConfig(config);
         this.client.setScreen(this.parent);
      }
   }

   public void close() {
      if (!this.initialJson.equals(this.jsonField.getText())) {
         this.client.setScreen(new SaveChangesScreen(this, this::apply, () -> this.client.setScreen(this.parent)));
      } else {
         this.client.setScreen(this.parent);
      }
   }

   public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
      this.renderBackground(ctx, mouseX, mouseY, delta);
      super.render(ctx, mouseX, mouseY, delta);
      if (!this.error.isEmpty()) {
         ctx.drawText(this.textRenderer, this.error, 14, this.height - 44, 16733525, false);
      }
   }

   public boolean shouldPause() {
      return true;
   }
}
