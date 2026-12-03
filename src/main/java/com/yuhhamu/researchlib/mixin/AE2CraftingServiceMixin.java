package com.yuhhamu.researchlib.mixin;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.GenericStack;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.me.service.CraftingService;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.ae2.AE2CraftGate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * §98 (2026-12-04): every AE2 crafting job - from a terminal or from automation - is submitted
 * through {@code CraftingService#submitJob}. A plan that uses a locked recipe anywhere is refused
 * as a whole; AE2 reports the locked item as the missing ingredient, and a player also gets a
 * chat-bar line. Replaces the old {@code CraftConfirmMenuMixin} (terminal only, final item only).
 */
@Mixin(value = CraftingService.class, remap = false)
public abstract class AE2CraftingServiceMixin {

    @Inject(method = "submitJob", at = @At("HEAD"), cancellable = true)
    private void researchlib$gateSubmitJob(ICraftingPlan plan, ICraftingRequester requester, ICraftingCPU cpu,
                                           boolean prioritizePower, IActionSource source,
                                           CallbackInfoReturnable<ICraftingSubmitResult> cir) {
        if (!ResearchLibServerConfig.enableAe2CraftingTerminalLock() || plan.simulation()) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ServerLevel level = server.overworld();
        Optional<GenericStack> locked = AE2CraftGate.lockedOutput(plan, level, AE2CraftGate.scopeOf(source));
        if (locked.isEmpty()) {
            return;
        }
        cir.setReturnValue(CraftingSubmitResult.missingIngredient(locked.get()));
        source.player().ifPresent(player -> {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("research_lib.ae2.locked_item",
                        locked.get().what().getDisplayName()), true);
            }
        });
    }
}
