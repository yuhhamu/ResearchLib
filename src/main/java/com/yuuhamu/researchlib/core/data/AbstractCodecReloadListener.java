package com.yuuhamu.researchlib.core.data;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * Generic {@code data/&lt;namespace&gt;/&lt;directory&gt;/*.json} loader backed by a Mojang {@link Codec}
 * (design doc §6.2/§7.3/§7.5). Kept as a thin subclass of the non-generic vanilla
 * {@code SimpleJsonResourceReloadListener} (rather than any newer codec-aware base class) for
 * 1.20.1 compatibility.
 */
public abstract class AbstractCodecReloadListener<T> extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final Codec<T> codec;
    private final String logName;
    private volatile Map<ResourceLocation, T> entries = Map.of();

    protected AbstractCodecReloadListener(Codec<T> codec, String directory, String logName) {
        super(new Gson(), directory);
        this.codec = codec;
        this.logName = logName;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> object, ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<ResourceLocation, T> parsed = new HashMap<>();
        object.forEach((id, json) -> codec.parse(JsonOps.INSTANCE, json).resultOrPartial(
                error -> LOGGER.error("research_lib: failed to parse {} {}: {}", logName, id, error)
        ).ifPresent(value -> parsed.put(id, value)));
        this.entries = Map.copyOf(parsed);
        LOGGER.info("research_lib: loaded {} {}", parsed.size(), logName);
    }

    public Map<ResourceLocation, T> entries() {
        return entries;
    }
}
