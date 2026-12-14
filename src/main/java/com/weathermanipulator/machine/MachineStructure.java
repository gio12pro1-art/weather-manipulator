package com.weathermanipulator.machine;

import com.weathermanipulator.block.MachinePartBlock;
import com.weathermanipulator.registry.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Структура 3x3x3, ядро в центре среднего слоя. Симметрична, поэтому поворот не важен.
 *
 *   y-1: C C C     y: P . P     y+1: R . R
 *        C P C        . W .          . . .
 *        C C C        P . P          R . R
 *
 *   C - корпус, P - энергокатушка, R - резонансный кристалл, W - ядро, . - воздух
 */
public final class MachineStructure {
    public record Part(int x, int y, int z, Supplier<? extends Block> block) {}

    public static final List<Part> PARTS = new ArrayList<>();
    private static final List<BlockPos> EMPTY = new ArrayList<>();

    static {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                boolean center = x == 0 && z == 0;
                boolean corner = x != 0 && z != 0;
                PARTS.add(new Part(x, -1, z, center ? ModRegistry.ENERGY_COIL : ModRegistry.MACHINE_CASING));
                if (corner) {
                    PARTS.add(new Part(x, 0, z, ModRegistry.ENERGY_COIL));
                    PARTS.add(new Part(x, 1, z, ModRegistry.RESONANCE_CRYSTAL));
                } else {
                    if (!center) EMPTY.add(new BlockPos(x, 0, z));
                    EMPTY.add(new BlockPos(x, 1, z));
                }
            }
        }
    }

    /** Позиция с ошибкой; expected == null означает, что там должен быть воздух. */
    public record Problem(BlockPos pos, Block expected) {}

    public static List<Problem> check(Level level, BlockPos core) {
        List<Problem> problems = new ArrayList<>();
        for (Part part : PARTS) {
            BlockPos pos = core.offset(part.x(), part.y(), part.z());
            if (!level.getBlockState(pos).is(part.block().get())) {
                problems.add(new Problem(pos, part.block().get()));
            }
        }
        for (BlockPos offset : EMPTY) {
            BlockPos pos = core.offset(offset);
            if (!level.getBlockState(pos).isAir()) {
                problems.add(new Problem(pos, null));
            }
        }
        return problems;
    }

    public static void setLit(Level level, BlockPos core, boolean lit) {
        for (Part part : PARTS) {
            BlockPos pos = core.offset(part.x(), part.y(), part.z());
            BlockState state = level.getBlockState(pos);
            if (state.hasProperty(MachinePartBlock.LIT) && state.getValue(MachinePartBlock.LIT) != lit) {
                level.setBlock(pos, state.setValue(MachinePartBlock.LIT, lit), Block.UPDATE_CLIENTS);
            }
        }
    }

    private MachineStructure() {}
}
