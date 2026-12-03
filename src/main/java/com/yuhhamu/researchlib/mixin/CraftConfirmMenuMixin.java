package com.yuhhamu.researchlib.mixin;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.menu.me.crafting.CraftConfirmMenu;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.ae2.AE2CraftGate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gates {@code CraftConfirmMenu#startJob} (design doc §12.8 Phase 3, 2026-08-15): AE2's own
 * "confirm and start autocrafting" action, reached from both the ME crafting terminal and the
 * pattern terminal. Lives in a separate, {@code required: false} mixin config
 * ({@code research_lib_ae2.mixins.json}) rather than the main {@code research_lib.mixins.json}: AE2
 * is an optional/soft dependency (§12.8, same compileOnly-only treatment as JEI/KubeJS elsewhere in
 * this project), so this mixin's target class must be allowed to simply not exist without crashing
 * mixin application when AE2 isn't installed.
 *
 * <p>No {@code Accessor} is needed for the acting player unlike {@code SmithingMenuMixin}'s
 * {@code ItemCombinerMenuAccessor} case: {@code CraftConfirmMenu} extends {@code AEBaseMenu}, whose
 * {@code getPlayer()} is already {@code public} (verified via {@code javap} against the AE2 15.4.10
 * official-mapped jar) and inherited directly by {@code CraftConfirmMenu} itself, so it's called via
 * a plain {@code (CraftConfirmMenu)(Object) this} cast (both classes are on the compile classpath as
 * a {@code compileOnly} dependency). {@code whatToCraft} (the requested {@code AEKey}) is declared
 * directly on {@code CraftConfirmMenu} itself, so a plain {@code @Shadow} works for it.</p>
 */
@Mixin(value = CraftConfirmMenu.class, remap = false)
public abstract class CraftConfirmMenuMixin {

    @Shadow
    private AEKey whatToCraft;

    @Inject(method = "startJob()V", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateStartJob(CallbackInfo ci) {
        if (!ResearchLibServerConfig.enableAe2CraftingTerminalLock()) {
            return;
        }
        CraftConfirmMenu self = (CraftConfirmMenu) (Object) this;
        Player player = self.getPlayer();
        Level level = self.getLevel();
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(whatToCraft instanceof AEItemKey itemKey)) {
            return; // §12.8 Phase 3 scope: item results only, fluids are not recipe-gated by ResearchLib
        }
        if (AE2CraftGate.isLocked(serverLevel, serverPlayer, itemKey.getItem())) {
            ci.cancel();
            serverPlayer.displayClientMessage(Component.translatable("research_lib.ae2.locked"), true);
        }
    }
}
