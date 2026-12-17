package fr.zazac1.customrecipe.compat;

import top.theillusivec4.polymorph.api.PolymorphApi;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ICraftingRecipe;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Loaded only when the optional Polymorph mod is present. */
public final class PolymorphCompat {
    private PolymorphCompat() {}

    public static void selectBookRecipe(ServerPlayerEntity player, IRecipe<?> recipe) {
        PolymorphApi.common().getRecipeData(player).ifPresent(data -> data.selectRecipe(recipe));
    }

    /** Drop disabled entries even when Polymorph reused its previous input cache. */
    public static void filterCachedChoices(ServerPlayerEntity player, List<ICraftingRecipe> allowed,
                                          Optional<ICraftingRecipe> chosen) {
        var ids = allowed.stream().map(IRecipe::getId).collect(Collectors.toSet());
        PolymorphApi.common().getRecipeData(player).ifPresent(data -> {
            var filtered = new TreeSet<>(data.getRecipesList());
            boolean removed = filtered.removeIf(pair -> !ids.contains(pair.getResourceLocation()));
            boolean changed = !data.getSelectedRecipe().map(IRecipe::getId).equals(chosen.map(IRecipe::getId));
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
