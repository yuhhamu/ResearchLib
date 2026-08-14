package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffect;
import com.yuuhamu.researchlib.core.unlock.ResearchUnlockEffects;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** data/&lt;namespace&gt;/research_node/&lt;id&gt;.json (design doc §6.2). */
public record ResearchNode(
        List<ResourceLocation> prerequisites,
        List<CostEntry> cost,
        List<ResearchUnlockEffect> unlocks,
        DisplayInfo display
) {

    public static final Codec<ResearchNode> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("prerequisites", List.of()).forGetter(ResearchNode::prerequisites),
            CostEntry.CODEC.listOf().optionalFieldOf("cost", List.of()).forGetter(ResearchNode::cost),
            ResearchUnlockEffects.CODEC.listOf().optionalFieldOf("unlocks", List.of()).forGetter(ResearchNode::unlocks),
            DisplayInfo.CODEC.fieldOf("display").forGetter(ResearchNode::display)
    ).apply(instance, ResearchNode::new));

    public record CostEntry(ResourceLocation currency, long amount) {
        public static final Codec<CostEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("currency").forGetter(CostEntry::currency),
                Codec.LONG.fieldOf("amount").forGetter(CostEntry::amount)
        ).apply(instance, CostEntry::new));
    }

    public record DisplayInfo(
            String title,
            String description,
            ResourceLocation icon,
            ResourceLocation category,
            int sortHint
    ) {
        public static final Codec<DisplayInfo> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("title").forGetter(DisplayInfo::title),
                Codec.STRING.optionalFieldOf("description", "").forGetter(DisplayInfo::description),
                ResourceLocation.CODEC.fieldOf("icon").forGetter(DisplayInfo::icon),
                ResourceLocation.CODEC.fieldOf("category").forGetter(DisplayInfo::category),
                Codec.INT.optionalFieldOf("sort_hint", 0).forGetter(DisplayInfo::sortHint)
        ).apply(instance, DisplayInfo::new));
    }
}
