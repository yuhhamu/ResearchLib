package com.yuhhamu.researchlib.core.data;

public final class ResearchCurrencyReloadListener extends AbstractCodecReloadListener<ResearchCurrency> {
    public ResearchCurrencyReloadListener() {
        super(ResearchCurrency.CODEC, "research_currency", "research currencies");
    }
}
