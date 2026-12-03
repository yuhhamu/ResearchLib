package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.StrictOptionalFieldCodec;
import com.yuhhamu.researchlib.core.spec.ItemSpec;
import com.yuhhamu.researchlib.core.spec.SpecResolver;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Built-in lock target {@code research_lib:element} (design doc §14.3) - "existence-level" locking
 * of items/blocks, independent of any specific recipe. Declares that this node manages whether the
 * listed items can be picked up from the world / used (right-click), and whether the listed blocks
 * can be placed. Unlike {@link RecipeLockTarget} this only blocks the three broad interactions
 * §14.3 specifies (pickup/place/use) - it does not attempt to block every conceivable way to
 * "obtain" an item (crafting results, container withdrawal, etc. are explicitly out of scope, same
 * narrow-by-design choice as {@code core.trigger.PickupItemTrigger}).
 *
 * <p>{@code hide_from_jei} (§14.3, confirmed 2026-08-14 "JEI表示は既定値表示、非表示もできる") defaults to
 * {@code false} (JEI stays fully browsable by default, matching §12.1/§12.2's existing policy for
 * recipes). When {@code true}, an item/block declared here is unconditionally removed from JEI's
 * ingredient list by {@code client.jei.ResearchLibJeiPlugin} - this is a static, not per-player,
 * decision (consistent with how that same class already treats recipe gating via {@code isGated} -
 * see its Javadoc), intended for permanent spoiler-prevention rather than a live reveal-on-unlock
 * effect.</p>
 */
public record ElementLockTarget(List<ItemSpec> itemSpecs, List<ItemSpec> blockSpecs, boolean hideFromJei) implements LockTarget {

    /** §96: KubeJS-style selectors ({@code "#forge:ingots"}, {@code "@create"}, a regex) as well as plain ids. */
    public static final Codec<ItemSpec> SPEC_CODEC = Codec.STRING.comapFlatMap(ItemSpec::parse, ItemSpec::toString);

    /** §96: the item ids these selectors stand for right now (tags/mods/regexes resolved by {@link SpecResolver}). */
    public List<ResourceLocation> items() {
        return SpecResolver.items(itemSpecs);
    }

    /** §96: see {@link #items()}. */
    public List<ResourceLocation> blocks() {
        return SpecResolver.blocks(blockSpecs);
    }

    /**
     * §81 (2026-10-31): {@code items}/{@code blocks}/{@code hide_from_jei} を §52 の
     * {@link StrictOptionalFieldCodec} に揃えた。DFU の {@code optionalFieldOf} は
     * <b>値が存在するが壊れている</b>場合もフィールド欠落と同じ扱いで既定値に差し替えるため、
     * ID が1件でも不正だと {@code items}/{@code blocks} が丸ごと {@code List.of()} になり、
     * <b>要素ロックが何もゲートしないままノードはロード成功扱い</b>になっていた - §52 の根本原因
     * そのもの(当時は {@code locks} が空リストに化けて93ノードが何もゲートしなくなった)。
     *
     * <p>{@code RecordCodecBuilder.mapCodec} + {@code MapCodec#flatXmap(...).codec()} の形は
     * {@link RecipeLockTarget#CODEC} と同じ理由で必須: {@link LockTargets#CODEC} は DFU の
     * {@code KeyDispatchCodec} で、per-type codec が {@code MapCodec.MapCodecCodec} のときだけ
     * {@code {"type": ..., "items": [...]}} というインライン形を展開できる。
     * {@code Codec#flatXmap} を使うと素の {@code Codec} になり、ディスパッチャが入れ子の
     * {@code "value"} を探しに行って全ノードのデコードが壊れる。</p>
     */
    private static final MapCodec<ElementLockTarget> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            StrictOptionalFieldCodec.listOrEmpty(SPEC_CODEC, "items").forGetter(ElementLockTarget::itemSpecs),
            StrictOptionalFieldCodec.listOrEmpty(SPEC_CODEC, "blocks").forGetter(ElementLockTarget::blockSpecs),
            StrictOptionalFieldCodec.withDefault(Codec.BOOL, "hide_from_jei", false).forGetter(ElementLockTarget::hideFromJei)
    ).apply(instance, ElementLockTarget::new));

    public static final Codec<ElementLockTarget> CODEC =
            MAP_CODEC.flatXmap(ElementLockTarget::validate, DataResult::success).codec();

    /**
     * §81: {@code items} と {@code blocks} が両方空なら何もゲートしないので拒否する
     * ({@link RecipeLockTarget} の空 {@code recipes} チェックと同趣旨の防御)。
     */
    private static DataResult<ElementLockTarget> validate(ElementLockTarget target) {
        if (target.itemSpecs().isEmpty() && target.blockSpecs().isEmpty()) {
            return DataResult.error(() -> "research_lib:element lock target declares neither 'items' nor 'blocks' - it would gate nothing (design doc §52 defensive check)");
        }
        return DataResult.success(target);
    }

    public static final LockTargetType<ElementLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "element"), CODEC);

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
