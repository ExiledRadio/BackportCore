package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.inventory.ContainerMerchant;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketClickWindow;
import net.minecraft.network.play.client.CPacketCreativeInventoryAction;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.network.play.client.CPacketPlayerDigging;
import net.minecraft.network.play.client.CPacketPlayerTryUseItem;
import net.minecraft.network.play.client.CPacketPlayerTryUseItemOnBlock;
import net.minecraft.network.play.client.CPacketUseEntity;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketOpenWindow;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowProperty;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * On the connection of a player whose client lacks some of the server's entries, between vanilla's packets and their
 * bytes. Out: each packet as the client can read it ({@link PacketView}). In: stacks are the real ones again before
 * the server sees them, and a click on a part of a stand-in is one on its entity. What the client works out by itself
 * from stand-ins, and would get wrong (an anvil's result, a block that was no use to it), is sent again after.
 *
 * @since 1.9.0
 */
final class JoinConnection extends ChannelDuplexHandler {

    static final String NAME = "backportcore:join";

    private static final Field CLICKED = ReflectionHelper.findField(CPacketClickWindow.class, "clickedItem", "field_149551_e");
    private static final Field CREATIVE = ReflectionHelper.findField(CPacketCreativeInventoryAction.class, "stack", "field_149628_b");
    private static final Field ENTITY = ReflectionHelper.findField(CPacketUseEntity.class, "entityId", "field_149567_a");
    private static final Field PAYLOAD = ReflectionHelper.findField(CPacketCustomPayload.class, "data", "field_149561_c");

    private final PacketView packets;
    private final NetHandlerPlayServer net;
    private boolean counted;
    /** What an anvil's box last held, and the window it was in. */
    private String typed = "";
    private int typedIn = -1;
    /** Problems logged: the first few of a connection, not one per packet. */
    private int problems;

    JoinConnection(ClientView view, NetHandlerPlayServer net) {
        this.packets = new PacketView(view);
        this.net = net;
    }

    ClientView view() {
        return this.packets.view;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        if (!this.counted) {
            this.counted = true;
            JoinHooks.connections.incrementAndGet();
        }
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        if (this.counted) {
            this.counted = false;
            JoinHooks.connections.decrementAndGet();
        }
    }

    // ---- to the client

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!(msg instanceof Packet)) {
            super.write(ctx, msg, promise);
            return;
        }
        JoinHooks.begin(this.packets.view);
        try {
            if (msg instanceof SPacketOpenWindow) {
                PacketBuffer b = new PacketBuffer(Unpooled.buffer());
                ((SPacketOpenWindow) msg).writePacketData(b);
                b.readUnsignedByte();
                this.packets.enchanting = "minecraft:enchanting_table".equals(b.readString(32));
            }
            List<ByteBuf> out;
            try {
                out = this.packets.rewrite((Packet<?>) msg);
            } catch (Exception e) {
                // Half understood is worse than unseen: the client could leave over a number it does not know.
                problem("Left out a " + msg.getClass().getSimpleName() + " that could not be fitted to a player's client", e);
                promise.trySuccess();
                return;
            }
            if (PacketView.same(out)) {
                super.write(ctx, msg, promise);
            } else if (out.isEmpty()) {
                promise.trySuccess();
            } else {
                for (int i = 0; i < out.size(); i++) {
                    ctx.write(out.get(i), i == out.size() - 1 ? promise : ctx.newPromise());
                }
            }
        } finally {
            JoinHooks.end();
        }
        List<BlockPos> touched = this.packets.stands.touched;
        if (!touched.isEmpty()) {
            final BlockPos[] places = touched.toArray(new BlockPos[0]);
            touched.clear();
            // After the client ticked the new falling blocks once.
            ctx.executor().schedule(new Runnable() {
                @Override
                public void run() {
                    later(new Runnable() {
                        @Override
                        public void run() {
                            for (BlockPos pos : places) {
                                if (net.player.world.isBlockLoaded(pos)) {
                                    net.sendPacket(new SPacketBlockChange(net.player.world, pos));
                                }
                            }
                        }
                    });
                }
            }, 300L, TimeUnit.MILLISECONDS);
        }
    }

    private void problem(String what, Exception e) {
        if (this.problems++ < 5) {
            BackportCore.LOGGER.warn("{} ({}).", what, this.net.player.getName(), e);
        }
    }

    private void later(Runnable task) {
        this.net.player.getServer().addScheduledTask(task);
    }

    // ---- from the client

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        Runnable after = null;
        try {
            if (msg instanceof CPacketClickWindow) {
                CLICKED.set(msg, JoinItems.in(((CPacketClickWindow) msg).getClickedItem()));
                after = new Runnable() {
                    @Override
                    public void run() {
                        results();
                    }
                };
            } else if (msg instanceof CPacketCreativeInventoryAction) {
                CREATIVE.set(msg, JoinItems.in(((CPacketCreativeInventoryAction) msg).getStack()));
            } else if (msg instanceof CPacketUseEntity) {
                int id = ENTITY.getInt(msg);
                int real = this.packets.stands.real(id);
                if (real != id) {
                    ENTITY.setInt(msg, real);
                }
            } else if (msg instanceof CPacketCustomPayload && "MC|ItemName".equals(((CPacketCustomPayload) msg).getChannelName())) {
                final CPacketCustomPayload p = (CPacketCustomPayload) msg;
                // On the server's thread, where the anvil's item is, before the packet itself gets there.
                later(new Runnable() {
                    @Override
                    public void run() {
                        rename(p);
                    }
                });
                after = new Runnable() {
                    @Override
                    public void run() {
                        results();
                    }
                };
            } else if (msg instanceof CPacketPlayerDigging && ((CPacketPlayerDigging) msg).getAction() == CPacketPlayerDigging.Action.START_DESTROY_BLOCK) {
                final BlockPos pos = ((CPacketPlayerDigging) msg).getPosition();
                final EnumFacing side = ((CPacketPlayerDigging) msg).getFacing();
                after = new Runnable() {
                    @Override
                    public void run() {
                        started(pos, side);
                    }
                };
            } else if (msg instanceof CPacketPlayerTryUseItemOnBlock) {
                after = held(((CPacketPlayerTryUseItemOnBlock) msg).getHand());
            } else if (msg instanceof CPacketPlayerTryUseItem) {
                after = held(((CPacketPlayerTryUseItem) msg).getHand());
            }
        } catch (RuntimeException e) {
            problem("Could not read a " + msg.getClass().getSimpleName() + " of a player", e);
        }
        super.channelRead(ctx, msg);
        if (after != null) {
            // The packet itself waits for the server's thread too: this comes after it.
            later(after);
        }
    }

    /** The name in an anvil's box, without the codes this server put before it. */
    private void rename(CPacketCustomPayload p) {
        EntityPlayerMP player = this.net.player;
        PacketBuffer data = p.getBufferData();
        if (!(player.openContainer instanceof ContainerRepair) || data == null || !data.isReadable()) {
            return;
        }
        ItemStack item = player.openContainer.getSlot(0).getStack();
        try {
            int start = data.readerIndex();
            this.typed = data.readString(32767);
            this.typedIn = player.openContainer.windowId;
            data.readerIndex(start);
            if (item.isEmpty() || view().item(Item.getIdFromItem(item.getItem()))) {
                return;
            }
            String name = JoinItems.anvilName(typed, item);
            if (!name.equals(typed)) {
                PAYLOAD.set(p, new PacketBuffer(Unpooled.buffer()).writeString(name));
            }
        } catch (RuntimeException | IllegalAccessException e) {
            problem("Could not read an anvil's name", e instanceof RuntimeException ? (RuntimeException) e : new RuntimeException(e));
        }
    }

    /**
     * An anvil's or a villager's result: vanilla never sends one that a click made, as the client works it out itself.
     * From stand-ins it would come out without the pack's enchantments.
     */
    private void results() {
        EntityPlayerMP player = this.net.player;
        Container open = player.openContainer;
        if (!(open instanceof ContainerRepair) && !(open instanceof ContainerMerchant)) {
            return;
        }
        if (open instanceof ContainerRepair) {
            ItemStack item = open.getSlot(0).getStack();
            if (this.typedIn == open.windowId && !item.isEmpty() && !view().item(Item.getIdFromItem(item.getItem()))) {
                // The client sends the name of a block it puts in before the click that does.
                ((ContainerRepair) open).updateItemName(ChatAllowedCharacters.filterAllowedCharacters(JoinItems.anvilName(this.typed, item)));
            }
            this.net.sendPacket(new SPacketWindowProperty(open.windowId, 0, ((ContainerRepair) open).maximumCost));
        }
        this.net.sendPacket(new SPacketSetSlot(open.windowId, 2, open.getSlot(2).getStack()));
    }

    /**
     * The client broke at once what takes the server longer, and says no more of it: the server goes on as for any client
     * that is done too early, which sees the block again until its time is up.
     */
    private void started(BlockPos pos, EnumFacing side) {
        EntityPlayerMP player = this.net.player;
        if (player.interactionManager.isCreative() || !player.world.isBlockLoaded(pos)) {
            return;
        }
        IBlockState real = player.world.getBlockState(pos);
        IBlockState shown = view().shown(real);
        if (shown != real && atOnce(shown, player, pos)) {
            // Its other constructor is on clients only.
            PacketBuffer b = new PacketBuffer(Unpooled.buffer());
            b.writeEnumValue(CPacketPlayerDigging.Action.STOP_DESTROY_BLOCK).writeBlockPos(pos).writeByte(side.getIndex());
            CPacketPlayerDigging stop = new CPacketPlayerDigging();
            try {
                stop.readPacketData(b);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            this.net.processPlayerDigging(stop);
        }
    }

    /** What the client's own count says of the block it sees there (Forge's looks at the world's block instead). */
    private static boolean atOnce(IBlockState shown, EntityPlayerMP player, BlockPos pos) {
        float hardness = shown.getBlockHardness(player.world, pos);
        return hardness >= 0.0F && player.getDigSpeed(shown, pos) >= hardness * (player.canHarvestBlock(shown) ? 30.0F : 100.0F);
    }

    /** What the hand holds after a use of an item the client knows as another. */
    private Runnable held(final EnumHand hand) {
        return new Runnable() {
            @Override
            public void run() {
                EntityPlayerMP player = net.player;
                ItemStack stack = player.getHeldItem(hand);
                if (stack.isEmpty() || view().item(Item.getIdFromItem(stack.getItem()))) {
                    return;
                }
                for (Slot s : player.inventoryContainer.inventorySlots) {
                    if (s.inventory == player.inventory && s.getSlotIndex() == (hand == EnumHand.MAIN_HAND ? player.inventory.currentItem : 40)) {
                        net.sendPacket(new SPacketSetSlot(0, s.slotNumber, stack));
                        return;
                    }
                }
            }
        };
    }
}
