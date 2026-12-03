package com.yuhhamu.researchlib.core.recipe;

import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import java.util.List;
import java.util.UUID;

/**
 * Public extension point for "cannot actually craft until researched" (design doc §12.1) for
 * ResearchLib-owned/API-integrated blocks and their own menus.
 *
 * <p><b>Scope note (corrected 2026-08-14):</b> this class is for containers/menus that ResearchLib
 * itself owns, or that a dependent mod owns and explicitly calls into this class from — vanilla's
 * {@code CraftingMenu}/{@code FurnaceMenu} and friends never pass a {@code Player} or block position
 * into {@link Recipe#matches}/{@link Recipe#assemble}, so there is no hook point at that level to gate
 * crafting. <b>The vanilla crafting table (2x2/3x3 grid) is nonetheless covered without Mixin</b>: it
 * is handled separately via the {@code doLimitedCrafting} game rule + {@code ServerPlayer}'s own
 * recipe-book unlock state (see {@code core.recipe.VanillaRecipeLockSync} and
 * {@code ModEventHandler#onServerStarting}), which Mojang's own bug tracker (MC-143214) confirms is
 * enforced at the {@code CraftingMenu} level with full player context — this class is not involved in
 * that path at all. <b>Furnace/blast furnace/smoker/campfire are now also covered (design doc §12.5,
 * 2026-08-14)</b>, but via Mixin rather than this class: {@code AbstractFurnaceBlockEntityMixin} gates
 * the shared {@code canBurn} choke point (furnace family), and {@code CampfireBlockEntityMixin} gates
 * {@code cookTick}'s recipe lookup (campfire, lower confidence / opt-in — see its Javadoc), both
 * consulting {@code VanillaStationCraftGate} (itself built on {@link #isRecipeUnlocked}) rather than
 * this class directly. <b>Stonecutter/smithing table are also covered (design doc §12.6,
 * 2026-08-14)</b>, again via Mixin: {@code StonecutterMenuMixin}/{@code SmithingMenuMixin} redirect
 * their menu's {@code assemble} call and consult {@code VanillaMenuCraftGate} (also built on {@link
 * #isRecipeUnlocked}). Unlike the furnace-family/campfire case, these two need no placer-scope
 * tracking at all — {@code StonecutterMenu}/{@code SmithingMenu} are per-player {@code
 * AbstractContainerMenu} instances constructed fresh whenever a player opens the block, so the
 * interacting {@code Player} is already reliably available for the menu's whole lifetime. Mod authors building their
 * own machine menu (which, being their own {@code AbstractContainerMenu} subclass, does have access to
 * the interacting {@code Player} or to a placer-scoped {@code BlockEntity} exactly like
 * {@code ResearchLabBlockEntity} does) should call {@link #isRecipeUnlocked} from their own
 * {@code slotsChanged}/result-slot logic to withhold the result while locked, mirroring how
 * {@code ResearchLabBlockEntity} is placer-scoped.</p>
 *
 * <p><b>§14.6 update:</b> a recipe's unlock status is no longer tied to a single node - {@link
 * ResearchRecipeIndex#revealersFor} may return more than one node id (§14.2's partial-reveal
 * semantics, e.g. two different nodes both able to grant the same recipe via alternate research
 * paths). {@link #isRecipeUnlocked} now ORs across every revealer: the recipe counts as unlocked
 * for a scope the moment <em>any</em> revealer node is unlocked for it.</p>
 */
public final class ResearchLockedRecipeSupport {

    /**
     * True if {@code recipeId} is either not gated by any research node at all (§12.2 — untracked
     * recipes are always craftable), or is gated and at least one revealer node (§14.2/§14.6) is
     * already unlocked for {@code scopeKey}.
     */
    public static boolean isRecipeUnlocked(ServerLevel overworld, UUID scopeKey, ResourceLocation recipeId) {
        if (!ResearchRecipeIndex.isGated(recipeId)) {
            return true;
        }
        // §99: null scope = an actor nobody can name (policy: locked while gated).
        if (scopeKey == null) {
            return false;
        }
        List<ResourceLocation> revealers = ResearchRecipeIndex.revealersFor(recipeId);
        for (ResourceLocation nodeId : revealers) {
            if (ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                return true;
            }
        }
        return false;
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
