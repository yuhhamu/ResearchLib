package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.generic.PlayerRecipeGate;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flux Networks turns dropped redstone into flux dust when obsidian above it is left clicked: no
 * recipe is involved, so the virtual id {@code fluxnetworks:flux_dust} locks it. Only the handler is
 * skipped, the click itself (mining) goes on.
 */
@Pseudo
@Mixin(targets = "sonar.fluxnetworks.register.EventHandler", remap = false)
public abstract class FluxNetworksDustMixin {

    @Unique
    private static final ResourceLocation researchlib$FLUX_DUST = new ResourceLocation("fluxnetworks", "flux_dust");

    @Inject(method = "onPlayerInteract", at = @At("HEAD"), cancellable = true)
    private static void researchlib$lockFluxDust(PlayerInteractEvent.LeftClickBlock event, CallbackInfo ci) {
        Level level = event.getLevel();
        if (level.isClientSide() || !PlayerRecipeGate.isLocked(event.getEntity(), researchlib$FLUX_DUST)) {
            return;
        }
        ci.cancel();
        if (level.getBlockState(event.getPos()).is(Blocks.OBSIDIAN)
                && !level.getEntitiesOfClass(ItemEntity.class, new AABB(event.getPos().below()),
                        item -> item.getItem().is(Items.REDSTONE)).isEmpty()) {
            event.getEntity().displayClientMessage(Component.translatable("research_lib.action.locked"), true);
        }
    }
}
