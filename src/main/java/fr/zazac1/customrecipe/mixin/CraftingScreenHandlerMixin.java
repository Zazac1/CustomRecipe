package fr.zazac1.customrecipe.mixin;

import fr.zazac1.customrecipe.CustomRecipeBookSelection;
import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.compat.PolymorphCompat;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.CraftResultInventory;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.crafting.ICraftingRecipe;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.IRecipeType;
import net.minecraft.inventory.container.WorkbenchContainer;
import net.minecraft.inventory.container.Container;
import net.minecraft.world.World;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Optional;

/** Keeps a custom recipe chosen from the green book selected during shift-crafting. */
@Mixin(WorkbenchContainer.class)
abstract class CraftingMenuMixin {
    @ModifyVariable(
            method = "slotChangedCraftingGrid",
            at = @At("STORE"), ordinal = 0
    )
    private static Optional<ICraftingRecipe> customrecipe$keepBookRecipe(
            Optional<ICraftingRecipe> resolved, int containerId, World world, PlayerEntity player,
            CraftingInventory inventory, CraftResultInventory resultContainer) {
        // Polymorph resolves its own selection. The recipe-book bridge updates
        // that selection too, so never overwrite a later choice in its selector.
        if (ModList.get().isLoaded("polymorph")) {
            var root = ConfigLoader.get();
            var worldConfig = ConfigLoader.activeWorldConfig(root);
            if (resolved.isPresent() && (!ConfigLoader.effectiveDisabledRecipes(root, worldConfig).isEmpty()
                    || !ConfigLoader.effectiveDisabledRecipeVariants(root, worldConfig).isEmpty())) {
                var allowed = world.getRecipeManager().getRecipesFor(IRecipeType.CRAFTING, inventory, world);
                // Polymorph can reuse its cached choice without querying the
                // filtered list again. Reject that choice when rules changed.
                Optional<ICraftingRecipe> chosen = allowed.stream()
                        .anyMatch(candidate -> candidate.getId().equals(resolved.get().getId()))
                        ? resolved : allowed.stream().findFirst();
                if (player instanceof ServerPlayerEntity serverPlayer) {
                    PolymorphCompat.filterCachedChoices(serverPlayer, allowed, chosen);
                }
                return chosen;
            }
            return resolved;
        }
        // Minecraft 1.16 passes the menu ID rather than the menu itself here.
        // Only reuse a selection belonging to the player's matching open menu.
        Container handler = player.containerMenu;
        if (handler != null && handler.containerId == containerId
                && handler instanceof CustomRecipeBookSelection selection) {
            IRecipe<?> saved = selection.customrecipe$getBookRecipe();
            if (saved instanceof ICraftingRecipe craftingRecipe
                    && craftingRecipe.matches(inventory, world)
                    && world.getRecipeManager().getRecipesFor(IRecipeType.CRAFTING, inventory, world)
                    .stream().anyMatch(candidate -> candidate.getId().equals(craftingRecipe.getId()))) {
                return Optional.of(craftingRecipe);
            }
        }
        return resolved;
    }
}
