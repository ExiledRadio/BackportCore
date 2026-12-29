package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.boat.BoatWood;
import com.exiledradio.backportcore.emulated.EntityDisplay;
import com.exiledradio.backportcore.mcfunction.entity.EntityInteraction;
import com.exiledradio.backportcore.speleothem.EntityFallingSpeleothem;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityFlying;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketDestroyEntities;
import net.minecraft.network.play.server.SPacketEntityEquipment;
import net.minecraft.network.play.server.SPacketEntityMetadata;
import net.minecraft.network.play.server.SPacketEntityTeleport;
import net.minecraft.network.play.server.SPacketSpawnMob;
import net.minecraft.network.play.server.SPacketSpawnObject;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.registries.GameData;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The entities of one connection that its client does not know, each as the vanilla entity (or a few) nearest to it. A
 * display becomes a still falling block, or an unseen armor stand that wears the item or carries the text; an
 * interaction becomes blocks nobody sees and everybody can click. Their own ids stay; further ids are negative (the
 * server's never are). Used on the connection's thread only, but for {@link #real}.
 *
 * @since 1.9.0
 */
final class StandIns {

    private static final int BOAT = 1;
    private static final int FALLING_BLOCK = 70;
    private static final int ARMOR_STAND = 78;
    /** Armor stand status: no base plate, marker (no box, so no click meant for something behind it is lost). */
    private static final int MARKER = 8 | 16;
    private static final int SMALL = 1;
    private static final int MAX_PARTS = 27;

    private enum Kind { SAME, BOAT, FALLING, BLOCK, ITEM, TEXT, INTERACTION }

    private static final class Part {
        int id;
        double dx;
        double dy;
        double dz;
        float yaw;
    }

    private static final class Stand {
        final int id;
        final UUID uuid;
        final Kind kind;
        double x;
        double y;
        double z;
        byte yaw;
        byte pitch;
        /** The last entity data index the nearest entity has too. */
        int last = 255;
        NBTTagCompound drawn;
        float width = 1.0F;
        float height = 1.0F;
        final List<Part> parts = new ArrayList<Part>();

        Stand(int id, UUID uuid, Kind kind) {
            this.id = id;
            this.uuid = uuid;
            this.kind = kind;
        }
    }

    private final ClientView view;
    private final Map<Integer, Stand> stands = new HashMap<Integer, Stand>();
    /** Part id to the entity it stands for; read by the connection's thread for what the client sends. */
    private final Map<Integer, Integer> real = new ConcurrentHashMap<Integer, Integer>();
    private int nextPart = -1000;
    /** Where the client was sent a falling block: it empties that place when the same block is in it. */
    final List<BlockPos> touched = new ArrayList<BlockPos>();

    StandIns(ClientView view) {
        this.view = view;
    }

    void clear() {
        this.stands.clear();
        this.real.clear();
    }

    boolean has(int id) {
        return this.stands.containsKey(id);
    }

    boolean isEmpty() {
        return this.stands.isEmpty();
    }

    /** @return the server's entity for an id the client sent */
    int real(int id) {
        Integer r = this.real.get(id);
        return r == null ? id : r;
    }

    /** @return true for a block, item or text display: today's game lets a click through it */
    boolean clickedThrough(int id) {
        Stand s = this.stands.get(id);
        return s != null && (s.kind == Kind.BLOCK || s.kind == Kind.ITEM || s.kind == Kind.TEXT);
    }

    // ---- spawning

    /**
     * An entity the client does not know, from Forge's spawn message.
     *
     * @param extra what follows the thrower and speeds
     * @return the packets to send, none when nothing in 1.12.2 is near
     */
    List<ByteBuf> spawn(Class<? extends Entity> type, int id, UUID uuid, double[] pos, byte yaw, byte pitch, byte head, Metadata data, int thrower,
            short[] speed, ByteBuf extra) throws IOException {
        List<ByteBuf> out = new ArrayList<ByteBuf>();
        Stand before = this.stands.remove(id);
        if (before != null) {
            remove(before, out);
        }
        if (EntityDisplay.class.isAssignableFrom(type)) {
            Metadata.Entry draw = data.entries.get(EntityDisplay.DRAW.getId());
            String name = type.getSimpleName();
            Stand s = stand(id, uuid, name.contains("Text") ? Kind.TEXT : name.contains("Item") ? Kind.ITEM : Kind.BLOCK, pos, yaw, pitch);
            s.drawn = draw != null && draw.value instanceof NBTTagCompound ? (NBTTagCompound) draw.value : new NBTTagCompound();
            build(s, out);
            return out;
        }
        if (EntityInteraction.class.isAssignableFrom(type)) {
            Stand s = stand(id, uuid, Kind.INTERACTION, pos, yaw, pitch);
            size(s, data);
            build(s, out);
            return out;
        }
        if (EntityBoat.class.isAssignableFrom(type)) {
            stand(id, uuid, Kind.BOAT, pos, yaw, pitch);
            out.add(object(id, uuid, BOAT, pos, pitch, yaw, 0, speed));
            out.add(data(id, boat(data)));
            return out;
        }
        if (EntityFallingSpeleothem.class.isAssignableFrom(type)) {
            stand(id, uuid, Kind.FALLING, pos, yaw, pitch).last = 5;
            out.add(object(id, uuid, FALLING_BLOCK, pos, pitch, yaw, extra.readableBytes() >= 4 ? this.view.stateId(extra.readInt()) : 1, speed));
            out.add(data(id, data.upTo(5)));
            return out;
        }
        return other(stand(id, uuid, Kind.SAME, pos, yaw, pitch), type, pos, head, data, thrower, speed, out);
    }

    private Stand stand(int id, UUID uuid, Kind kind, double[] pos, byte yaw, byte pitch) {
        Stand s = new Stand(id, uuid, kind);
        s.x = pos[0];
        s.y = pos[1];
        s.z = pos[2];
        s.yaw = yaw;
        s.pitch = pitch;
        this.stands.put(id, s);
        return s;
    }

    /** A mod's entity: the vanilla one it extends, else one that moves like it. */
    private List<ByteBuf> other(Stand s, Class<? extends Entity> type, double[] pos, byte head, Metadata data, int thrower, short[] speed,
            List<ByteBuf> out) {
        if (EntityLiving.class.isAssignableFrom(type)) {
            Class<? extends Entity> near = nearestMob(type);
            s.last = common(type, near);
            PacketBuffer b = begin(new SPacketSpawnMob());
            b.writeVarInt(s.id);
            b.writeUniqueId(s.uuid);
            b.writeVarInt(EntityList.getID(near));
            for (double d : pos) {
                b.writeDouble(d);
            }
            b.writeByte(s.yaw);
            b.writeByte(s.pitch);
            b.writeByte(head);
            for (int i = 0; i < 3; i++) {
                b.writeShort(speed[i]);
            }
            data.upTo(s.last).write(b);
            out.add(b);
            return out;
        }
        int object;
        int value = 0;
        Class<?> near;
        if (EntityArrow.class.isAssignableFrom(type)) {
            object = 60;
            near = EntityArrow.class;
            value = thrower + 1;
        } else if (EntityThrowable.class.isAssignableFrom(type)) {
            object = 61;
            near = EntityThrowable.class;
        } else if (EntityItem.class.isAssignableFrom(type)) {
            object = 2;
            near = EntityItem.class;
            value = 1;
        } else if (EntityMinecart.class.isAssignableFrom(type)) {
            object = 10;
            near = EntityMinecart.class;
        } else if (EntityFireball.class.isAssignableFrom(type)) {
            object = 64;
            near = Entity.class;
            value = thrower;
        } else if (EntityFallingBlock.class.isAssignableFrom(type)) {
            object = FALLING_BLOCK;
            near = EntityFallingBlock.class;
            value = Block.getStateId(Blocks.STONE.getDefaultState());
        } else {
            // Nothing like it: the client never hears of it, and leaves out every later packet about it.
            this.stands.remove(s.id);
            return out;
        }
        s.last = Metadata.last(near);
        out.add(object(s.id, s.uuid, object, pos, s.pitch, s.yaw, value, speed));
        out.add(data(s.id, data.upTo(s.last)));
        return out;
    }

    private Class<? extends Entity> nearestMob(Class<? extends Entity> type) {
        for (Class<?> c = type; c != null && EntityLiving.class.isAssignableFrom(c); c = c.getSuperclass()) {
            @SuppressWarnings("unchecked")
            Class<? extends Entity> k = (Class<? extends Entity>) c;
            int id = EntityList.getID(k);
            if (id > 0 && c.getName().startsWith("net.minecraft.") && this.view.entity(id)) {
                return k;
            }
        }
        return type.getSimpleName().contains("Goat") ? EntitySheep.class : IMob.class.isAssignableFrom(type) ? EntityZombie.class
                : EntityWaterMob.class.isAssignableFrom(type) ? EntitySquid.class : EntityFlying.class.isAssignableFrom(type) ? EntityBat.class
                : EntityPig.class;
    }

    /** @return the last data index two mobs share */
    private static int common(Class<?> type, Class<?> near) {
        return near.isAssignableFrom(type) ? Metadata.last(near)
                : EntityAgeable.class.isAssignableFrom(type) && EntityAgeable.class.isAssignableFrom(near) ? Metadata.last(EntityAgeable.class)
                : Metadata.last(EntityLiving.class);
    }

    /**
     * A mob whose own spawn packet names a type the client lacks (a mod that registers it as vanilla does).
     *
     * @param data cut to what the nearest mob has
     * @return the type to send
     */
    int mobType(int type, int id, UUID uuid, double[] pos, byte yaw, byte pitch, Metadata data) {
        if (this.view.entity(type)) {
            return type;
        }
        EntityEntry entry = GameData.getEntityRegistry().getValue(type);
        Class<? extends Entity> c = entry == null ? null : entry.getEntityClass();
        Class<? extends Entity> near = c == null ? EntityPig.class : nearestMob(c);
        Stand s = stand(id, uuid, Kind.SAME, pos, yaw, pitch);
        s.last = c == null ? Metadata.last(EntityLiving.class) : common(c, near);
        data.upTo(s.last);
        return EntityList.getID(near);
    }

    // ---- updates

    /** @return the packets for an entity's changed data */
    List<ByteBuf> changed(int id, Metadata data) throws IOException {
        Stand s = this.stands.get(id);
        List<ByteBuf> out = new ArrayList<ByteBuf>();
        switch (s.kind) {
            case BLOCK:
            case ITEM:
            case TEXT: {
                Metadata.Entry draw = data.entries.get(EntityDisplay.DRAW.getId());
                if (draw != null && draw.value instanceof NBTTagCompound && !draw.value.equals(s.drawn)) {
                    remove(s, out);
                    s.drawn = (NBTTagCompound) draw.value;
                    build(s, out);
                }
                return out;
            }
            case INTERACTION: {
                float w = s.width;
                float h = s.height;
                size(s, data);
                if (w != s.width || h != s.height) {
                    remove(s, out);
                    build(s, out);
                }
                return out;
            }
            case BOAT:
                data = boat(data);
                break;
            default:
                data.upTo(s.last);
        }
        if (!data.entries.isEmpty()) {
            out.add(data(id, data));
        }
        return out;
    }

    /** An entity is somewhere else. @return the packets, or null when the server's own packet is right */
    List<ByteBuf> moved(int id, double x, double y, double z, boolean relative, boolean turned, byte yaw, byte pitch, boolean ground) {
        Stand s = this.stands.get(id);
        if (s == null) {
            return null;
        }
        s.x = relative ? s.x + x : x;
        s.y = relative ? s.y + y : y;
        s.z = relative ? s.z + z : z;
        if (turned) {
            s.yaw = yaw;
            s.pitch = pitch;
        }
        if (s.kind == Kind.SAME || s.kind == Kind.BOAT || s.kind == Kind.FALLING) {
            return null;
        }
        List<ByteBuf> out = new ArrayList<ByteBuf>();
        for (Part p : s.parts) {
            PacketBuffer b = begin(new SPacketEntityTeleport());
            b.writeVarInt(p.id);
            b.writeDouble(s.x + p.dx);
            b.writeDouble(s.y + p.dy);
            b.writeDouble(s.z + p.dz);
            b.writeByte(s.yaw + angle(p.yaw));
            b.writeByte(0);
            b.writeBoolean(ground);
            out.add(b);
        }
        return out;
    }

    /** The server takes entities away: the parts of each go with it. @return every id to remove */
    int[] destroyed(int[] ids) {
        List<Integer> all = new ArrayList<Integer>();
        for (int id : ids) {
            all.add(id);
            Stand s = this.stands.remove(id);
            if (s != null) {
                for (Part p : s.parts) {
                    this.real.remove(p.id);
                    if (p.id != id) {
                        all.add(p.id);
                    }
                }
            }
        }
        int[] out = new int[all.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = all.get(i);
        }
        return out;
    }

    private void remove(Stand s, List<ByteBuf> out) {
        if (s.parts.isEmpty()) {
            return;
        }
        PacketBuffer b = begin(new SPacketDestroyEntities());
        b.writeVarInt(s.parts.size());
        for (Part p : s.parts) {
            this.real.remove(p.id);
            b.writeVarInt(p.id);
        }
        s.parts.clear();
        out.add(b);
    }

    // ---- displays and interactions

    private Part part(Stand s, double dx, double dy, double dz) {
        Part p = new Part();
        p.id = s.parts.isEmpty() ? s.id : this.nextPart--;
        p.dx = dx;
        p.dy = dy;
        p.dz = dz;
        s.parts.add(p);
        if (p.id != s.id) {
            this.real.put(p.id, s.id);
        }
        return p;
    }

    private void build(Stand s, List<ByteBuf> out) {
        if (s.kind == Kind.INTERACTION) {
            interaction(s, out);
            return;
        }
        float[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        NBTTagList l = s.drawn.getTagList("m", 5);
        if (l.tagCount() == 16) {
            for (int i = 0; i < 16; i++) {
                m[i] = l.getFloatAt(i);
            }
        }
        // The display's own turn also turns its matrix.
        double turn = s.yaw * Math.PI / 128.0D;
        double cos = Math.cos(turn);
        double sin = Math.sin(turn);
        float scale = Math.max(length(m, 0), Math.max(length(m, 4), length(m, 8)));
        if (s.kind == Kind.TEXT) {
            text(s, m, cos, sin, scale, out);
            return;
        }
        if (scale < 0.01F) {
            return;
        }
        // A block's corner is at its entity, an item's middle.
        double half = s.kind == Kind.BLOCK ? 0.5D : 0.0D;
        double cx = (m[0] + m[4] + m[8]) * half + m[12];
        double cy = (m[1] + m[5] + m[9]) * half + m[13];
        double cz = (m[2] + m[6] + m[10]) * half + m[14];
        double x = cx * cos - cz * sin;
        double z = cx * sin + cz * cos;
        ItemStack worn;
        if (s.kind == Kind.BLOCK) {
            int state = this.view.stateId(s.drawn.getInteger("state"));
            if (state == 0) {
                return;
            }
            if (scale >= 0.8F) {
                still(s, part(s, x, cy - 0.5D, z), state, out);
                return;
            }
            Block b = Block.getBlockById(state & 4095);
            worn = new ItemStack(b, 1, b.damageDropped(Block.getStateById(state)));
        } else {
            worn = new ItemStack(s.drawn.getCompoundTag("item"));
        }
        if (worn.isEmpty()) {
            return;
        }
        boolean small = scale < 0.55F;
        // A stand's head holds a thing this far above its feet.
        Part p = part(s, x, cy - (small ? 0.97D : 1.75D), z);
        p.yaw = (float) Math.toDegrees(Math.atan2(-m[8], m[10])) + (s.kind == Kind.ITEM ? 180.0F : 0.0F);
        out.add(object(p.id, s.uuid, ARMOR_STAND, at(s, p), (byte) 0, (byte) (s.yaw + angle(p.yaw)), 0, new short[3]));
        out.add(data(p.id, stand(MARKER | (small ? SMALL : 0))));
        PacketBuffer b = begin(new SPacketEntityEquipment());
        b.writeVarInt(p.id);
        b.writeEnumValue(EntityEquipmentSlot.HEAD);
        b.writeItemStack(worn);
        out.add(b);
    }

    private static int angle(float degrees) {
        return (int) (degrees * 256.0F / 360.0F);
    }

    private static float length(float[] m, int at) {
        return MathHelper.sqrt(m[at] * m[at] + m[at + 1] * m[at + 1] + m[at + 2] * m[at + 2]);
    }

    private static double[] at(Stand s, Part p) {
        return new double[] {s.x + p.dx, s.y + p.dy, s.z + p.dz};
    }

    /** An unseen armor stand: 0 unseen, 5 no gravity, 11 its own status. */
    private static Metadata stand(int status) {
        return new Metadata().put(0, Metadata.bits(32)).put(5, Metadata.yes()).put(11, Metadata.bits(status));
    }

    /** A falling block that stays where it is. */
    private void still(Stand s, Part p, int state, List<ByteBuf> out) {
        double[] pos = at(s, p);
        out.add(object(p.id, p.id == s.id ? s.uuid : UUID.randomUUID(), FALLING_BLOCK, pos, (byte) 0, (byte) 0, state, new short[3]));
        out.add(data(p.id, new Metadata().put(5, Metadata.yes())));
        this.touched.add(new BlockPos(pos[0], pos[1], pos[2]));
    }

    private void text(Stand s, float[] m, double cos, double sin, float scale, List<ByteBuf> out) {
        ITextComponent text = null;
        try {
            text = ITextComponent.Serializer.jsonToComponent(s.drawn.getString("text"));
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("A text display's text is not one: {}", s.drawn.getString("text"));
        }
        if (text == null) {
            return;
        }
        String[] lines = text.getFormattedText().split("\n");
        int n = Math.min(lines.length, MAX_PARTS);
        for (int i = 0; i < n; i++) {
            if (lines[i].trim().isEmpty()) {
                continue;
            }
            double up = m[13] + (n - 1 - i) * 0.25D * Math.max(0.8F, Math.min(scale, 4.0F)) - 0.3D;
            Part p = part(s, m[12] * cos - m[14] * sin, up, m[12] * sin + m[14] * cos);
            out.add(object(p.id, p.id == s.id ? s.uuid : UUID.randomUUID(), ARMOR_STAND, at(s, p), (byte) 0, s.yaw, 0, new short[3]));
            String line = lines[i].length() > 250 ? lines[i].substring(0, 250) : lines[i];
            // 2: its name; 3: always shown.
            out.add(data(p.id, stand(MARKER).put(2, Metadata.string(line)).put(3, Metadata.yes())));
        }
    }

    private static void size(Stand s, Metadata data) {
        int first = Metadata.last(Entity.class) + 1;
        Metadata.Entry w = data.entries.get(first);
        Metadata.Entry h = data.entries.get(first + 1);
        if (w != null && w.value instanceof Float) {
            s.width = (Float) w.value;
        }
        if (h != null && h.value instanceof Float) {
            s.height = (Float) h.value;
        }
    }

    /** Barriers as falling blocks, which no one sees and which push no one, side by side to about the size. */
    private void interaction(Stand s, List<ByteBuf> out) {
        if (s.width <= 0.0F || s.height <= 0.0F) {
            return;
        }
        int state = Block.getStateId(Blocks.BARRIER.getDefaultState());
        int across = Math.max(1, Math.min(3, Math.round(s.width)));
        int up = Math.max(1, Math.min(MAX_PARTS / (across * across), Math.round(s.height)));
        double stepX = across == 1 ? 0 : (s.width - 0.98D) / (across - 1);
        double stepY = up == 1 ? 0 : (s.height - 0.98D) / (up - 1);
        for (int y = 0; y < up; y++) {
            for (int x = 0; x < across; x++) {
                for (int z = 0; z < across; z++) {
                    // A box flatter than a block keeps its top where it is.
                    double dy = up == 1 ? Math.min(0, s.height - 0.98D) : y * stepY;
                    still(s, part(s, (x - (across - 1) / 2.0D) * stepX, dy, (z - (across - 1) / 2.0D) * stepX), state, out);
                }
            }
        }
    }

    /** A boat's own data with vanilla's nearest wood. */
    private static Metadata boat(Metadata data) {
        int last = Metadata.last(EntityBoat.class);
        Metadata.Entry wood = data.entries.get(last + 1);
        data.upTo(last);
        if (wood != null && wood.value instanceof String) {
            // 9: the boat's type.
            data.put(9, Metadata.varint(Metadata.VARINT, NearestItems.type(BoatWood.get((String) wood.value)).ordinal()));
        }
        return data;
    }

    // ---- packets

    /** @return a buffer that begins with the packet's number */
    static PacketBuffer begin(Packet<?> kind) {
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        try {
            b.writeVarInt(EnumConnectionState.PLAY.getPacketId(EnumPacketDirection.CLIENTBOUND, kind));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return b;
    }

    private static ByteBuf object(int id, UUID uuid, int type, double[] pos, byte pitch, byte yaw, int value, short[] speed) {
        PacketBuffer b = begin(new SPacketSpawnObject());
        b.writeVarInt(id);
        b.writeUniqueId(uuid);
        b.writeByte(type);
        for (double d : pos) {
            b.writeDouble(d);
        }
        b.writeByte(pitch);
        b.writeByte(yaw);
        b.writeInt(value);
        for (int i = 0; i < 3; i++) {
            b.writeShort(speed[i]);
        }
        return b;
    }

    static ByteBuf data(int id, Metadata data) {
        PacketBuffer b = begin(new SPacketEntityMetadata());
        b.writeVarInt(id);
        data.write(b);
        return b;
    }
}
