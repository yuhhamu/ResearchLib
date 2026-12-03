package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.data.ResolvedResearchGraph;
import com.yuhhamu.researchlib.core.lock.ActionLockTarget;
import com.yuhhamu.researchlib.core.lock.BrewingLockTarget;
import com.yuhhamu.researchlib.core.lock.ElementLockTarget;
import com.yuhhamu.researchlib.core.lock.LockTarget;
import com.yuhhamu.researchlib.core.lock.RecipeLockTarget;
import com.yuhhamu.researchlib.core.lock.RecipeTypeLockTarget;
import com.mojang.serialization.JsonOps;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.progress.ScopeProgress;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuhhamu.researchlib.core.tree.ResearchTreeLayout;
import com.yuhhamu.researchlib.core.tree.ResearchTreeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 設訁Eoc §6.9「クライアントへの同期、E custom S2C sync + C2S action packets. */
public final class NetworkHandler {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ResearchLib.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, SyncProgressPacket.class, SyncProgressPacket::encode, SyncProgressPacket::decode,
                SyncProgressPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, TreeSyncPacket.class, TreeSyncPacket::encode, TreeSyncPacket::decode,
                TreeSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, SelectNodePacket.class, SelectNodePacket::encode, SelectNodePacket::decode,
                SelectNodePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, EnqueueNodePacket.class, EnqueueNodePacket::encode, EnqueueNodePacket::decode,
                EnqueueNodePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, DequeueNodePacket.class, DequeueNodePacket::encode, DequeueNodePacket::decode,
                DequeueNodePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ReorderQueuePacket.class, ReorderQueuePacket::encode, ReorderQueuePacket::decode,
                ReorderQueuePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, RequestSyncPacket.class, RequestSyncPacket::encode, RequestSyncPacket::decode,
                RequestSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, CrankBenchPacket.class, CrankBenchPacket::encode, CrankBenchPacket::decode,
                CrankBenchPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // §6.12
        CHANNEL.registerMessage(id++, StartBenchQtePacket.class, StartBenchQtePacket::encode, StartBenchQtePacket::decode,
                StartBenchQtePacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // §6.12 QTE
        CHANNEL.registerMessage(id++, NodeUnlockToastPacket.class, NodeUnlockToastPacket::encode, NodeUnlockToastPacket::decode,
                NodeUnlockToastPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // §15.3
        CHANNEL.registerMessage(id++, LockStatusSyncPacket.class, LockStatusSyncPacket::encode, LockStatusSyncPacket::decode,
                LockStatusSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // §28
        CHANNEL.registerMessage(id++, RequestLockStatusPacket.class, RequestLockStatusPacket::encode, RequestLockStatusPacket::decode,
                RequestLockStatusPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // §31
        CHANNEL.registerMessage(id++, EditorSyncPacket.class, EditorSyncPacket::encode, EditorSyncPacket::decode,
                EditorSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // research node editor
        CHANNEL.registerMessage(id++, RequestEditorDataPacket.class, RequestEditorDataPacket::encode, RequestEditorDataPacket::decode,
                RequestEditorDataPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // research node editor
        CHANNEL.registerMessage(id++, SaveEditorDataPacket.class, SaveEditorDataPacket::encode, SaveEditorDataPacket::decode,
                SaveEditorDataPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // research node editor
        CHANNEL.registerMessage(id++, EditorSaveResultPacket.class, EditorSaveResultPacket::encode, EditorSaveResultPacket::decode,
                EditorSaveResultPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // research node editor
        CHANNEL.registerMessage(id++, CreativeUnlockNodePacket.class, CreativeUnlockNodePacket::encode, CreativeUnlockNodePacket::decode,
                CreativeUnlockNodePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // §58 creative instant unlock
        CHANNEL.registerMessage(id++, CreativeRelockNodePacket.class, CreativeRelockNodePacket::encode, CreativeRelockNodePacket::decode,
                CreativeRelockNodePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // §63 creative relock
        // §81 [14] (2026-10-31): the only packet registered without a NetworkDirection, so Forge did
        // not refuse a client-bound ToggleRepeatPacket - a server could be made to run this C2S
        // handler's logic from a packet it sent itself, and the handler's getSender() would be null.
        CHANNEL.registerMessage(id++, ToggleRepeatPacket.class, ToggleRepeatPacket::encode, ToggleRepeatPacket::decode,
                ToggleRepeatPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER)); // §72
        CHANNEL.registerMessage(id++, ResearchEtaPacket.class, ResearchEtaPacket::encode, ResearchEtaPacket::decode,
                ResearchEtaPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // §69 (F-4) completion estimate
        CHANNEL.registerMessage(id++, BenchQteResultPacket.class, BenchQteResultPacket::encode, BenchQteResultPacket::decode,
                BenchQteResultPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // 2026-09-11 QTE hit/miss feedback
        CHANNEL.registerMessage(id, ResearchNoticePacket.class, ResearchNoticePacket::encode, ResearchNoticePacket::decode,
                ResearchNoticePacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // 2026-09-11 inline refusal notice
    }

    /** §69 (F-4): pushes the current completion estimate to {@code player} - see
     * {@code ResearchEtaTracker} for when and how often this is called. */
    public static void sendEta(ServerPlayer player, ResearchEtaPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /**
     * §81 [10] (2026-10-31): the last {@link SyncProgressPacket} each online player was actually
     * sent, so an identical snapshot costs nothing. Same shape and rationale as
     * {@code ResearchEtaTracker.LAST_SENT}.
     *
     * <p>This is what makes the §81 [1] fix affordable. {@code ResearchProgressStore} now pushes a
     * snapshot from every mutation path (queue change, unlock, revoke), and a single research
     * completion legitimately passes through two or three of them in one tick; without this map that
     * would be two or three full snapshots - the whole unlocked set plus every node's progress - for
     * one event. It also defuses the C2S amplification the reviewer flagged: a client spamming
     * {@code SelectNodePacket} for a node that is already the queue head produces a byte-identical
     * snapshot, which is now simply not sent.</p>
     */
    private static final java.util.Map<UUID, SyncProgressPacket> LAST_PROGRESS_SENT = new java.util.HashMap<>();

    /**
     * §81 [10]: last server tick each player had a queue-mutating C2S packet accepted - see
     * {@link #allowQueueAction(ServerPlayer)}.
     */
    private static final java.util.Map<UUID, Long> LAST_QUEUE_ACTION_TICK = new java.util.HashMap<>();

    /** §81 [10]: minimum server ticks between two accepted queue actions from one player. A human
     * drag/click cannot exceed this; a scripted client can. */
    private static final int QUEUE_ACTION_INTERVAL_TICKS = 2;

    /**
     * §81 [10]: per-player rate limit for the C2S queue packets
     * ({@code SelectNodePacket}/{@code EnqueueNodePacket}/{@code DequeueNodePacket}/
     * {@code ReorderQueuePacket}/{@code ToggleRepeatPacket}). Each of those used to re-derive the
     * scope, mutate the queue and broadcast a full snapshot on every packet, with no check that
     * anything had changed and no interval - so a modified client could have the server build and
     * fan out a complete progress snapshot 20 times a second per player.
     *
     * @return {@code true} if this action may proceed
     */
    public static boolean allowQueueAction(ServerPlayer player) {
        long now = player.getServer().overworld().getGameTime();
        Long last = LAST_QUEUE_ACTION_TICK.get(player.getUUID());
        if (last != null && now >= last && now - last < QUEUE_ACTION_INTERVAL_TICKS) {
            return false;
        }
        LAST_QUEUE_ACTION_TICK.put(player.getUUID(), now);
        return true;
    }

    /** §81: drops a disconnecting player's cached snapshot / rate-limit entry. Safe to call for a
     * player that was never tracked. */
    public static void forgetPlayer(UUID playerId) {
        LAST_PROGRESS_SENT.remove(playerId);
        LAST_QUEUE_ACTION_TICK.remove(playerId);
    }

    public static void syncToPlayer(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        // Deliberately NOT de-duplicated: this is the login / explicit-RequestSyncPacket path, i.e.
        // exactly the case where the client's state may be wrong for reasons the server cannot see.
        SyncProgressPacket packet = SyncProgressPacket.of(progress);
        LAST_PROGRESS_SENT.put(player.getUUID(), packet);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), buildTreeSyncPacket(overworld));
    }

    public static void syncToScope(ServerLevel overworld, UUID scopeKey) {
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        SyncProgressPacket packet = SyncProgressPacket.of(progress);
        List<ServerPlayer> players = overworld.getServer().getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            if (!scopeKey.equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                continue;
            }
            // §81 [10]: skip a player whose last snapshot is identical - see LAST_PROGRESS_SENT.
            if (packet.equals(LAST_PROGRESS_SENT.get(player.getUUID()))) {
                continue;
            }
            LAST_PROGRESS_SENT.put(player.getUUID(), packet);
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
        if (LAST_PROGRESS_SENT.size() > players.size()) {
            LAST_PROGRESS_SENT.keySet().retainAll(players.stream().map(ServerPlayer::getUUID).toList());
        }
    }

    /** §15.3: fires the one-shot unlock toast for {@code nodeId} on {@code player}'s client. */
    public static void sendNodeUnlockToast(ServerPlayer player, ResourceLocation nodeId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new NodeUnlockToastPacket(nodeId));
    }

    /** §28: sends the lock-status snapshot to {@code player}, which also opens {@code ResearchLockStatusScreen} client-side. */
    public static void sendLockStatus(ServerPlayer player, LockStatusSyncPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    private static final Gson EDITOR_GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Research node editor: sends the editor data snapshot to {@code player} (opens/refreshes {@code ResearchNodeEditorScreen} client-side). */
    public static void sendEditorSync(ServerPlayer player, EditorSyncPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** Research node editor: reports the result of a {@link SaveEditorDataPacket} to {@code player}. */
    public static void sendEditorSaveResult(ServerPlayer player, EditorSaveResultPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /**
     * Research node editor: snapshots every currently-loaded raw {@link ResearchNode} as canonical
     * {@code ResearchNode.CODEC}-encoded JSON text (see {@link EditorSyncPacket}'s Javadoc for why
     * JSON text rather than a bespoke binary field schema). Deliberately reads {@link
     * ResearchDataManager#nodes()} (the raw loaded map) rather than {@link
     * ResearchDataManager#graph()} - unlike {@link #buildTreeSyncPacket}, the editor must be able to
     * see and fix a node that is currently excluded for a prerequisite cycle, not have it silently
     * omitted.
     */
    public static EditorSyncPacket buildEditorSyncPacket() {
        List<EditorSyncPacket.NodeEntry> nodeEntries = ResearchDataManager.nodes().entrySet().stream()
                .map(e -> {
                    JsonElement encoded = ResearchNode.CODEC.encodeStart(JsonOps.INSTANCE, e.getValue()).result().orElse(null);
                    String json = encoded != null ? EDITOR_GSON.toJson(encoded) : "{}";
                    return new EditorSyncPacket.NodeEntry(e.getKey(), json);
                }).toList();
        List<ResourceLocation> categories = ResearchDataManager.trees().keySet().stream().sorted().toList();
        List<ResourceLocation> currencies = ResearchDataManager.currencies().keySet().stream().sorted().toList();
        return new EditorSyncPacket(nodeEntries, categories, currencies);
    }

    /** §6.12 QTE: announces an upcoming bench crank timing challenge to {@code player}. 2026-09-11:
     * sent {@code leadTicks} ticks BEFORE the scoreable window opens, so the client can telegraph it. */
    public static void sendStartBenchQte(ServerPlayer player, long telegraphGameTime, int leadTicks, int displayTicks,
                                         int hitStartTick, int hitEndTick) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new StartBenchQtePacket(telegraphGameTime, leadTicks, displayTicks, hitStartTick, hitEndTick));
    }

    /** 2026-09-11: reports whether {@code player}'s crank click landed inside the QTE hit zone. */
    public static void sendBenchQteResult(ServerPlayer player, boolean hit) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new BenchQteResultPacket(hit));
    }

    /**
     * 2026-09-11: sends a refusal/explanation line to {@code player}, letting the client choose
     * between the research tree screen's own inline toast and the vanilla action bar - see
     * {@link ResearchNoticePacket}. A {@code null}/empty key sends nothing.
     */
    public static void sendResearchNotice(ServerPlayer player, String messageKey) {
        if (messageKey == null || messageKey.isEmpty()) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ResearchNoticePacket(messageKey));
    }

    /** Broadcasts the tree definitions/layout to every online player; call after a data reload. */
    public static void broadcastTreeSync(MinecraftServer server) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), buildTreeSyncPacket(server.overworld()));
    }

    /**
     * Builds the S2C tree sync payload from the {@link ResolvedResearchGraph} (§13.2/§13.6/§13.8/
     * §13.10) rather than the raw node map directly: nodes excluded for a prerequisite cycle (§13.8)
     * are omitted entirely (clients must never be told about a node that failed to load), and each
     * entry's {@code prerequisites}/{@code cost}/{@code icon} are the graph's soft-dependency-resolved,
     * fallback-applied values - so the client-side tree view, cost display, and icon rendering are
     * automatically consistent with what the server actually enforces, without duplicating any of
     * that filtering logic on the client.
     */
    private static TreeSyncPacket buildTreeSyncPacket(ServerLevel overworld) {
        var nodes = ResearchDataManager.nodes();
        ResolvedResearchGraph graph = ResearchDataManager.graph();
        var layout = ResearchTreeLayout.compute(nodes, graph);
        List<TreeSyncPacket.NodeEntry> nodeEntries = nodes.entrySet().stream()
                .filter(e -> !graph.isExcluded(e.getKey()) && ResearchTreeState.isNodeTreeEnabled(overworld, e.getKey()))
                .map(e -> {
                    ResourceLocation id = e.getKey();
                    ResearchNode node = e.getValue();
                    ResearchTreeLayout.Position pos = layout.getOrDefault(id, new ResearchTreeLayout.Position(0, 0));
                    List<TreeSyncPacket.CostEntry> cost = graph.costOf(id).stream()
                            .map(c -> new TreeSyncPacket.CostEntry(c.currency(), c.amount(), c.pack()))
                            .toList();
                    ResourceLocation icon = graph.iconOf(id, node.display().icon());
                    // §42: science_pack_cost is read straight off the raw node (not soft-dependency-
                    // resolved through ResolvedResearchGraph, which only ever tracked 'cost' - see
                    // design doc §42's decision to keep this simple: a pack id that doesn't resolve
                    // to a loaded research_conversion just never gets a lab input slot, so that node
                    // can never complete a cycle rather than crashing or silently substituting).
                    Optional<TreeSyncPacket.ScienceCostEntry> scienceCost = node.scienceCost()
                            .map(sp -> new TreeSyncPacket.ScienceCostEntry(sp.packs(), sp.processingTicks(), sp.times()));
                    // §70 (F-6): the trigger's own hint key, resolved server-side (only the server
                    // parses the trigger's type at all) so the client can name the actual action.
                    String triggerHint = node.trigger()
                            .map(com.yuhhamu.researchlib.core.trigger.ResearchTriggerCondition::hintTranslationKey)
                            .orElse("");
                    return new TreeSyncPacket.NodeEntry(id, graph.prerequisitesOf(id), cost, node.trigger().isPresent(), triggerHint, node.display().title(),
                            node.display().description(), icon, node.display().category(), pos.column(), pos.row(),
                            node.tags(), node.display().sortHint(), flattenReveals(node), scienceCost,
                            node.levels()); // §71 (F-7): levelled/infinite progression, read straight off the raw node like scienceCost
                }).toList();
        List<TreeSyncPacket.CurrencyEntry> currencyEntries = ResearchDataManager.currencies().entrySet().stream()
                .map(e -> new TreeSyncPacket.CurrencyEntry(e.getKey(), e.getValue().displayName(), e.getValue().icon()))
                .toList();
        // Factorio-style cost display (added 2026-08-16): every research_conversion, synced so the
        // client can resolve a cost entry's 'pack' reference to a processing_ticks/amount/item.
        List<TreeSyncPacket.ConversionEntry> conversionEntries = ResearchDataManager.conversions().entrySet().stream()
                .map(e -> new TreeSyncPacket.ConversionEntry(e.getKey(), e.getValue().input().left(), e.getValue().currency(),
                        e.getValue().amount(), e.getValue().processingTicks()))
                .toList();
        List<TreeSyncPacket.RecipeLinkEntry> recipeLinkEntries = ResearchRecipeIndex.asMap().entrySet().stream()
                .map(e -> new TreeSyncPacket.RecipeLinkEntry(e.getKey(), e.getValue()))
                .toList();
        return new TreeSyncPacket(nodeEntries, currencyEntries, conversionEntries, recipeLinkEntries);
    }

    /**
     * §35 (2026-08-17, user request "コストの下に解禁されるものの一覧を表示してください"): flattens
     * {@code node.effectiveReveals()} (design doc §14.2 - the subset of {@code locks} this node
     * actually grants) down to one display-atomic {@link TreeSyncPacket.RevealEntry} per recipe/
     * item/block/action/brewing-match, so the client never needs to know about {@code
     * recipe_lock_group} expansion or any other server-only data (a {@link RecipeLockTarget}'s
     * {@code recipes()} is already the fully-expanded flat list by the time it reaches here - see
     * that class's Codec, §24.2.2 - so no group re-resolution happens here either, this method only
     * re-shapes already-resolved {@link LockTarget} data into the sync wire format). No new lock
     * data or judgement logic is introduced - purely a re-shape of {@code ResearchNode#locks}/{@code
     * reveals}, mirroring how {@code core.lock.LockStatusQuery} likewise only re-reads existing data.
     */
    private static List<TreeSyncPacket.RevealEntry> flattenReveals(ResearchNode node) {
        List<TreeSyncPacket.RevealEntry> result = new ArrayList<>();
        for (LockTarget lock : node.effectiveReveals()) {
            if (lock instanceof RecipeLockTarget recipeLock) {
                for (ResourceLocation recipeId : recipeLock.recipes()) {
                    result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.RECIPE, recipeId, Optional.empty(), Optional.empty()));
                }
            } else if (lock instanceof ElementLockTarget elementLock) {
                for (ResourceLocation itemId : elementLock.items()) {
                    result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.ITEM, itemId, Optional.empty(), Optional.empty()));
                }
                for (ResourceLocation blockId : elementLock.blocks()) {
                    result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.BLOCK, blockId, Optional.empty(), Optional.empty()));
                }
            } else if (lock instanceof RecipeTypeLockTarget typeLock) {
                // §89: one row for the machine, then every recipe it covers (so the client-side
                // recipe-lock view / JEI treat them exactly like individually listed recipes).
                for (ResourceLocation typeId : typeLock.recipeTypes()) {
                    result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.RECIPE_TYPE, typeId, Optional.empty(), Optional.empty()));
                    for (ResourceLocation recipeId : ResearchRecipeIndex.recipesOfType(typeId)) {
                        result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.RECIPE, recipeId, Optional.empty(), Optional.empty()));
                    }
                }
            } else if (lock instanceof ActionLockTarget actionLock) {
                result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.ACTION, actionLock.action(), Optional.empty(), Optional.empty()));
            } else if (lock instanceof BrewingLockTarget brewingLock) {
                // §98: one entry per item the ingredient selector stands for.
                for (ResourceLocation ingredientId : brewingLock.ingredients()) {
                    result.add(new TreeSyncPacket.RevealEntry(TreeSyncPacket.RevealKind.BREWING, ingredientId,
                            brewingLock.basePotion(), brewingLock.resultPotion()));
                }
            }
            // Any future third-party LockTarget type (design doc §14.2: dependent mods may register
            // their own via LockTargets#register) is simply not represented in the unlock list -
            // display-only omission, never affects the actual lock/unlock judgement.
        }
        return result;
    }

    private NetworkHandler() {
    }
}
