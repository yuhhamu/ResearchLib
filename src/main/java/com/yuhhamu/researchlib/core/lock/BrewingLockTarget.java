package com.yuhhamu.researchlib.core.lock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.StrictOptionalFieldCodec;
import com.yuhhamu.researchlib.core.spec.ItemSpec;
import com.yuhhamu.researchlib.core.spec.SpecResolver;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * Built-in lock target {@code research_lib:brewing} (design doc §24.2.1) - vanilla potion brewing
 * cannot be gated the way {@link RecipeLockTarget} gates ordinary recipes because it is entirely
 * hardcoded ({@code BrewingStandBlockEntity}'s brewing logic, not backed by any recipe JSON at
 * all). Declares that this node manages the lock state of brewing a specific {@code ingredient}
 * into a specific (optional) {@code base_potion}, consulted by {@link BrewingLockEventHandler} via
 * {@link ResearchBrewingIndex}/{@link BrewingLockSupport}.
 *
 * <p>{@code ingredient} (required) is the item id placed in the brewing stand's ingredient slot
 * (slot index 3 of 5 - confirmed via {@code javap} against the real Forge 1.20.1-47.4.6 mapped jar,
 * see {@code claude/ResearchLib-PotionBrewEvent-verification.md}). {@code base_potion} (optional) -
 * when present, this lock only matches a bottle slot (indices 0-2) whose current potion ({@code
 * PotionUtils#getPotion}) equals it; when absent, this lock matches on {@code ingredient} alone
 * regardless of what potion is already in the bottle (e.g. gating "any use of ghast tears in
 * brewing" broadly, not just the awkward-potion base case). {@code result_potion} (optional) - when
 * present, the lock only matches a brew whose output is that potion.</p>
 *
 * <p>§98 (2026-12-04): {@code ingredient} is an item selector like every other §96 item field
 * ({@code minecraft:ghast_tear}, {@code #forge:dusts/glowstone}, {@code @create}, {@code /regex/});
 * {@link #ingredients()} resolves it. {@code result_potion} now takes part in matching (it used
 * to be display-only, which made the 3-argument {@code lockBrewing(ingredient, input, output)} lock
 * every output of that ingredient + input pair).</p>
 */
public record BrewingLockTarget(ItemSpec ingredient, Optional<ResourceLocation> basePotion, Optional<ResourceLocation> resultPotion) implements LockTarget {

    /**
     * §81 (2026-10-31): {@code base_potion}/{@code result_potion} を §52 の
     * {@link StrictOptionalFieldCodec} に揃えた。DFU の {@code optionalFieldOf} は値が存在しても
     * デコードに失敗すると黙って {@code Optional.empty()} を返すため、{@code base_potion} の
     * ID が壊れていると「任意のベースポーション」に<b>ロック範囲が勝手に拡大</b>していた
     * (本来は特定のベースポーションだけを塞ぐ宣言のはずが、その材料を使う全醸造を塞ぐ)。
     * 壊れたデータは既定値に化けるのではなくノードごとエラーで落とすのが §52 の規律。
     */
    public static final Codec<BrewingLockTarget> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ElementLockTarget.SPEC_CODEC.fieldOf("ingredient").forGetter(BrewingLockTarget::ingredient),
            StrictOptionalFieldCodec.of(ResourceLocation.CODEC, "base_potion").forGetter(BrewingLockTarget::basePotion),
            StrictOptionalFieldCodec.of(ResourceLocation.CODEC, "result_potion").forGetter(BrewingLockTarget::resultPotion)
    ).apply(instance, BrewingLockTarget::new));

    public static final LockTargetType<BrewingLockTarget> TYPE =
            LockTargets.register(new ResourceLocation(ResearchLib.MODID, "brewing"), CODEC);

    /** §98: the item ids {@link #ingredient} stands for right now. */
    public List<ResourceLocation> ingredients() {
        return SpecResolver.items(List.of(ingredient));
    }

    @Override
    public LockTargetType<?> type() {
        return TYPE;
    }
}
