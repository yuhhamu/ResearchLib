package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.data.ResolvedResearchGraph;
import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.core.progress.ScopeProgress;
import com.yuuhamu.researchlib.core.recipe.ResearchRecipeIndex;
import com.yuuhamu.researchlib.core.tree.ResearchTreeLayout;
import com.yuuhamu.researchlib.core.tree.ResearchTreeState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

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
        CHANNEL.registerMessage(id, NodeUnlockToastPacket.class, NodeUnlockToastPacket::encode, NodeUnlockToastPacket::decode,
                NodeUnlockToastPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT)); // §15.3
    }

    public static void syncToPlayer(ServerPlayer player) {
        ServerLevel overworld = player.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), SyncProgressPacket.of(progress));
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), buildTreeSyncPacket(overworld));
    }

    public static void syncToScope(ServerLevel overworld, UUID scopeKey) {
        ScopeProgress progress = ResearchProgressStore.get(overworld, scopeKey);
        SyncProgressPacket packet = SyncProgressPacket.of(progress);
        for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
            if (scopeKey.equals(ResearchScopeResolver.get().resolveScopeKey(player))) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    /** §15.3: fires the one-shot unlock toast for {@code nodeId} on {@code player}'s client. */
    public static void sendNodeUnlockToast(ServerPlayer player, ResourceLocation nodeId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new NodeUnlockToastPacket(nodeId));
    }

    /** §6.12 QTE: notifies {@code player} that a new bench crank timing challenge window has started. */
    public static void sendStartBenchQte(ServerPlayer player, long startGameTime, int displayTicks, int hitStartTick, int hitEndTick) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new StartBenchQtePacket(startGameTime, displayTicks, hitStartTick, hitEndTick));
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
                            .map(c -> new TreeSyncPacket.CostEntry(c.currency(), c.amount()))
                            .toList();
                    ResourceLocation icon = graph.iconOf(id, node.display().icon());
                    return new TreeSyncPacket.NodeEntry(id, graph.prerequisitesOf(id), cost, node.trigger().isPresent(), node.display().title(),
                            node.display().description(), icon, node.display().category(), pos.column(), pos.row());
                }).toList();
        List<TreeSyncPacket.CurrencyEntry> currencyEntries = ResearchDataManager.currencies().entrySet().stream()
                .map(e -> new TreeSyncPacket.CurrencyEntry(e.getKey(), e.getValue().displayName(), e.getValue().icon()))
                .toList();
        List<TreeSyncPacket.RecipeLinkEntry> recipeLinkEntries = ResearchRecipeIndex.asMap().entrySet().stream()
                .map(e -> new TreeSyncPacket.RecipeLinkEntry(e.getKey(), e.getValue()))
                .toList();
        return new TreeSyncPacket(nodeEntries, currencyEntries, recipeLinkEntries);
    }

    private NetworkHandler() {
    }
}
