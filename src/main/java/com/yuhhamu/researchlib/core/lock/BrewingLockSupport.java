package com.yuhhamu.researchlib.core.lock;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;
import java.util.List;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Public decision point for {@code research_lib:brewing} locks (design doc §24.2.1). Mirrors
 * {@link ActionLockSupport}/{@link ElementLockSupport}'s OR-across-revealers shape: an
 * (ingredient, base_potion) combination never declared in any node's {@code locks} is always
 * unlocked (untracked = always allowed, §12.1's opt-in principle).
 *
 * <p>A single bottle slot is checked against <em>two</em> possible {@link
 * ResearchBrewingIndex.Match} keys - a specific one (this ingredient with this bottle's actual
 * base potion) and a generic one (this ingredient with no base potion specified, i.e. "any base
 * potion") - because a node may have declared either shape (design doc §24.2.1: {@code
 * base_potion} omitted means "ingredient alone gates every base potion"). The slot is locked if
 * either key is gated and unrevealed for this scope.</p>
 */
public final class BrewingLockSupport {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * §81 (2026-10-31): {@code BrewingStandBlockEntityMixin#isBrewable} が1度でも実行されたか。
     *
     * <p>醸造ロックには二重の防御がある: Mixin による {@code isBrewable} の封鎖(醸造が始まらない)
     * と、{@code BrewingLockEventHandler} による {@code PotionBrewEvent.Pre} のキャンセルである。
     * 後者は {@code doBrew} 到達後 = <b>燃料1チャージと400tickを消費した後</b>に発火するため、
     * Mixin が効いていない環境では「20秒ごとに燃料を1チャージ食い続け、ポーションは永遠に
     * 変わらない」という、プレイヤーから見てほぼデバッグ不能な状態になる(§73.14 で実機報告された
     * 「ロックされていない」の正体)。Mixin の適用失敗は {@code research_lib.mixins.json} の
     * {@code required: true} で普通はクラッシュするが、他Modとの競合で {@code isBrewable} に
     * 注入できない構成は起こりうる。その場合にログで気付けるようにするのがこのフラグ。</p>
     */
    private static final AtomicBoolean BREWABLE_GATE_ACTIVE = new AtomicBoolean(false);
    private static final AtomicBoolean MIXIN_MISSING_WARNED = new AtomicBoolean(false);

    /** §81: Mixin 側から毎回呼ばれる(セットするだけ)。 */
    public static void markBrewableGateActive() {
        BREWABLE_GATE_ACTIVE.set(true);
    }

    /**
     * §81: {@code PotionBrewEvent.Pre} をキャンセルする直前に呼ぶ。Mixin が1度も動いていない
     * のにここに来たということは、{@code isBrewable} の封鎖が効いていない = 燃料と時間を
     * 捨ててから何も起きない経路しか残っていない、ということなので一度だけ WARN を出す。
     */
    public static void warnIfBrewableGateMissing() {
        if (BREWABLE_GATE_ACTIVE.get()) {
            return;
        }
        if (MIXIN_MISSING_WARNED.compareAndSet(false, true)) {
            LOGGER.warn("research_lib: BrewingStandBlockEntityMixin#isBrewable が一度も実行されていないのに "
                    + "research_lib:brewing ロックが PotionBrewEvent.Pre をキャンセルしました。Mixin が適用されていない"
                    + "可能性があります(他Modとの競合など)。この状態では醸造台は燃料1チャージと400tickを消費してから"
                    + "何も起きず、20秒ごとに燃料を消費し続けます。ロック自体は機能していますが、プレイヤーには"
                    + "「壊れている」ようにしか見えないため、research_lib.mixins.json の適用状況を確認してください。");
        }
    }

    /**
     * §98: is this (ingredient, bottle potion, output potion) brew locked for {@code scopeKey}?
     * Checks the four keys a lock can be written as - each of base / result given or "any".
     */
    public static boolean isBrewLocked(ServerLevel overworld, UUID scopeKey, ResourceLocation ingredientId,
                                       Optional<ResourceLocation> basePotionId, Optional<ResourceLocation> resultPotionId) {
        for (Optional<ResourceLocation> base : basePotionId.isPresent() ? List.of(basePotionId, Optional.<ResourceLocation>empty()) : List.of(basePotionId)) {
            for (Optional<ResourceLocation> result : resultPotionId.isPresent() ? List.of(resultPotionId, Optional.<ResourceLocation>empty()) : List.of(resultPotionId)) {
                if (isMatchLocked(overworld, scopeKey, new ResearchBrewingIndex.Match(ingredientId, base, result))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** §98: one gated key as declared (the lock-status screen lists keys, not brews). */
    public static boolean isKeyLocked(ServerLevel overworld, UUID scopeKey, ResearchBrewingIndex.Match match) {
        return isMatchLocked(overworld, scopeKey, match);
    }

    // ---- §98 (2026-12-04): whose research a brewing stand uses --------------------------------

    private record StandContext(ServerLevel level, BlockPos pos) {
    }

    /** Set by {@code BrewingStandBlockEntityMixin} around {@code serverTick}, read by both gates. */
    private static final ThreadLocal<StandContext> CURRENT_STAND = new ThreadLocal<>();

    public static void enterStand(net.minecraft.world.level.Level level, BlockPos pos) {
        if (level instanceof ServerLevel serverLevel) {
            CURRENT_STAND.set(new StandContext(serverLevel, pos));
        }
    }

    public static void exitStand() {
        CURRENT_STAND.remove();
    }

    /**
     * §98: would the brewing stand currently ticking (see {@link #enterStand}) be refused for these
     * slots? The stand uses the research of the player who placed it (WhoPutItThere), like furnaces
     * ({@code MachineCraftGate}); unknown placer, or no stand context, is an unknown actor (§99).
     * Every bottle is checked with its real output ({@link BrewingRecipeRegistry#getOutput}, which
     * covers vanilla and modded brewing recipes); one locked bottle stops the whole stand.
     */
    public static boolean isStandLocked(List<ItemStack> items) {
        if (items.size() <= INGREDIENT_SLOT || ResearchBrewingIndex.gatedMatches().isEmpty()) {
            return false;
        }
        ItemStack ingredient = items.get(INGREDIENT_SLOT);
        if (ingredient.isEmpty()) {
            return false;
        }
        ResourceLocation ingredientId = ForgeRegistries.ITEMS.getKey(ingredient.getItem());
        if (ingredientId == null || !ResearchBrewingIndex.isGatedIngredient(ingredientId)) {
            return false;
        }
        StandContext stand = CURRENT_STAND.get();
        MinecraftServer server = stand != null ? stand.level().getServer() : ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return false; // fail open (§12.1)
        }
        // §99: unknown placer (or no stand context) = unknown actor.
        UUID scopeKey = (stand == null ? Optional.<UUID>empty() : WhoPutItTherePlacerLookup.placerScopeOf(stand.level(), stand.pos()))
                .or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
        ServerLevel overworld = server.overworld();
        for (int slot = 0; slot < BOTTLE_SLOT_COUNT && slot < items.size(); slot++) {
            ItemStack bottle = items.get(slot);
            if (bottle.isEmpty()) {
                continue;
            }
            ItemStack output = BrewingRecipeRegistry.getOutput(bottle, ingredient);
            if (output.isEmpty()) {
                continue; // this bottle would not brew anyway
            }
            Optional<ResourceLocation> base = Optional.ofNullable(ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(bottle)));
            Optional<ResourceLocation> result = Optional.ofNullable(ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(output)));
            if (isBrewLocked(overworld, scopeKey, ingredientId, base, result)) {
                return true;
            }
        }
        return false;
    }

    private static final int INGREDIENT_SLOT = 3;
    private static final int BOTTLE_SLOT_COUNT = 3;

    private static boolean isMatchLocked(ServerLevel overworld, UUID scopeKey, ResearchBrewingIndex.Match match) {
        if (!ResearchBrewingIndex.isGated(match)) {
            return false;
        }
        // §99: null scope = an actor nobody can name (policy: locked while gated).
        if (scopeKey == null) {
            return true;
        }
        for (ResourceLocation nodeId : ResearchBrewingIndex.revealersFor(match)) {
            if (ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                return false;
            }
        }
        return true;
    }

    private BrewingLockSupport() {
    }
}
