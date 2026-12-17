package fr.zazac1.customrecipe.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import fr.zazac1.customrecipe.RecipeTarget;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Client presentation only: IDs, configuration data and wire messages stay stable. */
final class UiText {
    private static final Map<String, String> ENGLISH = loadEnglish();
    private UiText() {}

    static String tr(String key, Object... args) {
        String rendered = net.minecraft.network.chat.Component.translatable(key, args).getString();
        if (!key.equals(rendered)) return rendered;
        String fallback = ENGLISH.get(key);
        return fallback == null ? key : String.format(Locale.ROOT, fallback, args);
    }

    static String targetName(RecipeTarget target) {
        return target.isWorld() ? target.displayName() : tr("customrecipe.screen.global_library");
    }

    static Locale locale() { return Locale.forLanguageTag(tr("customrecipe.language_tag")); }

    /** Translate known server/file errors on the receiving client, preserving technical details. */
    static String message(String text) {
        if (text == null) return "";
        for (Map.Entry<String, String> entry : ENGLISH.entrySet()) {
            if (entry.getValue().equals(text)) return tr(entry.getKey());
        }
        return text;
    }

    private static Map<String, String> loadEnglish() {
        Map<String, String> values = new LinkedHashMap<>();
        try (InputStream stream = UiText.class.getResourceAsStream("/assets/customrecipe/lang/en_us.json")) {
            if (stream != null) {
                JsonObject json = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject.class);
                for (Map.Entry<String, com.google.gson.JsonElement> entry : json.entrySet()) values.put(entry.getKey(), entry.getValue().getAsString());
            }
        } catch (Exception ignored) {
            // A missing fallback must not stop the editor from opening.
        }
        return values;
    }
}
