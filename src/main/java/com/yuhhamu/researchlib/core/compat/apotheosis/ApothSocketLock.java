package com.yuhhamu.researchlib.core.compat.apotheosis;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.lock.InstallLock;
import dev.shadowsoffire.apotheosis.adventure.event.ItemSocketingEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;

/**
 * The install lock per gem. The event carries no player: the smithing table asks while the server handles
 * that player's click, and asks again before the result can be taken.
 */
public final class ApothSocketLock {

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(ApothSocketLock::onCanSocket);
    }

    private static void onCanSocket(ItemSocketingEvent.CanSocket event) {
        ResourceLocation gem = ApothItems.gemId(event.getInputGem());
        if (gem != null && InstallLock.isLocked(gem, null)) {
            event.setResult(Event.Result.DENY);
            InstallLock.notify(GenericCraftGate.actingPlayer());
        }
    }

    private ApothSocketLock() {
    }
}
