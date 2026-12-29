package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketBlockAction;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketCooldown;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.network.play.server.SPacketDestroyEntities;
import net.minecraft.network.play.server.SPacketEffect;
import net.minecraft.network.play.server.SPacketEntity;
import net.minecraft.network.play.server.SPacketEntityEffect;
import net.minecraft.network.play.server.SPacketEntityMetadata;
import net.minecraft.network.play.server.SPacketEntityProperties;
import net.minecraft.network.play.server.SPacketEntityTeleport;
import net.minecraft.network.play.server.SPacketJoinGame;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.network.play.server.SPacketParticles;
import net.minecraft.network.play.server.SPacketPlaceGhostRecipe;
import net.minecraft.network.play.server.SPacketRecipeBook;
import net.minecraft.network.play.server.SPacketRemoveEntityEffect;
import net.minecraft.network.play.server.SPacketRespawn;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.network.play.server.SPacketSpawnMob;
import net.minecraft.network.play.server.SPacketSpawnObject;
import net.minecraft.network.play.server.SPacketSpawnPainting;
import net.minecraft.network.play.server.SPacketSpawnPlayer;
import net.minecraft.network.play.server.SPacketWindowProperty;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.registries.GameData;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One connection's outgoing packets as its client can read them. Each packet that can name something the client lacks is
 * written as vanilla writes it and its numbers exchanged; every other packet is left to vanilla's own encoder. Stacks
 * and texts inside any packet are exchanged as they are written ({@link JoinHooks}).
 *
 * @since 1.9.0
 */
final class PacketView {

    /** Says the packet is right as it is. */
    private static final List<ByteBuf> SAME = new ArrayList<ByteBuf>();

    private static final int MINECART = 10;
    private static final int FALLING_BLOCK = 70;
    private static final Set<String> PAINTINGS = new HashSet<String>(Arrays.asList("Kebab", "Aztec", "Alban", "Aztec2", "Bomb", "Plant", "Wasteland", "Pool",
            "Courbet", "Sea", "Sunset", "Creebet", "Wanderer", "Graham", "Match", "Bust", "Stage", "Void", "SkullAndRoses", "Wither", "Fighters", "Pointer",
            "Pigscene", "BurningSkull", "Skeleton", "DonkeyKong"));

    /** What every living entity has. */
    private static final Set<String> ATTRIBUTES = new HashSet<String>(Arrays.asList("generic.maxHealth", "generic.knockbackResistance", "generic.movementSpeed",
            "generic.armor", "generic.armorToughness", "generic.followRange"));
    /** And what some have. */
    private static final Set<String> MORE_ATTRIBUTES = new HashSet<String>(Arrays.asList("generic.attackDamage", "generic.attackSpeed", "generic.flyingSpeed",
            "generic.luck", "horse.jumpStrength", "zombie.spawnReinforcements"));

    final ClientView view;
    final StandIns stands;
    /** Mobs shown as another kind of mob. */
    private final Set<Integer> disguised = new HashSet<Integer>();
    private final Set<Integer> minecarts = new HashSet<Integer>();
    /** The server's dimension and the one the client was told. */
    private int dimension;
    private int told;

    PacketView(ClientView view) {
        this.view = view;
        this.stands = new StandIns(view);
    }

    static boolean same(List<ByteBuf> out) {
        return out == SAME;
    }

    /** @return the packets to send in its place (each with its number first), or {@link #same} */
    List<ByteBuf> rewrite(Packet<?> p) throws IOException {
        Class<?> c = p.getClass();
        if (p instanceof SPacketEntity) {
            return this.stands.isEmpty() ? SAME : move((SPacketEntity) p);
        }
        if (c == SPacketChunkData.class) {
            return chunk(p);
        }
        if (c == SPacketEntityMetadata.class) {
            return metadata(p);
        }
        if (c == SPacketBlockChange.class) {
            return blockChange(p);
        }
        if (c == SPacketMultiBlockChange.class) {
            return blockChanges(p);
        }
        if (c == SPacketSoundEffect.class) {
            return sound(p);
        }
        if (c == SPacketEffect.class) {
            return effect(p);
        }
        if (c == SPacketParticles.class) {
            return particles(p);
        }
        if (c == SPacketSpawnObject.class) {
            return object(p);
        }
        if (c == SPacketSpawnMob.class) {
            return mob(p);
        }
        if (c == SPacketSpawnPlayer.class) {
            return player(p);
        }
        if (c == SPacketSpawnPainting.class) {
            return painting(p);
        }
        if (c == SPacketEntityTeleport.class) {
            return teleport(p);
        }
        if (c == SPacketDestroyEntities.class) {
            return destroy(p);
        }
        if (c == SPacketEntityEffect.class) {
            PacketBuffer in = in(p);
            in.readVarInt();
            return this.view.potion(in.readUnsignedByte()) ? SAME : none();
        }
        if (c == SPacketRemoveEntityEffect.class) {
            PacketBuffer in = in(p);
            in.readVarInt();
            return this.view.potion(in.readUnsignedByte()) ? SAME : none();
        }
        if (c == SPacketEntityProperties.class) {
            return this.view.kind == ClientView.Kind.VANILLA ? attributes(p) : SAME;
        }
        if (c == SPacketCooldown.class) {
            return cooldown(p);
        }
        if (c == SPacketBlockAction.class) {
            return blockAction(p);
        }
        if (c == SPacketWindowProperty.class) {
            return property(p);
        }
        if (c == SPacketRecipeBook.class) {
            return recipes(p);
        }
        if (c == SPacketPlaceGhostRecipe.class) {
            PacketBuffer in = in(p);
            in.readByte();
            return this.view.recipe(in.readVarInt()) ? SAME : none();
        }
        if (c == SPacketCustomPayload.class) {
            return payload(p);
        }
        if (c == SPacketJoinGame.class) {
            return joinGame(p);
        }
        if (c == SPacketRespawn.class) {
            return respawn(p);
        }
        return SAME;
    }

    private List<ByteBuf> blockChange(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        PacketBuffer out = StandIns.begin(p);
        out.writeLong(in.readLong());
        out.writeVarInt(this.view.state(in.readVarInt()));
        return one(out);
    }

    private List<ByteBuf> blockChanges(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        PacketBuffer out = StandIns.begin(p);
        out.writeLong(in.readLong());
        int n = in.readVarInt();
        out.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            out.writeShort(in.readShort());
            out.writeVarInt(this.view.state(in.readVarInt()));
        }
        return one(out);
    }

    private List<ByteBuf> sound(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int sound = this.view.sound(in.readVarInt());
        if (sound < 0) {
            return none();
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(sound);
        out.writeBytes(in);
        return one(out);
    }

    private List<ByteBuf> player(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        forget(id);
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(id);
        // Its UUID, position and turn.
        out.writeBytes(in, 16 + 24 + 2);
        Metadata.read(in).translate(this.view).write(out);
        return one(out);
    }

    private List<ByteBuf> teleport(Packet<?> p) throws IOException {
        if (this.stands.isEmpty()) {
            return SAME;
        }
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        List<ByteBuf> out = this.stands.moved(id, in.readDouble(), in.readDouble(), in.readDouble(), false, true, in.readByte(), in.readByte(),
                in.readBoolean());
        return out == null ? SAME : out;
    }

    private List<ByteBuf> cooldown(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int item = in.readVarInt();
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(this.view.item(item) ? item : this.view.nearestItem(Item.getItemById(item), 0)[0]);
        out.writeVarInt(in.readVarInt());
        return one(out);
    }

    private List<ByteBuf> blockAction(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        PacketBuffer out = StandIns.begin(p);
        out.writeBytes(in, 10);
        out.writeVarInt(this.view.state((in.readVarInt() & 4095) << 4) >> 4);
        return one(out);
    }

    private List<ByteBuf> joinGame(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        PacketBuffer out = StandIns.begin(p);
        out.writeBytes(in, 5);
        this.dimension = in.readInt();
        this.told = this.view.dimension(this.dimension);
        out.writeInt(this.told);
        out.writeBytes(in);
        return one(out);
    }

    private static PacketBuffer in(Packet<?> p) throws IOException {
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        p.writePacketData(b);
        return b;
    }

    private static List<ByteBuf> one(ByteBuf b) {
        return Collections.singletonList(b);
    }

    private static List<ByteBuf> none() {
        return Collections.emptyList();
    }

    private void forget(int id) {
        if (!this.stands.isEmpty()) {
            this.stands.destroyed(new int[] {id});
        }
        this.minecarts.remove(id);
        this.disguised.remove(id);
    }

    // ---- blocks

    private List<ByteBuf> chunk(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        PacketBuffer out = StandIns.begin(p);
        out.writeInt(in.readInt());
        out.writeInt(in.readInt());
        boolean full = in.readBoolean();
        out.writeBoolean(full);
        int sections = in.readVarInt();
        out.writeVarInt(sections);
        byte[] bytes = new byte[in.readVarInt()];
        in.readBytes(bytes);
        PacketBuffer to = ChunkSections.rewrite(this.view, bytes, sections, full, new PacketBuffer(Unpooled.buffer(bytes.length + 64)));
        if (to == null) {
            return SAME;
        }
        out.writeVarInt(to.readableBytes());
        out.writeBytes(to);
        out.writeBytes(in);
        return one(out);
    }

    private List<ByteBuf> effect(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int type = in.readInt();
        long pos = in.readLong();
        int data = in.readInt();
        if (type == 2001) {
            data = this.view.stateId(data);
        } else if (type == 1010 && data != 0 && !this.view.item(data)) {
            data = this.view.nearestItem(Item.getItemById(data), 0)[0];
        } else {
            return SAME;
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeInt(type);
        out.writeLong(pos);
        out.writeInt(data);
        out.writeBoolean(in.readBoolean());
        return one(out);
    }

    private List<ByteBuf> particles(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readInt();
        if (!this.view.particle(id)) {
            return none();
        }
        boolean item = id == EnumParticleTypes.ITEM_CRACK.getParticleID();
        if (!item && id != EnumParticleTypes.BLOCK_CRACK.getParticleID() && id != EnumParticleTypes.BLOCK_DUST.getParticleID()
                && id != EnumParticleTypes.FALLING_DUST.getParticleID()) {
            return SAME;
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeInt(id);
        out.writeBytes(in, 1 + 7 * 4 + 4);
        int first = in.readVarInt();
        if (item) {
            int damage = in.isReadable() ? in.readVarInt() : 0;
            if (!this.view.item(first)) {
                int[] near = this.view.nearestItem(Item.getItemById(first), damage);
                first = near[0];
                damage = near[1];
            }
            out.writeVarInt(first);
            out.writeVarInt(damage);
        } else {
            out.writeVarInt(this.view.stateId(first));
            out.writeBytes(in);
        }
        return one(out);
    }

    // ---- entities

    private List<ByteBuf> move(SPacketEntity p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        if (!this.stands.has(id)) {
            return SAME;
        }
        boolean moves = !(p instanceof SPacketEntity.S16PacketEntityLook) && p.getClass() != SPacketEntity.class;
        boolean turns = p instanceof SPacketEntity.S16PacketEntityLook || p instanceof SPacketEntity.S17PacketEntityLookMove;
        if (!moves && !turns) {
            return SAME;
        }
        double x = moves ? in.readShort() / 4096.0D : 0;
        double y = moves ? in.readShort() / 4096.0D : 0;
        double z = moves ? in.readShort() / 4096.0D : 0;
        byte yaw = turns ? in.readByte() : 0;
        byte pitch = turns ? in.readByte() : 0;
        List<ByteBuf> out = this.stands.moved(id, x, y, z, true, turns, yaw, pitch, in.readBoolean());
        return out == null ? SAME : out;
    }

    private List<ByteBuf> metadata(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        Metadata data = Metadata.read(in);
        if (this.stands.has(id)) {
            return this.stands.changed(id, data.translate(this.view));
        }
        data = data.translate(this.view);
        if (this.minecarts.contains(id)) {
            displayed(data);
        }
        return one(StandIns.data(id, data));
    }

    /** 9: the block a minecart shows, as a plain number. */
    private void displayed(Metadata data) {
        Metadata.Entry e = data.entries.get(9);
        if (e != null && e.value instanceof Integer) {
            data.put(9, Metadata.varint(e.type, this.view.stateId((Integer) e.value)));
        }
    }

    private List<ByteBuf> object(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        forget(id);
        long most = in.readLong();
        long least = in.readLong();
        int type = in.readByte();
        if (type == MINECART) {
            this.minecarts.add(id);
        }
        if (type != FALLING_BLOCK) {
            return SAME;
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(id);
        out.writeLong(most);
        out.writeLong(least);
        out.writeByte(type);
        out.writeBytes(in, 24 + 2);
        out.writeInt(this.view.stateId(in.readInt()));
        out.writeBytes(in);
        return one(out);
    }

    private List<ByteBuf> mob(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        forget(id);
        UUID uuid = in.readUniqueId();
        int type = in.readVarInt();
        double[] pos = {in.readDouble(), in.readDouble(), in.readDouble()};
        byte yaw = in.readByte();
        byte pitch = in.readByte();
        byte[] rest = new byte[1 + 6];
        in.readBytes(rest);
        Metadata data = Metadata.read(in).translate(this.view);
        int shown = this.stands.mobType(type, id, uuid, pos, yaw, pitch, data);
        if (shown != type) {
            this.disguised.add(id);
        }
        type = shown;
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(id);
        out.writeUniqueId(uuid);
        out.writeVarInt(type);
        for (double d : pos) {
            out.writeDouble(d);
        }
        out.writeByte(yaw);
        out.writeByte(pitch);
        out.writeBytes(rest);
        data.write(out);
        return one(out);
    }

    /** A vanilla client throws at the first attribute its entity lacks and leaves out the ones after it (MC-150405), such as Forge's reach. */
    private List<ByteBuf> attributes(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        int count = in.readInt();
        boolean disguised = this.disguised.contains(id);
        PacketBuffer kept = new PacketBuffer(Unpooled.buffer());
        int n = 0;
        for (int i = 0; i < count; i++) {
            String name = in.readString(64);
            int start = in.readerIndex();
            in.skipBytes(8);
            in.skipBytes(in.readVarInt() * (16 + 8 + 1));
            if (ATTRIBUTES.contains(name) || !disguised && MORE_ATTRIBUTES.contains(name)) {
                kept.writeString(name);
                kept.writeBytes(in, start, in.readerIndex() - start);
                n++;
            }
        }
        if (n == count) {
            return SAME;
        }
        if (n == 0) {
            return none();
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(id);
        out.writeInt(n);
        out.writeBytes(kept);
        return one(out);
    }

    private List<ByteBuf> painting(Packet<?> p) throws IOException {
        if (this.view.kind == ClientView.Kind.OLD_CORE) {
            return SAME;
        }
        PacketBuffer in = in(p);
        int id = in.readVarInt();
        UUID uuid = in.readUniqueId();
        String title = in.readString(32767);
        if (PAINTINGS.contains(title)) {
            return SAME;
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(id);
        out.writeUniqueId(uuid);
        out.writeString(nearestPainting(title));
        out.writeBytes(in);
        return one(out);
    }

    /** @return the vanilla painting of the same size, else the largest that fits in its place */
    static String nearestPainting(String title) {
        EntityPainting.EnumArt art = null;
        for (EntityPainting.EnumArt a : EntityPainting.EnumArt.values()) {
            if (a.title.equals(title)) {
                art = a;
            }
        }
        EntityPainting.EnumArt best = EntityPainting.EnumArt.KEBAB;
        for (EntityPainting.EnumArt a : EntityPainting.EnumArt.values()) {
            // Odd and even widths hang half a block apart.
            if (art != null && PAINTINGS.contains(a.title) && a.sizeX <= art.sizeX && a.sizeY <= art.sizeY && a.sizeX * a.sizeY > best.sizeX * best.sizeY) {
                best = a;
            }
        }
        return best.title;
    }

    private List<ByteBuf> destroy(Packet<?> p) throws IOException {
        if (this.stands.isEmpty() && this.minecarts.isEmpty() && this.disguised.isEmpty()) {
            return SAME;
        }
        PacketBuffer in = in(p);
        int[] ids = new int[in.readVarInt()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = in.readVarInt();
            this.minecarts.remove(ids[i]);
            this.disguised.remove(ids[i]);
        }
        ids = this.stands.destroyed(ids);
        PacketBuffer out = StandIns.begin(p);
        out.writeVarInt(ids.length);
        for (int id : ids) {
            out.writeVarInt(id);
        }
        return one(out);
    }

    // ---- screens

    /** An enchanting table's hint (properties 4 to 6): no hint for an enchantment without a name there. */
    private List<ByteBuf> property(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        int window = in.readUnsignedByte();
        int property = in.readShort();
        int value = in.readShort();
        if (property < 4 || property > 6 || value < 0 || !this.enchanting || this.view.enchantment(value)) {
            return SAME;
        }
        PacketBuffer out = StandIns.begin(p);
        out.writeByte(window);
        out.writeShort(property);
        out.writeShort(-1);
        return one(out);
    }

    /** Set while the player's open screen is an enchanting table. */
    volatile boolean enchanting;

    private List<ByteBuf> recipes(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        PacketBuffer out = StandIns.begin(p);
        int state = in.readVarInt();
        out.writeVarInt(state);
        out.writeBytes(in, 2);
        int kept = list(in, out);
        // 0: the whole book, with a second list.
        if (state == 0) {
            list(in, out);
        } else if (kept == 0) {
            return none();
        }
        return one(out);
    }

    private int list(PacketBuffer in, PacketBuffer out) {
        int n = in.readVarInt();
        List<Integer> kept = new ArrayList<Integer>();
        for (int i = 0; i < n; i++) {
            int id = in.readVarInt();
            if (this.view.recipe(id)) {
                kept.add(id);
            }
        }
        out.writeVarInt(kept.size());
        for (int id : kept) {
            out.writeVarInt(id);
        }
        return kept.size();
    }

    // ---- the world

    private List<ByteBuf> respawn(Packet<?> p) throws IOException {
        this.stands.clear();
        this.minecarts.clear();
        PacketBuffer in = in(p);
        int dim = in.readInt();
        int tell = this.view.dimension(dim);
        byte[] rest = new byte[in.readableBytes()];
        in.readBytes(rest);
        List<ByteBuf> out = new ArrayList<ByteBuf>();
        if (tell == this.told && dim != this.dimension) {
            // The client only leaves its old world behind when the number changes.
            out.add(respawn(p, tell == 0 ? -1 : 0, rest));
        }
        this.dimension = dim;
        this.told = tell;
        out.add(respawn(p, tell, rest));
        return out;
    }

    private static ByteBuf respawn(Packet<?> p, int dim, byte[] rest) {
        PacketBuffer b = StandIns.begin(p);
        b.writeInt(dim);
        b.writeBytes(rest);
        return b;
    }

    // ---- channels

    private List<ByteBuf> payload(Packet<?> p) throws IOException {
        PacketBuffer in = in(p);
        String channel = in.readString(64);
        if ("MC|TrList".equals(channel)) {
            return trades(p, channel, in);
        }
        if ("FML".equals(channel) && in.isReadable() && in.getByte(in.readerIndex()) == 2) {
            List<ByteBuf> out = entity(in);
            return out == null ? SAME : out;
        }
        if (this.view.kind != ClientView.Kind.OLD_CORE && channel.startsWith(BackportCore.MOD_ID)) {
            return none();
        }
        return SAME;
    }

    /** A villager's trades: their stacks were written for any client, and are written again for this one. */
    private List<ByteBuf> trades(Packet<?> p, String channel, PacketBuffer in) throws IOException {
        PacketBuffer out = StandIns.begin(p);
        out.writeString(channel);
        out.writeInt(in.readInt());
        int n = in.readUnsignedByte();
        out.writeByte(n);
        for (int i = 0; i < n; i++) {
            stack(in, out);
            stack(in, out);
            boolean second = in.readBoolean();
            out.writeBoolean(second);
            if (second) {
                stack(in, out);
            }
            out.writeBytes(in, 1 + 4 + 4);
        }
        out.writeBytes(in);
        return one(out);
    }

    private static void stack(PacketBuffer in, PacketBuffer out) throws IOException {
        ItemStack s = in.readItemStack();
        out.writeItemStack(s);
    }

    /** Forge's spawn message of an entity the client lacks. @return null when the client has it */
    @Nullable
    private List<ByteBuf> entity(PacketBuffer in) throws IOException {
        in.readByte();
        int id = in.readInt();
        String mod = ByteBufUtils.readUTF8String(in);
        int type = in.readInt();
        ModContainer container = Loader.instance().getIndexedModList().get(mod);
        EntityRegistry.EntityRegistration er = container == null ? null : EntityRegistry.instance().lookupModSpawn(container, type);
        if (er == null) {
            return none();
        }
        if (!this.view.hidden(GameData.ENTITIES, er.getRegistryName(), -1)) {
            forget(id);
            return null;
        }
        forget(id);
        UUID uuid = new UUID(in.readLong(), in.readLong());
        double[] pos = {in.readDouble(), in.readDouble(), in.readDouble()};
        byte yaw = in.readByte();
        byte pitch = in.readByte();
        byte head = in.readByte();
        Metadata data = Metadata.read(in);
        int thrower = in.readableBytes() >= 4 ? in.readInt() : 0;
        short[] speed = new short[3];
        if (thrower != 0 && in.readableBytes() >= 12) {
            for (int i = 0; i < 3; i++) {
                speed[i] = (short) in.readInt();
            }
        }
        Class<? extends Entity> c = er.getEntityClass();
        // A display's own data is Core's; every other entity's goes to a vanilla one.
        return this.stands.spawn(c, id, uuid, pos, yaw, pitch, head, data.translate(this.view), thrower, speed, in);
    }
}
