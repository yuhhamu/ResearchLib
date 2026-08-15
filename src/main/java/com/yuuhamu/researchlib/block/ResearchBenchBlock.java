package com.yuuhamu.researchlib.block;

import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * The research bench block (design doc §6.12): a primitive, single-slot, tick-free, power-free
 * "manual" research station usable before a player has any power infrastructure at all - directly
 * inspired by AE2's Wooden Crank (right-click repeatedly to advance processing one unit at a
 * time). Deliberately a separate, simpler tool category from {@link ResearchLabBlock} rather than
 * a "weaker lab" (§6.12's third confirmed decision): no module slots, no dynamic per-conversion
 * slot layout, no energy capability. Carries its own {@code research_bench} id (§6.12) the same
 * way {@link ResearchLabBlock} carries a {@code research_lab_tier} id (§7.5) - so adding a new
 * bench variant bound to a different accepted currency (e.g. from a dependent mod, §7.6-style
 * extensibility) is "register one Block + add one JSON", no core code changes.
 */
public class ResearchBenchBlock extends Block implements EntityBlock {

    private final ResourceLocation benchId;

    public ResearchBenchBlock(BlockBehaviour.Properties properties, ResourceLocation benchId) {
        super(properties);
        this.benchId = benchId;
    }

    public ResourceLocation benchId() {
        return benchId;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ResearchBenchBlockEntity(pos, state, benchId);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // No ticker: unlike the electric lab (§6.3, tick-driven), the bench only ever processes in
        // direct response to a player's crank click (§6.12's "instant processing" decision), never
        // on its own over time.
        return null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof ResearchBenchBlockEntity benchBlockEntity
                && player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, benchBlockEntity, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide
                && placer instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ResearchBenchBlockEntity benchBlockEntity) {
            benchBlockEntity.setScopeKey(ResearchScopeResolver.get().resolveScopeKey(serverPlayer));
        }
    }
}
