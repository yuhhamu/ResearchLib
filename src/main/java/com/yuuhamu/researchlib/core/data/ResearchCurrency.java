package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/**
 * data/&lt;namespace&gt;/research_currency/&lt;id&gt;.json (design doc §6.2).
 *
 * <p>{@code tree} (ツリーパック概念, added 2026-08-15): この通貨が所属する{@code research_tree}のID。
 * 省略時はグローバル通貨(どのツリーからも依存関係宣言なしで参照可能)として扱う後方互換動作になる。
 * 設定した場合、所属ツリー以外の{@code research_node}の{@code cost}からこの通貨を参照するには、
 * 参照元ノードの所属ツリー({@code research_tree}の{@code dependencies})にこの通貨の所属ツリーIDを
 * 追加する必要がある({@link ResearchGraphResolver}の依存関係検証パス参照)。</p>
 */
public record ResearchCurrency(String displayName, ResourceLocation icon, Optional<ResourceLocation> tree) {

    public static final Codec<ResearchCurrency> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("display_name").forGetter(ResearchCurrency::displayName),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ResearchCurrency::icon),
            ResourceLocation.CODEC.optionalFieldOf("tree").forGetter(ResearchCurrency::tree)
    ).apply(instance, ResearchCurrency::new));
}
