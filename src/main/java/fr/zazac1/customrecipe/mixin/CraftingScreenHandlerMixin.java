package fr.zazac1.customrecipe.mixin;

import fr.zazac1.customrecipe.CustomRecipeMod;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers a book selection without replacing other mods' recipe lookup. */
@Mixin(value = CraftingMenu.class, remap = false)
public abstract class CraftingScreenHandlerMixin {
    @Unique private RecipeHolder<CraftingRecipe> customrecipe$bookRecipe;

    @Inject(method = "finishPlacingRecipe", at = @At("HEAD"), remap = false)
    private void customrecipe$rememberBookRecipe(RecipeHolder<CraftingRecipe> recipe, CallbackInfo ci) {
        customrecipe$bookRecipe = recipe != null && recipe.id().getNamespace().equals(CustomRecipeMod.MOD_ID)
                ? recipe : null;
    }

    @ModifyVariable(method = "slotChangedCraftingGrid", at = @At("HEAD"),
            argsOnly = true, ordinal = 0, remap = false)
    private static RecipeHolder<CraftingRecipe> customrecipe$keepBookRecipe(
            RecipeHolder<CraftingRecipe> requested, AbstractContainerMenu menu, Level world, Player player,
            CraftingContainer inventory, ResultContainer result, RecipeHolder<CraftingRecipe> currentRecipe) {
        if (requested != null || !(menu instanceof CraftingMenu)) return requested;
        CraftingScreenHandlerMixin state = (CraftingScreenHandlerMixin) (Object) menu;
        RecipeHolder<CraftingRecipe> saved = state.customrecipe$bookRecipe;
        if (saved != null && saved.value().matches(inventory.asCraftInput(), world)) return saved;
        state.customrecipe$bookRecipe = null;
        return null;
    }
}
