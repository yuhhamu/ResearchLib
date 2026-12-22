package com.yuhhamu.researchlib.mixin;

import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import com.yuhhamu.researchlib.core.compat.ae2.AE2AssemblerGate;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A hand-placed pattern does not craft while its recipe is locked; the ingredients stay in the grid. */
@Mixin(value = MolecularAssemblerBlockEntity.class, remap = false)
public abstract class AE2MolecularAssemblerMixin {

    @Shadow
    private boolean forcePlan;

    @Redirect(method = "tickingRequest", at = @At(value = "INVOKE",
            target = "Lappeng/blockentity/crafting/IMolecularAssemblerSupportedPattern;assemble(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack researchlib$gateAssemble(IMolecularAssemblerSupportedPattern plan, Container container, Level level) {
        MolecularAssemblerBlockEntity self = (MolecularAssemblerBlockEntity) (Object) this;
        if (!forcePlan && AE2AssemblerGate.isLocked(level, self.getMainNode().getNode(), plan)) {
            return ItemStack.EMPTY;
        }
        return plan.assemble(container, level);
    }
}
