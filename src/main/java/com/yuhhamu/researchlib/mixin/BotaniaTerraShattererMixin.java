package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vazkii.botania.common.item.equipment.tool.terrasteel.TerraShattererItem;

/**
 * Terra Shatterer rank cap: {@code botania:terra_pick/1} (C) to {@code /5} (SS). The area mined is that of
 * the rank below the first locked one; the stored mana and the displayed rank are not touched.
 */
@Pseudo
@Mixin(targets = "vazkii.botania.common.item.equipment.tool.terrasteel.TerraShattererItem", remap = false)
public abstract class BotaniaTerraShattererMixin {

    @Unique
    private static final ResourceLocation researchlib$TERRA_PICK = new ResourceLocation("botania", "terra_pick");

    @Redirect(method = "breakOtherBlock", at = @At(value = "INVOKE",
            target = "Lvazkii/botania/common/item/equipment/tool/terrasteel/TerraShattererItem;getLevel(Lnet/minecraft/world/item/ItemStack;)I"))
    private int researchlib$capRank(ItemStack ranked, Player player, ItemStack stack, BlockPos pos, BlockPos origin,
                                    Direction side) {
        int rank = TerraShattererItem.getLevel(ranked);
        for (int tier = 1; tier <= rank; tier++) {
            if (InstallLock.isLockedFor(player, VariantIds.tier(researchlib$TERRA_PICK, tier))) {
                InstallLock.notify(player);
                return tier - 1;
            }
        }
        return rank;
    }
}
