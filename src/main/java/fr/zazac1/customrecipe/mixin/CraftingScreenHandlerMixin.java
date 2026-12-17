package fr.zazac1.customrecipe.mixin;

import fr.zazac1.customrecipe.CustomRecipeBookSelection;
import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.compat.PolymorphCompat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Optional;

/** Keeps a custom recipe chosen from the green book selected during shift-crafting. */
@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin {
    @ModifyVariable(
            method = "slotChangedCraftingGrid",
            at = @At("STORE"), ordinal = 0
    )
    private static Optional<CraftingRecipe> customrecipe$keepBookRecipe(
            Optional<CraftingRecipe> resolved, AbstractContainerMenu handler, Level world, Player player,
            CraftingContainer inventory, ResultContainer resultContainer) {
        // Polymorph resolves its own selection. The recipe-book bridge updates
        // that selection too, so never overwrite a later choice in its selector.
        if (ModList.get().isLoaded("polymorph")) {
            var root = ConfigLoader.get();
            var worldConfig = ConfigLoader.activeWorldConfig(root);
            if (resolved.isPresent() && (!ConfigLoader.effectiveDisabledRecipes(root, worldConfig).isEmpty()
                    || !ConfigLoader.effectiveDisabledRecipeVariants(root, worldConfig).isEmpty())) {
                var allowed = world.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, inventory, world);
                // Polymorph can reuse its cached choice without querying the
                // filtered list again. Reject that choice when rules changed.
                Optional<CraftingRecipe> chosen = allowed.stream()
                        .anyMatch(candidate -> candidate.getId().equals(resolved.get().getId()))
                        ? resolved : allowed.stream().findFirst();
                if (player instanceof ServerPlayer serverPlayer) {
                    PolymorphCompat.filterCachedChoices(serverPlayer, allowed, chosen);
                }
                return chosen;
            }
            return resolved;
        }
        if (handler instanceof CustomRecipeBookSelection selection) {
            Recipe<?> saved = selection.customrecipe$getBookRecipe();
            if (saved instanceof CraftingRecipe craftingRecipe
                    && craftingRecipe.matches(inventory, world)
                    && world.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, inventory, world)
                    .stream().anyMatch(candidate -> candidate.getId().equals(craftingRecipe.getId()))) {
                return Optional.of(craftingRecipe);
            }
        }
        return resolved;
    }
}
