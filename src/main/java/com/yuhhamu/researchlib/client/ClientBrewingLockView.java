package com.yuhhamu.researchlib.client;

import com.yuhhamu.researchlib.network.TreeSyncPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §73.15 (2026-09-12): the brewing counterpart of {@link ClientRecipeLockView} - "is this
 * (ingredient, base potion) combination locked right now, and which node would unlock it" - so JEI
 * can mark a locked brewing recipe the same way it marks a locked crafting recipe.
 *
 * <p>Until now nothing client-side could answer that. {@code ResearchBrewingIndex} is server state
 * (empty on a dedicated-server client, §63's argument for {@link ClientRecipeLockView} applies
 * verbatim), and while the per-node {@code reveals} lists were already synced with brewing entries
 * ({@code TreeSyncPacket.RevealKind#BREWING}, carrying {@code ingredient} + optional
 * {@code base_potion}), nobody inverted them. This class does exactly that inversion and then
 * applies the same OR-across-revealers rule the server's {@code BrewingLockSupport} uses, including
 * its two-key lookup: a bottle is checked against both the specific {@code (ingredient, this base
 * potion)} key and the generic {@code (ingredient, any base potion)} key, because §24.2.1 lets a
 * node declare either shape.</p>
 *
 * <p><b>Known gap, deliberate:</b> {@code TreeSyncPacket} carries no brewing equivalent of
 * {@code recipeLinks} (the representative <em>locking</em> node), so a match that some node locks
 * but no node reveals is invisible here and shows as unlocked in JEI even though the server will
 * refuse it. That is the same §14.2 data slip {@link ClientRecipeLockView} papers over with its
 * {@code recipeLinks} fallback; for brewing the fallback does not exist. Every brewing lock in this
 * repo reveals what it locks, so this does not bite today - it is recorded here rather than
 * silently assumed.</p>
 *
 * <p>Rebuilt from {@link ClientResearchTreeData#apply} on every {@code TreeSyncPacket}; progress is
 * read live from {@link ClientResearchProgress} so finishing the research clears the marker at once.</p>
 */
public final class ClientBrewingLockView {

    /** {@code (ingredient, base_potion, result_potion)}; empty = "any" (§24.2.1, result since §98). */
    public record BrewMatch(ResourceLocation ingredient, Optional<ResourceLocation> basePotion, Optional<ResourceLocation> resultPotion) {
    }

    private static volatile Map<BrewMatch, List<ResourceLocation>> revealers = Map.of();

    static void rebuild(TreeSyncPacket packet) {
        Map<BrewMatch, List<ResourceLocation>> next = new HashMap<>();
        for (TreeSyncPacket.NodeEntry node : packet.nodes()) {
            for (TreeSyncPacket.RevealEntry reveal : node.reveals()) {
                if (reveal.kind() != TreeSyncPacket.RevealKind.BREWING) {
                    continue;
                }
                BrewMatch match = new BrewMatch(reveal.id(), reveal.basePotion(), reveal.resultPotion());
                next.computeIfAbsent(match, key -> new ArrayList<>()).add(node.id());
            }
        }
        Map<BrewMatch, List<ResourceLocation>> frozen = new HashMap<>();
        for (Map.Entry<BrewMatch, List<ResourceLocation>> entry : next.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        revealers = Map.copyOf(frozen);
    }

    /**
     * §81 (2026-10-31, レビュー「ワールド離脈時にクライアント static キャッシュがクリアされない」):
     * drops the cache, called from {@code ClientEventHandler}'s {@code LoggingOut} handler.
     *
     * <p>Same stale-between-worlds problem {@link ClientRecipeLockView#reset} describes, for the brewing side of the JEI overlay.</p>
     */
    public static void reset() {
        revealers = Map.of();
    }

    /** Whether research gates this combination at all (false = brewing it is never research-dependent). */
    public static boolean isGated(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId, Optional<ResourceLocation> resultPotionId) {
        return matchOf(ingredientId, basePotionId, resultPotionId) != null;
    }

    /**
     * Whether this combination is gated and no revealer node is unlocked yet - i.e. whether the
     * brewing stand would currently refuse to even start (§73.14's {@code isBrewable} gate).
     */
    public static boolean isLocked(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId, Optional<ResourceLocation> resultPotionId) {
        BrewMatch match = matchOf(ingredientId, basePotionId, resultPotionId);
        if (match == null) {
            return false;
        }
        for (ResourceLocation nodeId : revealers.getOrDefault(match, List.of())) {
            if (ClientResearchProgress.isUnlocked(nodeId)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The node to point the player at, chosen by the same rule as
     * {@link ClientRecipeLockView#blockingNodeFor}: prefer a still-locked revealer whose own
     * prerequisites are already met, otherwise the first still-locked revealer.
     */
    public static ResourceLocation blockingNodeFor(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId, Optional<ResourceLocation> resultPotionId) {
        BrewMatch match = matchOf(ingredientId, basePotionId, resultPotionId);
        if (match == null) {
            return null;
        }
        ResourceLocation firstLocked = null;
        for (ResourceLocation nodeId : revealers.getOrDefault(match, List.of())) {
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
        return firstLocked;
    }

    /** The display title (translation key) of {@link #blockingNodeFor}'s node, or {@code null}. */
    public static String blockingNodeTitle(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId, Optional<ResourceLocation> resultPotionId) {
        ResourceLocation nodeId = blockingNodeFor(ingredientId, basePotionId, resultPotionId);
        if (nodeId == null) {
            return null;
        }
        TreeSyncPacket.NodeEntry node = ClientResearchTreeData.node(nodeId);
        return node == null ? null : node.title();
    }

    /**
     * The gated key this bottle+ingredient pair falls under, specific key first then the "any base
     * potion" key - mirroring {@code BrewingLockSupport#isBrewLocked}. {@code null} = not gated.
     */
    private static BrewMatch matchOf(ResourceLocation ingredientId, Optional<ResourceLocation> basePotionId, Optional<ResourceLocation> resultPotionId) {
        if (ingredientId == null) {
            return null;
        }
        // §98: specific keys first, then "any" - the four shapes BrewingLockSupport#isBrewLocked checks.
        List<Optional<ResourceLocation>> bases = basePotionId != null && basePotionId.isPresent()
                ? List.of(basePotionId, Optional.empty()) : List.of(Optional.empty());
        List<Optional<ResourceLocation>> results = resultPotionId != null && resultPotionId.isPresent()
                ? List.of(resultPotionId, Optional.empty()) : List.of(Optional.empty());
        for (Optional<ResourceLocation> base : bases) {
            for (Optional<ResourceLocation> result : results) {
                BrewMatch key = new BrewMatch(ingredientId, base, result);
                if (revealers.containsKey(key)) {
                    return key;
                }
            }
        }
        return null;
    }

    private ClientBrewingLockView() {
    }
}
