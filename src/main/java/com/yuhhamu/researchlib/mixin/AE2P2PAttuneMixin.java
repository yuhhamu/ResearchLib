package com.yuhhamu.researchlib.mixin;

import appeng.api.features.P2PTunnelAttunement;
import appeng.api.implementations.items.IMemoryCard;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartItem;
import appeng.parts.p2p.P2PTunnelPart;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Changing a P2P tunnel's type, by holding an attunement item or pasting a memory card, needs the
 * action {@code <namespace>:p2p_attune/<tunnel part item>} of the type it changes into.
 */
@Pseudo
@Mixin(targets = "appeng.parts.p2p.P2PTunnelPart", remap = false)
public abstract class AE2P2PAttuneMixin {

    @Inject(method = "onPartActivate", at = @At("HEAD"), cancellable = true)
    private void researchlib$refuseLockedType(Player player, InteractionHand hand, Vec3 pos,
                                              CallbackInfoReturnable<Boolean> cir) {
        if (player.level().isClientSide() || hand != InteractionHand.MAIN_HAND) {
            return;
        }
        Item target = researchlib$targetType(player.getItemInHand(hand));
        if (target == null || target == ((IPart) (Object) this).getPartItem().asItem()) {
            return;
        }
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(target);
        if (ModActionLock.deny(player, new ResourceLocation(item.getNamespace(), "p2p_attune/" + item.getPath()))) {
            cir.setReturnValue(true);
        }
    }

    @Unique
    private static Item researchlib$targetType(ItemStack held) {
        if (held.isEmpty()) {
            return null;
        }
        if (held.getItem() instanceof IMemoryCard card) {
            ResourceLocation type = ResourceLocation.tryParse(card.getData(held).getString("p2pType"));
            IPartItem<?> part = type == null ? null : IPartItem.byId(type);
            return part != null && P2PTunnelPart.class.isAssignableFrom(part.getPartClass()) ? part.asItem() : null;
        }
        ItemStack attuned = P2PTunnelAttunement.getTunnelPartByTriggerItem(held);
        return attuned.isEmpty() ? null : attuned.getItem();
    }
}
