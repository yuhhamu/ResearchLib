package com.yuhhamu.researchlib.block;

import com.yuhhamu.researchlib.config.ResearchLibCommonConfig;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.registry.ModBlockEntities;
import com.yuhhamu.researchlib.config.ResearchLibClientConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkHooks;

import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The research lab block (design doc §6.3/§6.7/§7). Carries its own {@code research_lab_tier} id
 * so that adding a new lab tier (§7.6) is "register one Block + add one JSON", matching the
 * design doc's promise that core logic does not need to change: the tier id flows from this
 * field into {@link ResearchLabBlockEntity} via the placed {@code BlockState}, which then looks
 * up its behaviour purely from data. See also the Javadoc on {@link ResearchLabBlockEntity}.
 */
public class ResearchLabBlock extends Block implements EntityBlock, ResearchMachineBlock {

    /** Horizontal facing of the lab's front panel (light strip); the model is authored facing SOUTH. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** True while research is actually progressing in this lab (packs present, powered, node selected);
     * lights the core/front strip and spins the pack ring in {@code ResearchLabRenderer}. Set by the block
     * entity with a short hysteresis so a momentary pack shortage does not flicker it. */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    /** Chassis plus the core cap (model design 2026-09-10, LAB-A); the chimneys are left out of the collision box. */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 9, 16),
            Block.box(4.5, 9, 4.5, 11.5, 14, 11.5));

    private final ResourceLocation labTierId;
    private final MachineSpec spec;

    public ResearchLabBlock(BlockBehaviour.Properties properties, ResourceLocation labTierId) {
        this(properties, labTierId, MachineSpec.BUILTIN);
    }

    protected ResearchLabBlock(BlockBehaviour.Properties properties, ResourceLocation labTierId, MachineSpec spec) {
        super(properties);
        this.labTierId = labTierId;
        this.spec = spec;
        BlockState def = stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ACTIVE, false);
        if (spec.partProperty() != null) {
            def = def.setValue(spec.partProperty(), 0);
        }
        registerDefaultState(def);
    }

    public static ResearchLabBlock scripted(BlockBehaviour.Properties properties, ResourceLocation labTierId, MachineSpec spec) {
        MachineSpec.PENDING.set(spec);
        try {
            return new ResearchLabBlock(properties, labTierId, spec);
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

    /**
     * Exhaust smoke from the two chimneys while researching (model design 2026-09-10: "排気パーティクルあり").
     * Client-only by contract of {@code animateTick}; the chimney mouths are model-local points rotated for
     * the placed facing.
     */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!spec.builtin() || !state.getValue(ACTIVE) || !ResearchLibClientConfig.labSmokeParticles()) {
            return;
        }
        Direction facing = state.getValue(FACING);
        double[][] chimneys = {
                BlockFacing.rotatePoint(facing, 13.5 / 16.0, 14.7 / 16.0, 3.0 / 16.0),
                BlockFacing.rotatePoint(facing, 11.0 / 16.0, 13.2 / 16.0, 3.0 / 16.0)};
        for (double[] c : chimneys) {
            if (random.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.SMOKE,
                        pos.getX() + c[0] + (random.nextDouble() - 0.5) * 0.06,
                        pos.getY() + c[1],
                        pos.getZ() + c[2] + (random.nextDouble() - 0.5) * 0.06,
                        0.0, 0.02 + random.nextDouble() * 0.01, 0.0);
            }
        }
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

    public ResourceLocation labTierId() {
        return labTierId;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (spec.partOf(state) != 0) {
            return new MachinePartBlockEntity(pos, state);
        }
        return new ResearchLabBlockEntity(pos, state, labTierId);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || disabled() || spec.partOf(state) != 0) {
            return null;
        }
        return type == ModBlockEntities.RESEARCH_LAB.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<ResearchLabBlockEntity>) ResearchLabBlockEntity::serverTick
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
                && level.getBlockEntity(masterPos(state, pos)) instanceof ResearchLabBlockEntity labBlockEntity
                && player instanceof ServerPlayer serverPlayer) {
            // §53: the buffer carries the lab's slot layout as well as its position, so a
            // dedicated server's client builds ResearchLabMenu with the same slot count/order the
            // server used (see ResearchLabBlockEntity#writeClientSlotLayout).
            // §81 [17] (2026-10-31): a lab with no research scope returns from tickServer on its very
            // first line - no power drawn, no packs consumed, nothing in the GUI saying why. That is
            // every lab placed by /setblock, by a Create contraption, or by a fake player. The class
            // Javadoc already promised "stays idle until a player right-clicks them once
            // scope-assignment UI exists"; this is that right-click.
            labBlockEntity.adoptScopeKeyIfUnset(ResearchScopeResolver.get().resolveScopeKey(serverPlayer));
            NetworkHooks.openScreen(serverPlayer, labBlockEntity, buf -> {
                buf.writeBlockPos(masterPos(state, pos));
                labBlockEntity.writeClientSlotLayout(buf);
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
                && level.getBlockEntity(pos) instanceof ResearchLabBlockEntity labBlockEntity) {
            labBlockEntity.setScopeKey(ResearchScopeResolver.get().resolveScopeKey(serverPlayer));
        }
    }

    /**
     * §81 [5] (2026-10-31): drops the lab's contents when it is removed.
     *
     * <p>Nothing in the mod overrode {@code onRemove} or {@code getDrops}, and
     * {@code loot_tables/blocks/research_lab.json} lists only the block item - so breaking or
     * replacing a lab destroyed its modules (a T3 module is an expensive item), the science packs in
     * its input slots, its redstone fuel, and the §75 pack set it had prepaid. Silently, and every
     * time anybody moved a lab.</p>
     *
     * <p>Modelled on vanilla's own container blocks: drop on an actual block CHANGE only (not on a
     * blockstate change such as the ACTIVE flag this block flips constantly), then delegate to
     * {@code super} so the block's own loot table still runs.</p>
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
                && level.getBlockEntity(pos) instanceof ResearchLabBlockEntity labBlockEntity) {
            List<ItemStack> contents = labBlockEntity.contentsForDrop();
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
