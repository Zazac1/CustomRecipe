package fr.zazac1.customrecipe.compat;

import com.illusivesoulworks.polymorph.api.PolymorphApi;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Loaded only when the optional Polymorph mod is present. */
public final class PolymorphCompat {
    private PolymorphCompat() {}

    public static void selectBookRecipe(ServerPlayer player, Recipe<?> recipe) {
        PolymorphApi.common().getRecipeData(player).ifPresent(data -> data.selectRecipe(recipe));
    }

    /** Drop disabled entries even when Polymorph reused its previous input cache. */
    public static void filterCachedChoices(ServerPlayer player, List<CraftingRecipe> allowed,
                                          Optional<CraftingRecipe> chosen) {
        var ids = allowed.stream().map(Recipe::getId).collect(Collectors.toSet());
        PolymorphApi.common().getRecipeData(player).ifPresent(data -> {
            var filtered = new TreeSet<>(data.getRecipesList());
            boolean removed = filtered.removeIf(pair -> !ids.contains(pair.getResourceLocation()));
            boolean changed = !data.getSelectedRecipe().map(Recipe::getId).equals(chosen.map(Recipe::getId));
            if (!removed && !changed) return;
            data.setRecipesList(filtered);
            if (chosen.isPresent()) {
                data.selectRecipe(chosen.get());
            } else {
                data.setFailing(true);
                PolymorphApi.common().getPacketDistributor().sendPlayerSyncS2C(player, filtered, null);
            }
        });
    }
}
