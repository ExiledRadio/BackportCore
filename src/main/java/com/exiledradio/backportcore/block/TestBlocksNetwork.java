package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.block.client.TestBlocksClient;
import com.exiledradio.backportcore.gametest.GameTestInstance;
import com.exiledradio.backportcore.gametest.GameTestRegistry;
import com.exiledradio.backportcore.gametest.TestStructures;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;

/**
 * The test blocks' packets, as 1.21.5's: {@code ServerboundSetTestBlockPacket} (mode and message),
 * {@code ServerboundTestInstanceBlockActionPacket} (init, query, set, reset, save, export, run, with the screen's fields)
 * and {@code ClientboundTestInstanceBlockStatus} (the test's description and its structure's size). The server acts only
 * for a player who may use operator blocks ({@code canUseGameMasterBlocks}: creative mode and permission level 2).
 * Since Core 1.8.0.
 */
public final class TestBlocksNetwork {

    public static final String CHANNEL = "backportcore_test";
    static final int MAX_TEXT = 32767;

    private static SimpleNetworkWrapper channel;

    private TestBlocksNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(SetHandler.class, SetTestBlock.class, 0, Side.SERVER);
        channel.registerMessage(ActionHandler.class, InstanceAction.class, 1, Side.SERVER);
        channel.registerMessage(StatusHandler.class, InstanceStatus.class, 2, Side.CLIENT);
    }

    /** Client side. */
    public static void send(IMessage message) {
        channel.sendToServer(message);
    }

    /** 1.21.5's {@code handleSetTestBlock}. @return whether the block took the mode and message */
    public static boolean apply(EntityPlayerMP player, SetTestBlock p) {
        if (!player.canUseCommandBlock() || !player.world.isBlockLoaded(p.pos)) {
            return false;
        }
        World world = player.world;
        IBlockState before = world.getBlockState(p.pos);
        TileEntity te = world.getTileEntity(p.pos);
        if (!(te instanceof TileEntityTestBlock)) {
            return false;
        }
        TileEntityTestBlock block = (TileEntityTestBlock) te;
        block.setMode(p.mode);
        block.setMessage(p.message);
        block.markDirty();
        world.notifyBlockUpdate(p.pos, before, world.getBlockState(p.pos), 3);
        return true;
    }

    /**
     * 1.21.5's {@code handleTestInstanceBlockAction}: init and query answer with the test's description (query also
     * with its structure's size); the others set the fields, then reset, save, export or run.
     *
     * @return the status sent back, or null
     */
    @Nullable
    public static InstanceStatus apply(EntityPlayerMP player, InstanceAction p) {
        if (!player.canUseCommandBlock() || !player.world.isBlockLoaded(p.pos)) {
            return null;
        }
        TileEntity te = player.world.getTileEntity(p.pos);
        if (!(te instanceof TileEntityTestInstance)) {
            return null;
        }
        TileEntityTestInstance block = (TileEntityTestInstance) te;
        if (p.action != Action.QUERY && p.action != Action.INIT) {
            // The packet's data: its fields, status cleared, no error.
            block.set(new TileEntityTestInstance.Data(p.test, p.size, p.rotation, p.ignoreEntities, TileEntityTestInstance.Status.CLEARED,
                    null));
            switch (p.action) {
                case RESET:
                    block.resetTest(player::sendMessage);
                    break;
                case SAVE:
                    block.saveTest(player::sendMessage);
                    break;
                case EXPORT:
                    block.exportTest(player::sendMessage);
                    break;
                case RUN:
                    block.runTest(player::sendMessage);
                    break;
                default:
                    break;
            }
            player.world.notifyBlockUpdate(p.pos, Blocks.AIR.getDefaultState(), player.world.getBlockState(p.pos), 3);
            return null;
        }
        GameTestInstance test = GameTestRegistry.get(p.test);
        ITextComponent description;
        if (test != null) {
            description = test.describe();
        } else {
            description = new TextComponentTranslation("test_instance.description.no_test");
            description.getStyle().setColor(TextFormatting.RED);
        }
        BlockPos size = p.action == Action.QUERY && p.test != null ? TestStructures.size((WorldServer) player.world, p.test) : null;
        InstanceStatus status = new InstanceStatus(description, size);
        channel.sendTo(status, player);
        return status;
    }

    // ---- set test block

    /** 1.21.5's {@code ServerboundSetTestBlockPacket}. */
    public static final class SetTestBlock implements IMessage {
        BlockPos pos = BlockPos.ORIGIN;
        TestBlockMode mode = TestBlockMode.START;
        String message = "";

        public SetTestBlock() {
        }

        public SetTestBlock(BlockPos pos, TestBlockMode mode, String message) {
            this.pos = pos;
            this.mode = mode;
            this.message = message;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            PacketBuffer in = new PacketBuffer(buf);
            this.pos = in.readBlockPos();
            this.mode = TestBlockMode.byId(in.readVarInt());
            this.message = in.readString(MAX_TEXT);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            PacketBuffer out = new PacketBuffer(buf);
            out.writeBlockPos(this.pos);
            out.writeVarInt(this.mode.ordinal());
            out.writeString(this.message);
        }
    }

    // ---- test instance block actions

    /** 1.21.5's {@code ServerboundTestInstanceBlockActionPacket.Action}. */
    public enum Action {
        INIT, QUERY, SET, RESET, SAVE, EXPORT, RUN
    }

    /** 1.21.5's {@code ServerboundTestInstanceBlockActionPacket}. */
    public static final class InstanceAction implements IMessage {
        BlockPos pos = BlockPos.ORIGIN;
        Action action = Action.INIT;
        @Nullable
        ResourceLocation test;
        BlockPos size = BlockPos.ORIGIN;
        Rotation rotation = Rotation.NONE;
        boolean ignoreEntities;

        public InstanceAction() {
        }

        public InstanceAction(BlockPos pos, Action action, @Nullable ResourceLocation test, BlockPos size, Rotation rotation,
                              boolean ignoreEntities) {
            this.pos = pos;
            this.action = action;
            this.test = test;
            this.size = size;
            this.rotation = rotation;
            this.ignoreEntities = ignoreEntities;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            PacketBuffer in = new PacketBuffer(buf);
            this.pos = in.readBlockPos();
            int a = in.readVarInt();
            this.action = a >= 0 && a < Action.values().length ? Action.values()[a] : Action.INIT;
            this.test = in.readBoolean() ? new ResourceLocation(in.readString(MAX_TEXT)) : null;
            this.size = new BlockPos(in.readVarInt(), in.readVarInt(), in.readVarInt());
            int r = in.readVarInt();
            this.rotation = r >= 0 && r < Rotation.values().length ? Rotation.values()[r] : Rotation.NONE;
            this.ignoreEntities = in.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            PacketBuffer out = new PacketBuffer(buf);
            out.writeBlockPos(this.pos);
            out.writeVarInt(this.action.ordinal());
            out.writeBoolean(this.test != null);
            if (this.test != null) {
                out.writeString(this.test.toString());
            }
            out.writeVarInt(this.size.getX());
            out.writeVarInt(this.size.getY());
            out.writeVarInt(this.size.getZ());
            out.writeVarInt(this.rotation.ordinal());
            out.writeBoolean(this.ignoreEntities);
        }
    }

    /** 1.21.5's {@code ClientboundTestInstanceBlockStatus}. */
    public static final class InstanceStatus implements IMessage {
        ITextComponent status;
        @Nullable
        BlockPos size;

        public InstanceStatus() {
        }

        public InstanceStatus(ITextComponent status, @Nullable BlockPos size) {
            this.status = status;
            this.size = size;
        }

        public ITextComponent status() {
            return this.status;
        }

        @Nullable
        public BlockPos size() {
            return this.size;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            PacketBuffer in = new PacketBuffer(buf);
            this.status = ITextComponent.Serializer.jsonToComponent(in.readString(MAX_TEXT));
            this.size = in.readBoolean() ? new BlockPos(in.readVarInt(), in.readVarInt(), in.readVarInt()) : null;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            PacketBuffer out = new PacketBuffer(buf);
            out.writeString(ITextComponent.Serializer.componentToJson(this.status));
            out.writeBoolean(this.size != null);
            if (this.size != null) {
                out.writeVarInt(this.size.getX());
                out.writeVarInt(this.size.getY());
                out.writeVarInt(this.size.getZ());
            }
        }
    }

    // ---- handlers

    public static final class SetHandler implements IMessageHandler<SetTestBlock, IMessage> {
        @Override
        public IMessage onMessage(SetTestBlock message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            ((WorldServer) player.world).addScheduledTask(() -> apply(player, message));
            return null;
        }
    }

    public static final class ActionHandler implements IMessageHandler<InstanceAction, IMessage> {
        @Override
        public IMessage onMessage(InstanceAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            ((WorldServer) player.world).addScheduledTask(() -> apply(player, message));
            return null;
        }
    }

    public static final class StatusHandler implements IMessageHandler<InstanceStatus, IMessage> {
        @Override
        public IMessage onMessage(InstanceStatus message, MessageContext ctx) {
            TestBlocksClient.status(message);
            return null;
        }
    }
}
