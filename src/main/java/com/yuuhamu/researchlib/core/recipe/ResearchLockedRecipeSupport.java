package com.yuuhamu.researchlib.core.recipe;

import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import java.util.Optional;
import java.util.UUID;

/**
 * Public extension point for "cannot actually craft until researched" (design doc §12.1).
 *
 * <p><b>Important scope note:</b> this can only ever be wired up for containers/menus that ResearchLib
 * itself owns, or that a dependent mod owns and explicitly calls into this class from. Vanilla's
 * {@code CraftingMenu}/{@code FurnaceMenu} and friends never pass a {@code Player} or block position
 * into {@link Recipe#matches}/{@link Recipe#assemble}, so there is no supported (non-Mixin) hook point
 * to gate crafting on a plain vanilla crafting table or furnace — ResearchLib deliberately does not
 * introduce Mixin to work around this (§12.1). Mod authors building their own machine menu (which,
 * being their own {@code AbstractContainerMenu} subclass, does have access to the interacting
 * {@code Player} or to a placer-scoped {@code BlockEntity} exactly like {@code ResearchLabBlockEntity}
 * does) should call {@link #isRecipeUnlocked} from their own {@code slotsChanged}/result-slot logic to
 * withhold the result while locked, mirroring how {@code ResearchLabBlockEntity} is placer-scoped.</p>
 */
public final class ResearchLockedRecipeSupport {

    /**
     * True if {@code recipeId} is either not gated by any research node at all (§12.2 — untracked
     * recipes are always craftable), or is gated and already unlocked for {@code scopeKey}.
     */
    public static boolean isRecipeUnlocked(ServerLevel overworld, UUID scopeKey, ResourceLocation recipeId) {
        Optional<ResourceLocation> nodeId = ResearchRecipeIndex.nodeForRecipe(recipeId);
        return nodeId.isEmpty() || ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId.get());
    }

    /**
     * Convenience for menu {@code slotsChanged}/result-slot implementations: returns {@code result}
     * unchanged if the recipe is unlocked (or untracked), otherwise {@link ItemStack#EMPTY} so the
     * result slot stays empty while the underlying items remain visible/held in the input slots.
     */
    public static ItemStack withholdIfLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation recipeId, ItemStack result) {
        return isRecipeUnlocked(overworld, scopeKey, recipeId) ? result : ItemStack.EMPTY;
    }

    private ResearchLockedRecipeSupport() {
    }
}
