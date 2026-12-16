package fr.zazac1.customrecipe.validation;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** The shared menu driver leaves shutdown to its launcher; this probe exits cleanly. */
public final class MenuSmokeStopper implements ClientModInitializer {
    private boolean stopped;
    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (stopped) return;
            var report = client.gameDirectory.toPath().resolve("menu-smoke-result.json");
            if (!Files.isRegularFile(report)) return;
            try {
                var result = JsonParser.parseString(Files.readString(report)).getAsJsonObject();
                if (!result.has("status")) return;
                stopped = true;
                client.stop();
            } catch (Exception incompleteWrite) {
                // Retry a partially written result on the next client tick.
            }
        });
    }
}
