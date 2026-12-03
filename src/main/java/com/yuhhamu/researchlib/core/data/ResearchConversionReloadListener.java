package com.yuhhamu.researchlib.core.data;

public final class ResearchConversionReloadListener extends AbstractCodecReloadListener<ResearchConversion> {
    public ResearchConversionReloadListener() {
        super(ResearchConversion.CODEC, "research_conversion", "research conversions");
    }
}
