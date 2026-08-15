package com.yuuhamu.researchlib.core.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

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

    public static final Codec<ResearchConversion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            INPUT_CODEC.fieldOf("input").forGetter(ResearchConversion::input),
            ResourceLocation.CODEC.fieldOf("currency").forGetter(ResearchConversion::currency),
            Codec.LONG.fieldOf("amount").forGetter(ResearchConversion::amount),
            Codec.INT.fieldOf("processing_ticks").forGetter(ResearchConversion::processingTicks),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(ResearchConversion::tier),
            ResourceLocation.CODEC.optionalFieldOf("tree").forGetter(ResearchConversion::tree)
    ).apply(instance, ResearchConversion::new));
}
