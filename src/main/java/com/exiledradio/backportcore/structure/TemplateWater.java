package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.waterlog.Waterlogging;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** Water a piece was placed into: today's {@code lockedFluids} and {@code toFill}. */
final class TemplateWater {

    private static final EnumFacing[] FLOWS_FROM = {EnumFacing.UP, EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};

    final Set<BlockPos> locked = new HashSet<BlockPos>();
    final List<BlockPos> toFill = new ArrayList<BlockPos>();

    /** Blocks that can hold water take it from a source above or beside them, as long as any does. */
    void fill(World world, int flags) {
        boolean filled = true;
        while (filled && !this.toFill.isEmpty()) {
            filled = false;
            for (Iterator<BlockPos> it = this.toFill.iterator(); it.hasNext(); ) {
                BlockPos pos = it.next();
                for (EnumFacing side : FLOWS_FROM) {
                    BlockPos from = pos.offset(side);
                    if (world.isBlockLoaded(from) && !this.locked.contains(from) && Waterlogging.hasWaterSource(world, from)) {
                        Waterlogging.setWater(world, pos, true, flags);
                        filled = true;
                        it.remove();
                        break;
                    }
                }
            }
        }
    }
}
