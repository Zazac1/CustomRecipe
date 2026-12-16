package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.mixin.client.ScreenRenderablesAccessor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;

/** Keeps decorations in vanilla's ordered render list and clearWidgets lifecycle. */
public final class ScreenRenderables {
    private ScreenRenderables() {}

    public static <T extends Renderable> T add(Screen screen, T renderable) {
        ((ScreenRenderablesAccessor) screen).customrecipe$renderables().add(renderable);
        return renderable;
    }
}
