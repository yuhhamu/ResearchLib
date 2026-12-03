package com.yuhhamu.researchlib.core.lock;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.core.recipe.VanillaRecipeLockSync;
import com.yuhhamu.researchlib.core.tree.ResearchTreeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.function.Predicate;

/**
 * §52 (2026-09-08): single entry point for rebuilding the four server-side lock indices
 * ({@link ResearchRecipeIndex}/{@link ResearchElementIndex}/{@link ResearchActionIndex}/
 * {@link ResearchBrewingIndex}) against the research trees currently enabled for a world, plus
 * the follow-up recipe-book re-sync every online player needs once gating changed. Called from
 * {@code ModEventHandler#onDatapackSync} (login / reload) and {@code /research tree enable|disable}
 * (live tree toggles, which previously never refreshed the indices at all).
 */
public final class LockIndices {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static void rebuildAll(ServerLevel overworld) {
        // §96: KubeJS-style selectors (recipe filters, #tags, @mods) resolve against this server's
        // recipe manager and the now-bound tags; every cached resolution from the previous load is dropped.
        com.yuhhamu.researchlib.core.spec.SpecResolver.prepare(overworld.getServer());
        Predicate<ResourceLocation> enabled = nodeId -> ResearchTreeState.isNodeTreeEnabled(overworld, nodeId);
        ResearchRecipeIndex.rebuild(enabled, overworld.getServer().getRecipeManager()); // §89: recipe_type expansion
        ResearchElementIndex.rebuild(enabled); // §14.3
        ResearchActionIndex.rebuild(enabled); // §14.4
        ResearchBrewingIndex.rebuild(enabled); // §24.2.1
        // §81 (2026-10-31): ゲート集合が確定した直後に「ゲート対象外のクラフトレシピ一覧」を
        // 1回だけ作り直す。これを VanillaRecipeLockSync#syncPlayer のたびに全レシピ走査で
        // 作っていたのが大型modpackでの重さの原因だった。
        VanillaRecipeLockSync.rebuildUngatedCraftingCache(overworld.getServer());
        LOGGER.info("research_lib: lock indices rebuilt - gated recipes={} items={} blocks={} actions={} brewing={}",
                ResearchRecipeIndex.gatedRecipeIds().size(),
                ResearchElementIndex.gatedItemIds().size(),
                ResearchElementIndex.gatedBlockIds().size(),
                ResearchActionIndex.gatedActionIds().size(),
                ResearchBrewingIndex.gatedMatches().size());
    }

    /** Re-converges every online player's vanilla recipe book (§12.4 gate) after gating changed. */
    public static void resyncAllRecipeBooks(MinecraftServer server) {
        if (!ResearchLibServerConfig.enableVanillaCraftingTableLock()) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            VanillaRecipeLockSync.syncPlayer(player);
        }
    }

    private LockIndices() {
    }
}
