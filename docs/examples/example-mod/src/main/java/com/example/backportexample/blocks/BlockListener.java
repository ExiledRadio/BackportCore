package com.example.backportexample.blocks;

import com.exiledradio.backportcore.gameevent.GameEvent;
import com.exiledradio.backportcore.gameevent.GameEventContext;
import com.exiledradio.backportcore.gameevent.GameEventListener;
import com.exiledradio.backportcore.gameevent.GameEvents;
import com.exiledradio.backportcore.gameevent.PositionSource;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** A block that rings when a chest is opened within 8 blocks. It uses game events, what sculk sensors listen to. */
public class BlockListener extends Block {

    public BlockListener() {
        super(Material.WOOD);
        setHardness(1.0F);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new Tile();
    }

    public static class Tile extends TileEntity implements GameEventListener {

        private boolean added;

        @Override
        public void onLoad() {
            if (!this.world.isRemote && !this.added) {
                GameEvents.add(this.world, this);
                this.added = true;
            }
        }

        // Both: the block may be broken, or its chunk may be unloaded.

        @Override
        public void invalidate() {
            super.invalidate();
            stop();
        }

        @Override
        public void onChunkUnload() {
            stop();
        }

        private void stop() {
            if (this.added) {
                GameEvents.remove(this.world, this);
                this.added = false;
            }
        }

        @Override
        public PositionSource position() {
            return new PositionSource.Block(this.pos);
        }

        @Override
        public int radius() {
            return 8;
        }

        @Override
        public boolean handle(WorldServer world, GameEvent event, Vec3d origin, GameEventContext context) {
            if (event != GameEvent.CONTAINER_OPEN) {
                return false; // not for this block
            }
            world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, 1.0F, 1.0F);
            return true;
        }
    }
}
