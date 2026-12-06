package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/**
 * 1.21.5's {@code TestBlockEntity}: the test block's {@code mode}, {@code message} and {@code powered}, under those
 * keys, plus whether it was triggered (not saved). Setting the mode sets the block's {@code mode} too. Since Core
 * 1.8.0.
 */
public class TileEntityTestBlock extends TileEntity {

    private TestBlockMode mode;
    private String message = "";
    private boolean powered;
    private boolean triggered;

    public TileEntityTestBlock() {
        this(TestBlockMode.START);
    }

    public TileEntityTestBlock(TestBlockMode mode) {
        this.mode = mode;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("mode", this.mode.getName());
        tag.setString("message", this.message);
        tag.setBoolean("powered", this.powered);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        // 1.21.5's loadAdditional: a missing or unknown mode reads as fail.
        this.mode = tag.hasKey("mode", Constants.NBT.TAG_STRING) ? TestBlockMode.byName(tag.getString("mode"), TestBlockMode.FAIL)
                : TestBlockMode.FAIL;
        this.message = tag.getString("message");
        this.powered = tag.getBoolean("powered");
    }

    private void updateBlockState() {
        if (this.world != null) {
            IBlockState state = this.world.getBlockState(this.pos);
            if (state.getBlock() instanceof BlockTestBlock && state.getValue(BlockTestBlock.MODE) != this.mode) {
                this.world.setBlockState(this.pos, state.withProperty(BlockTestBlock.MODE, this.mode), 2);
            }
        }
    }

    public boolean isPowered() {
        return this.powered;
    }

    public void setPowered(boolean powered) {
        this.powered = powered;
    }

    public TestBlockMode getMode() {
        return this.mode;
    }

    public void setMode(TestBlockMode mode) {
        this.mode = mode;
        updateBlockState();
    }

    public String getMessage() {
        return this.message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean hasTriggered() {
        return this.triggered;
    }

    /** 1.21.5's {@code reset}: not triggered; a start block stops giving its signal. */
    public void reset() {
        this.triggered = false;
        if (this.mode == TestBlockMode.START && this.world != null) {
            setPowered(false);
            this.world.notifyNeighborsOfStateChange(this.pos, getBlockType(), false);
        }
    }

    /**
     * 1.21.5's {@code trigger}: a start block powers its neighbors and logs its message; a log block logs; any other
     * is marked triggered.
     */
    public void trigger() {
        if (this.mode == TestBlockMode.START && this.world != null) {
            setPowered(true);
            this.world.notifyNeighborsOfStateChange(this.pos, getBlockType(), false);
            log();
        } else {
            if (this.mode == TestBlockMode.LOG) {
                log();
            }
            this.triggered = true;
        }
    }

    /** 1.21.5's {@code log}: {@code Test <mode> (at <pos>): <message>}, unless the message is blank. */
    public void log() {
        if (!this.message.trim().isEmpty()) {
            BackportCore.LOGGER.info("Test {} (at {}): {}", this.mode.getName(), this.pos, this.message);
        }
    }

    @Override
    public boolean onlyOpsCanSetNbt() {
        return true;
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(this.pos, 0, getUpdateTag());
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        readFromNBT(pkt.getNbtCompound());
    }

    /** A mode change keeps the tile entity: only another block replaces it. */
    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
