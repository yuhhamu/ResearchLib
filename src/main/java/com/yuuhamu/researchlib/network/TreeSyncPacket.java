package com.yuuhamu.researchlib.network;

import com.yuuhamu.researchlib.client.ClientResearchTreeData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * S2C: node definitions + server-computed layout positions (design doc §6.6: layout is computed
 * once server-side and delivered to clients, rather than each client recomputing it) and currency
 * display info, sent on login and whenever server data reloads.
 */
public record TreeSyncPacket(List<NodeEntry> nodes, List<CurrencyEntry> currencies, List<RecipeLinkEntry> recipeLinks) {

    /** {@code recipeId -> nodeId} that unlocks it (design doc §12.2), for the JEI "研究へ" button. */
    public record RecipeLinkEntry(ResourceLocation recipeId, ResourceLocation nodeId) {
    }

    /**
     * @param trigger true if this node unlocks via a Factorio-style trigger (§6.10) rather than
     *                currency cost - {@code cost} is always empty in that case (mutual exclusivity
     *                enforced server-side by {@code ResearchNode#validate}). The client uses this to
     *                skip the progress bar (already implied by an empty {@code cost}) and to refuse
     *                select/enqueue clicks locally rather than round-tripping to the server just to
     *                be told no.
     */
    public record NodeEntry(
            ResourceLocation id,
            List<ResourceLocation> prerequisites,
            List<CostEntry> cost,
            boolean trigger,
            String title,
            String description,
            ResourceLocation icon,
            ResourceLocation category,
            int column,
            int row
    ) {
    }

    public record CostEntry(ResourceLocation currency, long amount) {
    }

    public record CurrencyEntry(ResourceLocation id, String displayName, ResourceLocation icon) {
    }

    public static void encode(TreeSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.nodes, (b, n) -> {
            b.writeResourceLocation(n.id());
            b.writeCollection(n.prerequisites(), FriendlyByteBuf::writeResourceLocation);
            b.writeCollection(n.cost(), (bb, c) -> {
                bb.writeResourceLocation(c.currency());
                bb.writeVarLong(c.amount());
            });
            b.writeBoolean(n.trigger());
            b.writeUtf(n.title());
            b.writeUtf(n.description());
            b.writeResourceLocation(n.icon());
            b.writeResourceLocation(n.category());
            b.writeVarInt(n.column());
            b.writeVarInt(n.row());
        });
        buf.writeCollection(packet.currencies, (b, c) -> {
            b.writeResourceLocation(c.id());
            b.writeUtf(c.displayName());
            b.writeResourceLocation(c.icon());
        });
        buf.writeCollection(packet.recipeLinks, (b, l) -> {
            b.writeResourceLocation(l.recipeId());
            b.writeResourceLocation(l.nodeId());
        });
    }

    public static TreeSyncPacket decode(FriendlyByteBuf buf) {
        List<NodeEntry> nodes = new ArrayList<>(buf.readList(b -> {
            ResourceLocation id = b.readResourceLocation();
            List<ResourceLocation> prereqs = new ArrayList<>(b.readList(FriendlyByteBuf::readResourceLocation));
            List<CostEntry> cost = new ArrayList<>(b.readList(bb -> new CostEntry(bb.readResourceLocation(), bb.readVarLong())));
            boolean trigger = b.readBoolean();
            String title = b.readUtf();
            String description = b.readUtf();
            ResourceLocation icon = b.readResourceLocation();
            ResourceLocation category = b.readResourceLocation();
            int column = b.readVarInt();
            int row = b.readVarInt();
            return new NodeEntry(id, prereqs, cost, trigger, title, description, icon, category, column, row);
        }));
        List<CurrencyEntry> currencies = new ArrayList<>(
                buf.readList(b -> new CurrencyEntry(b.readResourceLocation(), b.readUtf(), b.readResourceLocation())));
        List<RecipeLinkEntry> recipeLinks = new ArrayList<>(
                buf.readList(b -> new RecipeLinkEntry(b.readResourceLocation(), b.readResourceLocation())));
        return new TreeSyncPacket(nodes, currencies, recipeLinks);
    }

    public static void handle(TreeSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientResearchTreeData.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
