package com.yuhhamu.researchlib.core.compat.generic;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.MachineCraftGate;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.UUID;

public final class GenericCraftGate {

    public static final TagKey<Block> EXEMPT = TagKey.create(Registries.BLOCK,
            new ResourceLocation(ResearchLib.MODID, "generic_lock_exempt"));

    private static final Set<String> HANDLED_ELSEWHERE = Set.of("minecraft", ResearchLib.MODID, "ae2");
    private static final Object NONE = new Object();

    private static final ThreadLocal<Object> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Deque<Object>> SAVED = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<boolean[]> HIDDEN = ThreadLocal.withInitial(() -> new boolean[1]);

    public static void enterMachine(BlockEntity blockEntity) {
        CURRENT.set(blockEntity);
    }

    public static void exitMachine() {
        CURRENT.remove();
    }

    public static void enterPlayerAtBlock(ServerPlayer player, BlockState state) {
        push(covers(state) ? player : null);
    }

    public static void enterPlayerInMenu(ServerPlayer player, AbstractContainerMenu menu) {
        push(coversMenu(menu) ? player : null);
    }

    public static void exitPlayer() {
        Deque<Object> saved = SAVED.get();
        Object previous = saved.isEmpty() ? NONE : saved.pop();
        if (previous == NONE) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    private static void push(Object context) {
        Object previous = CURRENT.get();
        SAVED.get().push(previous == null ? NONE : previous);
        if (context == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(context);
        }
    }

    public static boolean active(RecipeType<?> type) {
        return CURRENT.get() != null
                && ResearchRecipeIndex.hasGatedRecipes(type)
                && ResearchLibServerConfig.enableGenericMachineLock();
    }

    public static boolean isLocked(Recipe<?> recipe) {
        ResourceLocation recipeId = recipe.getId();
        if (recipeId == null || !ResearchRecipeIndex.isGated(recipeId)) {
            return false;
        }
        Object context = CURRENT.get();
        if (context instanceof BlockEntity blockEntity) {
            if (!(blockEntity.getLevel() instanceof ServerLevel) || !covers(blockEntity.getBlockState())) {
                return false;
            }
            return MachineCraftGate.isLocked(blockEntity, recipeId);
        }
        if (context instanceof ServerPlayer player) {
            UUID scopeKey = ResearchScopeResolver.get().resolveScopeKey(player);
            return !ResearchLockedRecipeSupport.isRecipeUnlocked(player.server.overworld(), scopeKey, recipeId);
        }
        return false;
    }

    public static boolean isLockedForMachine(BlockEntity blockEntity, ResourceLocation recipeId) {
        if (recipeId == null || !ResearchRecipeIndex.isGated(recipeId)
                || !(blockEntity.getLevel() instanceof ServerLevel)
                || !ResearchLibServerConfig.enableGenericMachineLock()
                || !covers(blockEntity.getBlockState())) {
            return false;
        }
        return MachineCraftGate.isLocked(blockEntity, recipeId);
    }

    public static void startWatching() {
        HIDDEN.get()[0] = false;
    }

    public static void noteHidden() {
        HIDDEN.get()[0] = true;
    }

    public static boolean stopWatching() {
        boolean[] hidden = HIDDEN.get();
        boolean result = hidden[0];
        hidden[0] = false;
        return result;
    }

    private static boolean covers(BlockState state) {
        if (state.is(EXEMPT)) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return coversNamespace(id.getNamespace());
    }

    private static boolean coversMenu(AbstractContainerMenu menu) {
        if (menu == null || menu instanceof InventoryMenu) {
            return false;
        }
        try {
            ResourceLocation id = BuiltInRegistries.MENU.getKey(menu.getType());
            return id != null && coversNamespace(id.getNamespace());
        } catch (UnsupportedOperationException e) {
            return false;
        }
    }

    private static boolean coversNamespace(String namespace) {
        return !HANDLED_ELSEWHERE.contains(namespace)
                && !ResearchLibServerConfig.genericLockExcludedMods().contains(namespace);
    }

    private GenericCraftGate() {
    }
}
