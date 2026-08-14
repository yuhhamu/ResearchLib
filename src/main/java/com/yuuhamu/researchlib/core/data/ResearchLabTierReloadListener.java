package com.yuuhamu.researchlib.core.data;

public final class ResearchLabTierReloadListener extends AbstractCodecReloadListener<ResearchLabTier> {
    public ResearchLabTierReloadListener() {
        super(ResearchLabTier.CODEC, "research_lab_tier", "research lab tiers");
    }
}
