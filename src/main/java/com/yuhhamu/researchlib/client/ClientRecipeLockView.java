package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * §63 (2026-09-08): the client-side answer to "is this recipe locked right now, and which research
 * node would unlock it" - the two questions the JEI integration (§12.2) needs and that no existing
 * client-side data structure could answer.
 *
 * <p>Why this class exists rather than reusing what was there:</p>
 * <ul>
 *   <li>{@code ResearchRecipeIndex} is <b>server-side</b> static state. On a singleplayer world the
 *       integrated server shares the JVM so it happens to be readable from the client, but on a real
 *       dedicated server it is empty on the client - so anything keyed off it silently does nothing
 *       in multiplayer.</li>
 *   <li>{@link ClientResearchTreeData#nodeForRecipe} is fed by {@code TreeSyncPacket.recipeLinks},
 *       which carries {@code ResearchRecipeIndex}'s <em>representative</em> node - deterministically
 *       the lowest-sorted node that <b>locks</b> the recipe. §14.2 allows a node to lock a recipe
 *       without revealing it, so that node is not necessarily one that would unlock anything. It is
 *       a fine "which corner of the tree does this belong to" pointer and is kept as a last-resort
 *       fallback, but it cannot answer "what should I research".</li>
 * </ul>
 *
 * <p>The real answer is built here from the per-node {@code reveals} lists already synced in
 * {@code TreeSyncPacket.NodeEntry} (§35, the same data {@code ResearchTreeScreen#resolveUnlockRows}
 * renders in the detail panel): inverting them gives {@code recipeId -> every node that actually
 * grants it}, i.e. the client-side mirror of {@code ResearchRecipeIndex#revealersFor}. Lock state is
 * then the same OR-across-revealers rule the server uses in {@code VanillaRecipeLockSync} - unlocked
 * as soon as <em>any</em> revealer node is unlocked.</p>
 *
 * <p>Rebuilt from {@link ClientResearchTreeData#apply} on every {@code TreeSyncPacket} (login,
 * datapack reload, tree enable/disable), so it always describes the trees currently in effect.
 * Progress is <em>not</em> baked in here - {@link #isLocked} consults
 * {@link ClientResearchProgress} live, so a node unlocked mid-session immediately stops showing its
 * recipes as locked without waiting for a tree resync.</p>
 */
public final class ClientRecipeLockView {

    /** {@code recipeId -> representative locking node}, straight from {@code TreeSyncPacket.recipeLinks}. */
    private static volatile Map<ResourceLocation, ResourceLocation> gated = Map.of();
    /** {@code recipeId -> nodes whose reveals actually grant it} (may be empty for a gated recipe). */
    private static volatile Map<ResourceLocation, List<ResourceLocation>> revealers = Map.of();

    static void rebuild(TreeSyncPacket packet) {
        Map<ResourceLocation, ResourceLocation> nextGated = new HashMap<>();
        for (TreeSyncPacket.RecipeLinkEntry link : packet.recipeLinks()) {
            // putIfAbsent, not put: the server sends one entry per recipe today, but a duplicate must
            // never make this throw the way Collectors.toMap would.
            nextGated.putIfAbsent(link.recipeId(), link.nodeId());
        }

        Map<ResourceLocation, List<ResourceLocation>> nextRevealers = new HashMap<>();
        for (TreeSyncPacket.NodeEntry node : packet.nodes()) {
            for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
                if (reveal.kind() == TreeSyncPacket.RevealKind.RECIPE) {
                    nextRevealers.computeIfAbsent(reveal.id(), id -> new ArrayList<>()).add(node.id());
                    // A node may reveal a recipe no node's locks declared (data slip): treat it as
                    // gated anyway so the JEI overlay reflects what unlocking that node would do.
                    nextGated.putIfAbsent(reveal.id(), node.id());
                }
            }
        }

        Map<ResourceLocation, List<ResourceLocation>> frozen = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : nextRevealers.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        gated = Map.copyOf(nextGated);
        revealers = Map.copyOf(frozen);
    }

    /**
     * §81 (2026-10-31, レビュー「ワールド離脈時にクライアント static キャッシュがクリアされない」):
     * drops the cache, called from {@code ClientEventHandler}'s {@code LoggingOut} handler.
     *
     * <p>Nothing cleared this between worlds, so leaving a world mid-research and joining another carried the first world's lock map into the second until a TreeSyncPacket replaced it - JEI drew locked badges for the wrong world's research in the meantime.</p>
     */
    public static void reset() {
        gated = Map.of();
        revealers = Map.of();
    }

    /** Whether any research node gates {@code recipeId} at all (false = never affected by research). */
    public static boolean isGated(ResourceLocation recipeId) {
        return gated.containsKey(recipeId);
    }

    /** Every node whose {@code reveals} grants {@code recipeId} (§14.2 - possibly empty even when gated). */
    public static List<ResourceLocation> revealersFor(ResourceLocation recipeId) {
        return revealers.getOrDefault(recipeId, List.of());
    }

    /**
     * Whether {@code recipeId} is gated and none of its revealer nodes is unlocked for this client's
     * scope - i.e. whether the vanilla crafting grid would currently refuse to produce it (§12.4).
     * A gated recipe with no revealer at all counts as locked: nothing in the enabled trees can
     * grant it, which is precisely the state a player most needs to see flagged.
     */
    public static boolean isLocked(ResourceLocation recipeId) {
        if (!isGated(recipeId)) {
            return false;
        }
        for (ResourceLocation nodeId : revealersFor(recipeId)) {
            if (ClientResearchProgress.isUnlocked(nodeId)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The single node to point the player at for {@code recipeId}, or {@code null} if there is none.
     *
     * <p>Selection rule deliberately matches §62.2 (the action-lock message's "which node is
     * blocking this" pick), so the whole mod names the same node for the same situation: prefer a
     * still-locked revealer whose own prerequisites are already met (= the player can start
     * researching it right now), otherwise the first still-locked revealer, otherwise fall back to
     * {@code TreeSyncPacket.recipeLinks}' representative locking node so the button still lands
     * somewhere sensible for a gated-but-never-revealed recipe. One node is a complete instruction,
     * not a partial one: unlocking any revealer unlocks the recipe (OR-across-revealers).</p>
     */
    public static ResourceLocation blockingNodeFor(ResourceLocation recipeId) {
        ResourceLocation firstLocked = null;
        for (ResourceLocation nodeId : revealersFor(recipeId)) {
            if (ClientResearchTreeData.node(nodeId) == null || ClientResearchProgress.isUnlocked(nodeId)) {
                continue;
            }
            if (!ClientResearchProgress.prerequisitesUnmet(nodeId)) {
                return nodeId;
            }
            if (firstLocked == null) {
                firstLocked = nodeId;
            }
        }
        if (firstLocked != null) {
            return firstLocked;
        }
        ResourceLocation representative = gated.get(recipeId);
        return representative != null && ClientResearchTreeData.node(representative) != null ? representative : null;
    }

    /** The display title (a translation key, as synced) of {@link #blockingNodeFor}'s node, or {@code null}. */
    public static String blockingNodeTitle(ResourceLocation recipeId) {
        ResourceLocation nodeId = blockingNodeFor(recipeId);
        if (nodeId == null) {
            return null;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(nodeId);
        return node == null ? null : node.title();
    }

    private ClientRecipeLockView() {
    }
}
