package com.exiledradio.backportcore.attachment.client;

import com.exiledradio.backportcore.attachment.AttachmentHolder;
import com.exiledradio.backportcore.attachment.AttachmentSync;
import com.exiledradio.backportcore.attachment.AttachmentType;
import com.exiledradio.backportcore.attachment.Attachments;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Applies the server's synced attachment values to the client's copies of the holders. */
@SideOnly(Side.CLIENT)
public final class AttachmentClient {

    private static int received;

    private AttachmentClient() {
    }

    /** Packets applied since start, for tests. */
    public static int receivedCount() {
        return received;
    }

    public static void receive(AttachmentSync.Packet msg) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null || world.provider.getDimension() != msg.dimension) {
            return;
        }
        ICapabilityProvider owner;
        switch (msg.kind) {
            case 0:
                owner = world.getEntityByID(msg.a);
                break;
            case 1:
                owner = world.getTileEntity(BlockPos.fromLong(msg.pos));
                break;
            case 2:
                owner = world.getChunkProvider().getLoadedChunk(msg.a, msg.b);
                break;
            default:
                owner = world;
                break;
        }
        AttachmentHolder holder = Attachments.holder(owner);
        if (holder == null) {
            return;
        }
        for (int i = 0; i < msg.ids.size(); i++) {
            AttachmentType<?> type = Attachments.type(new ResourceLocation(msg.ids.get(i)));
            if (type != null) {
                holder.applyFromServer(type, msg.values.get(i));
            }
        }
        received++;
    }
}
