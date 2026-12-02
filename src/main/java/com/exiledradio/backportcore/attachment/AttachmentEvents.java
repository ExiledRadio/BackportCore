package com.exiledradio.backportcore.attachment;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;

/** Attaches the holder everywhere, copies players' values on clone, and sends synced values when clients need them. */
final class AttachmentEvents {

    /** The capability provider: one holder, saved under {@link Attachments#KEY}. */
    static final class Provider implements ICapabilitySerializable<NBTTagCompound> {
        final AttachmentHolder holder;

        Provider(Object owner) {
            this.holder = new AttachmentHolder(owner);
        }

        @Override
        public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == Attachments.CAPABILITY;
        }

        @Override
        @Nullable
        public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
            return capability == Attachments.CAPABILITY ? Attachments.CAPABILITY.cast(this.holder) : null;
        }

        @Override
        public NBTTagCompound serializeNBT() {
            return this.holder.serializeNBT();
        }

        @Override
        public void deserializeNBT(NBTTagCompound nbt) {
            this.holder.deserializeNBT(nbt);
        }
    }

    private static void attach(AttachCapabilitiesEvent<?> event, Object owner) {
        if (Attachments.CAPABILITY != null && !event.getCapabilities().containsKey(Attachments.KEY)) {
            event.addCapability(Attachments.KEY, new Provider(owner));
        }
    }

    @SubscribeEvent
    public void attachEntity(AttachCapabilitiesEvent<Entity> event) {
        attach(event, event.getObject());
    }

    @SubscribeEvent
    public void attachTile(AttachCapabilitiesEvent<TileEntity> event) {
        attach(event, event.getObject());
    }

    @SubscribeEvent
    public void attachChunk(AttachCapabilitiesEvent<Chunk> event) {
        attach(event, event.getObject());
    }

    @SubscribeEvent
    public void attachWorld(AttachCapabilitiesEvent<World> event) {
        attach(event, event.getObject());
    }

    /** Early, so mods reading attachments in their own clone handlers see the copied values. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void clone(PlayerEvent.Clone event) {
        AttachmentHolder old = Attachments.holder(event.getOriginal());
        AttachmentHolder now = Attachments.holder(event.getEntityPlayer());
        if (old != null && now != null && old != now) {
            now.copyFrom(old, event.isWasDeath());
        }
    }

    @SubscribeEvent
    public void login(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            AttachmentSync.sendOwnAndWorld((EntityPlayerMP) event.player);
        }
    }

    /** The client made a new player and world: everything again. */
    @SubscribeEvent
    public void changedDimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            AttachmentSync.sendOwnAndWorld((EntityPlayerMP) event.player);
        }
    }

    /** The client made a new player. */
    @SubscribeEvent
    public void respawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            AttachmentSync.sendOwnAndWorld((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP) {
            AttachmentSync.sendEntityTo(event.getTarget(), (EntityPlayerMP) event.getEntityPlayer());
        }
    }

    /** Fired after the chunk's own packet, so the client has the chunk and its tile entities. */
    @SubscribeEvent
    public void watchChunk(ChunkWatchEvent.Watch event) {
        Chunk chunk = event.getChunkInstance();
        if (chunk != null) {
            AttachmentSync.sendChunkTo(chunk, event.getPlayer());
        }
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            AttachmentSync.flush();
        }
    }
}
