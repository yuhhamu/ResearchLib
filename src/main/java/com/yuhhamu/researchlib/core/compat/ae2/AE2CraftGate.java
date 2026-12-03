package com.yuhhamu.researchlib.core.compat.ae2;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.crafting.pattern.AESmithingTablePattern;
import appeng.crafting.pattern.AEStonecuttingPattern;
import appeng.parts.AEBasePart;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.mixin.AECraftingPatternAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Optional;
import java.util.UUID;

/**
 * AE2 craft gating (design doc §12.8 Phase 3; rewritten in §98, 2026-12-04).
 *
 * <p>§98: the whole crafting plan is checked, not just the requested item, and for every source -
 * the terminal ({@code CraftConfirmMenu}) and automation (crafting cards, interfaces, level
 * emitters, other mods' requesters) all go through {@code CraftingService#submitJob}
 * ({@code AE2CraftingServiceMixin}). A plan with a locked recipe anywhere in it is refused as a whole
 * (user decision). Patterns with a recipe are checked by that recipe: crafting, stonecutting and
 * smithing patterns. Processing patterns have no recipe - the machine they feed is gated by its own
 * gate (furnaces, the Inscriber and Charger, ...).</p>
 *
 * <p>Whose research: a player request uses that player's scope; an automated request uses the
 * owner AE2 recorded for the requesting node (the player who placed it), else the WhoPutItThere
 * placer of its block; with neither it is an unknown actor (§99: shared progress = server-wide,
 * per-player / team progress = locked) - the same rule as furnaces. A {@code null} scope below
 * means that unknown-and-locked case.</p>
 */
public final class AE2CraftGate {

    /** The first locked pattern's output in {@code plan} for {@code scopeKey}, or empty if the plan may run. */
    public static Optional<GenericStack> lockedOutput(ICraftingPlan plan, ServerLevel level, UUID scopeKey) {
        if (ResearchRecipeIndex.gatedRecipeIds().isEmpty()) {
            return Optional.empty();
        }
        ServerLevel overworld = level.getServer().overworld();
        for (IPatternDetails pattern : plan.patternTimes().keySet()) {
            ResourceLocation recipeId = recipeIdOf(pattern);
            if (recipeId != null && ResearchRecipeIndex.isGated(recipeId)
                    && !ResearchLockedRecipeSupport.isRecipeUnlocked(overworld, scopeKey, recipeId)) {
                return Optional.ofNullable(pattern.getPrimaryOutput());
            }
        }
        return Optional.empty();
    }

    /** The recipe a pattern crafts with, or {@code null} (processing patterns, other mods' patterns). */
    static ResourceLocation recipeIdOf(IPatternDetails pattern) {
        if (pattern instanceof AECraftingPattern crafting) {
            Recipe<?> recipe = ((AECraftingPatternAccessor) (Object) crafting).researchlib$getRecipe();
            return recipe == null ? null : recipe.getId();
        }
        if (pattern instanceof AEStonecuttingPattern stonecutting) {
            return stonecutting.getRecipeId();
        }
        if (pattern instanceof AESmithingTablePattern smithing) {
            return smithing.getRecipeId();
        }
        return null;
    }

    /** Whose research an AE2 action uses (see the class doc). */
    public static UUID scopeOf(IActionSource source) {
        Optional<Player> player = source.player();
        if (player.isPresent()) {
            return ResearchScopeResolver.get().resolveScopeKeyForPlayer(player.get().getUUID());
        }
        Optional<IActionHost> host = source.machine();
        if (host.isPresent()) {
            return scopeOfNode(host.get().getActionableNode());
        }
        return unknownScope();
    }

    /** §99: nobody can be named - see {@code ResearchScopeResolver#scopeForUnknownActor}; null = locked while gated. */
    public static UUID unknownScope() {
        return ResearchScopeResolver.get().scopeForUnknownActor().orElse(null);
    }

    /** The node's AE2 owner, else its block's WhoPutItThere placer, else the server-wide scope. */
    public static UUID scopeOfNode(IGridNode node) {
        if (node == null) {
            return unknownScope();
        }
        UUID owner = node.getOwningPlayerProfileId();
        if (owner != null) {
            return ResearchScopeResolver.get().resolveScopeKeyForPlayer(owner);
        }
        Object nodeOwner = node.getOwner();
        BlockEntity blockEntity = nodeOwner instanceof BlockEntity be ? be
                : nodeOwner instanceof AEBasePart part ? part.getBlockEntity() : null;
        if (blockEntity != null && blockEntity.getLevel() instanceof ServerLevel serverLevel) {
            return WhoPutItTherePlacerLookup.placerScopeOf(serverLevel, blockEntity.getBlockPos())
                    .orElseGet(AE2CraftGate::unknownScope);
        }
        return unknownScope();
    }

    /** Whether {@code recipeId} is locked for {@code scopeKey} (fast exit for ungated recipes). */
    public static boolean isRecipeLocked(ServerLevel level, UUID scopeKey, ResourceLocation recipeId) {
        if (recipeId == null || !ResearchRecipeIndex.isGated(recipeId)) {
            return false;
        }
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(level.getServer().overworld(), scopeKey, recipeId);
    }

    private AE2CraftGate() {
    }
}
