package com.yuhhamu.researchlib.core.data;

public final class ResearchTreeReloadListener extends AbstractCodecReloadListener<ResearchTree> {
    public ResearchTreeReloadListener() {
        super(ResearchTree.CODEC, "research_tree", "research trees");
    }
}
