package com.yuhhamu.researchlib.core.data;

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

    /**
     * §81 (2026-10-31): §13.7 の条件評価に渡す {@link ICondition.IContext}。
     *
     * <p>以前は {@code ICondition.IContext.EMPTY} を渡していた。EMPTY はタグ情報を一切持たない
     * スタブなので、{@code forge:tag_empty} のようにタグの中身を参照する条件が常に
     * 「タグは空」として評価され、本来成立するはずの variant が選ばれなかった(逆も起こる)。
     * Forge は {@code AddReloadListenerEvent#getConditionContext()} で、そのリロードで実際に
     * 構築されたタグを見られる本物の {@code IContext} を渡してくれる - レシピ/アドバンスメントの
     * 条件評価が使っているのと同じものなので、§13.7 もそれに揃える。</p>
     *
     * <p>{@code AddReloadListenerEvent} ごとに {@code ResearchDataManager#onAddReloadListeners}
     * から差し替えられる。差し替え前(= まだ1度もリロードが始まっていない)に読まれた場合は
     * 従来どおり EMPTY にフォールバックする。</p>
     */
    private static volatile ICondition.IContext conditionContext = ICondition.IContext.EMPTY;

    /** §81: {@code ResearchDataManager#onAddReloadListeners} から、リロード開始時に1回呼ばれる。 */
    public static void setConditionContext(ICondition.IContext context) {
        conditionContext = context != null ? context : ICondition.IContext.EMPTY;
    }

    private final Codec<T> codec;
    private final String logName;
    private volatile Map<ResourceLocation, T> entries = Map.of();
    /**
     * §81 (2026-10-31): {@link #apply} が走るたびに1つ増える世代カウンタ。
     *
     * <p>{@code ResearchDataManager#graph()} はこれまで「{@code entries()} の<b>参照</b>が
     * 前回と違うか」でキャッシュの陳腐化を判定していたが、{@code Map.copyOf} は要素0件のとき
     * JDK のシングルトン空Mapを返すため、2回連続で0件だと参照が同一になりグラフが再計算されない
     * (例: データパックを一時的に外して {@code /reload} → 戻して {@code /reload} の片方が
     * 取りこぼされる)。単調増加の世代番号なら内容に依存せず必ず無効化できる。</p>
     */
    private volatile int generation;

    protected AbstractCodecReloadListener(Codec<T> codec, String directory, String logName) {
        super(new Gson(), directory);
        this.codec = codec;
        this.logName = logName;
    }

    /** §96: runs once at the start of {@link #apply}, before anything is parsed. */
    protected void beforeApply() {
    }

    /** §96: entries defined by scripts (KubeJS), added after the datapack files - a script entry wins over a file. */
    protected Map<ResourceLocation, JsonElement> scriptEntries() {
        return Map.of();
    }

    /** §96: ids a script removed; a datapack file with one of these ids is not loaded. */
    protected java.util.Set<ResourceLocation> scriptRemovals() {
        return java.util.Set.of();
    }

    /** §96: the published file format -> the shape {@link #codec} decodes. Identity by default. */
    protected JsonElement toInternal(ResourceLocation id, JsonElement json) {
        return json;
    }

    protected Map<ResourceLocation, JsonElement> builtinEntries() {
        return Map.of();
    }

    protected boolean mergeFields() {
        return false;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> object, ResourceManager resourceManager, ProfilerFiller profiler) {
        beforeApply();
        Map<ResourceLocation, JsonElement> merged = mergeFields()
                ? layered(object)
                : new java.util.LinkedHashMap<>(object);
        if (!mergeFields()) {
            scriptRemovals().forEach(merged::remove);
            merged.putAll(scriptEntries());
        }
        Map<ResourceLocation, T> parsed = new HashMap<>();
        merged.forEach((id, json) -> {
            JsonElement selected = selectConditionalVariant(json);
            if (selected == null) {
                // §13.7: no variant's conditions matched - treat as though this ID was never
                // defined at all (not an error, no log; same as a plain missing file).
                return;
            }
            try {
                selected = toInternal(id, selected);
            } catch (RuntimeException e) {
                LOGGER.error("research_lib: failed to parse {} {}: {}", logName, id, e.toString());
                return;
            }
            codec.parse(JsonOps.INSTANCE, selected).resultOrPartial(
                    error -> LOGGER.error("research_lib: failed to parse {} {}: {}", logName, id, error)
            ).ifPresent(value -> parsed.put(id, value));
        });
        this.entries = Map.copyOf(parsed);
        this.generation++; // §81: 参照同一性ではなく世代番号でキャッシュを無効化する
        LOGGER.info("research_lib: loaded {} {}", parsed.size(), logName);
    }

    private Map<ResourceLocation, JsonElement> layered(Map<ResourceLocation, JsonElement> files) {
        Map<ResourceLocation, JsonElement> out = new java.util.LinkedHashMap<>();
        builtinEntries().forEach((id, json) -> out.put(id, json.deepCopy()));
        files.forEach((id, json) -> {
            JsonElement selected = selectConditionalVariant(json);
            if (selected != null) {
                overlay(out, id, selected);
            }
        });
        scriptRemovals().forEach(out::remove);
        scriptEntries().forEach((id, json) -> overlay(out, id, json));
        return out;
    }

    private static void overlay(Map<ResourceLocation, JsonElement> out, ResourceLocation id, JsonElement json) {
        JsonElement base = out.get(id);
        if (base != null && base.isJsonObject() && json.isJsonObject()) {
            JsonObject combined = base.getAsJsonObject().deepCopy();
            json.getAsJsonObject().entrySet().forEach(e -> combined.add(e.getKey(), e.getValue().deepCopy()));
            out.put(id, combined);
        } else {
            out.put(id, json.deepCopy());
        }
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
        // §81: EMPTY ではなく AddReloadListenerEvent 由来の本物の IContext(フィールドの Javadoc 参照)。
        ICondition.IContext ctx = conditionContext;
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

    /**
     * §81: このリスナーが何回 {@link #apply} を終えたか。{@code ResearchDataManager#graph()} の
     * キャッシュ無効化に使う(フィールドの Javadoc 参照)。
     */
    public int generation() {
        return generation;
    }
}
