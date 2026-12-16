package fr.zazac1.customrecipe.mixin.client;

import fr.zazac1.customrecipe.CustomRecipeMod;
import fr.zazac1.customrecipe.client.ConfigScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiPipeline;
import fr.zazac1.customrecipe.client.ScreenRenderables;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opens the local recipe library before joining a world. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    private static final Identifier RECIPE_CREATOR_LOGO = Identifier.fromNamespaceAndPath(CustomRecipeMod.MOD_ID,
            "textures/gui/pause_button.png");

    protected TitleScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void customrecipe$addRecipeCreator(CallbackInfo ci) {
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu")) return;
        int buttonX = width - 28;
        int buttonY = height - 40;
        addRenderableWidget(Button.builder(Component.empty(),
                button -> minecraft.gui.setScreen(ConfigScreen.fromModMenu((Screen) (Object) this)))
                .tooltip(Tooltip.create(Component.translatable("customrecipe.tooltip.open")))
                .bounds(buttonX, buttonY, 20, 20).build());
        ScreenRenderables.add(this, context -> context.blit(
                GuiPipeline.TEXTURED, RECIPE_CREATOR_LOGO,
                buttonX + 2, buttonY + 2, 0, 0, 16, 16, 16, 16));
    }
}
