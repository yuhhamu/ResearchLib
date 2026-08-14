package com.yuuhamu.researchlib.core.data;

public final class ResearchModuleReloadListener extends AbstractCodecReloadListener<ResearchModule> {
    public ResearchModuleReloadListener() {
        super(ResearchModule.CODEC, "research_module", "research modules");
    }
}
