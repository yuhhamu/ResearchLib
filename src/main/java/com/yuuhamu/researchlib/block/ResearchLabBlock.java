package com.yuuhamu.researchlib.block;

import com.yuuhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuuhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * The research lab block (design doc §6.3/§6.7/§7). Carries its own {@code research_lab_tier} id
 * so that adding a new lab tier (§7.6) is "register one Block + add one JSON", matching the
 * design doc's promise that core logic does not need to change: the tier id flows from this
 * field into {@link ResearchLabBlockEntity} via the placed {@code BlockState}, which then looks
 * up its behaviour purely from data. See also the Javadoc on {@link ResearchLabBlockEntity}.
 */
public class ResearchLabBlock extends Block implements EntityBlock {

    private final ResourceLocation labTierId;

    public ResearchLabBlock(BlockBehaviour.Properties properties, ResourceLocation labTierId) {
        super(properties);
        this.labTierId = labTierId;
    }

    public ResourceLocation labTierId() {
        return labTierId;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ResearchLabBlockEntity(pos, state, labTierId);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return type == ModBlockEntities.RESEARCH_LAB.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<ResearchLabBlockEntity>) ResearchLabBlockEntity::serverTick
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof ResearchLabBlockEntity labBlockEntity
                && player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, labBlockEntity, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide
                && placer instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ResearchLabBlockEntity labBlockEntity) {
            labBlockEntity.setScopeKey(ResearchScopeResolver.get().resolveScopeKey(serverPlayer));
        }
    }
}
