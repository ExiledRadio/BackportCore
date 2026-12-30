package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.util.ResourceIds;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/**
 * The server's side of 26.3's {@code /posteffect}: a player's post effects ({@code ServerPlayer.postEffects}), kept in
 * order of adding, and {@code ClientboundPostEffectsPacket} on its own channel ({@code backportcore_pfx}). As 26.3:
 * the list is saved with the player ({@code PlayerPersisted}, so it stays through relog and Forge copies it to the
 * respawned player, as {@code PlayerList.respawn} copies it whether or not the player died), and the whole list goes to
 * the client at the end of the player's tick after a change, on login, on respawn and on a dimension change. The server
 * never checks an id: an id the client cannot draw is skipped there ({@code client.PostEffectsClient}).
 *
 * @since 1.9.0
 */
public final class PostEffects {

    public static final String CHANNEL = "backportcore_pfx";
    static final String KEY = "backportcore:post_effects";

    /**
     * Today's post effect id to 1.12.2 post shaders ({@code shaders/post/*.json}, drawn by {@code EntityRenderer}'s one
     * shader group), first choice first; a later one is tried when an earlier one fails to load. "core x.json" is
     * {@code backportcore:shaders/post/x.json}, a 1.12.2-format chain written to match the modern effect, of 1.12.2's
     * programs and Core's own GLSL 1.20 ones in {@code minecraft:shaders/program/backportcore_*} ({@code _mirror}, a
     * vertex shader; {@code _color_matrix}, color_convolve without its saturation step, whose 1.8 default a chain's
     * override did not reliably replace; {@code _nightvision}, the pack's fragment shader); a bare name is 1.12.2's own
     * {@code minecraft:shaders/post/x.json}, the nearest stock shader.
     *
     * <pre>
     * modern id                    1.12.2 shader (then the fallback)       what differs
     * minecraft:invert             invert.json                             same (InverseAmount 0.8)
     * minecraft:creeper            creeper.json                            same
     * minecraft:spider             spider.json                             same
     * minecraft:blur               core menu_blur.json, blur.json          six box-blur passes of radius 5; 26.3 reads Menu Background Blurriness (default 5)
     * minecraft:entity_outline     (none)                                  none; 26.3 rejects it as a post effect too (it reads the outline target)
     * enchantencore:blur           core blur_step2.json, blur.json         same six passes stepping 2 pixels; no bilinear filtering, so a little grainier
     * enchantencore:nightvision    core nightvision.json, green.json       same (the pack's shader: gain, gamma, green tint, grain, vignette); grain changes once a second
     * enchantencore:achromatopsia  core achromatopsia.json, desaturate.json   same (luminance gray)
     * enchantencore:protanopia     core protanopia.json, desaturate.json     same matrix
     * enchantencore:deuteranopia   core deuteranopia.json, desaturate.json   same matrix
     * enchantencore:tritanopia     core tritanopia.json, desaturate.json     same matrix
     * enchantencore:mirror_h       core mirror_h.json, flip.json           same (left-right mirror)
     * enchantencore:void_warp      core void_warp.json, deconverge.json    same radial color split and purple tint; no static specks
     * any other ns:path            ns:shaders/post/path.json if a resource pack has one; else none, with 26.3's warning
     * </pre>
     */
    public static final Map<String, String[]> SHADERS = new LinkedHashMap<String, String[]>();

    static {
        SHADERS.put("minecraft:blur", new String[] {"backportcore:shaders/post/menu_blur.json", "minecraft:shaders/post/blur.json"});
        SHADERS.put("minecraft:creeper", new String[] {"minecraft:shaders/post/creeper.json"});
        SHADERS.put("minecraft:entity_outline", new String[0]);
        SHADERS.put("minecraft:invert", new String[] {"minecraft:shaders/post/invert.json"});
        SHADERS.put("minecraft:spider", new String[] {"minecraft:shaders/post/spider.json"});
        SHADERS.put("enchantencore:achromatopsia", new String[] {"backportcore:shaders/post/achromatopsia.json", "minecraft:shaders/post/desaturate.json"});
        SHADERS.put("enchantencore:blur", new String[] {"backportcore:shaders/post/blur_step2.json", "minecraft:shaders/post/blur.json"});
        SHADERS.put("enchantencore:deuteranopia", new String[] {"backportcore:shaders/post/deuteranopia.json", "minecraft:shaders/post/desaturate.json"});
        SHADERS.put("enchantencore:mirror_h", new String[] {"backportcore:shaders/post/mirror_h.json", "minecraft:shaders/post/flip.json"});
        SHADERS.put("enchantencore:nightvision", new String[] {"backportcore:shaders/post/nightvision.json", "minecraft:shaders/post/green.json"});
        SHADERS.put("enchantencore:protanopia", new String[] {"backportcore:shaders/post/protanopia.json", "minecraft:shaders/post/desaturate.json"});
        SHADERS.put("enchantencore:tritanopia", new String[] {"backportcore:shaders/post/tritanopia.json", "minecraft:shaders/post/desaturate.json"});
        SHADERS.put("enchantencore:void_warp", new String[] {"backportcore:shaders/post/void_warp.json", "minecraft:shaders/post/deconverge.json"});
    }

    private static SimpleNetworkWrapper channel;
    private static final Set<EntityPlayerMP> DIRTY = Collections.newSetFromMap(new WeakHashMap<EntityPlayerMP, Boolean>());
    /** For the self-test: the list each player was last sent. */
    private static final Map<EntityPlayerMP, List<String>> SENT = new WeakHashMap<EntityPlayerMP, List<String>>();
    /** By player: what their client said it can draw. */
    private static final Map<UUID, List<String>> AVAILABLE = new ConcurrentHashMap<UUID, List<String>>();
    /** Set by the client: what the packet does there. */
    private static volatile ClientHandler client;

    private PostEffects() {
    }

    public interface ClientHandler {
        void set(List<String> ids);
    }

    static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(Packet.Handler.class, Packet.class, 0, Side.CLIENT);
        channel.registerMessage(Available.Handler.class, Available.class, 1, Side.SERVER);
        FMLCommonHandler.instance().bus().register(new Events());
    }

    private static NBTTagCompound persisted(EntityPlayer p) {
        NBTTagCompound data = p.getEntityData();
        if (!data.hasKey(EntityPlayer.PERSISTED_NBT_TAG, Constants.NBT.TAG_COMPOUND)) {
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    /** The player's post effects, in order of adding. */
    public static List<ResourceLocation> get(EntityPlayer p) {
        NBTTagList list = persisted(p).getTagList(KEY, Constants.NBT.TAG_STRING);
        List<ResourceLocation> out = new ArrayList<ResourceLocation>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            out.add(ResourceIds.of(list.getStringTagAt(i)));
        }
        return out;
    }

    private static void put(EntityPlayerMP p, List<ResourceLocation> ids) {
        NBTTagList list = new NBTTagList();
        for (ResourceLocation id : ids) {
            list.appendTag(new NBTTagString(id.toString()));
        }
        if (ids.isEmpty()) {
            persisted(p).removeTag(KEY);
        } else {
            persisted(p).setTag(KEY, list);
        }
        DIRTY.add(p);
    }

    /** {@code addPostEffect}: false when the player already has it. */
    public static boolean add(EntityPlayerMP p, ResourceLocation id) {
        List<ResourceLocation> ids = get(p);
        if (ids.contains(id)) {
            return false;
        }
        ids.add(id);
        put(p, ids);
        return true;
    }

    /** {@code removePostEffect}: false when the player does not have it. */
    public static boolean remove(EntityPlayerMP p, ResourceLocation id) {
        List<ResourceLocation> ids = get(p);
        if (!ids.remove(id)) {
            return false;
        }
        put(p, ids);
        return true;
    }

    /** {@code clearPostEffects}: false when the player has none. */
    public static boolean clear(EntityPlayerMP p) {
        if (get(p).isEmpty()) {
            return false;
        }
        put(p, Collections.<ResourceLocation>emptyList());
        return true;
    }

    /** {@code sendPostEffects}. */
    public static void send(EntityPlayerMP p) {
        DIRTY.remove(p);
        List<String> ids = new ArrayList<String>();
        for (ResourceLocation id : get(p)) {
            ids.add(id.toString());
        }
        SENT.put(p, ids);
        if (channel != null && p.connection != null) {
            channel.sendTo(new Packet(ids), p);
        }
    }

    /** For the self-test: what the player was last sent, or null. */
    public static List<String> lastSent(EntityPlayerMP p) {
        return SENT.get(p);
    }

    /** For the self-test: whether a change waits for the end of the player's tick. */
    public static boolean dirty(EntityPlayerMP p) {
        return DIRTY.contains(p);
    }

    /**
     * The ids to suggest: what the asking player's client has ({@code ShaderManager.getAvailablePostEffects}), else the
     * ones Core knows.
     */
    public static List<String> known(@Nullable Entity asking) {
        List<String> theirs = asking instanceof EntityPlayerMP ? AVAILABLE.get(asking.getUniqueID()) : null;
        return theirs != null ? theirs : new ArrayList<String>(SHADERS.keySet());
    }

    /** Client: tells the server what this client can draw. */
    public static void available(List<String> ids) {
        if (channel != null) {
            channel.sendToServer(new Available(ids));
        }
    }

    /** The post effects a client has, for suggestions. */
    public static final class Available extends Packet {
        private static final int MOST = 1024;

        public Available() {
        }

        Available(List<String> ids) {
            super(ids.size() > MOST ? ids.subList(0, MOST) : ids);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            int n = Math.min(MOST, ByteBufUtils.readVarInt(buf, 5));
            ids = new ArrayList<String>();
            for (int i = 0; i < n; i++) {
                ids.add(ByteBufUtils.readUTF8String(buf));
            }
        }

        public static final class Handler implements IMessageHandler<Available, IMessage> {
            @Override
            public IMessage onMessage(Available message, MessageContext ctx) {
                AVAILABLE.put(ctx.getServerHandler().player.getUniqueID(), message.ids);
                return null;
            }
        }
    }

    public static final class Events {
        @SubscribeEvent
        public void left(PlayerEvent.PlayerLoggedOutEvent event) {
            AVAILABLE.remove(event.player.getUniqueID());
        }

        @SubscribeEvent
        public void tick(TickEvent.PlayerTickEvent event) {
            if (event.phase == TickEvent.Phase.END && event.player instanceof EntityPlayerMP && DIRTY.contains(event.player)) {
                send((EntityPlayerMP) event.player);
            }
        }

        @SubscribeEvent
        public void login(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.player instanceof EntityPlayerMP) {
                send((EntityPlayerMP) event.player);
            }
        }

        @SubscribeEvent
        public void respawn(PlayerEvent.PlayerRespawnEvent event) {
            if (event.player instanceof EntityPlayerMP) {
                send((EntityPlayerMP) event.player);
            }
        }

        @SubscribeEvent
        public void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.player instanceof EntityPlayerMP) {
                send((EntityPlayerMP) event.player);
            }
        }
    }

    public static class Packet implements IMessage {
        List<String> ids = new ArrayList<String>();

        public Packet() {
        }

        Packet(List<String> ids) {
            this.ids = ids;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            int n = ByteBufUtils.readVarInt(buf, 5);
            ids = new ArrayList<String>(n);
            for (int i = 0; i < n; i++) {
                ids.add(ByteBufUtils.readUTF8String(buf));
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeVarInt(buf, ids.size(), 5);
            for (String id : ids) {
                ByteBufUtils.writeUTF8String(buf, id);
            }
        }

        public static final class Handler implements IMessageHandler<Packet, IMessage> {
            @Override
            public IMessage onMessage(Packet message, MessageContext ctx) {
                ClientHandler handler = client;
                if (handler != null) {
                    handler.set(message.ids);
                }
                return null;
            }
        }
    }

    public static void setClient(ClientHandler value) {
        client = value;
    }
}
