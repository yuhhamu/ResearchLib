package com.yuhhamu.researchlib.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MachineSpec {

    public static final ThreadLocal<MachineSpec> PENDING = new ThreadLocal<>();

    public static final MachineSpec BUILTIN = new MachineSpec(true, List.of(Vec3i.ZERO), Map.of(), Set.of());

    private final boolean builtin;
    private final List<Vec3i> parts;
    @Nullable
    private final IntegerProperty partProperty;
    private final Set<Integer> ports;
    private final Map<Direction, VoxelShape[]> shapes = new EnumMap<>(Direction.class);
    private final int extent;

    public MachineSpec(boolean builtin, List<Vec3i> parts, Map<Integer, List<AABB>> partBoxes, Set<Integer> ports) {
        if (parts.isEmpty() || !parts.get(0).equals(Vec3i.ZERO)) {
            throw new IllegalArgumentException("the first part of a machine must be [0, 0, 0]");
        }
        this.builtin = builtin;
        this.parts = List.copyOf(parts);
        this.partProperty = parts.size() > 1 ? IntegerProperty.create("part", 0, parts.size() - 1) : null;
        this.ports = Set.copyOf(ports);
        int ext = 0;
        for (Vec3i p : parts) {
            ext = Math.max(ext, Math.abs(p.getX()) + Math.abs(p.getY()) + Math.abs(p.getZ()));
        }
        this.extent = ext;
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            VoxelShape[] perPart = new VoxelShape[parts.size()];
            for (int i = 0; i < parts.size(); i++) {
                List<AABB> boxes = partBoxes.get(i);
                perPart[i] = boxes == null || boxes.isEmpty() ? Shapes.block() : rotated(boxes, facing);
            }
            shapes.put(facing, perPart);
        }
    }

    private static VoxelShape rotated(List<AABB> boxes, Direction facing) {
        VoxelShape shape = Shapes.empty();
        for (AABB b : boxes) {
            AABB r = switch (facing) {
                case EAST -> new AABB(1 - b.maxZ, b.minY, b.minX, 1 - b.minZ, b.maxY, b.maxX);
                case SOUTH -> new AABB(1 - b.maxX, b.minY, 1 - b.maxZ, 1 - b.minX, b.maxY, 1 - b.minZ);
                case WEST -> new AABB(b.minZ, b.minY, 1 - b.maxX, b.maxZ, b.maxY, 1 - b.minX);
                default -> b;
            };
            shape = Shapes.or(shape, Shapes.create(r));
        }
        return shape.optimize();
    }

    public boolean builtin() {
        return builtin;
    }

    public int partCount() {
        return parts.size();
    }

    public boolean multipart() {
        return partProperty != null;
    }

    @Nullable
    public IntegerProperty partProperty() {
        return partProperty;
    }

    public List<Vec3i> parts() {
        return parts;
    }

    public int partOf(BlockState state) {
        return partProperty != null && state.hasProperty(partProperty) ? state.getValue(partProperty) : 0;
    }

    public static BlockPos offset(Direction facing, Vec3i local) {
        Direction right = facing.getCounterClockWise();
        Direction back = facing.getOpposite();
        return new BlockPos(
                right.getStepX() * local.getX() + back.getStepX() * local.getZ(),
                local.getY(),
                right.getStepZ() * local.getX() + back.getStepZ() * local.getZ());
    }

    public BlockPos masterPos(BlockPos pos, Direction facing, int part) {
        if (part <= 0 || part >= parts.size()) {
            return pos;
        }
        return pos.subtract(offset(facing, parts.get(part)));
    }

    public List<BlockPos> positions(BlockPos master, Direction facing) {
        List<BlockPos> out = new ArrayList<>(parts.size());
        for (Vec3i p : parts) {
            out.add(master.offset(offset(facing, p)));
        }
        return out;
    }

    public VoxelShape shape(Direction facing, int part) {
        VoxelShape[] perPart = shapes.get(facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
        return part >= 0 && part < perPart.length ? perPart[part] : Shapes.block();
    }

    public boolean isPort(int part) {
        return ports.isEmpty() || ports.contains(part);
    }

    public double reachBonus() {
        double r = 8.0 + extent;
        return r * r - 64.0;
    }
}
