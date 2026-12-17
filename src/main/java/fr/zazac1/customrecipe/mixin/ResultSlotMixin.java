package fr.zazac1.customrecipe.mixin;

import fr.zazac1.customrecipe.CountedCraftingRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Consumes each configured ingredient amount once when a counted recipe is crafted. */
@Mixin(value = ResultSlot.class, remap = false)
public abstract class ResultSlotMixin {
    @Shadow @Final private CraftingContainer craftSlots;

    @Unique private int[] customrecipe$requiredCounts = new int[0];
    @Unique private RecipeHolder<?> customrecipe$selectedRecipe;

    // Shift-click awards the recipe before onTake and clears ResultContainer's
    // recipeUsed. Remember that exact selection before it is cleared, rather
    // than resolving the first matching recipe again and charging its amounts.
    @Inject(method = "checkTakeAchievements", at = @At("HEAD"), remap = false)
    private void customrecipe$rememberSelectedRecipe(CallbackInfo ci) {
        if (((Slot) (Object) this).container instanceof ResultContainer result
                && result.getRecipeUsed() != null) {
            customrecipe$selectedRecipe = result.getRecipeUsed();
        }
    }

    @Inject(method = "onTake", at = @At("HEAD"), remap = false)
    private void customrecipe$captureRequiredCounts(Player player, ItemStack result, CallbackInfo ci) {
        customrecipe$requiredCounts = new int[0];
        if (!(player.level() instanceof ServerLevel level)) return;
        CraftingInput input = craftSlots.asCraftInput();
        RecipeHolder<?> recipe = ((Slot) (Object) this).container instanceof ResultContainer resultContainer
                && resultContainer.getRecipeUsed() != null
                ? resultContainer.getRecipeUsed() : customrecipe$selectedRecipe;
        if (recipe == null || !(recipe.value() instanceof CraftingRecipe selected)
                || !selected.matches(input, level)) {
            recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
        }
        if (recipe != null && recipe.value() instanceof CountedCraftingRecipe counted) {
            customrecipe$requiredCounts = counted.requiredCounts(input);
        }
    }

    @Redirect(
            method = "onTake",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/CraftingContainer;removeItem(II)Lnet/minecraft/world/item/ItemStack;"),
            remap = false
    )
    private ItemStack customrecipe$consumeConfiguredAmount(CraftingContainer inventory, int slot, int vanillaAmount) {
        int amount = slot >= 0 && slot < customrecipe$requiredCounts.length
                ? customrecipe$requiredCounts[slot] : vanillaAmount;
        return inventory.removeItem(slot, Math.max(vanillaAmount, amount));
    }

    @Inject(method = "onTake", at = @At("RETURN"), remap = false)
    private void customrecipe$clearRequiredCounts(Player player, ItemStack result, CallbackInfo ci) {
        customrecipe$requiredCounts = new int[0];
        customrecipe$selectedRecipe = null;
    }
}
