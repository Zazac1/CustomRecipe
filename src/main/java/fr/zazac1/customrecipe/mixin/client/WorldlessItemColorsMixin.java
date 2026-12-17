package fr.zazac1.customrecipe.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.zazac1.customrecipe.CustomRecipeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.block.LeavesBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps world-dependent tint providers from crashing the editor before joining a world. */
@Mixin(value = ItemColors.class, remap = false)
public abstract class WorldlessItemColorsMixin {
    @Unique private static final Set<ResourceLocation> customrecipe$reportedWorldlessColors = ConcurrentHashMap.newKeySet();

    @WrapMethod(method = "getColor", remap = false)
    private int customrecipe$guardWorldlessEditorTint(ItemStack stack, int tintIndex, Operation<Integer> original) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.screen == null
                || !client.screen.getClass().getName().startsWith("fr.zazac1.customrecipe.client.")
                || (client.player != null && client.level != null)) {
            return original.call(stack, tintIndex);
        }
        try {
            // Healthy providers retain their exact colors. Do not cache failures:
            // a provider must resume normally when a world/player becomes available.
            return original.call(stack, tintIndex);
        } catch (NullPointerException error) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (customrecipe$reportedWorldlessColors.add(itemId)) {
                CustomRecipeMod.LOGGER.warn("[CustomRecipe] Using default editor tint for {}: its color provider requires an unavailable world/player ({})",
                        itemId, error.getMessage());
            }
            if (stack.is(Items.BIRCH_LEAVES)) return FoliageColor.getBirchColor();
            if (stack.is(Items.SPRUCE_LEAVES)) return FoliageColor.getEvergreenColor();
            if (stack.is(Items.MANGROVE_LEAVES)) return FoliageColor.getMangroveColor();
            if (stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof LeavesBlock) {
                return FoliageColor.getDefaultColor();
            }
            return -1;
        }
    }
}
