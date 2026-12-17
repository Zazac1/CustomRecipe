package fr.zazac1.customrecipe.validation;

import fr.zazac1.customrecipe.CustomRecipeMod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Development-only menu smoke test shared by every loader and mapping family.
 * It uses reflection so the same source can drive Yarn and Mojang mappings.
 */
public final class MenuSmokeValidation {
    private static final long CLIENT_ACTION_TIMEOUT_SECONDS = 120L;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final Path RESULT = Paths.get("menu-smoke-result.json");

    private MenuSmokeValidation() {}

    public static void install() {
        if (!INSTALLED.compareAndSet(false, true)) return;
        Thread launcher = new Thread(MenuSmokeValidation::openWhenReady, "Custom Recipe menu smoke launcher");
        launcher.setDaemon(true);
        launcher.start();
    }

    private static void openWhenReady() {
        try {
            Object client = waitForClient();
            // Minecraft may create its client instance several seconds before
            // the initial resource reload installs the title screen. Opening our
            // menu earlier lets that final title-screen transition overwrite it.
            waitForStableTitleScreen(client);
            execute(client, () -> openMenu(client));
        } catch (Throwable error) {
            fail("launcher", error);
        }
    }

    private static Object waitForClient() throws Exception {
        Class<?> clientClass;
        try {
            clientClass = Class.forName("net.minecraft.client.MinecraftClient");
        } catch (ClassNotFoundException ignored) {
            clientClass = Class.forName("net.minecraft.client.Minecraft");
        }
        Method getInstance = clientClass.getMethod("getInstance");
        for (int attempt = 0; attempt < 240; attempt++) {
            Object client = getInstance.invoke(null);
            if (client != null) return client;
            Thread.sleep(250L);
        }
        throw new IllegalStateException("Minecraft client instance was not created");
    }

    private static void waitForStableTitleScreen(Object client) throws Exception {
        int stablePolls = 0;
        for (int attempt = 0; attempt < 720; attempt++) {
            AtomicReference<Object> current = new AtomicReference<>();
            executeAndWait(client, () -> {
                try {
                    Object overlay = member(client, "getOverlay");
                    if (overlay == null) overlay = member(client, "overlay");
                    if (overlay == null) current.set(currentScreenUnchecked(client));
                } catch (Exception error) {
                    throw asRuntime(error);
                }
            });
            Object screen = current.get();
            if (screen != null && isTitleScreen(screen)) {
                if (++stablePolls >= 8) return;
            } else {
                stablePolls = 0;
            }
            Thread.sleep(250L);
        }
        throw new IllegalStateException("Minecraft title screen did not remain stable for two seconds");
    }

    private static boolean isTitleScreen(Object screen) {
        String simpleName = screen.getClass().getSimpleName();
        // Mojang mappings used MainMenuScreen through 1.16.5. Newer mappings
        // call the same screen TitleScreen.
        return simpleName.equals("TitleScreen") || simpleName.equals("MainMenuScreen");
    }

    private static void openMenu(Object client) {
        try {
            List<Scenario> scenarios = buildScenarios();
            Thread verifier = new Thread(() -> verifyScreens(client, scenarios),
                    "Custom Recipe menu smoke verifier");
            verifier.setDaemon(true);
            verifier.start();
        } catch (Throwable error) {
            fail("open", error);
            throw asRuntime(error);
        }
    }

    private static void verifyScreens(Object client, List<Scenario> scenarios) {
        try {
            List<String> captures = new ArrayList<>();
            verifyTitleButton(client);
            for (int index = 0; index < scenarios.size(); index++) {
                Scenario scenario = scenarios.get(index);
                executeAndWait(client, () -> {
                    try {
                        setScreen(client, scenario.screen);
                    } catch (Exception error) {
                        throw asRuntime(error);
                    }
                });
                CustomRecipeMod.LOGGER.info("[CustomRecipe] [MENU SMOKE] OPEN {}", scenario.name);
                Thread.sleep(index == 0 ? 2_000L : 1_000L);

                AtomicReference<Path> requestedScreenshot = new AtomicReference<>();
                executeAndWait(client, () -> {
                    Object current = currentScreenUnchecked(client);
                    if (!scenario.type.isInstance(current)) {
                        throw new IllegalStateException(scenario.name + " is no longer active: "
                                + (current == null ? "null" : current.getClass().getName()));
                    }
                    requestedScreenshot.set(requestScreenshot(client, scenario.name));
                });
                Path screenshot = waitForScreenshot(requestedScreenshot.get());
                captures.add(screenshot.toAbsolutePath().normalize().toString());
                CustomRecipeMod.LOGGER.info("[CustomRecipe] [MENU SMOKE] CAPTURE {} screenshot={}",
                        scenario.name, screenshot);
            }
            writeResult("PASS", scenarios.size() + " screens rendered and captured", captures);
            CustomRecipeMod.LOGGER.info("[CustomRecipe] [MENU SMOKE] PASS screens={}", scenarios.size());
        } catch (Throwable error) {
            fail("verifier", error);
        }
    }

    /** Exercise the actual title-screen entry point with no loaded world. */
    private static void verifyTitleButton(Object client) throws Exception {
        executeAndWait(client, () -> {
            try {
                Object title = currentScreen(client);
                if (!isTitleScreen(title)) throw new IllegalStateException("Expected title screen");
                Object children = member(title, "children");
                Object found = null;
                int count = 0;
                for (Object child : (Iterable<?>) children) {
                    Object x = member(child, "getX");
                    Object y = member(child, "getY");
                    if (x == null) x = member(child, "x");
                    if (y == null) y = member(child, "y");
                    if (Integer.valueOf(((Number) member(title, "width")).intValue() - 28).equals(x)
                            && Integer.valueOf(((Number) member(title, "height")).intValue() - 40).equals(y)) {
                        found = child;
                        count++;
                    }
                }
                boolean modMenuLoaded = false;
                try {
                    Class<?> loaderType = Class.forName("net.fabricmc.loader.api.FabricLoader");
                    Object loader = loaderType.getMethod("getInstance").invoke(null);
                    modMenuLoaded = (Boolean) loaderType.getMethod("isModLoaded", String.class).invoke(loader, "modmenu");
                } catch (ClassNotFoundException forge) {
                    // Forge and NeoForge do not install the Fabric Mod Menu integration.
                }
                int expected = modMenuLoaded ? 0 : 1;
                if (count != expected) throw new IllegalStateException("Expected " + expected + " title buttons, got " + count);
                requestScreenshot(client, "00-title-button");
                if (modMenuLoaded) {
                    Class<?> integrationType = Class.forName("fr.zazac1.customrecipe.client.ModMenuIntegration");
                    Object integration = integrationType.getConstructor().newInstance();
                    Object factory = integrationType.getMethod("getModConfigScreenFactory").invoke(integration);
                    Class<?> factoryType = Class.forName("com.terraformersmc.modmenu.api.ConfigScreenFactory");
                    for (Method method : factoryType.getMethods()) {
                        if (method.getName().equals("create") && method.getParameterCount() == 1) {
                            setScreen(client, method.invoke(factory, title));
                            break;
                        }
                    }
                } else {
                    Method press = null;
                    for (Method method : found.getClass().getMethods()) {
                        if (method.getName().equals("onPress") && method.getParameterCount() <= 1) {
                            press = method;
                            break;
                        }
                    }
                    if (press == null) throw new NoSuchMethodException("Button.onPress");
                    if (press.getParameterCount() == 0) press.invoke(found);
                    else press.invoke(found, new Object[] { null });
                }
                Object editor = currentScreen(client);
                if (!editor.getClass().getSimpleName().equals("ConfigScreen"))
                    throw new IllegalStateException("Title button did not open ConfigScreen");
                if (!Boolean.FALSE.equals(member(editor, "targetLocked")))
                    throw new IllegalStateException("Title editor must allow target selection");
                if (member(editor, "parent") != title)
                    throw new IllegalStateException("Title editor lost its parent screen");
                try {
                    editor.getClass().getMethod("onClose").invoke(editor);
                } catch (NoSuchMethodException yarn) {
                    editor.getClass().getMethod("close").invoke(editor);
                }
                if (currentScreen(client) != title)
                    throw new IllegalStateException("Closing title editor did not restore title screen");
                CustomRecipeMod.LOGGER.info("[CustomRecipe] [TITLE BUTTON] PASS open, target selection, return");
            } catch (Exception error) {
                throw asRuntime(error);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Scenario> buildScenarios() throws Exception {
        Object root = construct("fr.zazac1.customrecipe.client.ConfigScreen", new Object[] { null });
        Object config = member(root, "baseConfig");
        if (config == null) throw new IllegalStateException("ConfigScreen config is unavailable");

        Object recipe = Class.forName("fr.zazac1.customrecipe.CustomRecipeEntry").getConstructor().newInstance();
        setField(recipe, "id", "menu_smoke_recipe");
        setField(recipe, "type", "shapeless");
        setField(recipe, "result", "minecraft:diamond");
        setField(recipe, "count", 1);
        ((List<String>) member(recipe, "ingredients")).add("minecraft:stone");
        ((List<List<String>>) member(recipe, "ingredient_alternatives"))
                .add(new ArrayList<>(Arrays.asList("minecraft:cobblestone", "minecraft:andesite")));
        ((List<Integer>) member(recipe, "ingredient_counts")).add(1);
        ((List<Boolean>) member(recipe, "ingredient_distinct")).add(false);
        ((List<Object>) member(root, "recipes")).add(recipe);

        Object item = Class.forName("fr.zazac1.customrecipe.CustomItemEntry").getConstructor().newInstance();
        setField(item, "id", "menu_smoke_item");
        setField(item, "name", "Menu Smoke Item");
        setField(item, "item_id", "minecraft:stone");
        ((List<Object>) member(root, "customItems")).add(item);

        Object recipes = construct("fr.zazac1.customrecipe.client.CustomRecipesScreen", root);
        Object builder = construct("fr.zazac1.customrecipe.client.RecipeBuilderScreen", root, recipe, 0);
        Object recipeWorlds = construct("fr.zazac1.customrecipe.client.RecipeWorldsScreen", root, recipes, 0);
        Object customItems = construct("fr.zazac1.customrecipe.client.CustomItemsScreen", root);
        Object vanillaRecipes = construct("fr.zazac1.customrecipe.client.VanillaRecipesScreen", root, true);
        Object vanillaInfo = construct("fr.zazac1.customrecipe.VanillaRecipePage$VanillaRecipeInfo",
                "minecraft:stonecutting", "minecraft:stone",
                Arrays.asList("minecraft:cobblestone"), 1, 1, true, false);

        List<Scenario> scenarios = new ArrayList<>();
        scenarios.add(scenario("01-config", root));
        scenarios.add(scenario("02-mod-settings",
                construct("fr.zazac1.customrecipe.client.ModSettingsScreen", root)));
        scenarios.add(scenario("03-custom-recipes", recipes));
        scenarios.add(scenario("04-recipe-builder", builder));
        scenarios.add(scenario("05-ingredient-alternatives",
                construct("fr.zazac1.customrecipe.client.IngredientAlternativesScreen", builder,
                        "minecraft:stone", new ArrayList<>(Arrays.asList("minecraft:cobblestone")))));
        scenarios.add(scenario("06-recipe-target-select",
                construct("fr.zazac1.customrecipe.client.RecipeTargetSelectScreen", root)));
        scenarios.add(scenario("07-recipe-worlds", recipeWorlds));
        scenarios.add(scenario("08-world-recipes", worldRecipesScreen(root, recipeWorlds)));
        scenarios.add(scenario("09-custom-items", customItems));
        scenarios.add(scenario("10-rename-custom-item",
                construct("fr.zazac1.customrecipe.client.RenameCustomItemScreen", customItems, item)));
        scenarios.add(scenario("11-vanilla-recipes", vanillaRecipes));
        scenarios.add(scenario("12-vanilla-recipe-details",
                construct("fr.zazac1.customrecipe.client.VanillaRecipeDetailsScreen", vanillaRecipes, vanillaInfo)));
        scenarios.add(scenario("13-server-json",
                construct("fr.zazac1.customrecipe.client.ServerJsonScreen", root, config)));
        scenarios.add(scenario("14-export-format",
                construct("fr.zazac1.customrecipe.client.ExportFormatScreen", root)));
        scenarios.add(scenario("15-datapack-export",
                construct("fr.zazac1.customrecipe.client.DatapackExportScreen", root, root)));
        Object imported = Class.forName("fr.zazac1.customrecipe.ModConfig").getConstructor().newInstance();
        scenarios.add(scenario("16-import-configuration",
                construct("fr.zazac1.customrecipe.client.ImportConfigurationScreen", root, imported, 1, 1)));
        scenarios.add(scenario("17-import-global-library",
                construct("fr.zazac1.customrecipe.client.ImportGlobalLibraryScreen", root, recipes, 1)));
        Runnable noOp = () -> {};
        scenarios.add(scenario("18-save-changes",
                construct("fr.zazac1.customrecipe.client.SaveChangesScreen", root, noOp, noOp)));
        return scenarios;
    }

    private static Object worldRecipesScreen(Object root, Object recipeWorlds) throws Exception {
        String className = "fr.zazac1.customrecipe.client.WorldRecipesScreen";
        try {
            return construct(className, root, recipeWorlds, null);
        } catch (NoSuchMethodException ignored) {
            return construct(className, root, recipeWorlds, "menu-smoke-world", "Menu Smoke World");
        }
    }

    private static Scenario scenario(String name, Object screen) {
        return new Scenario(name, screen.getClass(), screen);
    }

    private static Object construct(String className, Object... arguments) throws Exception {
        Class<?> type = Class.forName(className);
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            Class<?>[] parameterTypes = constructor.getParameterTypes();
            if (parameterTypes.length != arguments.length) continue;
            boolean compatible = true;
            for (int index = 0; index < arguments.length; index++) {
                if (!isCompatible(parameterTypes[index], arguments[index])) {
                    compatible = false;
                    break;
                }
            }
            if (!compatible) continue;
            constructor.setAccessible(true);
            return constructor.newInstance(arguments);
        }
        throw new NoSuchMethodException(className + " constructor with " + arguments.length + " arguments");
    }

    private static boolean isCompatible(Class<?> type, Object value) {
        if (value == null) return !type.isPrimitive();
        if (type.isInstance(value)) return true;
        if (!type.isPrimitive()) return false;
        return (type == int.class && value instanceof Integer)
                || (type == boolean.class && value instanceof Boolean)
                || (type == long.class && value instanceof Long)
                || (type == double.class && value instanceof Double)
                || (type == float.class && value instanceof Float);
    }

    private static Object currentScreenUnchecked(Object client) {
        try {
            return currentScreen(client);
        } catch (Exception error) {
            throw asRuntime(error);
        }
    }

    private static void executeAndWait(Object client, Runnable action) throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        execute(client, () -> {
            try {
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                finished.countDown();
            }
        });
        if (!finished.await(CLIENT_ACTION_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Minecraft client thread did not execute the menu validation within "
                    + CLIENT_ACTION_TIMEOUT_SECONDS + " seconds");
        }
        if (failure.get() != null) throw asRuntime(failure.get());
    }

    private static Path requestScreenshot(Object client, String scenarioName) {
        try {
            Path gameDirectory = Paths.get(".").toAbsolutePath().normalize();
            Path screenshotDirectory = gameDirectory.resolve("screenshots");
            Files.createDirectories(screenshotDirectory);
            String fileName = "menu-smoke-" + scenarioName + ".png";
            Path expectedScreenshot = screenshotDirectory.resolve(fileName);
            Files.deleteIfExists(expectedScreenshot);

            Object framebuffer = framebuffer(client);
            Object window = member(client, "getWindow");
            int width = integerMember(window, "getWidth", 1);
            int height = integerMember(window, "getHeight", 1);
            String[] screenshotClasses = {
                    "net.minecraft.client.Screenshot",
                    "net.minecraft.client.util.ScreenshotRecorder",
                    "net.minecraft.client.ScreenshotRecorder",
                    "net.minecraft.client.renderer.ScreenShotHelper",
                    "net.minecraft.util.ScreenShotHelper"
            };
            Throwable lastFailure = null;
            for (String className : screenshotClasses) {
                Class<?> screenshotClass;
                try {
                    screenshotClass = Class.forName(className);
                } catch (ClassNotFoundException ignored) {
                    continue;
                }
                for (Method method : screenshotClass.getMethods()) {
                    if (!Modifier.isStatic(method.getModifiers())) continue;
                    if (!method.getName().equals("grab") && !method.getName().equals("saveScreenshot")) continue;
                    Object[] arguments = screenshotArguments(method.getParameterTypes(), gameDirectory,
                            fileName, framebuffer, width, height);
                    if (arguments == null) continue;
                    try {
                        method.invoke(null, arguments);
                        return expectedScreenshot;
                    } catch (Throwable error) {
                        lastFailure = error;
                    }
                }
            }
            throw new IllegalStateException("No compatible Minecraft screenshot method", lastFailure);
        } catch (Throwable error) {
            throw asRuntime(error);
        }
    }

    private static Object[] screenshotArguments(Class<?>[] parameterTypes, Path gameDirectory,
            String fileName, Object framebuffer, int width, int height) {
        Object[] arguments = new Object[parameterTypes.length];
        int integerCount = 0;
        boolean hasDirectory = false;
        boolean hasName = false;
        boolean hasFramebuffer = false;
        boolean hasCallback = false;
        for (int index = 0; index < parameterTypes.length; index++) {
            Class<?> type = parameterTypes[index];
            if (type == java.io.File.class) {
                arguments[index] = gameDirectory.toFile();
                hasDirectory = true;
            } else if (type == Path.class) {
                arguments[index] = gameDirectory;
                hasDirectory = true;
            } else if (type == String.class) {
                arguments[index] = fileName;
                hasName = true;
            } else if (type == int.class || type == Integer.class) {
                arguments[index] = integerCount++ == 0 ? width : height;
            } else if (Consumer.class.isAssignableFrom(type)) {
                arguments[index] = (Consumer<Object>) message -> {};
                hasCallback = true;
            } else if (type.isInstance(framebuffer)) {
                arguments[index] = framebuffer;
                hasFramebuffer = true;
            } else {
                return null;
            }
        }
        if (integerCount == 1) {
            for (int index = 0; index < parameterTypes.length; index++) {
                if (parameterTypes[index] == int.class || parameterTypes[index] == Integer.class) {
                    arguments[index] = 1;
                }
            }
        }
        return hasDirectory && hasName && hasFramebuffer && hasCallback ? arguments : null;
    }

    private static Object framebuffer(Object client) throws Exception {
        for (String name : new String[] { "getFramebuffer", "getMainRenderTarget", "framebuffer", "mainRenderTarget" }) {
            Object value = member(client, name);
            if (value != null) return value;
        }
        Object renderer = member(client, "gameRenderer");
        if (renderer != null) {
            for (String name : new String[] { "mainRenderTarget", "getMainRenderTarget", "getFramebuffer" }) {
                Object value = member(renderer, name);
                if (value != null) return value;
            }
        }
        throw new NoSuchFieldException("Minecraft framebuffer/render target");
    }

    private static int integerMember(Object target, String name, int fallback) {
        if (target == null) return fallback;
        try {
            Object value = member(target, name);
            return value instanceof Number ? ((Number) value).intValue() : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static Path waitForScreenshot(Path screenshot) throws Exception {
        if (screenshot == null) throw new IllegalStateException("Screenshot path was not reported");
        for (int attempt = 0; attempt < 200; attempt++) {
            if (Files.isRegularFile(screenshot) && Files.size(screenshot) > 0L) return screenshot;
            Thread.sleep(50L);
        }
        throw new IllegalStateException("Minecraft did not produce " + screenshot);
    }

    private static void execute(Object client, Runnable action) throws Exception {
        for (Method method : client.getClass().getMethods()) {
            if (method.getName().equals("execute") && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isAssignableFrom(Runnable.class)) {
                method.invoke(client, action);
                return;
            }
        }
        throw new NoSuchMethodException(client.getClass().getName() + "#execute(Runnable)");
    }

    private static void setScreen(Object client, Object screen) throws Exception {
        if (invokeScreenSetter(client, screen)) return;
        Object gui = member(client, "gui");
        if (gui != null && invokeScreenSetter(gui, screen)) return;
        throw new NoSuchMethodException("No compatible setScreen method on Minecraft or its GUI facade");
    }

    private static boolean invokeScreenSetter(Object target, Object screen) throws Exception {
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals("setScreen") || method.getParameterCount() != 1) continue;
            if (!method.getParameterTypes()[0].isAssignableFrom(screen.getClass())) continue;
            method.invoke(target, screen);
            return true;
        }
        return false;
    }

    private static Object currentScreen(Object client) throws Exception {
        Object value = member(client, "currentScreen");
        if (value == null) value = member(client, "screen");
        if (value != null) return value;
        Object gui = member(client, "gui");
        if (gui == null) return null;
        value = member(gui, "screen");
        if (value == null) value = member(gui, "currentScreen");
        return value;
    }

    private static Object member(Object target, String name) throws Exception {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == 0
                    && !Modifier.isStatic(method.getModifiers())) {
                return method.invoke(target);
            }
        }
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                // Try the superclass.
            }
        }
        return null;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                // Try the superclass.
            }
        }
        throw new NoSuchFieldException(target.getClass().getName() + "." + name);
    }

    private static void fail(String phase, Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        String details = phase + ": " + cause.getClass().getName() + ": " + cause.getMessage();
        writeResult("FAIL", details);
        CustomRecipeMod.LOGGER.error("[CustomRecipe] [MENU SMOKE] FAIL " + details, cause);
    }

    private static void writeResult(String status, String details) {
        writeResult(status, details, Collections.emptyList());
    }

    private static void writeResult(String status, String details, List<String> screenshots) {
        StringBuilder json = new StringBuilder("{\n  \"status\": \"")
                .append(escape(status)).append("\",\n  \"details\": \"")
                .append(escape(details)).append("\",\n  \"screenshots\": [");
        for (int index = 0; index < screenshots.size(); index++) {
            if (index > 0) json.append(',');
            json.append("\n    \"").append(escape(screenshots.get(index))).append("\"");
        }
        if (!screenshots.isEmpty()) json.append('\n');
        json.append("  ]\n}\n");
        try {
            Files.write(RESULT, json.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception error) {
            CustomRecipeMod.LOGGER.error("[CustomRecipe] [MENU SMOKE] Could not write result", error);
        }
    }

    private static String escape(String value) {
        return String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n");
    }

    private static RuntimeException asRuntime(Throwable error) {
        return error instanceof RuntimeException ? (RuntimeException) error : new RuntimeException(error);
    }

    private static final class Scenario {
        private final String name;
        private final Class<?> type;
        private final Object screen;

        private Scenario(String name, Class<?> type, Object screen) {
            this.name = name;
            this.type = type;
            this.screen = screen;
        }
    }
}
