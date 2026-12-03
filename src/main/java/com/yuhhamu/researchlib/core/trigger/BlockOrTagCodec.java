package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

/**
 * §70 (F-6): the block-registry twin of {@link ItemOrTagCodec} - {@code "minecraft:diamond_ore"} or
 * {@code "#minecraft:logs"}, using the exact same {@code "#"}-prefix convention already established
 * for items (§6.2/§6.10) so a JSON author never has to learn a second syntax.
 *
 * <p>Tag support matters far more here than it does for items: Factorio's "mine this entity"
 * trigger technologies exist to guarantee ordering ("you have actually seen this resource"), and in
 * Minecraft the natural unit of "this resource" is almost always a tag - {@code #minecraft:logs},
 * {@code #forge:ores/iron} - never one of the many wood/stone variants in isolation.</p>
 */
final class BlockOrTagCodec {

    static final Codec<Either<ResourceLocation, TagKey<Block>>> CODEC = Codec.STRING.comapFlatMap(
            BlockOrTagCodec::parse, BlockOrTagCodec::toStringValue
    );

    static boolean matches(Either<ResourceLocation, TagKey<Block>> matcher, BlockState state) {
        // §81 (2026-10-31): Objects.equals で null 安全に比較する。getKey は該当レジストリに
        // 登録されていない値に対して null を返すため(他Modが動的に差し込んだ値など)、素の
        // equals だとそこで NPE になりトリガー判定ごとサーバー側の処理が落ちていた。
        // ResearchConversion#matches はもともとこの形になっている。
        return matcher.map(
                id -> Objects.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()), id),
                state::is
        );
    }

    private static DataResult<Either<ResourceLocation, TagKey<Block>>> parse(String value) {
        if (value.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(value.substring(1));
            if (id == null) {
                return DataResult.error(() -> "Invalid block tag id: " + value);
            }
            return DataResult.success(Either.right(TagKey.create(Registries.BLOCK, id)));
        }
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            return DataResult.error(() -> "Invalid block id: " + value);
        }
        return DataResult.success(Either.left(id));
    }

    private static String toStringValue(Either<ResourceLocation, TagKey<Block>> either) {
        return either.map(ResourceLocation::toString, tag -> "#" + tag.location());
    }

    private BlockOrTagCodec() {
    }
}
