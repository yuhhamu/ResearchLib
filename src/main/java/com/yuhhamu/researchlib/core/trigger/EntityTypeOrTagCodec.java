package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

import java.util.Objects;

/**
 * §70 (F-6): the entity-type twin of {@link ItemOrTagCodec} - {@code "minecraft:zombie"} or
 * {@code "#minecraft:skeletons"}. {@code EntityType#is(TagKey)} was verified to exist on the real
 * Forge 1.20.1-47.4.6 mapped jar before this was written (design doc §70.2).
 */
final class EntityTypeOrTagCodec {

    static final Codec<Either<ResourceLocation, TagKey<EntityType<?>>>> CODEC = Codec.STRING.comapFlatMap(
            EntityTypeOrTagCodec::parse, EntityTypeOrTagCodec::toStringValue
    );

    static boolean matches(Either<ResourceLocation, TagKey<EntityType<?>>> matcher, EntityType<?> type) {
        // §81 (2026-10-31): Objects.equals で null 安全に比較する。getKey は該当レジストリに
        // 登録されていない値に対して null を返すため(他Modが動的に差し込んだ値など)、素の
        // equals だとそこで NPE になりトリガー判定ごとサーバー側の処理が落ちていた。
        // ResearchConversion#matches はもともとこの形になっている。
        return matcher.map(
                id -> Objects.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type), id),
                type::is
        );
    }

    private static DataResult<Either<ResourceLocation, TagKey<EntityType<?>>>> parse(String value) {
        if (value.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(value.substring(1));
            if (id == null) {
                return DataResult.error(() -> "Invalid entity type tag id: " + value);
            }
            return DataResult.success(Either.right(TagKey.create(Registries.ENTITY_TYPE, id)));
        }
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            return DataResult.error(() -> "Invalid entity type id: " + value);
        }
        return DataResult.success(Either.left(id));
    }

    private static String toStringValue(Either<ResourceLocation, TagKey<EntityType<?>>> either) {
        return either.map(ResourceLocation::toString, tag -> "#" + tag.location());
    }

    private EntityTypeOrTagCodec() {
    }
}
