package com.yuhhamu.researchlib.core.lock;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.event.brewing.PotionBrewEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Native implementation of {@code research_lib:brewing} (design doc §24.2.1), confirmed via
 * {@code javap} against the real Forge 1.20.1-47.4.6 mapped jar (2026-08-16, see {@code
 * claude/ResearchLib-PotionBrewEvent-verification.md}): {@link PotionBrewEvent.Pre} is {@code
 * @Cancelable}, and cancelling it skips the actual {@code brewPotions(...)} call inside {@code
 * BrewingStandBlockEntity} entirely - no Mixin needed. Slot layout (also javap-confirmed): indices
 * 0-2 are the three potion bottle slots, index 3 is the ingredient slot, index 4 is the fuel slot
 * (unused here).
 *
 * <p><b>Scope resolution (deviation from the general "resolve a per-player/placer scope" pattern
 * used elsewhere in this package):</b> unlike every other lock event handler here,
 * {@code PotionBrewEvent} carries <em>no</em> player, level, or block-position reference at all -
 * its only field is the {@code stacks} item list (confirmed via {@code javap}: the event's
 * constructor takes only a {@code NonNullList<ItemStack>}, and {@code
 * ForgeEventFactory#onPotionAttemptBrew} which constructs/posts it is likewise only ever called
 * with that list, never a level or position). [§98 (2026-12-04): superseded - the stand's position now
 * comes from the serverTick context set by BrewingStandBlockEntityMixin, and the stand uses its
 * placer's research; the text below is the original reasoning.] This rules out both a per-player scope (no {@code
 * Player} to resolve from, unlike {@link ElementLockEventHandler}/most of {@link
 * ActionLockEventHandler}) and a block-placer scope via WhoPutItThere (§66; formerly ResearchLib's
 * own {@code MachineScopeRegistry}) - that lookup is keyed by {@code BlockPos}, but nothing in this
 * event identifies which brewing stand fired it, so there is no position to look up in the first
 * place - a genuine API limitation, not an oversight. This handler therefore follows the exact same established precedent as {@link
 * ActionLockEventHandler#onPortalSpawn} (also a player-less/position-less-from-the-event's-own-data
 * situation, see that method's Javadoc) and checks the server-wide scope key ({@link
 * DefaultScopeResolver#SERVER_WIDE_KEY}) directly, rather than inventing a new scope-tracking
 * mechanism. This is exactly correct under the default config ({@code per_player_scope=false}) but
 * is a known imprecise approximation when per-player scope or FTB Teams scoping is active - the
 * same documented limitation as the portal case.</p>
 */
@Mod.EventBusSubscriber(modid = ResearchLib.MODID)
public final class BrewingLockEventHandler {

    private static final int INGREDIENT_SLOT = 3;
    private static final int BOTTLE_SLOT_COUNT = 3;

    @SubscribeEvent
    public static void onPotionBrew(PotionBrewEvent.Pre event) {
        if (!ResearchLibServerConfig.enableBrewingLock()) {
            return;
        }
        List<ItemStack> items = new ArrayList<>(event.getLength());
        for (int i = 0; i < event.getLength(); i++) {
            items.add(event.getItem(i));
        }
        // §98: same decision as the isBrewable gate (placer scope via the serverTick context).
        if (BrewingLockSupport.isStandLocked(items)) {
            // §81: reaching this point means the isBrewable gate did not stop the stand first.
            BrewingLockSupport.warnIfBrewableGateMissing();
            event.setCanceled(true);
        }
    }

    private BrewingLockEventHandler() {
    }
}
