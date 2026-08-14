package com.yuuhamu.researchlib.core.data;

public final class ResearchNodeReloadListener extends AbstractCodecReloadListener<ResearchNode> {
    public ResearchNodeReloadListener() {
        super(ResearchNode.CODEC, "research_node", "research nodes");
    }
}
