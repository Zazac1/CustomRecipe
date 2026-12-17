package fr.zazac1.customrecipe.validation;

import fr.zazac1.customrecipe.CustomItemCraftingRecipe;
import fr.zazac1.customrecipe.CustomRecipeEntry;
import fr.zazac1.customrecipe.CustomRecipeMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Exercises the exact Fabric serializer payload path activated by JEI. */
public final class FabricRecipeSyncValidation {
    private FabricRecipeSyncValidation() {}

    public static void install() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                RecipeHolder<?> vanillaHolder = server.getRecipeManager().getRecipes().stream()
                        .filter(holder -> holder.value() instanceof CraftingRecipe)
                        .filter(holder -> holder.value().getClass().getSimpleName().equals("ShapedRecipe"))
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("No vanilla shaped recipe found"));
                CraftingRecipe vanillaRecipe = (CraftingRecipe) vanillaHolder.value();
                CustomItemCraftingRecipe wrapped = new CustomItemCraftingRecipe(
                        vanillaRecipe, new CustomRecipeEntry(), Map.of());
                RecipeHolder<CraftingRecipe> wrappedHolder = new RecipeHolder<>(vanillaHolder.id(), wrapped);

                Class<?> entryClass = Class.forName(
                        "net.fabricmc.fabric.impl.recipe.sync.ClientboundRecipeSyncPayload$Entry");
                Constructor<?> constructor = Arrays.stream(entryClass.getDeclaredConstructors())
                        .filter(candidate -> candidate.getParameterCount() == 2)
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("Fabric recipe sync entry constructor not found"));
                constructor.setAccessible(true);
                Object syncEntry = constructor.newInstance(vanillaRecipe.getSerializer(), List.of(wrappedHolder));

                Field recipesField = Arrays.stream(entryClass.getDeclaredFields())
                        .filter(field -> List.class.isAssignableFrom(field.getType()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("Fabric recipe sync list field not found"));
                recipesField.setAccessible(true);
                List<?> syncedRecipes = (List<?>) recipesField.get(syncEntry);
                if (syncedRecipes.size() != 1) {
                    throw new IllegalStateException("Unexpected synced recipe count: " + syncedRecipes.size());
                }
                Object syncedRecipe = ((RecipeHolder<?>) syncedRecipes.getFirst()).value();
                if (syncedRecipe != vanillaRecipe) {
                    throw new IllegalStateException("Custom recipe wrapper reached Fabric's vanilla serializer");
                }
                CustomRecipeMod.LOGGER.info("[CustomRecipe] [RECIPE SYNC TEST] PASS: wrapper replaced by vanilla delegate");
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Fabric recipe sync regression test failed", error);
            }
        });
    }
}
