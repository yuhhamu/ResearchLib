package com.yuhhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

public record ResearchBench(
        ResourceLocation block,
        List<ResourceLocation> acceptedConversions,
        PackSlotLayout packSlots
) {

    private record Raw(ResourceLocation block, Optional<ResourceLocation> single, List<ResourceLocation> list,
                       PackSlotLayout packSlots) {
    }

    private static final Codec<Raw> RAW = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(Raw::block),
            StrictOptionalFieldCodec.of(ResourceLocation.CODEC, "accepted_conversion").forGetter(Raw::single),
            StrictOptionalFieldCodec.listOrEmpty(ResourceLocation.CODEC, "accepted_conversions").forGetter(Raw::list),
            StrictOptionalFieldCodec.withDefault(PackSlotLayout.CODEC, "pack_slots", PackSlotLayout.DEDICATED_LAYOUT).forGetter(Raw::packSlots)
    ).apply(instance, Raw::new));

    public static final Codec<ResearchBench> CODEC = RAW.comapFlatMap(ResearchBench::fromRaw,
            bench -> new Raw(bench.block(), Optional.empty(), bench.acceptedConversions(), bench.packSlots()));

    private static DataResult<ResearchBench> fromRaw(Raw raw) {
        LinkedHashSet<ResourceLocation> ids = new LinkedHashSet<>();
        raw.single().ifPresent(ids::add);
        ids.addAll(raw.list());
        if (ids.isEmpty()) {
            return DataResult.error(() -> "research_bench needs accepted_conversions (or accepted_conversion)");
        }
        return DataResult.success(new ResearchBench(raw.block(), List.copyOf(new ArrayList<>(ids)), raw.packSlots()));
    }
}
