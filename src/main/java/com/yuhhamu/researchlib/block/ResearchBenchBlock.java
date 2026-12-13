package com.yuhhamu.researchlib.block;

import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;

import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The research bench block (design doc &sect;6.12): a primitive, single-slot, power-free "manual"
 * research station usable before a player has any power infrastructure at all - directly inspired
 * by AE2's Wooden Crank. Deliberately a separate, simpler tool category from
 * {@link ResearchLabBlock} rather than a "weaker lab" (&sect;6.12's third confirmed decision): no
 * module slots, no dynamic per-conversion slot layout, no energy capability.
 *
 * <p><b>Ticking (revised)</b>: unlike the original design ("no ticker, only reacts to a crank
 * click"), the bench now ticks server-side ({@link ResearchBenchBlockEntity#serverTick}) so it can
 * auto-process its slot while a player has the GUI open, and drive the periodic "crank timing
 * challenge" QTE - see {@link ResearchBenchBlockEntity} for the full processing model.</p>
 */
public class ResearchBenchBlock extends Block implements EntityBlock, ResearchMachineBlock {

    /** Horizontal facing of the desk's front (the side the writer stands at); the model is authored facing SOUTH. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** True while a research cycle is actually advancing (someone has the GUI open and the slot is being processed);
     * drives the writing animation in {@code ResearchBenchRenderer}. Set by the block entity, never by players. */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    /** Desk top plus the leg/drawer box underneath (model design 2026-09-10, DESK-A). */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 10, 0, 16, 12, 16),
            Block.box(1, 0, 1, 15, 10, 15),
            Block.box(2, 12, 1, 14.5, 14.2, 5),
            Block.box(12.2, 12, 10.5, 14.2, 14, 12.5));

    private final ResourceLocation benchId;
    private final MachineSpec spec;

    public ResearchBenchBlock(BlockBehaviour.Properties properties, ResourceLocation benchId) {
        this(properties, benchId, MachineSpec.BUILTIN);
    }

    protected ResearchBenchBlock(BlockBehaviour.Properties properties, ResourceLocation benchId, MachineSpec spec) {
        super(properties);
        this.benchId = benchId;
        this.spec = spec;
        BlockState def = stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ACTIVE, false);
        if (spec.partProperty() != null) {
            def = def.setValue(spec.partProperty(), 0);
        }
        registerDefaultState(def);
    }

    public static ResearchBenchBlock scripted(BlockBehaviour.Properties properties, ResourceLocation benchId, MachineSpec spec) {
        MachineSpec.PENDING.set(spec);
        try {
            return new ResearchBenchBlock(properties, benchId, spec);
        } finally {
            MachineSpec.PENDING.remove();
        }
    }

    @Override
    public MachineSpec machineSpec() {
        return spec;
    }

    private boolean disabled() {
        return spec.builtin() && ResearchLibCommonConfig.defaultItemsDisabled();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
        MachineSpec pending = MachineSpec.PENDING.get();
        if (pending != null && pending.partProperty() != null) {
            builder.add(pending.partProperty());
        }
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (disabled()) {
            return null;
        }
        // the front (the side the player stands at) faces the placer, like a furnace
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!MachineShapes.canPlace(spec, context, facing)) {
            return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return spec.builtin() ? SHAPE : spec.shape(state.getValue(FACING), spec.partOf(state));
    }

    public ResourceLocation benchId() {
        return benchId;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (spec.partOf(state) != 0) {
            return new MachinePartBlockEntity(pos, state);
        }
        return new ResearchBenchBlockEntity(pos, state, benchId);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || disabled() || spec.partOf(state) != 0) {
            return null;
        }
        return type == ModBlockEntities.RESEARCH_BENCH.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<ResearchBenchBlockEntity>) ResearchBenchBlockEntity::serverTick
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (disabled()) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("research_lib.message.default_items_disabled"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide
                && level.getBlockEntity(masterPos(state, pos)) instanceof ResearchBenchBlockEntity benchBlockEntity
                && player instanceof ServerPlayer serverPlayer) {
            // §53: see ResearchLabBlock#use - the buffer carries client-side validation data on
            // top of the position, since ResearchDataManager is server-only.
            // §81 [17] (2026-10-31): see ResearchLabBlock#use - a bench with no research scope ticks
            // nowhere and says nothing about it. Opening the GUI assigns the opener's scope.
            benchBlockEntity.adoptScopeKeyIfUnset(ResearchScopeResolver.get().resolveScopeKey(serverPlayer));
            NetworkHooks.openScreen(serverPlayer, benchBlockEntity, buf -> {
                buf.writeBlockPos(masterPos(state, pos));
                benchBlockEntity.writeClientSlotLayout(buf);
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        MachineShapes.placeParts(level, pos, state, spec, state.getValue(FACING));
        if (!level.isClientSide
                && placer instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ResearchBenchBlockEntity benchBlockEntity) {
            benchBlockEntity.setScopeKey(ResearchScopeResolver.get().resolveScopeKey(serverPlayer));
        }
    }

    /**
     * §81 [5] (2026-10-31): drops the bench's contents when it is removed - the science pack in its
     * slot and an untouched §75 prepaid one. See {@code ResearchLabBlock#onRemove}: no
     * {@code onRemove}/{@code getDrops} override existed anywhere in the mod and the loot table lists
     * only the block item, so moving a bench deleted whatever was in it.
     */
    @Override
    @SuppressWarnings("deprecation")
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        MachineShapes.beforePlayerBreak(level, pos, state, player, spec, state.getValue(FACING));
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            MachineShapes.removeOthers(level, pos, state, spec, state.getValue(FACING));
        }
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof ResearchBenchBlockEntity benchBlockEntity) {
            List<ItemStack> contents = benchBlockEntity.contentsForDrop();
            if (!contents.isEmpty()) {
                SimpleContainer bag = new SimpleContainer(contents.size());
                for (int i = 0; i < contents.size(); i++) {
                    bag.setItem(i, contents.get(i));
                }
                Containers.dropContents(level, pos, bag);
            }
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
