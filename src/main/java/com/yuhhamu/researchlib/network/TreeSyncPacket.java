package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientResearchTreeData;
import com.yuhhamu.researchlib.core.data.ResearchLevels;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * S2C: node definitions + server-computed layout positions (design doc §6.6: layout is computed
 * once server-side and delivered to clients, rather than each client recomputing it) and currency
 * display info, sent on login and whenever server data reloads.
 */
public record TreeSyncPacket(List<NodeEntry> nodes, List<CurrencyEntry> currencies, List<ConversionEntry> conversions, List<RecipeLinkEntry> recipeLinks) {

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
     * @param reveals §35 (2026-08-17, user request "コストの下に解禁されるものの一覧を表示して
     *                ください"/"検索の対象に解禁されるものを含めるようにしてください"): this node's
     *                {@code ResearchNode#effectiveReveals()} ({@code locks}/{@code reveals}, design
     *                doc §14.2), already flattened to display-atomic entries server-side (recipe
     *                groups expanded, one entry per item/block/action, one entry per brewing match) -
     *                see {@code NetworkHandler#flattenReveals}. Synced so {@code ResearchTreeScreen}
     *                can both list what a node unlocks in its detail panel and let the search box
     *                match against it, via the shared {@code ResearchTreeScreen#resolveUnlockRows}.
     */
    public record NodeEntry(
            ResourceLocation id,
            List<ResourceLocation> prerequisites,
            List<CostEntry> cost,
            boolean trigger,
            /** §70 (F-6, 2026-09-10): translation key of the "how does this node unlock" hint line
             * for {@code trigger} nodes ({@code ResearchTriggerCondition#hintTranslationKey}), or
             * {@code ""} when {@link #trigger} is false. Synced because only the server parses the
             * trigger's {@code type} - before F-6 the client hardcoded one craft/pickup-specific
             * sentence, which stopped being true the moment mine/kill/dimension triggers existed. */
            String triggerHint,
            String title,
            String description,
            ResourceLocation icon,
            ResourceLocation category,
            int column,
            int row,
            /** §27.3: free-form search/classification tags, synced for client-side search matching. */
            List<String> tags,
            /** §27 (client-side compact re-layout, §25.6 "案B"): the node's {@code display.sort_hint},
             * synced so {@link com.yuhhamu.researchlib.core.tree.ResearchTreeLayout#computeSubset} can be
             * called client-side with the same sibling ordering the server-side full-tree layout uses. */
            int sortHint,
            List<RevealEntry> reveals,
            /** §42 (2026-08-19): this node's {@code science_pack_cost} (design doc §42, replacing
             * §41's per-pack-fixed-seconds model), if it uses the synchronized multi-pack cost model
             * instead of (or in addition to being empty alongside) {@code cost}. */
            Optional<ScienceCostEntry> scienceCost,
            /** §71 (F-7, 2026-09-10): this node's {@code levels} progression, or empty for an
             * ordinary one-shot node. Synced because the client has to be able to work out the
             * <em>next</em> level's cost on its own (the ∞ / level badge, the detail panel's
             * "レベル N / M" line, the cost lines and the progress ring all need the scaled
             * {@code times}), and the scaling maths lives in {@code ResearchLevels} which is shared
             * by both sides - so client and server can never disagree about what a level costs. */
            Optional<ResearchLevels> levels
    ) {
    }

    public record CostEntry(ResourceLocation currency, long amount, Optional<ResourceLocation> pack) {
    }

    /** §42: wire form of {@code ResearchNode.ScienceProcessing} - see that class's Javadoc for the semantics. */
    public record ScienceCostEntry(List<ResourceLocation> packs, int processingTicks, int times) {
    }

    public record CurrencyEntry(ResourceLocation id, String displayName, ResourceLocation icon) {
    }

    /**
     * Synced {@code research_conversion} entries (Factorio-style cost display, added 2026-08-16),
     * keyed by conversion id so a {@code CostEntry.pack()} reference can be resolved client-side.
     * {@code item} is present only when the conversion's {@code input} is a plain item id (not an
     * item tag) - a tag has no single item to show as the "science pack" icon/name, so the client
     * falls back to the plain currency display for those.
     */
    public record ConversionEntry(ResourceLocation id, Optional<ResourceLocation> item, ResourceLocation currency, long amount, int processingTicks) {
    }

    /** §35: which built-in {@code LockTarget} kind a flattened {@link RevealEntry} came from - one
     * entry per {@code recipe_id}/{@code item_id}/{@code block_id}/{@code action_id}/brewing match
     * (a node's {@code research_lib:recipe} lock target with a multi-recipe {@code group} becomes
     * several {@code RECIPE} entries, one per recipe, already expanded server-side). */
    public enum RevealKind {
        RECIPE, ITEM, BLOCK, ACTION, BREWING,
        /** §89: a whole recipe type ("processing in a machine"); its recipes follow as RECIPE entries. */
        RECIPE_TYPE;

        /**
         * §81 [15] (2026-10-31): cached {@code values()} plus a range-checked lookup.
         *
         * <p>{@code decode} did {@code RevealKind.values()[bb.readVarInt()]}, which throws
         * {@link ArrayIndexOutOfBoundsException} for any ordinal outside 0..4 - and it throws it
         * inside the decoder, i.e. before {@code setPacketHandled}, so a corrupt or mismatched
         * payload disconnects the client instead of degrading. ({@code values()} also allocated a
         * fresh array for every reveal entry of every node on every tree sync.) An unknown ordinal
         * now falls back to {@link #RECIPE}: a reveal list is display-only (§35), so the worst case
         * is one mislabelled row rather than a dropped connection.</p>
         */
        private static final RevealKind[] VALUES = values();

        /** §81 [15]: {@code ordinal} -> kind, {@link #RECIPE} when out of range. */
        public static RevealKind byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : RECIPE;
        }
    }

    /**
     * §35: one display-atomic "thing this node unlocks" - {@code id} is the recipe id / item id /
     * block id / action id / brewing {@code ingredient} depending on {@link #kind}. {@code
     * basePotion}/{@code resultPotion} are only ever populated for {@link RevealKind#BREWING}
     * (mirroring {@code BrewingLockTarget}'s own fields) and are always empty otherwise.
     */
    public record RevealEntry(RevealKind kind, ResourceLocation id, Optional<ResourceLocation> basePotion, Optional<ResourceLocation> resultPotion) {
    }

    public static void encode(TreeSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.nodes, (b, n) -> {
            b.writeResourceLocation(n.id());
            b.writeCollection(n.prerequisites(), FriendlyByteBuf::writeResourceLocation);
            b.writeCollection(n.cost(), (bb, c) -> {
                bb.writeResourceLocation(c.currency());
                bb.writeVarLong(c.amount());
                bb.writeOptional(c.pack(), FriendlyByteBuf::writeResourceLocation);
            });
            b.writeBoolean(n.trigger());
            b.writeUtf(n.triggerHint());
            b.writeUtf(n.title());
            b.writeUtf(n.description());
            b.writeResourceLocation(n.icon());
            b.writeResourceLocation(n.category());
            b.writeVarInt(n.column());
            b.writeVarInt(n.row());
            b.writeCollection(n.tags(), FriendlyByteBuf::writeUtf);
            b.writeVarInt(n.sortHint());
            b.writeCollection(n.reveals(), (bb, r) -> {
                bb.writeVarInt(r.kind().ordinal());
                bb.writeResourceLocation(r.id());
                bb.writeOptional(r.basePotion(), FriendlyByteBuf::writeResourceLocation);
                bb.writeOptional(r.resultPotion(), FriendlyByteBuf::writeResourceLocation);
            });
            b.writeOptional(n.scienceCost(), (bb, sc) -> {
                bb.writeCollection(sc.packs(), FriendlyByteBuf::writeResourceLocation);
                bb.writeVarInt(sc.processingTicks());
                bb.writeVarInt(sc.times());
            });
            b.writeOptional(n.levels(), (bb, lv) -> {
                bb.writeVarInt(lv.maxLevel());
                bb.writeBoolean(lv.infinite());
                bb.writeEnum(lv.scaling());
                bb.writeDouble(lv.factor());
                bb.writeEnum(lv.appliesTo());
            });
        });
        buf.writeCollection(packet.currencies, (b, c) -> {
            b.writeResourceLocation(c.id());
            b.writeUtf(c.displayName());
            b.writeResourceLocation(c.icon());
        });
        buf.writeCollection(packet.conversions, (b, c) -> {
            b.writeResourceLocation(c.id());
            b.writeOptional(c.item(), FriendlyByteBuf::writeResourceLocation);
            b.writeResourceLocation(c.currency());
            b.writeVarLong(c.amount());
            b.writeVarInt(c.processingTicks());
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
            List<CostEntry> cost = new ArrayList<>(b.readList(bb -> new CostEntry(bb.readResourceLocation(), bb.readVarLong(), bb.readOptional(FriendlyByteBuf::readResourceLocation))));
            boolean trigger = b.readBoolean();
            String triggerHint = b.readUtf();
            String title = b.readUtf();
            String description = b.readUtf();
            ResourceLocation icon = b.readResourceLocation();
            ResourceLocation category = b.readResourceLocation();
            int column = b.readVarInt();
            int row = b.readVarInt();
            List<String> tags = new ArrayList<>(b.readList(FriendlyByteBuf::readUtf));
            int sortHint = b.readVarInt();
            List<RevealEntry> reveals = new ArrayList<>(b.readList(bb -> new RevealEntry(
                    RevealKind.byOrdinal(bb.readVarInt()), // §81 [15]
                    bb.readResourceLocation(),
                    bb.readOptional(FriendlyByteBuf::readResourceLocation),
                    bb.readOptional(FriendlyByteBuf::readResourceLocation))));
            Optional<ScienceCostEntry> scienceCost = b.readOptional(bb -> new ScienceCostEntry(
                    new ArrayList<>(bb.readList(FriendlyByteBuf::readResourceLocation)),
                    bb.readVarInt(),
                    bb.readVarInt()));
            Optional<ResearchLevels> levels = b.readOptional(bb -> new ResearchLevels(
                    bb.readVarInt(),
                    bb.readBoolean(),
                    bb.readEnum(ResearchLevels.ScalingMode.class),
                    bb.readDouble(),
                    bb.readEnum(ResearchLevels.ScalingTarget.class)));
            return new NodeEntry(id, prereqs, cost, trigger, triggerHint, title, description, icon, category, column, row, tags, sortHint, reveals, scienceCost, levels);
        }));
        List<CurrencyEntry> currencies = new ArrayList<>(
                buf.readList(b -> new CurrencyEntry(b.readResourceLocation(), b.readUtf(), b.readResourceLocation())));
        List<ConversionEntry> conversions = new ArrayList<>(buf.readList(b -> new ConversionEntry(
                b.readResourceLocation(), b.readOptional(FriendlyByteBuf::readResourceLocation), b.readResourceLocation(), b.readVarLong(), b.readVarInt())));
        List<RecipeLinkEntry> recipeLinks = new ArrayList<>(
                buf.readList(b -> new RecipeLinkEntry(b.readResourceLocation(), b.readResourceLocation())));
        return new TreeSyncPacket(nodes, currencies, conversions, recipeLinks);
    }

    public static void handle(TreeSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientResearchTreeData.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
