package com.yuhhamu.researchlib.mixin;

import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.yuhhamu.researchlib.core.compat.ae2.AE2AssemblerGate;
import com.yuhhamu.researchlib.core.compat.extendedae.ExtendedAEHosts;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The Extended Molecular Assembler with a hand-placed pattern. 1.1.x assembles in {@code tick},
 * 1.4.x in {@code assemblePattern}. {@code hasMats} is left alone so the thread stays awake.
 */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.me.CraftingThread", remap = false)
public abstract class ExtendedAECraftingThreadMixin {

    @Shadow(remap = false)
    private boolean forcePlan;

    @Redirect(method = {"tick", "assemblePattern"}, at = @At(value = "INVOKE",
            target = "Lappeng/blockentity/crafting/IMolecularAssemblerSupportedPattern;assemble(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack researchlib$gateAssemble(IMolecularAssemblerSupportedPattern plan, Container container, Level level) {
        if (!forcePlan && ExtendedAEHosts.hostOf(this) instanceof IGridConnectedBlockEntity host
                && AE2AssemblerGate.isLocked(level, host.getMainNode().getNode(), plan)) {
            return ItemStack.EMPTY;
        }
        return plan.assemble(container, level);
    }
}
