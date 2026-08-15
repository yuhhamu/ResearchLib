package com.yuuhamu.researchlib.core.data;

public final class ResearchBenchReloadListener extends AbstractCodecReloadListener<ResearchBench> {
    public ResearchBenchReloadListener() {
        super(ResearchBench.CODEC, "research_bench", "research benches");
    }
}
