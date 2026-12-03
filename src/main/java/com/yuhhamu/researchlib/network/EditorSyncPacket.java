package com.yuhhamu.researchlib.network;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.client.ClientEditorData;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * S2C: the in-game research tree editor's data snapshot - reinstates the original intent of the
 * "ビジュアルエディター" request (design doc's original §26, later superseded by §28's separate
 * lock-status tool, now reinstated per the user's second explicit request).
 *
 * <p>Each {@link NodeEntry#json()} is the canonical {@code ResearchNode.CODEC}-encoded JSON text
 * for that node (pretty-printed) - not a bespoke field-by-field binary schema. This lets the client
 * edit a plain {@code com.google.gson.JsonObject} per node (any field the editor UI doesn't
 * specifically support - e.g. {@code trigger}, {@code silent}, {@code reveals}, an
 * {@code research_lib:action}/{@code research_lib:brewing} lock entry - simply round-trips
 * untouched) instead of requiring a full parallel Java/network model of every {@code ResearchNode}
 * field, and guarantees the editor can never represent something {@link
 * com.yuhhamu.researchlib.core.data.ResearchNode#CODEC} itself wouldn't accept.</p>
 *
 * <p>Sent in response to {@link RequestEditorDataPacket} (initial open) and again after a
 * successful {@link SaveEditorDataPacket} (so the editor's drafts reset to the freshly-persisted
 * canonical state) - see {@code NetworkHandler#buildEditorSyncPacket}.</p>
 */
public record EditorSyncPacket(List<NodeEntry> nodes, List<ResourceLocation> categories, List<ResourceLocation> currencies) {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * §81 (2026-10-31, レビュー「ノードJSONが32767文字を超えると保存も同期も例外で失敗」):
     * 1ノードの JSON 文字数上限。以前は {@code writeUtf(json, 32767)} だったため、{@code recipe_lock_group}
     * 展開で数百のレシピIDを持つノードが1つでもあると S2C エンコードが例外になり、そのプレイヤーの
     * 接続が壊れていた。上限を引き上げた上で、それでも超えるノードは「そのノードだけスキップ＋警告ログ」
     * にする（接続を切らない）。{@code FriendlyByteBuf#writeUtf} は UTF-8 バイト数も {@code max * 3} で見るので
     * この値は安全側に大きすぎない範囲にとどめている。
     */
    public static final int MAX_NODE_JSON_CHARS = 262_144;

    /** §81: S2C のノード件数上限（decode の初期容量を入力任せにしないためのガード）。 */
    private static final int MAX_NODES = 8192;
    /** §81: S2C のカテゴリ/通貨件数上限。 */
    private static final int MAX_IDS = 4096;

    public record NodeEntry(ResourceLocation id, String json) {
    }

    public static void encode(EditorSyncPacket packet, FriendlyByteBuf buf) {
        // §81: 長すぎるノードは書かずに落とす。writeCollection は件数を先に書くため、
        // フィルタはコレクションを渡す前にかけておく必要がある。
        List<NodeEntry> sendable = new ArrayList<>(packet.nodes.size());
        for (NodeEntry entry : packet.nodes) {
            if (entry.json().length() > MAX_NODE_JSON_CHARS) {
                LOGGER.warn("research_lib: editor sync skips node {} - its canonical JSON is {} characters (limit {})",
                        entry.id(), entry.json().length(), MAX_NODE_JSON_CHARS);
                continue;
            }
            sendable.add(entry);
        }
        buf.writeCollection(sendable, (b, n) -> {
            b.writeResourceLocation(n.id());
            b.writeUtf(n.json(), MAX_NODE_JSON_CHARS);
        });
        buf.writeCollection(packet.categories, FriendlyByteBuf::writeResourceLocation);
        buf.writeCollection(packet.currencies, FriendlyByteBuf::writeResourceLocation);
    }

    public static EditorSyncPacket decode(FriendlyByteBuf buf) {
        List<NodeEntry> nodes = readCapped(buf, MAX_NODES, "editor sync nodes",
                b -> new NodeEntry(b.readResourceLocation(), b.readUtf(MAX_NODE_JSON_CHARS)));
        List<ResourceLocation> categories = readCapped(buf, MAX_IDS, "editor sync categories", FriendlyByteBuf::readResourceLocation);
        List<ResourceLocation> currencies = readCapped(buf, MAX_IDS, "editor sync currencies", FriendlyByteBuf::readResourceLocation);
        return new EditorSyncPacket(nodes, categories, currencies);
    }

    /**
     * §81 (2026-10-31, レビュー「権限チェック前の無制限 readList → 一般プレイヤーからOOM」):
     * {@code FriendlyByteBuf#readList} は先頭の VarInt 件数をそのまま {@code ArrayList} の初期容量に使うため、
     * decode（Netty スレッド、権限判定より前）に巨大値を渡すだけで {@code OutOfMemoryError} にできた。
     * 件数を自分で読んで上限を検証し、外れたら {@link DecoderException} でその場で打ち切る。
     * 容量は上限ではなく件数で決めるが、その件数はこの時点で検証済みなので安全。
     */
    static <T> List<T> readCapped(FriendlyByteBuf buf, int max, String what, Function<FriendlyByteBuf, T> reader) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) {
            throw new DecoderException("research_lib: " + what + " count " + count + " is out of range (0.." + max + ")");
        }
        List<T> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(reader.apply(buf));
        }
        return list;
    }

    public static void handle(EditorSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientEditorData.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
