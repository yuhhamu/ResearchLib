package com.yuhhamu.researchlib.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * data/&lt;namespace&gt;/research_module/&lt;id&gt;.json (design doc §7.3).
 *
 * <p><b>§81 (2026-10-31) - 拡張用・現状未使用.</b> {@code ResearchDataManager#modules()} の
 * 呼び出し元はコード中に1件も無く、同梱データパックの {@code data/research_lib/research_module/}
 * も0ファイルである。モジュールの効果は現状すべて {@code core.module.BuiltinModuleEffects} /
 * {@code ModModuleEffects}(Javaレジストリ)と {@code item.ResearchModuleItem} が持つ
 * {@code (type, tier)} から決まっており、このデータパック型は一切参照されていない。</p>
 *
 * <p>削除せず残しているのは、§7.3 が「データパックからモジュール種別を追加できる」ことを
 * 前提にした将来の拡張ポイントとして定義しているため。<b>この型に対応する JSON を置いても
 * 現在は何も起きない</b>ので、使う側のコードを書くまではそのつもりで扱うこと
 * ({@link ResearchModuleReloadListener} も同様)。</p>
 */
public record ResearchModule(ResourceLocation type, int tier) {

    public static final Codec<ResearchModule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(ResearchModule::type),
            Codec.INT.fieldOf("tier").forGetter(ResearchModule::tier)
    ).apply(instance, ResearchModule::new));
}
