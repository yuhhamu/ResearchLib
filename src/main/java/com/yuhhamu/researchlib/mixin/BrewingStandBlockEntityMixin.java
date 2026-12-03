package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.BrewingLockSupport;
import com.yuhhamu.researchlib.core.lock.ResearchBrewingIndex;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * §73.14 (2026-09-12): makes a {@code research_lib:brewing} lock <b>visible</b>, on top of the
 * {@code PotionBrewEvent.Pre} cancel that {@link com.yuhhamu.researchlib.core.lock.BrewingLockEventHandler}
 * already performs.
 *
 * <p>The event cancel alone is a correct gate but an invisible one, and it was reported as
 * 「ロックされていない」 in実機 testing. Verified by driving a real brewing stand over RCON on the
 * test server: with the lock active the potion never changes - but the stand still runs the full
 * 400-tick timer, consumes a blaze-powder charge, then silently restarts the cycle, burning one
 * fuel charge every 20 seconds forever. From the player's chair that is indistinguishable from a
 * working brewing stand right up until they notice the bottle never changed, which is why it read
 * as "not locked at all".</p>
 *
 * <p>{@code isBrewable} is vanilla's single private choke point: {@code serverTick} consults it
 * both to decide whether to <em>start</em> a cycle (consuming fuel and setting {@code brewTime})
 * and whether to <em>finish</em> one ({@code doBrew}). Forcing {@code false} therefore stops the
 * bubbles and the arrow before they ever move and stops the fuel drain - the same "nothing happens
 * at all" signal a locked crafting recipe gives with an empty result slot. This mirrors
 * {@link AbstractFurnaceBlockEntityMixin}'s treatment of {@code canBurn} (§12.5) exactly.</p>
 *
 * <p>Mixin is justified here under known-issue #132's rule (check for a dedicated Forge event
 * first): Forge 1.20.1-47.4.6 exposes only {@code PotionBrewEvent.Pre}/{@code Post} and
 * {@code PlayerBrewedPotionEvent} for brewing - there is no "may this stand brew" event, and
 * {@code Pre} fires only at completion, i.e. after the fuel has already been spent. Target method
 * confirmed with {@code javap -p} against the pinned Forge 47.4.6 official-mapped jar:
 * {@code private static boolean isBrewable(NonNullList<ItemStack>)}.</p>
 *
 * <p>Scope: the same server-wide approximation the event handler documents - {@code isBrewable} is
 * static and carries no player, and while a {@code BlockPos} would be reachable from the block
 * entity, the gate must agree with the event handler's decision or the two would disagree on the
 * same brew.</p>
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandBlockEntityMixin {

    private static final int RESEARCHLIB_INGREDIENT_SLOT = 3;
    private static final int RESEARCHLIB_BOTTLE_SLOT_COUNT = 3;

    @Inject(
            method = "isBrewable(Lnet/minecraft/core/NonNullList;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void researchlib$gateIsBrewable(NonNullList<ItemStack> items, CallbackInfoReturnable<Boolean> cir) {
        // §81 (2026-10-31): Mixin が適用されたことの記録。BrewingLockEventHandler は
        // PotionBrewEvent.Pre のキャンセルが doBrew 到達後であることを知っているので、この
        // フラグが立っていなければ「Mixin が効いていない環境」と判断して一度だけ WARN を出す。
        BrewingLockSupport.markBrewableGateActive();
        if (!ResearchLibServerConfig.enableBrewingLock()) {
            return;
        }
        // §81: ホットパスの早期リターン。isBrewable は醸造台ごとに毎tick呼ばれるため、以前は
        // 材料スロットが空でなければ必ずボトル3本分の PotionUtils#getPotion(NBT読み＋
        // レジストリ解決)が走っていた。研究ノードが醸造ロックを1件も宣言していない(=大半の
        // modpack)なら、ここで即座に抜ける。
        if (ResearchBrewingIndex.gatedMatches().isEmpty()) {
            return;
        }
        if (items.size() <= RESEARCHLIB_INGREDIENT_SLOT) {
            return;
        }
        ItemStack ingredientStack = items.get(RESEARCHLIB_INGREDIENT_SLOT);
        if (ingredientStack.isEmpty()) {
            return;
        }
        ResourceLocation ingredientId = ForgeRegistries.ITEMS.getKey(ingredientStack.getItem());
        if (ingredientId == null) {
            return;
        }
        // §81: 材料IDがゲート対象集合に入っていなければ、ボトルのポーションを一切読まずに抜ける。
        if (!ResearchBrewingIndex.isGatedIngredient(ingredientId)) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            // Fail open (§12.1): no server context, nothing to gate against.
            return;
        }
        ServerLevel overworld = server.overworld();
        for (int slot = 0; slot < RESEARCHLIB_BOTTLE_SLOT_COUNT && slot < items.size(); slot++) {
            ItemStack bottleStack = items.get(slot);
            if (bottleStack.isEmpty()) {
                continue;
            }
            Potion potion = PotionUtils.getPotion(bottleStack);
            Optional<ResourceLocation> basePotion = Optional.ofNullable(ForgeRegistries.POTIONS.getKey(potion));
            if (BrewingLockSupport.isBrewLocked(overworld, DefaultScopeResolver.SERVER_WIDE_KEY, ingredientId, basePotion)) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
