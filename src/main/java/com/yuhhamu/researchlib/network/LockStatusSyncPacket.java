package com.yuhhamu.researchlib.network;

import com.yuhhamu.researchlib.client.ClientLockStatusData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * S2C: the "ロック状況テスト/警告表示ツール" (design doc §28) snapshot for whichever
 * player ran {@code /research locks} - the entire enumeration of every currently-gated recipe/
 * element/action/brewing lock, tagged with that scope's current unlocked/locked state and which
 * node(s) actually reveal it. Sent once per command invocation (no live re-push while the screen is
 * open, §28.3's "実データ準拠" - always a fresh server-computed snapshot, never a
 * simulation) - {@link #handle} both caches it ({@link ClientLockStatusData}) and opens
 * {@code ResearchLockStatusScreen} directly, mirroring how {@code NodeUnlockToastPacket} triggers a
 * one-shot client-side reaction on receipt.
 *
 * <p>Every entry's judgement itself is computed server-side by reusing the already-established
 * §12/§14/§24.2.1 decision points (§28.4: "既存のロック判定ロジック自体...をそのまま
 * 再利用し、新規の判定ロジックは持たない") - see
 * {@code core.lock.LockStatusQuery#build}, the only place this packet's payload is assembled.</p>
 */
public record LockStatusSyncPacket(
        List<RecipeEntry> recipes,
        List<ElementEntry> items,
        List<ElementEntry> blocks,
        List<ActionEntry> actions,
        List<BrewingEntry> brewing
) {

    /**
     * A single gated/locked target's status. {@code revealerNodes} empty means "no node in the
     * currently-loaded data actually reveals this target at all" - §28.3's stronger "理論上解禁
     * され得ない" warning tier (a configuration mistake, not just "not yet researched"): a
     * locked-and-empty-revealers entry can never become unlocked by any amount of normal play.
     */
    public record RecipeEntry(ResourceLocation recipeId, boolean unlocked, List<ResourceLocation> revealerNodes) {
    }

    public record ElementEntry(ResourceLocation id, boolean unlocked, List<ResourceLocation> revealerNodes) {
    }

    public record ActionEntry(ResourceLocation actionId, boolean unlocked, List<ResourceLocation> revealerNodes) {
    }

    public record BrewingEntry(ResourceLocation ingredient, Optional<ResourceLocation> basePotion,
                                Optional<ResourceLocation> resultPotion, boolean unlocked, List<ResourceLocation> revealerNodes) {
    }

    public static void encode(LockStatusSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.recipes, (b, e) -> {
            b.writeResourceLocation(e.recipeId());
            b.writeBoolean(e.unlocked());
            b.writeCollection(e.revealerNodes(), FriendlyByteBuf::writeResourceLocation);
        });
        buf.writeCollection(packet.items, LockStatusSyncPacket::encodeElement);
        buf.writeCollection(packet.blocks, LockStatusSyncPacket::encodeElement);
        buf.writeCollection(packet.actions, (b, e) -> {
            b.writeResourceLocation(e.actionId());
            b.writeBoolean(e.unlocked());
            b.writeCollection(e.revealerNodes(), FriendlyByteBuf::writeResourceLocation);
        });
        buf.writeCollection(packet.brewing, (b, e) -> {
            b.writeResourceLocation(e.ingredient());
            b.writeOptional(e.basePotion(), FriendlyByteBuf::writeResourceLocation);
            b.writeOptional(e.resultPotion(), FriendlyByteBuf::writeResourceLocation);
            b.writeBoolean(e.unlocked());
            b.writeCollection(e.revealerNodes(), FriendlyByteBuf::writeResourceLocation);
        });
    }

    private static void encodeElement(FriendlyByteBuf b, ElementEntry e) {
        b.writeResourceLocation(e.id());
        b.writeBoolean(e.unlocked());
        b.writeCollection(e.revealerNodes(), FriendlyByteBuf::writeResourceLocation);
    }

    public static LockStatusSyncPacket decode(FriendlyByteBuf buf) {
        List<RecipeEntry> recipes = new ArrayList<>(buf.readList(b ->
                new RecipeEntry(b.readResourceLocation(), b.readBoolean(), new ArrayList<>(b.readList(FriendlyByteBuf::readResourceLocation)))));
        List<ElementEntry> items = new ArrayList<>(buf.readList(LockStatusSyncPacket::decodeElement));
        List<ElementEntry> blocks = new ArrayList<>(buf.readList(LockStatusSyncPacket::decodeElement));
        List<ActionEntry> actions = new ArrayList<>(buf.readList(b ->
                new ActionEntry(b.readResourceLocation(), b.readBoolean(), new ArrayList<>(b.readList(FriendlyByteBuf::readResourceLocation)))));
        List<BrewingEntry> brewing = new ArrayList<>(buf.readList(b -> new BrewingEntry(
                b.readResourceLocation(),
                b.readOptional(FriendlyByteBuf::readResourceLocation),
                b.readOptional(FriendlyByteBuf::readResourceLocation),
                b.readBoolean(),
                new ArrayList<>(b.readList(FriendlyByteBuf::readResourceLocation)))));
        return new LockStatusSyncPacket(recipes, items, blocks, actions, brewing);
    }

    private static ElementEntry decodeElement(FriendlyByteBuf b) {
        return new ElementEntry(b.readResourceLocation(), b.readBoolean(), new ArrayList<>(b.readList(FriendlyByteBuf::readResourceLocation)));
    }

    public static void handle(LockStatusSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientLockStatusData.applyAndOpenScreen(packet));
        ctx.get().setPacketHandled(true);
    }
}
