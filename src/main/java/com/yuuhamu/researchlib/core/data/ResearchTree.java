package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * data/&lt;namespace&gt;/research_tree/&lt;id&gt;.json (design doc §13.3). The ID corresponds to the
 * value used in {@link ResearchNode.DisplayInfo#category()}. Whether a given tree is actually
 * active in a given world is NOT decided here - this record is just the reload-time definition;
 * live enable/disable evaluation (force config / world-creation choice / this record's
 * {@link #defaultEnabled()} fallback) is {@code core.tree.ResearchTreeState}'s job (§13.9).
 */
public record ResearchTree(
        String displayName,
        ResourceLocation icon,
        boolean defaultEnabled
) {

    public static final Codec<ResearchTree> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("display_name").forGetter(ResearchTree::displayName),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ResearchTree::icon),
            Codec.BOOL.optionalFieldOf("default_enabled", true).forGetter(ResearchTree::defaultEnabled)
    ).apply(instance, ResearchTree::new));
}
