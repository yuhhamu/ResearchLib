package com.yuhhamu.researchlib.core.compat.ae2;

import appeng.blockentity.grid.AENetworkPowerBlockEntity;
import appeng.api.networking.IGridNode;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.jade.MachineLockRecorder;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.lock.VanillaActionLocks;
import com.yuhhamu.researchlib.core.progress.DefaultScopeResolver;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * §98 (2026-12-04): AE2's own machines and tools ({@code ae2:inscriber}, {@code ae2:charger},
 * {@code ae2:entropy}, {@code ae2:transform}, and the Entropy Manipulator's in-world smelting).
 * Before this they showed as locked in JEI but were not stopped.
 *
 * <p>Whose research: the Inscriber and Charger use their AE2 owner (the player who placed them),
 * else the WhoPutItThere placer - like furnaces. The Entropy Manipulator uses its user. In-water /
 * explosion transforms use the player who threw the item (recorded on toss). Nobody known = an
 * unknown actor (§99).</p>
 */
public final class AE2Machines {

    private static final ThreadLocal<Player> ENTROPY_USER = new ThreadLocal<>();
    private static final ThreadLocal<ItemEntity> TRANSFORM_ITEM = new ThreadLocal<>();

    private static boolean enabled() {
        return ResearchLibServerConfig.enableAe2CraftingTerminalLock() && !ResearchRecipeIndex.gatedRecipeIds().isEmpty();
    }

    /** Inscriber / Charger: is {@code recipeId} locked for this machine's owner? */
    public static boolean isLocked(AENetworkPowerBlockEntity machine, ResourceLocation recipeId) {
        if (!enabled() || recipeId == null || !ResearchRecipeIndex.isGated(recipeId)
                || !(machine.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        IGridNode node = machine.getMainNode().getNode();
        UUID scope = node != null ? AE2CraftGate.scopeOfNode(node)
                : WhoPutItTherePlacerLookup.placerScopeOf(level, machine.getBlockPos()).orElseGet(AE2CraftGate::unknownScope);
        boolean locked = AE2CraftGate.isRecipeLocked(level, scope, recipeId);
        if (locked) {
            MachineLockRecorder.record(machine, recipeId, scope);
        }
        return locked;
    }

    // ---- Entropy Manipulator

    public static void enterEntropy(Player user) {
        ENTROPY_USER.set(user);
    }

    public static void exitEntropy() {
        ENTROPY_USER.remove();
    }

    /** {@code ae2:entropy} recipe found for the current Entropy Manipulator use: locked for its user? */
    public static boolean isEntropyLocked(Level level, ResourceLocation recipeId) {
        Player user = ENTROPY_USER.get();
        if (!enabled() || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        return AE2CraftGate.isRecipeLocked(serverLevel, scopeOfPlayer(user == null ? null : user.getUUID()), recipeId);
    }

    /**
     * The Entropy Manipulator's heat mode smelts a block's drops in place: refuse it if any drop's
     * smelting recipe is locked for the user (the same check a furnace would make).
     */
    public static boolean isInWorldSmeltingLocked(ItemStack tool, Level level, Player user, BlockPos pos) {
        if (!enabled() || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        List<ItemStack> drops = Block.getDrops(state, serverLevel, pos, level.getBlockEntity(pos), user, tool);
        UUID scope = scopeOfPlayer(user == null ? null : user.getUUID());
        SimpleContainer container = new SimpleContainer(1);
        for (ItemStack drop : drops) {
            container.setItem(0, drop);
            Optional<SmeltingRecipe> recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, container, level);
            if (recipe.isPresent() && AE2CraftGate.isRecipeLocked(serverLevel, scope, recipe.get().getId())) {
                return true;
            }
        }
        return false;
    }

    // ---- in-world transforms (fluix crystals and the like)

    public static void enterTransform(ItemEntity item) {
        TRANSFORM_ITEM.set(item);
    }

    public static void exitTransform() {
        TRANSFORM_ITEM.remove();
    }

    /** {@code ae2:transform} recipe being tried for the current item: locked for whoever threw it? */
    public static boolean isTransformLocked(ResourceLocation recipeId) {
        ItemEntity item = TRANSFORM_ITEM.get();
        if (!enabled() || item == null || !(item.level() instanceof ServerLevel level)) {
            return false;
        }
        UUID thrower = item.getPersistentData().hasUUID(VanillaActionLocks.THROWER_KEY)
                ? item.getPersistentData().getUUID(VanillaActionLocks.THROWER_KEY) : null;
        return AE2CraftGate.isRecipeLocked(level, scopeOfPlayer(thrower), recipeId);
    }

    private static UUID scopeOfPlayer(UUID playerId) {
        return playerId == null ? AE2CraftGate.unknownScope()
                : ResearchScopeResolver.get().resolveScopeKeyForPlayer(playerId);
    }

    private AE2Machines() {
    }
}
