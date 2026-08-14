package com.yuuhamu.researchlib.core.event;

import com.yuuhamu.researchlib.ResearchLib;
import com.yuuhamu.researchlib.core.data.ResearchDataManager;
import com.yuuhamu.researchlib.core.data.ResearchNode;
import com.yuuhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.core.trigger.CraftItemTrigger;
import com.yuuhamu.researchlib.core.trigger.PickupItemTrigger;
import com.yuuhamu.researchlib.core.trigger.ResearchTriggerCondition;
import com.yuuhamu.researchlib.network.NetworkHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;

/**
 * Handles Factorio-style "研究トリガー" unlocks (design doc §6.10, ユーザー要望 2026-08-14): a research
 * node whose JSON declares a {@code trigger} instead of a currency {@code cost} (§6.2) unlocks the
 * instant a player crafts or picks up (from the ground) a matching item, independent of the
 * single-selection research queue (§6.4) — mirroring how Factorio's craft-item/mine-entity trigger
 * technologies unlock outside the lab queue entirely.
 *
 * <p>Node count is expected to stay small (a handful to a few dozen per modpack, same order of
 * magnitude as the existing sample data), so this iterates {@link ResearchDataManager#nodes()} on
 * every craft/pickup rather than maintaining a separate reverse index — consistent with the rest
 * of this codebase's "don't over-engineer for scale" style (see e.g. {@code ResearchRecipeIndex}
 * which IS indexed, but only because it's queried from the JEI render loop, not from a one-shot
 * player action).</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class TriggerUnlockHandler {

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        handle(event.getEntity(), event.getCrafting(), CraftItemTrigger.class);
    }

    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        handle(event.getEntity(), event.getStack(), PickupItemTrigger.class);
    }

    private static void handle(Player player, ItemStack stack, Class<? extends ResearchTriggerCondition> triggerClass) {
        if (stack.isEmpty() || !(player instanceof ServerPlayer serverPlayer)) {
            return; // fires on both logical sides; only the server side owns progress (§6.9)
        }
        ServerLevel overworld = serverPlayer.getServer().overworld();
        UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(serverPlayer);

        boolean anyUnlocked = false;
        for (Map.Entry<ResourceLocation, ResearchNode> entry : ResearchDataManager.nodes().entrySet()) {
            ResearchNode node = entry.getValue();
            if (node.trigger().isEmpty() || !triggerClass.isInstance(node.trigger().get())) {
                continue;
            }
            if (!node.trigger().get().matches(stack)) {
                continue;
            }
            if (ResearchProgressStore.unlockViaTrigger(overworld, scopeKey, entry.getKey())) {
                anyUnlocked = true;
            }
        }
        if (anyUnlocked) {
            NetworkHandler.syncToScope(overworld, scopeKey);
        }
    }

    private TriggerUnlockHandler() {
    }
}
