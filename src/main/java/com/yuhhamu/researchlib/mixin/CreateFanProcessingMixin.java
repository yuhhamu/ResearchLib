package com.yuhhamu.researchlib.mixin;

import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessing;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FanProcessing.class, remap = false)
public abstract class CreateFanProcessingMixin {

    @Inject(method = "applyProcessing(Lcom/simibubi/create/content/kinetics/belt/transport/TransportedItemStack;Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Lcom/simibubi/create/content/kinetics/belt/behaviour/TransportedItemStackHandlerBehaviour$TransportedResult;",
            at = @At("HEAD"))
    private static void researchlib$watchBelt(TransportedItemStack transported, Level level, FanProcessingType type,
                                              CallbackInfoReturnable<TransportedItemStackHandlerBehaviour.TransportedResult> cir) {
        GenericCraftGate.startWatching();
    }

    @Inject(method = "applyProcessing(Lcom/simibubi/create/content/kinetics/belt/transport/TransportedItemStack;Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Lcom/simibubi/create/content/kinetics/belt/behaviour/TransportedItemStackHandlerBehaviour$TransportedResult;",
            at = @At("RETURN"))
    private static void researchlib$retryBelt(TransportedItemStack transported, Level level, FanProcessingType type,
                                              CallbackInfoReturnable<TransportedItemStackHandlerBehaviour.TransportedResult> cir) {
        if (GenericCraftGate.stopWatching() && transported.processingTime == -1) {
            transported.processedBy = null;
        }
    }

    @Inject(method = "applyProcessing(Lnet/minecraft/world/entity/item/ItemEntity;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Z",
            at = @At("HEAD"))
    private static void researchlib$watchEntity(ItemEntity entity, FanProcessingType type, CallbackInfoReturnable<Boolean> cir) {
        GenericCraftGate.startWatching();
    }

    @Inject(method = "applyProcessing(Lnet/minecraft/world/entity/item/ItemEntity;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Z",
            at = @At("RETURN"))
    private static void researchlib$retryEntity(ItemEntity entity, FanProcessingType type, CallbackInfoReturnable<Boolean> cir) {
        if (!GenericCraftGate.stopWatching()) {
            return;
        }
        CompoundTag data = entity.getPersistentData().getCompound("CreateData");
        if (data.contains("Processing") && data.getCompound("Processing").getInt("Time") == -1) {
            data.remove("Processing");
        }
    }
}
