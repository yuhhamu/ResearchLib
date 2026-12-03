package com.yuhhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * §52 (2026-09-08): an optional-field {@link MapCodec} that <b>propagates</b> decode errors instead
 * of swallowing them.
 *
 * <p>DFU's stock {@code Codec#optionalFieldOf} ({@code OptionalFieldCodec}, still the behavior in the
 * DFU 6.0.8 that ships with Minecraft 1.20.1) treats <em>any</em> decode failure of a present field
 * exactly like an absent field: it returns {@code Optional.empty()} (or the supplied default) and
 * discards the error. For {@code research_node}'s gameplay-semantic fields ({@code locks},
 * {@code reveals}, {@code unlocks}, {@code trigger}, {@code cost}, {@code science_pack_cost},
 * {@code prerequisites}) that leniency is actively dangerous: the §52 root cause was precisely a
 * {@code locks} array that failed to decode and was silently replaced by an empty list, so 93 nodes
 * "loaded fine" while gating nothing. With this codec the node instead fails to parse and
 * {@code AbstractCodecReloadListener} logs the real error with the node id.</p>
 *
 * <p>Absent field → {@code Optional.empty()} (unchanged). Present field → the element codec's
 * result, errors included. Encoding is identical to the stock codec (absent when empty).</p>
 */
public final class StrictOptionalFieldCodec<A> extends MapCodec<Optional<A>> {

    private final String name;
    private final Codec<A> elementCodec;

    private StrictOptionalFieldCodec(String name, Codec<A> elementCodec) {
        this.name = name;
        this.elementCodec = elementCodec;
    }

    public static <A> MapCodec<Optional<A>> of(Codec<A> elementCodec, String name) {
        return new StrictOptionalFieldCodec<>(name, elementCodec);
    }

    /** Convenience for the "absent means empty list" fields; an empty list encodes as absent. */
    public static <A> MapCodec<List<A>> listOrEmpty(Codec<A> elementCodec, String name) {
        return of(elementCodec.listOf(), name).xmap(
                opt -> opt.orElse(List.of()),
                list -> list.isEmpty() ? Optional.empty() : Optional.of(list)
        );
    }

    /**
     * §71: the "absent means this default" fields, kept strict for exactly the same reason - a
     * present-but-malformed value (a misspelled enum constant, a string where a number belongs)
     * must reject the node with a logged error rather than silently research on the default curve.
     * A value equal to the default encodes as absent, so round-tripping through the node editor
     * does not litter every node with redundant fields.
     */
    public static <A> MapCodec<A> withDefault(Codec<A> elementCodec, String name, A defaultValue) {
        return of(elementCodec, name).xmap(
                opt -> opt.orElse(defaultValue),
                value -> java.util.Objects.equals(value, defaultValue) ? Optional.empty() : Optional.of(value)
        );
    }

    @Override
    public <T> DataResult<Optional<A>> decode(DynamicOps<T> ops, MapLike<T> input) {
        T value = input.get(name);
        if (value == null) {
            return DataResult.success(Optional.empty());
        }
        return elementCodec.parse(ops, value).map(Optional::of);
    }

    @Override
    public <T> RecordBuilder<T> encode(Optional<A> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
        if (input.isPresent()) {
            return prefix.add(name, elementCodec.encodeStart(ops, input.get()));
        }
        return prefix;
    }

    @Override
    public <T> Stream<T> keys(DynamicOps<T> ops) {
        return Stream.of(ops.createString(name));
    }

    @Override
    public String toString() {
        return "StrictOptionalFieldCodec[" + name + ": " + elementCodec + ']';
    }
}
