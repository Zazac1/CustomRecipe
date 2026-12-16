package fr.zazac1.customrecipe.validation;

import com.google.gson.GsonBuilder;
import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.RecipeTarget;
import fr.zazac1.customrecipe.WorldRecipeAssignments;
import fr.zazac1.customrecipe.client.ConfigScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;

/** Additional native singleplayer/connection check; never shipped in the release. */
public final class NativeWorldValidation implements ClientModInitializer {
    private int ticks, stage, settle;
    private boolean captureRequested, done;
    private volatile boolean captured;
    private volatile String captureError;
    private final List<String> captures = new ArrayList<>();
    private Button editorButton;
    private ConfigScreen home;

    @Override public void onInitializeClient() {
        if (Boolean.getBoolean("customrecipe.nativeWorldValidation")) {
            ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        }
    }

    private void tick(Minecraft client) {
        if (done) return;
        try {
            if (++ticks > 3600) throw new IllegalStateException("Integrated-world watchdog expired at stage " + stage);
            if (stage == 0) {
                if (!(client.gui.screen() instanceof TitleScreen) || client.gui.overlay() != null) return;
                if (++settle < 40) return;
                stage = 1;
                client.createWorldOpenFlows().openWorld("probe-world", () -> finish(client, false, "World opening cancelled"));
                return;
            }
            if (stage == 1) {
                if (client.getSingleplayerServer() == null || client.player == null || client.level == null) return;
                if (client.gui.screen() != null) return;
                if (++settle < 80) return;
                client.gui.setScreen(new PauseScreen(true));
                var pause = client.gui.screen();
                editorButton = pause.children().stream().filter(child -> child instanceof Button)
                        .map(child -> (Button) child)
                        .filter(button -> button.getX() == pause.width - 28 && button.getY() == pause.height - 28)
                        .findFirst().orElseThrow(() -> new IllegalStateException("Missing solo pause editor button"));
                advance(2);
                return;
            }
            if (++settle < 40) return;
            if (stage == 2) {
                if (!(client.gui.screen() instanceof PauseScreen)) throw new IllegalStateException("Pause screen closed");
                if (!capture(client, "01-native-pause")) return;
                editorButton.onPress(new KeyEvent(257, 0, 0, false));
                if (!(client.gui.screen() instanceof ConfigScreen config)) throw new IllegalStateException("Pause button did not open editor");
                home = config;
                var field = ConfigScreen.class.getDeclaredField("target");
                field.setAccessible(true);
                var target = (RecipeTarget) field.get(config);
                if (!target.isWorld() || !target.id().equals(WorldRecipeAssignments.activeWorldId())) {
                    throw new IllegalStateException("Solo editor has incorrect world target");
                }
                advance(3);
                return;
            }
            if (stage == 3) {
                if (client.gui.screen() != home) throw new IllegalStateException("World editor was replaced");
                if (!capture(client, "02-native-world-editor")) return;
                var entry = new CustomRecipeEntry();
                entry.type = "shapeless";
                entry.ingredients = new ArrayList<>(List.of("minecraft:stone"));
                entry.ingredient_counts = new ArrayList<>(List.of(2));
                entry.result = "minecraft:diamond";
                Class<?> builder = Class.forName("fr.zazac1.customrecipe.client.RecipeBuilderScreen");
                var constructor = builder.getDeclaredConstructor(ConfigScreen.class, CustomRecipeEntry.class, int.class);
                constructor.setAccessible(true);
                client.gui.setScreen((Screen) constructor.newInstance(home, entry, -1));
                advance(4);
                return;
            }
            if (stage == 4) {
                if (!client.gui.screen().getClass().getSimpleName().equals("RecipeBuilderScreen")) {
                    throw new IllegalStateException("World recipe builder was replaced");
                }
                if (!capture(client, "03-native-world-builder")) return;
                finish(client, true, "Native world connected; pause button, world target and builder rendered");
            }
        } catch (Throwable error) {
            error.printStackTrace();
            finish(client, false, error.toString());
        }
    }

    private void advance(int next) {
        stage = next;
        settle = 0;
        captureRequested = false;
        captured = false;
        captureError = null;
    }

    private boolean capture(Minecraft client, String name) throws Exception {
        Path png = client.gameDirectory.toPath().resolve("screenshots").resolve(name + ".png");
        if (!captureRequested) {
            Files.createDirectories(png.getParent());
            Files.deleteIfExists(png);
            captureRequested = true;
            Screenshot.grab(client.gameDirectory, name + ".png", client.gameRenderer.mainRenderTarget(), 1, message -> {
                captured = Files.isRegularFile(png);
                if (!captured) captureError = "Screenshot was not written: " + message.getString();
            });
            return false;
        }
        if (captureError != null) throw new IllegalStateException(captureError);
        if (!captured) return false;
        captures.add(png.toAbsolutePath().toString());
        return true;
    }

    private void finish(Minecraft client, boolean pass, String detail) {
        if (done) return;
        done = true;
        try {
            var result = Map.of("status", pass ? "PASS" : "FAIL", "details", detail,
                    "screenshots", captures, "integrated_world_connected", client.player != null && client.getSingleplayerServer() != null);
            Files.writeString(client.gameDirectory.toPath().resolve("native-world-result.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(result));
            System.out.println("[NATIVE WORLD TEST] " + (pass ? "PASS" : "FAIL") + ": " + detail);
        } catch (Exception error) { error.printStackTrace(); }
        client.stop();
    }
}
