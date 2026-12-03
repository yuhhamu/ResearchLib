package com.yuhhamu.researchlib.core.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Optional;

/**
 * data/&lt;namespace&gt;/research_conversion/&lt;id&gt;.json (design doc §6.2). One entry corresponds to
 * exactly one input slot on any research lab that accepts its {@link #tier()} (§6.7).
 *
 * <p>{@code tree} (ツリーパック概念, added 2026-08-15): この変換レシピが所属する{@code research_tree}の
 * ID。省略時はグローバル(どのツリーからも依存関係宣言なしで参照可能)として扱う後方互換動作になる。</p>
 */
public record ResearchConversion(
        Either<ResourceLocation, TagKey<Item>> input,
        ResourceLocation currency,
        long amount,
        int processingTicks,
        int tier,
        Optional<ResourceLocation> tree
) {

    private static final Codec<Either<ResourceLocation, TagKey<Item>>> INPUT_CODEC = Codec.STRING.comapFlatMap(
            ResearchConversion::parseInput,
            ResearchConversion::inputToString
    );

    private static DataResult<Either<ResourceLocation, TagKey<Item>>> parseInput(String value) {
        if (value.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(value.substring(1));
            if (id == null) {
                return DataResult.error(() -> "Invalid item tag id: " + value);
            }
            return DataResult.success(Either.right(TagKey.create(Registries.ITEM, id)));
        }
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            return DataResult.error(() -> "Invalid item id: " + value);
        }
        return DataResult.success(Either.left(id));
    }

    private static String inputToString(Either<ResourceLocation, TagKey<Item>> either) {
        return either.map(ResourceLocation::toString, tag -> "#" + tag.location());
    }

    /**
     * §53 (2026-09-08): does {@code stack} satisfy this conversion's {@link #input()} (item id or
     * item tag)? Extracted into one shared definition because both the research bench (single
     * accepted conversion) and - as of §53 - the research lab (per-input-slot validation and
     * {@code science_pack_cost} satisfaction checks) need exactly this test. Before §53 the lab
     * only checked "is the mapped slot non-empty", so any item at all (cobblestone included) could
     * be inserted from the GUI or a hopper and would advance research.
     */
    public boolean matches(ItemStack stack) {
        return matches(input, stack);
    }

    /** Static form of {@link #matches(ItemStack)}, usable against a bare {@link #input()} value
     * (the client only ever receives the raw input matcher, never the whole conversion - see
     * {@code ResearchLabBlockEntity#applyClientSlotLayout}). */
    public static boolean matches(Either<ResourceLocation, TagKey<Item>> input, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return input.map(
                id -> id.equals(ForgeRegistries.ITEMS.getKey(stack.getItem())),
                tag -> stack.is(tag)
        );
    }

    /** §53: writes an {@link #input()} matcher into a menu open-buffer (see
     * {@code ResearchLabBlock#use}/{@code ResearchBenchBlock#use}). */
    public static void writeInput(FriendlyByteBuf buf, Either<ResourceLocation, TagKey<Item>> input) {
        Optional<ResourceLocation> asItem = input.left();
        if (asItem.isPresent()) {
            buf.writeBoolean(false);
            buf.writeResourceLocation(asItem.get());
        } else {
            buf.writeBoolean(true);
            buf.writeResourceLocation(input.right().orElseThrow().location());
        }
    }

    /** §53: inverse of {@link #writeInput}. */
    public static Either<ResourceLocation, TagKey<Item>> readInput(FriendlyByteBuf buf) {
        boolean isTag = buf.readBoolean();
        ResourceLocation id = buf.readResourceLocation();
        return isTag ? Either.right(TagKey.create(Registries.ITEM, id)) : Either.left(id);
    }

    /**
     * §81 (2026-10-31): {@code tier}/{@code tree} を §52 の {@link StrictOptionalFieldCodec} に
     * 揃えた。DFU の {@code optionalFieldOf} は値が存在してもデコード失敗を欠落と同じ扱いにして
     * 既定値で上書きするため、{@code "tier": "3"}(文字列)のような書き間違いが黙って
     * {@code tier = 1} になり、<b>tier5 のパックが tier1 のラボで使えてしまう</b>という
     * 進行バランスの崩壊が「ロード成功」のまま起きていた。{@code tree} も同様に黙って
     * グローバル扱いに化け、ツリー間依存関係の検証(§13.3)をすり抜ける。
     */
    public static final Codec<ResearchConversion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            INPUT_CODEC.fieldOf("input").forGetter(ResearchConversion::input),
            ResourceLocation.CODEC.fieldOf("currency").forGetter(ResearchConversion::currency),
            Codec.LONG.fieldOf("amount").forGetter(ResearchConversion::amount),
            Codec.INT.fieldOf("processing_ticks").forGetter(ResearchConversion::processingTicks),
            StrictOptionalFieldCodec.withDefault(Codec.INT, "tier", 1).forGetter(ResearchConversion::tier),
            StrictOptionalFieldCodec.of(ResourceLocation.CODEC, "tree").forGetter(ResearchConversion::tree)
    ).apply(instance, ResearchConversion::new));
}
