package com.yuhhamu.researchlib.core.data;

/**
 * §81 (2026-10-31): 拡張用・現状未使用。読み込んだ結果を参照するコードが存在しない -
 * 理由と扱いは {@link ResearchModule} の Javadoc 参照。
 */
public final class ResearchModuleReloadListener extends AbstractCodecReloadListener<ResearchModule> {
    public ResearchModuleReloadListener() {
        super(ResearchModule.CODEC, "research_module", "research modules");
    }
}
