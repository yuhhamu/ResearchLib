package com.yuhhamu.researchlib.mixin;

import net.minecraft.world.entity.player.Player;
import org.cyclops.cyclopscore.inventory.container.ContainerExtended;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(value = ContainerExtended.class, remap = false)
public interface CyclopsContainerPlayerAccessor {

    @Accessor("player")
    Player researchlib$player();
}
