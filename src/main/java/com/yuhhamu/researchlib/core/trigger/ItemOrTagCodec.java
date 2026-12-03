package com.yuhhamu.researchlib.core.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * Shared "exact item id, or {@code #namespace:tag}" matcher for trigger conditions (design doc
 * §6.10), following the same {@code "#"}-prefix convention already used by
 * {@code ResearchConversion#input} (§6.2) so trigger JSON authors don't have to learn a second
 * syntax.
 */
final class ItemOrTagCodec {

    static final Codec<Either<ResourceLocation, TagKey<Item>>> CODEC = Codec.STRING.comapFlatMap(
            ItemOrTagCodec::parse, ItemOrTagCodec::toStringValue
    );

    static boolean matches(Either<ResourceLocation, TagKey<Item>> matcher, ItemStack stack) {
        // §81 (2026-10-31): Objects.equals で null 安全に比較する。getKey は該当レジストリに
        // 登録されていない値に対して null を返すため(他Modが動的に差し込んだ値など)、素の
        // equals だとそこで NPE になりトリガー判定ごとサーバー側の処理が落ちていた。
        // ResearchConversion#matches はもともとこの形になっている。
        return matcher.map(
                id -> Objects.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()), id),
                stack::is
        );
    }

    private static DataResult<Either<ResourceLocation, TagKey<Item>>> parse(String value) {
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

    private static String toStringValue(Either<ResourceLocation, TagKey<Item>> either) {
        return either.map(ResourceLocation::toString, tag -> "#" + tag.location());
    }

    private ItemOrTagCodec() {
    }
}
