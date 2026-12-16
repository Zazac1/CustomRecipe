package fr.zazac1.customrecipe.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** File-backed icons survive texture reloads without retaining closed NativeImages. */
final class WorldIconTextures {
    private WorldIconTextures() {}

    static void register(TextureManager manager, Identifier id, Path path) {
        manager.registerProvider(id, new TextureProvider2d() {
            @Override
            public TextureContents prepareState(ResourceManager resources, Identifier location) throws IOException {
                try (InputStream input = Files.newInputStream(path)) {
                    return new TextureContents(NativeImage.read(input), null);
                }
            }
        });
    }
}
