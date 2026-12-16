package fr.zazac1.customrecipe.client;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.ModConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Validation-only journey through the real Custom Recipe screens.
 *
 * <p>This class is outside the production source tree and is compiled only by
 * {@code runVisualValidationClient}. It deliberately avoids a world so the
 * screenshots are fast, deterministic and independent from personal saves.</p>
 */
public final class VisualValidationRunner {
    private static final int STARTUP_TICKS = 80;
    private static final int SCREEN_SETTLE_TICKS = 30;
    private static final int CAPTURE_SETTLE_TICKS = 8;
    private static final int WATCHDOG_TICKS = 1_600;

    private static final List<String> captured = new ArrayList<>();
    private static final List<String> findings = new ArrayList<>();
    private static final List<Scenario> scenarios = new ArrayList<>();
    private static int totalTicks;
    private static int scenarioIndex;
    private static int waitTicks;
    private static boolean started;
    private static boolean screenOpened;
    private static boolean captureRequested;
    private static boolean scenarioVerified;
    private static volatile boolean captureFinished;
    private static volatile String captureFailure = "";
    private static Path currentCapture;

    private VisualValidationRunner() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(VisualValidationRunner::tick);
    }

    private static void tick(Minecraft client) {
        if (++totalTicks > WATCHDOG_TICKS) {
            finish(client, false, "Visual validation watchdog exceeded");
            return;
        }
        if (!started) {
            if (totalTicks < STARTUP_TICKS) return;
            try {
                prepare(client);
                started = true;
            } catch (Throwable error) {
                finish(client, false, "Preparation failed: " + error);
            }
            return;
        }
        if (scenarioIndex >= scenarios.size()) {
            finish(client, true, "");
            return;
        }

        Scenario scenario = scenarios.get(scenarioIndex);
        try {
            if (!screenOpened) {
                scenario.open().get();
                screenOpened = true;
                waitTicks = SCREEN_SETTLE_TICKS;
                System.out.println("[VISUAL TEST] OPEN " + scenario.name());
                return;
            }
            if (waitTicks-- > 0) return;
            if (!scenarioVerified) {
                verifyScenario(client, scenario.name());
                scenarioVerified = true;
            }
            if (!captureRequested) {
                captureRequested = true;
                captureFinished = false;
                captureFailure = "";
                currentCapture = client.gameDirectory.toPath().resolve("screenshots")
                        .resolve(scenario.name() + ".png");
                Files.createDirectories(currentCapture.getParent());
                Files.deleteIfExists(currentCapture);
                Screenshot.grab(client.gameDirectory, scenario.name() + ".png",
                        client.gameRenderer.mainRenderTarget(), 1, message -> {
                            if (Files.isRegularFile(currentCapture)) {
                                captureFinished = true;
                            } else {
                                captureFailure = message == null ? "Screenshot callback returned no file"
                                        : message.getString();
                            }
                        });
                return;
            }
            if (!captureFailure.isBlank()) {
                finish(client, false, scenario.name() + ": " + captureFailure);
                return;
            }
            if (!captureFinished) return;
            captured.add(scenario.name());
            System.out.println("[VISUAL TEST] CAPTURE " + scenario.name());
            scenarioIndex++;
            screenOpened = false;
            captureRequested = false;
            scenarioVerified = false;
            waitTicks = CAPTURE_SETTLE_TICKS;
        } catch (Throwable error) {
            finish(client, false, scenario.name() + " failed: " + error);
        }
    }

    private static void prepare(Minecraft client) {
        ConfigLoader.get().automatic_gui_scale = true;
        ConfigLoader.get().preload_recipes_on_startup = false;
        // Start from scale 4 at 1080p: opening any Custom Recipe screen must
        // exercise ClientInit's normal automatic correction back to scale 3.
        client.options.guiScale().set(4);
        client.resizeGui();

        ModConfig model = new ModConfig();
        model.automatic_gui_scale = true;
        model.preload_recipes_on_startup = false;
        ConfigScreen home = new ConfigScreen(null, model, "Custom Recipe — visual validation", false, ignored -> {});

        CustomRecipeEntry shaped = shapedRecipe();
        CustomRecipeEntry shapeless = shapelessRecipe();
        home.recipes.add(shaped);
        home.recipes.add(shapeless);

        final RecipeBuilderScreen[] shapedScreen = new RecipeBuilderScreen[1];
        final RecipeBuilderScreen[] shapelessScreen = new RecipeBuilderScreen[1];

        // A real file-backed world icon exercises 26.4's texture-provider API.
        final fr.zazac1.customrecipe.WorldRecipeTarget iconTarget;
        try {
            Path world = client.getLevelSource().getBaseDir().resolve("cr-26.4-visual-icon");
            Files.createDirectories(world);
            try (var icon = VisualValidationRunner.class.getResourceAsStream("/assets/customrecipe/textures/gui/world_globe.png")) {
                if (icon == null) throw new IOException("Missing icon fixture");
                Files.copy(icon, world.resolve("icon.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            iconTarget = new fr.zazac1.customrecipe.WorldRecipeTarget(
                    fr.zazac1.customrecipe.WorldRecipeAssignments.worldId(world), "Native world icon");
        } catch (IOException error) { throw new IllegalStateException("Could not prepare native icon", error); }
        scenarios.add(new Scenario("01-home-fr-scale-3", () -> {
            show(client, home);
            home.selectTarget(iconTarget);
            return client.gui.screen();
        }));
        scenarios.add(new Scenario("02-recipes-list", () -> show(client, new CustomRecipesScreen(home))));
        scenarios.add(new Scenario("03-shaped-alternatives-held", () -> {
            shapedScreen[0] = new RecipeBuilderScreen(home, shaped, -1);
            show(client, shapedScreen[0]);
            setField(shapedScreen[0], "heldItemId", "minecraft:acacia_boat");
            setField(shapedScreen[0], "heldAlternatives", boatAlternatives());
            // Place the pointer over the preview so the screenshot proves that
            // the carried group and its +19 decoration render above everything.
            client.mouseHandler.onMove(client.getWindow().handle(), 1_200, 500, 0, 0);
            return shapedScreen[0];
        }));
        scenarios.add(new Scenario("04-shapeless-nine-four-visible", () -> {
            shapelessScreen[0] = new RecipeBuilderScreen(home, shapeless, -1);
            return show(client, shapelessScreen[0]);
        }));
        scenarios.add(new Scenario("05-save-modal-no-background-hover", () -> {
            var background = shapelessScreen[0];
            var button = background.children().stream()
                    .filter(child -> child instanceof net.minecraft.client.gui.components.Button)
                    .map(child -> (net.minecraft.client.gui.components.Button) child).findFirst().orElseThrow();
            double scaleX = (double) client.getWindow().getWidth() / background.width;
            double scaleY = (double) client.getWindow().getHeight() / background.height;
            client.mouseHandler.onMove(client.getWindow().handle(), (button.getX() + 5) * scaleX,
                    (button.getY() + 5) * scaleY, 0, 0);
            return show(client, new SaveChangesScreen(background, () -> {}, () -> {}));
        }));
        scenarios.add(new Scenario("06-export-format", () -> show(client, new ExportFormatScreen(home))));
        scenarios.add(new Scenario("07-datapack-options", () ->
                show(client, new DatapackExportScreen(home, new ExportFormatScreen(home)))));
        scenarios.add(new Scenario("08-auto-scale-from-4-to-3", () -> {
            client.options.guiScale().set(4);
            client.resizeGui();
            return show(client, new RecipeBuilderScreen(home, shapeless, -1));
        }));
    }

    private static Screen show(Minecraft client, Screen screen) {
        client.gui.setScreen(screen);
        return screen;
    }

    private static CustomRecipeEntry shapedRecipe() {
        CustomRecipeEntry recipe = new CustomRecipeEntry();
        recipe.id = "visual_shaped_boats";
        recipe.type = "shaped";
        recipe.pattern = List.of("AAA", " A ", " A ");
        recipe.keys = new LinkedHashMap<>(Map.of("A", "minecraft:acacia_boat"));
        recipe.key_alternatives = new LinkedHashMap<>(Map.of("A", boatAlternatives()));
        recipe.key_counts = new LinkedHashMap<>(Map.of("A", 1));
        recipe.key_distinct = new LinkedHashMap<>(Map.of("A", true));
        recipe.result = "minecraft:diamond";
        recipe.count = 2;
        recipe.known_by_default = true;
        return recipe;
    }

    private static CustomRecipeEntry shapelessRecipe() {
        CustomRecipeEntry recipe = new CustomRecipeEntry();
        recipe.id = "visual_shapeless_nine";
        recipe.type = "shapeless";
        List<String> items = List.of(
                "minecraft:acacia_boat", "minecraft:oak_boat", "minecraft:spruce_boat",
                "minecraft:birch_boat", "minecraft:jungle_boat", "minecraft:dark_oak_boat",
                "minecraft:mangrove_boat", "minecraft:cherry_boat", "minecraft:bamboo_raft");
        recipe.ingredients = new ArrayList<>(items);
        recipe.ingredient_alternatives = new ArrayList<>();
        recipe.ingredient_counts = new ArrayList<>();
        recipe.ingredient_distinct = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            recipe.ingredient_alternatives.add(index == 0 ? boatAlternatives() : List.of());
            recipe.ingredient_counts.add(index + 1);
            recipe.ingredient_distinct.add(index == 0);
        }
        recipe.result = "minecraft:diamond_block";
        recipe.count = 3;
        return recipe;
    }

    /** Nineteen alternatives mirrors the large palette group from the reported UI issue. */
    private static List<String> boatAlternatives() {
        return List.of(
                "minecraft:oak_boat", "minecraft:spruce_boat", "minecraft:birch_boat",
                "minecraft:jungle_boat", "minecraft:dark_oak_boat", "minecraft:mangrove_boat",
                "minecraft:cherry_boat", "minecraft:bamboo_raft", "minecraft:pale_oak_boat",
                "minecraft:oak_chest_boat", "minecraft:spruce_chest_boat", "minecraft:birch_chest_boat",
                "minecraft:jungle_chest_boat", "minecraft:acacia_chest_boat", "minecraft:dark_oak_chest_boat",
                "minecraft:mangrove_chest_boat", "minecraft:cherry_chest_boat",
                "minecraft:bamboo_chest_raft", "minecraft:pale_oak_chest_boat");
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to prepare visual field " + name, error);
        }
    }

    private static int invokeInt(Object target, String name) {
        try {
            var method = target.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            return (int) method.invoke(target);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to inspect visual layout method " + name, error);
        }
    }

    private static void verifyScenario(Minecraft client, String name) {
        Screen current = client.gui.screen();
        if (current == null) {
            findings.add(name + ": no active screen");
            return;
        }
        if (name.equals("03-shaped-alternatives-held") && current instanceof RecipeBuilderScreen builder) {
            Object alternatives = readField(builder, "heldAlternatives");
            if (!(alternatives instanceof List<?> list) || list.size() != 19) {
                findings.add(name + ": carried alternative count is not 19");
            }
        }
        if (name.equals("04-shapeless-nine-four-visible") && current instanceof RecipeBuilderScreen builder) {
            if (invokeInt(builder, "visibleShapelessRows") != 4) {
                findings.add(name + ": shapeless viewport does not expose exactly four rows");
            }
            if (invokeInt(builder, "maxShapelessScroll") != 5) {
                findings.add(name + ": nine ingredients do not produce five scroll steps");
            }
        }
        if (name.equals("07-datapack-options")) {
            var version = (net.minecraft.client.gui.components.EditBox) readField(current, "versionField");
            if (!"26.4".equals(version.getValue())) {
                findings.add(name + ": client datapack target is not 26.4");
            }
            String rendered = client.font.plainSubstrByWidth(Component.translatable(
                    "customrecipe.export.datapack.supported", DatapackExporter.supportedVersions()).getString(), 380);
            int supportedWidth = client.font.width(rendered);
            if (supportedWidth > 380) {
                findings.add(name + ": supported-version text overflows its 380 px content area ("
                        + supportedWidth + " px)");
            }
        }
        if (name.equals("05-save-modal-no-background-hover")) {
            Screen background = (Screen) readField(current, "returnTo");
            if (background.children().stream().anyMatch(child ->
                    child instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.isHovered())) {
                findings.add(name + ": a background widget retained its mouse hover");
            }
        }
        if (name.equals("08-auto-scale-from-4-to-3") && client.options.guiScale().get() != 3) {
            findings.add(name + ": automatic GUI scale did not restore scale 3 at 1080p");
        }
    }

    private static Object readField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to inspect visual field " + name, error);
        }
    }

    private static void finish(Minecraft client, boolean passed, String error) {
        if (!client.isRunning()) return;
        Path result = client.gameDirectory.toPath().resolve("visual-validation-result.json");
        boolean success = passed && findings.isEmpty();
        if (passed && !findings.isEmpty()) error = String.join(" ; ", findings);
        String captures = captured.stream()
                .map(value -> "\"" + value + "\"")
                .reduce((left, right) -> left + "," + right)
                .orElse("");
        String safeError = error.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", " ").replace("\n", " ");
        String findingJson = findings.stream()
                .map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .reduce((left, right) -> left + "," + right)
                .orElse("");
        String json = "{\n  \"status\": \"" + (success ? "PASS" : "FAIL") + "\",\n"
                + "  \"captures\": [" + captures + "],\n"
                + "  \"findings\": [" + findingJson + "],\n"
                + "  \"error\": \"" + safeError + "\"\n}\n";
        try {
            Files.writeString(result, json, StandardCharsets.UTF_8);
        } catch (IOException writeError) {
            System.err.println("[VISUAL TEST] Unable to write result: " + writeError);
        }
        System.out.println("[VISUAL TEST] FINISHED: " + (success ? "PASS" : "FAIL")
                + (error.isBlank() ? "" : " — " + error));
        client.stop();
    }

    private record Scenario(String name, Supplier<Screen> open) {}
}
