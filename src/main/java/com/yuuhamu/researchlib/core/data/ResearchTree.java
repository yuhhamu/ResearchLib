package com.yuuhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * data/&lt;namespace&gt;/research_tree/&lt;id&gt;.json (design doc §13.3). The ID corresponds to the
 * value used in {@link ResearchNode.DisplayInfo#category()}. Whether a given tree is actually
 * active in a given world is NOT decided here - this record is just the reload-time definition;
 * live enable/disable evaluation (force config / world-creation choice / this record's
 * {@link #defaultEnabled()} fallback) is {@code core.tree.ResearchTreeState}'s job (§13.9).
 *
 * <p>{@code dependencies} (ツリーパック概念, added 2026-08-15): このツリー(1つの{@code research_tree}
 * とその配下の{@code research_node}/独自の{@code research_currency}/{@code research_conversion}から成る
 * 1パッケージ)が、他のツリーパックの要素(別ツリーのノードや、{@code tree}を宣言した通貨)を
 * {@code prerequisites}/{@code cost}経由で参照して良いことを示す、参照先ツリーIDの一覧。ここに
 * 列挙されていない他ツリーの要素を参照した場合、ロードは失敗しないが警告ログが出る
 * ({@link ResearchGraphResolver}の依存関係検証パス参照)。省略時は空リスト(=他ツリーへの依存なし)。</p>
 */
public record ResearchTree(
        String displayName,
        ResourceLocation icon,
        boolean defaultEnabled,
        List<ResourceLocation> dependencies
) {

    public static final Codec<ResearchTree> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("display_name").forGetter(ResearchTree::displayName),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ResearchTree::icon),
            Codec.BOOL.optionalFieldOf("default_enabled", true).forGetter(ResearchTree::defaultEnabled),
            ResourceLocation.CODEC.listOf().optionalFieldOf("dependencies", List.of()).forGetter(ResearchTree::dependencies)
    ).apply(instance, ResearchTree::new));
}
