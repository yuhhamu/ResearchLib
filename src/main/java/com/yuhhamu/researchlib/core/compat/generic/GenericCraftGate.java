package com.yuhhamu.researchlib.core.compat.generic;

import com.yuhhamu.researchlib.ResearchLib;
import com.yuhhamu.researchlib.client.ClientRecipeLockView;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.MachineCraftGate;
import com.yuhhamu.researchlib.core.compat.jade.MachineLockRecorder;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchLockedRecipeSupport;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;

public final class GenericCraftGate {

    public static final TagKey<Block> EXEMPT = TagKey.create(Registries.BLOCK,
            new ResourceLocation(ResearchLib.MODID, "generic_lock_exempt"));

    private static final Set<String> HANDLED_ELSEWHERE = Set.of("minecraft", ResearchLib.MODID, "ae2");
    private static final Object NONE = new Object();

    private static final ThreadLocal<Object> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Deque<Object>> SAVED = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<Object>> ACTORS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<boolean[]> HIDDEN = ThreadLocal.withInitial(() -> new boolean[1]);
    private static final ThreadLocal<int[]> FULL_LIST_FILTER = ThreadLocal.withInitial(() -> new int[1]);
    private static final ThreadLocal<int[]> SUSPENDED = ThreadLocal.withInitial(() -> new int[1]);

    private static final Map<EntityType<?>, String> ENTITY_NAMESPACES = new ConcurrentHashMap<>();
    private static final List<Function<Entity, Optional<UUID>>> OWNER_RESOLVERS = new CopyOnWriteArrayList<>();

    private record Owned(ServerLevel level, String namespace, @Nullable UUID owner) {
    }

    public static void registerOwnerResolver(Function<Entity, Optional<UUID>> resolver) {
        OWNER_RESOLVERS.add(resolver);
    }

    public static void enterMachine(BlockEntity blockEntity) {
        CURRENT.set(blockEntity);
    }

    public static void exitMachine() {
        CURRENT.remove();
        FULL_LIST_FILTER.get()[0] = 0;
        SUSPENDED.get()[0] = 0;
    }

    public static void suspend() {
        SUSPENDED.get()[0]++;
    }

    public static void resume() {
        int[] depth = SUSPENDED.get();
        depth[0] = Math.max(0, depth[0] - 1);
    }

    private static boolean suspended() {
        return SUSPENDED.get()[0] > 0;
    }

    public static boolean hasContext() {
        return CURRENT.get() != null && ResearchLibServerConfig.enableGenericMachineLock();
    }

    public static void beginFullListFilter() {
        FULL_LIST_FILTER.get()[0]++;
    }

    public static void endFullListFilter() {
        int[] depth = FULL_LIST_FILTER.get();
        depth[0] = Math.max(0, depth[0] - 1);
    }

    public static boolean fullListFilterActive() {
        return FULL_LIST_FILTER.get()[0] > 0 && !suspended();
    }

    public static void enterPlayer(ServerPlayer player) {
        push(player, player);
    }

    public static void enterPlayerAtBlock(ServerPlayer player, BlockState state) {
        push(covers(state) ? player : null, player);
    }

    public static void enterPlayerWithItem(ServerPlayer player, ItemStack stack) {
        push(!stack.isEmpty() && coversNamespace(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace()) ? player : null, player);
    }

    public static void enterPlayerAtEntity(ServerPlayer player, @Nullable Entity target) {
        push(target != null && coversNamespace(entityNamespace(target)) ? player : null, player);
    }

    public static void enterPlayerInMenu(ServerPlayer player, AbstractContainerMenu menu) {
        push(coversMenu(menu) ? player : null, player);
    }

    public static void enterNothing() {
        push(null);
    }

    public static void enterBlockEntity(BlockEntity blockEntity) {
        push(blockEntity);
    }

    public static void enterBlockAt(Level level, BlockPos pos) {
        BlockEntity blockEntity = level instanceof ServerLevel ? level.getBlockEntity(pos) : null;
        if (blockEntity != null) {
            push(blockEntity);
        } else {
            push(CURRENT.get());
        }
    }

    public static boolean isLockedHere(@Nullable Player player, @Nullable ResourceLocation recipeId) {
        if (CURRENT.get() != null) {
            return isLockedNow(recipeId);
        }
        return player != null && isLockedForPlayer(player, recipeId);
    }

    public static void enterActor(ServerLevel level, String namespace, @Nullable Entity actor) {
        UUID owner = actor instanceof Player player ? player.getUUID() : actor != null ? ownerOf(actor) : null;
        push(new Owned(level, namespace, owner));
    }

    public static void enterEntity(Entity entity) {
        String namespace = entityNamespace(entity);
        if (!(entity.level() instanceof ServerLevel level) || HANDLED_ELSEWHERE.contains(namespace)) {
            push(null);
            return;
        }
        push(new Owned(level, namespace, ownerOf(entity)));
    }

    public static void exit() {
        Deque<Object> actors = ACTORS.get();
        if (!actors.isEmpty()) {
            actors.pop();
        }
        Deque<Object> saved = SAVED.get();
        Object previous = saved.isEmpty() ? NONE : saved.pop();
        if (previous == NONE) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    @Nullable
    public static ServerPlayer actingPlayer() {
        Object actor = ACTORS.get().peek();
        return actor instanceof ServerPlayer player ? player : null;
    }

    private static void push(@Nullable Object context) {
        Object actor = ACTORS.get().peek();
        push(context, actor instanceof ServerPlayer player ? player : null);
    }

    private static void push(@Nullable Object context, @Nullable ServerPlayer actor) {
        ACTORS.get().push(actor == null ? NONE : actor);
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
                && !suspended()
                && ResearchRecipeIndex.hasGatedRecipes(type)
                && ResearchLibServerConfig.enableGenericMachineLock();
    }

    public static boolean isLocked(Recipe<?> recipe) {
        return isLockedNow(recipe.getId());
    }

    public static boolean isLockedNow(@Nullable ResourceLocation recipeId) {
        boolean locked = isLockedUnmatched(recipeId);
        if (locked && CURRENT.get() instanceof BlockEntity blockEntity) {
            MachineLockRecorder.record(blockEntity, recipeId);
        }
        return locked;
    }

    /**
     * {@link #isLockedNow} for filtering a recipe list before anything was matched against the machine,
     * so the refusal is not reported as the reason the machine stands still.
     */
    public static boolean isLockedUnmatched(@Nullable ResourceLocation recipeId) {
        if (recipeId == null || !ResearchRecipeIndex.isGated(recipeId)) {
            return false;
        }
        Object context = CURRENT.get();
        if (context == null || !ResearchLibServerConfig.enableGenericMachineLock()) {
            return false;
        }
        if (context instanceof BlockEntity blockEntity) {
            if (!(blockEntity.getLevel() instanceof ServerLevel) || !covers(blockEntity.getBlockState())) {
                return false;
            }
            return MachineCraftGate.isLocked(blockEntity, recipeId);
        }
        if (context instanceof ServerPlayer player) {
            return lockedFor(player, recipeId);
        }
        if (context instanceof Owned owned) {
            if (!coversNamespace(owned.namespace())) {
                return false;
            }
            UUID scopeKey = owned.owner() != null
                    ? ResearchScopeResolver.get().resolveScopeKeyForPlayer(owned.owner())
                    : ResearchScopeResolver.get().scopeForUnknownActor().orElse(null);
            return MachineCraftGate.isLocked(scopeKey, owned.level(), recipeId);
        }
        return false;
    }

    /**
     * Server-thread check for storage conversions, which run inside whatever inserted the item: unlike
     * {@link #isLockedNow} an uncovered block entity (a vanilla hopper) or no context at all does not pass.
     */
    public static boolean isLockedByAnyActor(String namespace, @Nullable ResourceLocation recipeId) {
        if (recipeId == null || !ResearchRecipeIndex.isGated(recipeId) || suspended()
                || !ResearchLibServerConfig.enableGenericMachineLock() || !coversNamespace(namespace)) {
            return false;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) {
            return false;
        }
        Object context = CURRENT.get();
        if (context instanceof BlockEntity blockEntity && blockEntity.getLevel() instanceof ServerLevel) {
            return !blockEntity.getBlockState().is(EXEMPT) && MachineCraftGate.isLocked(blockEntity, recipeId);
        }
        if (context instanceof ServerPlayer player) {
            return lockedFor(player, recipeId);
        }
        UUID scopeKey = context instanceof Owned owned && owned.owner() != null
                ? ResearchScopeResolver.get().resolveScopeKeyForPlayer(owned.owner())
                : ResearchScopeResolver.get().scopeForUnknownActor().orElse(null);
        return MachineCraftGate.isLocked(scopeKey, server.overworld(), recipeId);
    }

    @Nullable
    public static UUID scopeForFakePlayer(ServerPlayer fakePlayer) {
        ResearchScopeResolver resolver = ResearchScopeResolver.get();
        Object current = CURRENT.get();
        if (current != null && current != fakePlayer) {
            Optional<UUID> scope = actorScope(current, resolver);
            if (scope != null) {
                return scope.orElse(null);
            }
        }
        for (Object saved : SAVED.get()) {
            Optional<UUID> scope = actorScope(saved, resolver);
            if (scope != null) {
                return scope.orElse(null);
            }
        }
        return resolver.resolveScopeKey(fakePlayer);
    }

    @Nullable
    private static Optional<UUID> actorScope(Object context, ResearchScopeResolver resolver) {
        if (context instanceof BlockEntity blockEntity && blockEntity.getLevel() instanceof ServerLevel level) {
            return WhoPutItTherePlacerLookup.placerScopeOf(level, blockEntity.getBlockPos())
                    .or(resolver::scopeForUnknownActor);
        }
        if (context instanceof Owned owned) {
            return owned.owner() != null
                    ? Optional.of(resolver.resolveScopeKeyForPlayer(owned.owner()))
                    : resolver.scopeForUnknownActor();
        }
        if (context instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            return Optional.of(resolver.resolveScopeKey(player));
        }
        return null;
    }

    public static boolean isLockedForPlayer(Player player, @Nullable ResourceLocation recipeId) {
        if (recipeId == null || !(player instanceof ServerPlayer serverPlayer)
                || !ResearchRecipeIndex.isGated(recipeId)
                || !ResearchLibServerConfig.enableGenericMachineLock()) {
            return false;
        }
        return lockedFor(serverPlayer, recipeId);
    }

    public static boolean isGatedAt(BlockEntity table, @Nullable ResourceLocation recipeId) {
        if (recipeId == null) {
            return false;
        }
        if (table.getLevel() != null && table.getLevel().isClientSide()) {
            return Boolean.TRUE.equals(DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> () -> ClientRecipeLockView.isGated(recipeId)));
        }
        return ResearchRecipeIndex.isGated(recipeId);
    }

    public static boolean isLockedForUser(@Nullable Player player, BlockEntity table, @Nullable ResourceLocation recipeId) {
        if (recipeId != null && table.getLevel() != null && table.getLevel().isClientSide()) {
            return Boolean.TRUE.equals(DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> () -> ClientRecipeLockView.isLocked(recipeId)));
        }
        if (player instanceof ServerPlayer) {
            return isLockedForPlayer(player, recipeId);
        }
        ServerPlayer acting = actingPlayer();
        return acting != null ? isLockedForPlayer(acting, recipeId) : isLockedForMachine(table, recipeId);
    }

    public static boolean isLockedForMachine(BlockEntity blockEntity, @Nullable ResourceLocation recipeId) {
        if (recipeId == null || !ResearchRecipeIndex.isGated(recipeId)
                || !(blockEntity.getLevel() instanceof ServerLevel)
                || !ResearchLibServerConfig.enableGenericMachineLock()
                || !covers(blockEntity.getBlockState())) {
            return false;
        }
        boolean locked = MachineCraftGate.isLocked(blockEntity, recipeId);
        if (locked) {
            MachineLockRecorder.record(blockEntity, recipeId);
        }
        return locked;
    }

    public static <R extends Recipe<?>> Predicate<R> unlockedOnly(Predicate<R> matcher) {
        if (CURRENT.get() == null) {
            return matcher;
        }
        return recipe -> {
            if (!matcher.test(recipe)) {
                return false;
            }
            if (isLocked(recipe)) {
                noteHidden();
                return false;
            }
            return true;
        };
    }

    public static void startWatching() {
        HIDDEN.get()[0] = false;
    }

    public static void noteHidden() {
        HIDDEN.get()[0] = true;
    }

    public static boolean hiddenSoFar() {
        return HIDDEN.get()[0];
    }

    public static boolean stopWatching() {
        boolean[] hidden = HIDDEN.get();
        boolean result = hidden[0];
        hidden[0] = false;
        return result;
    }

    private static boolean lockedFor(ServerPlayer player, ResourceLocation recipeId) {
        UUID scopeKey = player instanceof FakePlayer
                ? scopeForFakePlayer(player)
                : ResearchScopeResolver.get().resolveScopeKey(player);
        return !ResearchLockedRecipeSupport.isRecipeUnlocked(player.server.overworld(), scopeKey, recipeId);
    }

    @Nullable
    private static UUID ownerOf(Entity entity) {
        for (Function<Entity, Optional<UUID>> resolver : OWNER_RESOLVERS) {
            Optional<UUID> owner = resolver.apply(entity);
            if (owner.isPresent()) {
                return owner.get();
            }
        }
        if (entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return ownable.getOwnerUUID();
        }
        if (entity instanceof TraceableEntity traceable && traceable.getOwner() instanceof Player player) {
            return player.getUUID();
        }
        return null;
    }

    private static String entityNamespace(Entity entity) {
        return ENTITY_NAMESPACES.computeIfAbsent(entity.getType(),
                type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace());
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
