package com.yuhhamu.researchlib.core.lock;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.core.data.StrictOptionalFieldCodec;
import com.yuhhamu.researchlib.core.spec.ItemSpec;
import com.yuhhamu.researchlib.core.spec.SpecResolver;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.Optional;

/**
 * Built-in lock target {@code research_lib:element} (design doc §14.3) - "existence-level" locking
 * of items/blocks, independent of any specific recipe. Each entry is a selector string (default
 * kinds: items {@code use}/{@code equip}/{@code tool}, blocks {@code place}) or an object
 * {@code {"item"|"block": selector, "kinds": [...]}} naming the kinds it locks
 * ({@link ItemLockKind}: use, pickup, equip, tool; {@link BlockLockKind}: place, break, use). Unlike {@link RecipeLockTarget} this only blocks the three broad interactions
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
public record ElementLockTarget(List<Entry<ItemLockKind>> itemEntries, List<Entry<BlockLockKind>> blockEntries, boolean hideFromJei) implements LockTarget {

    /** §96: KubeJS-style selectors ({@code "#forge:ingots"}, {@code "@create"}, a regex) as well as plain ids. */
    public static final Codec<ItemSpec> SPEC_CODEC = Codec.STRING.comapFlatMap(ItemSpec::parse, ItemSpec::toString);

    /** §96: the item ids these selectors stand for right now (tags/mods/regexes resolved by {@link SpecResolver}). */
    public List<ResourceLocation> items() {
        return SpecResolver.items(itemEntries.stream().map(Entry::spec).toList());
    }

    public List<ResourceLocation> items(ItemLockKind kind) {
        return SpecResolver.items(itemEntries.stream().filter(e -> e.kinds().contains(kind)).map(Entry::spec).toList());
    }

    /** §96: see {@link #items()}. */
    public List<ResourceLocation> blocks() {
        return SpecResolver.blocks(blockEntries.stream().map(Entry::spec).toList());
    }

    public List<ResourceLocation> blocks(BlockLockKind kind) {
        return SpecResolver.blocks(blockEntries.stream().filter(e -> e.kinds().contains(kind)).map(Entry::spec).toList());
    }

    public record Entry<K extends Enum<K>>(ItemSpec spec, Set<K> kinds) {
    }

    public static final Codec<Entry<ItemLockKind>> ITEM_ENTRY_CODEC =
            entryCodec("item", ItemLockKind.CODEC, ItemLockKind.DEFAULT, ItemLockKind.class);
    public static final Codec<Entry<BlockLockKind>> BLOCK_ENTRY_CODEC =
            entryCodec("block", BlockLockKind.CODEC, BlockLockKind.DEFAULT, BlockLockKind.class);

    private static <K extends Enum<K>> Codec<Entry<K>> entryCodec(String key, Codec<K> kindCodec, Set<K> defaults, Class<K> kindClass) {
        Codec<Entry<K>> objectCodec = RecordCodecBuilder.<Entry<K>>create(instance -> instance.group(
                SPEC_CODEC.fieldOf(key).forGetter(Entry::spec),
                kindCodec.listOf().fieldOf("kinds").forGetter(e -> List.copyOf(e.kinds()))
        ).apply(instance, (spec, kinds) -> new Entry<>(spec, kindSet(kinds, kindClass))));
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<Entry<K>, T>> decode(DynamicOps<T> ops, T input) {
                if (ops.getStringValue(input).result().isPresent()) {
                    return SPEC_CODEC.decode(ops, input).map(p -> p.mapFirst(spec -> new Entry<>(spec, defaults)));
                }
                Optional<MapLike<T>> map = ops.getMap(input).result();
                if (map.isEmpty()) {
                    return DataResult.error(() -> "expected a selector string or {\"" + key + "\": ..., \"kinds\": [...]}, got " + input);
                }
                T selectorValue = map.get().get(key);
                if (selectorValue == null) {
                    return DataResult.error(() -> "missing '" + key + "' in " + input);
                }
                DataResult<ItemSpec> spec = SPEC_CODEC.parse(ops, selectorValue);
                if (spec.error().isPresent()) {
                    String message = spec.error().get().message();
                    return DataResult.error(() -> message);
                }
                ItemSpec selector = spec.result().orElseThrow();
                T kindsValue = map.get().get("kinds");
                if (kindsValue == null) {
                    return DataResult.error(() -> "missing 'kinds' for '" + selector + "'");
                }
                DataResult<List<K>> kinds = ops.getStringValue(kindsValue).result().isPresent()
                        ? kindCodec.parse(ops, kindsValue).map(List::of)
                        : kindCodec.listOf().parse(ops, kindsValue);
                if (kinds.error().isPresent()) {
                    String message = kinds.error().get().message();
                    return DataResult.error(() -> "'" + selector + "': " + message);
                }
                List<K> kindList = kinds.result().orElseThrow();
                if (kindList.isEmpty()) {
                    return DataResult.error(() -> "'kinds' is empty for '" + selector + "'");
                }
                return DataResult.success(Pair.of(new Entry<>(selector, kindSet(kindList, kindClass)), input));
            }

            @Override
            public <T> DataResult<T> encode(Entry<K> input, DynamicOps<T> ops, T prefix) {
                if (input.kinds().equals(defaults)) {
                    return SPEC_CODEC.encode(input.spec(), ops, prefix);
                }
                return objectCodec.encode(input, ops, prefix);
            }
        };
    }

    private static <K extends Enum<K>> Set<K> kindSet(List<K> kinds, Class<K> kindClass) {
        EnumSet<K> set = EnumSet.noneOf(kindClass);
        set.addAll(kinds);
        return Collections.unmodifiableSet(set);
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
            StrictOptionalFieldCodec.listOrEmpty(ITEM_ENTRY_CODEC, "items").forGetter(ElementLockTarget::itemEntries),
            StrictOptionalFieldCodec.listOrEmpty(BLOCK_ENTRY_CODEC, "blocks").forGetter(ElementLockTarget::blockEntries),
            StrictOptionalFieldCodec.withDefault(Codec.BOOL, "hide_from_jei", false).forGetter(ElementLockTarget::hideFromJei)
    ).apply(instance, ElementLockTarget::new));

    private static final MapCodec<ElementLockTarget> CHECKED_MAP_CODEC = new MapCodec<>() {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return MAP_CODEC.keys(ops);
        }

        @Override
        public <T> DataResult<ElementLockTarget> decode(DynamicOps<T> ops, MapLike<T> input) {
            DataResult<ElementLockTarget> result = MAP_CODEC.decode(ops, input);
            if (result.error().isPresent()) {
                String message = result.error().get().message();
                return DataResult.error(() -> message);
            }
            return result.flatMap(ElementLockTarget::validate);
        }

        @Override
        public <T> RecordBuilder<T> encode(ElementLockTarget input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return MAP_CODEC.encode(input, ops, prefix);
        }
    };

    public static final Codec<ElementLockTarget> CODEC = CHECKED_MAP_CODEC.codec();

    /**
     * §81: {@code items} と {@code blocks} が両方空なら何もゲートしないので拒否する
     * ({@link RecipeLockTarget} の空 {@code recipes} チェックと同趣旨の防御)。
     */
    private static DataResult<ElementLockTarget> validate(ElementLockTarget target) {
        if (target.itemEntries().isEmpty() && target.blockEntries().isEmpty()) {
            return DataResult.error(() -> "research_lib:element lock target declares neither 'items' nor 'blocks' - it would gate nothing");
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
