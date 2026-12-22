package com.yuhhamu.researchlib.core.compat.ae2;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGridNode;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Molecular Assemblers (AE2's and ExtendedAE's) with a pattern put in by hand and fed by hopper or
 * pipe craft without {@code CraftingService#submitJob}. The pattern's recipe is checked for the
 * assembler's owner. Jobs pushed by the network are not checked here: they were already checked for
 * whoever requested them.
 */
public final class AE2AssemblerGate {

    public static boolean isLocked(Level level, IGridNode node, IPatternDetails pattern) {
        if (!ResearchLibServerConfig.enableAe2CraftingTerminalLock() || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        ResourceLocation recipeId = AE2CraftGate.recipeIdOf(pattern);
        return recipeId != null && AE2CraftGate.isRecipeLocked(serverLevel, AE2CraftGate.scopeOfNode(node), recipeId);
    }

    private AE2AssemblerGate() {
    }
}
