package fr.zazac1.customrecipe.mixin;

import fr.zazac1.customrecipe.ConfigLoader;
import fr.zazac1.customrecipe.ModConfig;
import fr.zazac1.customrecipe.RecipeVariantRule;
import fr.zazac1.customrecipe.WorldRecipeConfig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Applies disabled recipes and material variants to the 1.21.1 RecipeHolder lookup API. */
@Mixin(value = RecipeManager.class, remap = false)
abstract class RecipeManagerCraftingFilterMixin {
    @Shadow(remap = false) public abstract Collection<RecipeHolder<?>> getRecipes();

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true, remap = false)
    private <I extends net.minecraft.world.item.crafting.RecipeInput, T extends Recipe<I>> void customrecipe$filterFirst(RecipeType<T> type, I input, Level world,
                                                                                       CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        filter(type, input, world, null, cir);
    }

    /**
     * CraftingMenu and RecipeManager.CachedCheck use this preferred-recipe
     * overload in 1.21.1.  Filtering only the three-argument overload left
     * disabled vanilla recipes craftable from the normal in-game grid.
     */
    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true, remap = false)
    private <I extends net.minecraft.world.item.crafting.RecipeInput, T extends Recipe<I>> void customrecipe$filterPreferred(
            RecipeType<T> type, I input, Level world, RecipeHolder<T> preferred,
            CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        filter(type, input, world, preferred, cir);
    }

    /** Keep recipe selectors such as Polymorph from offering disabled candidates. */
    @Inject(method = "getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/List;", at = @At("RETURN"), cancellable = true, remap = false)
    private <I extends net.minecraft.world.item.crafting.RecipeInput, T extends Recipe<I>> void customrecipe$filterCandidates(
            RecipeType<T> type, I input, Level world,
            CallbackInfoReturnable<List<RecipeHolder<T>>> cir) {
        ModConfig root = ConfigLoader.get();
        WorldRecipeConfig worldConfig = ConfigLoader.activeWorldConfig(root);
        List<String> disabledRecipes = ConfigLoader.effectiveDisabledRecipes(root, worldConfig);
        List<RecipeVariantRule> disabledVariants = ConfigLoader.effectiveDisabledRecipeVariants(root, worldConfig);
        if (disabledRecipes.isEmpty() && disabledVariants.isEmpty()) return;
        cir.setReturnValue(cir.getReturnValue().stream()
                .filter(entry -> !blocked(entry, input, disabledRecipes, disabledVariants)).toList());
    }

    private <I extends net.minecraft.world.item.crafting.RecipeInput, T extends Recipe<I>> void filter(
            RecipeType<T> type, I input, Level world, RecipeHolder<T> preferred,
            CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        ModConfig root = ConfigLoader.get();
        WorldRecipeConfig worldConfig = ConfigLoader.activeWorldConfig(root);
        List<String> disabledRecipes = ConfigLoader.effectiveDisabledRecipes(root, worldConfig);
        List<RecipeVariantRule> disabledVariants = ConfigLoader.effectiveDisabledRecipeVariants(root, worldConfig);
        if (disabledRecipes.isEmpty() && disabledVariants.isEmpty()) return;
        // Preserve the book's selected recipe here instead of redirecting the
        // CraftingMenu call that Polymorph also needs to replace. Apply the same
        // disabled-recipe checks to the preferred entry as to every fallback.
        if (preferred != null && type.equals(preferred.value().getType())
                && !blocked(preferred, input, disabledRecipes, disabledVariants)
                && preferred.value().matches(input, world)) {
            cir.setReturnValue(Optional.of(preferred));
            return;
        }
        for (RecipeHolder<?> candidate : getRecipes()) {
            if (!type.equals(candidate.value().getType())) continue;
            @SuppressWarnings("unchecked") RecipeHolder<T> entry = (RecipeHolder<T>) candidate;
            if (!blocked(entry, input, disabledRecipes, disabledVariants) && entry.value().matches(input, world)) {
                cir.setReturnValue(Optional.of(entry));
                return;
            }
        }
        cir.setReturnValue(Optional.empty());
    }

    private static boolean blocked(RecipeHolder<?> entry, net.minecraft.world.item.crafting.RecipeInput input,
                                   List<String> disabledRecipes, List<RecipeVariantRule> disabledVariants) {
        if (disabledRecipes.contains(entry.id().toString())) return true;
        if (!(entry.value() instanceof CraftingRecipe) || !(input instanceof CraftingInput crafting)) return false;
        for (RecipeVariantRule rule : disabledVariants) {
            if (!entry.id().toString().equals(rule.recipe_id)) continue;
            for (int slot = 0; slot < crafting.size(); slot++) {
                ItemStack stack = crafting.getItem(slot);
                if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(rule.material_id)) return true;
            }
        }
        return false;
    }
}
