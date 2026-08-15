package com.yuuhamu.researchlib.core.data;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * Generic {@code data/&lt;namespace&gt;/&lt;directory&gt;/*.json} loader backed by a Mojang {@link Codec}
 * (design doc §6.2/§7.3/§7.5). Kept as a thin subclass of the non-generic vanilla
 * {@code SimpleJsonResourceReloadListener} (rather than any newer codec-aware base class) for
 * 1.20.1 compatibility.
 *
 * <p>Also implements design doc §13.7: a file's root JSON may be either a single object (the
 * original, still-supported form - always loaded unconditionally) or an array of
 * {@code {"conditions": [...], ...actual fields}} variants, evaluated top to bottom, first match
 * wins. This lets a mod that depends on ResearchLib swap an entire node's content based on which
 * other mods are installed ({@code forge:mod_loaded} etc.) without ResearchLib inventing its own
 * conditional-data format - it reuses Forge's standard {@link ICondition}/{@link CraftingHelper}
 * mechanism, the same one recipes/advancements already use.</p>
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
        object.forEach((id, json) -> {
            JsonElement selected = selectConditionalVariant(json);
            if (selected == null) {
                // §13.7: no variant's conditions matched - treat as though this ID was never
                // defined at all (not an error, no log; same as a plain missing file).
                return;
            }
            codec.parse(JsonOps.INSTANCE, selected).resultOrPartial(
                    error -> LOGGER.error("research_lib: failed to parse {} {}: {}", logName, id, error)
            ).ifPresent(value -> parsed.put(id, value));
        });
        this.entries = Map.copyOf(parsed);
        LOGGER.info("research_lib: loaded {} {}", parsed.size(), logName);
    }

    /**
     * §13.7: resolves the root JSON down to the single {@link JsonObject} that should actually be
     * decoded by {@link #codec}, or {@code null} if the file is the array form and no element's
     * {@code conditions} evaluated true.
     *
     * <p>A plain (non-array) root is returned as-is, unconditionally - this preserves every
     * existing single-object sample file's behavior exactly (§13.7: "単一オブジェクト形式も従来通り
     * 引き続き有効"), without depending on whatever default {@link CraftingHelper#processConditions}
     * happens to use for a missing {@code conditions} key (left unconfirmed by the design doc's
     * §13.7 javap investigation).</p>
     *
     * <p>Within the array form, an element with no {@code conditions} member is treated as
     * unconditionally true (§13.7: "conditionsを省略した要素は無条件で真として扱う") - checked
     * explicitly here rather than relying on {@code CraftingHelper}'s internal default, for the
     * same reason.</p>
     */
    private static JsonElement selectConditionalVariant(JsonElement root) {
        if (!root.isJsonArray()) {
            return root;
        }
        JsonArray array = root.getAsJsonArray();
        ICondition.IContext ctx = ICondition.IContext.EMPTY;
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject variant = element.getAsJsonObject();
            if (!variant.has("conditions") || CraftingHelper.processConditions(variant, "conditions", ctx)) {
                return variant;
            }
        }
        return null;
    }

    public Map<ResourceLocation, T> entries() {
        return entries;
    }
}
