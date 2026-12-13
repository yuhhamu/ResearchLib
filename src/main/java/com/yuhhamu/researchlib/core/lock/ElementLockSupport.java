package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.UUID;

/**
 * Public decision point for {@code research_lib:element} locks (design doc §14.3), consulted by
 * {@link ElementLockEventHandler}. Mirrors
 * {@code core.recipe.ResearchLockedRecipeSupport#isRecipeUnlocked}'s OR-across-revealers shape
 * (§14.2/§14.6): an item/block counts as unlocked for a scope the moment any revealer node is
 * unlocked, and an item/block never declared in any node's {@code locks} is always unlocked
 * (untracked = always allowed, same opt-in principle as the recipe lock system, §12.1).
 */
public final class ElementLockSupport {

    public static boolean isItemLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation itemId) {
        if (!ResearchElementIndex.isItemGated(itemId)) {
            return false;
        }
        for (ItemLockKind kind : ItemLockKind.values()) {
            if (isItemLocked(overworld, scopeKey, itemId, kind)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isItemLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation itemId, ItemLockKind kind) {
        if (!ResearchElementIndex.isItemGated(kind, itemId)) {
            return false;
        }
        return !anyRevealerUnlocked(overworld, scopeKey, ResearchElementIndex.itemRevealersFor(kind, itemId));
    }

    public static boolean isBlockLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation blockId) {
        if (!ResearchElementIndex.isBlockGated(blockId)) {
            return false;
        }
        for (BlockLockKind kind : BlockLockKind.values()) {
            if (isBlockLocked(overworld, scopeKey, blockId, kind)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBlockLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation blockId, BlockLockKind kind) {
        if (!ResearchElementIndex.isBlockGated(kind, blockId)) {
            return false;
        }
        return !anyRevealerUnlocked(overworld, scopeKey, ResearchElementIndex.blockRevealersFor(kind, blockId));
    }

    public static boolean isItemLockedFor(BlockEntity machine, ResourceLocation itemId, ItemLockKind kind) {
        if (itemId == null || !ResearchElementIndex.isItemGated(kind, itemId)
                || !(machine.getLevel() instanceof ServerLevel level) || !ResearchLibServerConfig.enableElementLock()) {
            return false;
        }
        return isItemLocked(level.getServer().overworld(), scopeOf(machine, level), itemId, kind);
    }

    public static boolean isBlockLockedFor(BlockEntity machine, ResourceLocation blockId, BlockLockKind kind) {
        if (blockId == null || !ResearchElementIndex.isBlockGated(kind, blockId)
                || !(machine.getLevel() instanceof ServerLevel level) || !ResearchLibServerConfig.enableElementLock()) {
            return false;
        }
        return isBlockLocked(level.getServer().overworld(), scopeOf(machine, level), blockId, kind);
    }

    private static UUID scopeOf(BlockEntity machine, ServerLevel level) {
        return WhoPutItTherePlacerLookup.placerScopeOf(level, machine.getBlockPos())
                .or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
    }

    private static boolean anyRevealerUnlocked(ServerLevel overworld, UUID scopeKey, List<ResourceLocation> revealers) {
        if (scopeKey == null) {
            return false;
        }
        for (ResourceLocation nodeId : revealers) {
            if (ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                return true;
            }
        }
        return false;
    }

    private ElementLockSupport() {
    }
}
