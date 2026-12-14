package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.mcfunction.cmd.WorldCommands;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernExport;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.supply.tile.ModernTileData;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.common.DimensionManager;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Entity fields today's game saves under another name or in another form than 1.12.2 (and the backports, whose mobs use
 * the names of the update they came in): fuses, owners, leashes, carried blocks, homes. By the field's name alone, since
 * no two mobs use one name for different things. Both ways; the view keeps the old names beside today's.
 *
 * @since 1.9.0
 */
final class EntityFields {

    /** Plain numbers: today's name, then every name here. */
    private static final String[][] NUMBERS = {{"fall_distance", "FallDistance"}, {"fuse", "Fuse", "TNTFuse"},
            {"life_ticks", "LifeTicks"}, {"has_egg", "HasEgg"}};
    /** {@code [I; x, y, z]} and the three numbers it is here. */
    private static final String[][] XYZ = {{"bound_pos", "BoundX", "BoundY", "BoundZ"}, {"anchor_pos", "AX", "AY", "AZ"},
            {"home_pos", "HomePosX", "HomePosY", "HomePosZ"}, {"block_pos", "TileX", "TileY", "TileZ"}};
    /** {@code [I; x, y, z]} and the {@code {X, Y, Z}} it is here. */
    private static final String[][] POSITIONS = {{"beam_target", "BeamTarget"}, {"hive_pos", "HivePos"},
            {"flower_pos", "FlowerPos"}, {"patrol_target", "PatrolTarget"}, {"wander_target", "WanderTarget"}};
    /** {@code [I; a, b, c, d]} and the {@code <name>Most}/{@code <name>Least} it is here. */
    private static final String[][] UUIDS = {{"Owner", "OwnerUUID"}, {"Owner", "Owner"}, {"LoveCause", "LoveCause"},
            {"ConversionPlayer", "ConversionPlayer"}, {"angry_at", "AngryAt"}};
    /** Today's {@code {Name, Properties}} and the block and its data here. */
    private static final String[][] STATES = {{"BlockState", "Block", "Data"}, {"DisplayState", "DisplayTile", "DisplayData"},
            {"carriedBlockState", "carried", "carriedData"}, {"inBlockState", "inTile", "inData"}};
    /** Today's field and where a backport keeps it in the Forge data. */
    private static final String[][] FORGE = {{"AgeLocked", "AgeLocked"}, {"sound_variant", "gamedropsbackport:SoundVariant"},
            {"ShotAtAngle", "BuzzyBeesShotAtAngle"}, {"Count", "cavesandcliffsbackport:Count"},
            {"Trusting", "villagerbackport:Trusting"}};
    /** Village &amp; Pillage Backport's compound of a raider, and its fields. */
    private static final String RAIDER = "villagerbackport";
    private static final String[][] RAID = {{"RaidId", "RaidId"}, {"Wave", "RaidWave"}};
    private static final String[] CATS = {"tabby", "black", "red", "siamese", "british_shorthair", "calico", "persian",
            "ragdoll", "white", "jellie", "all_black"};
    private static final String BROWN = "villagerbackport:BrownMooshroom";
    private static final String STEW = "villagerbackport:StewEffect";
    private static final String STEW_TIME = "villagerbackport:StewEffectDuration";
    private static final String FREEZE = "BCFreeze";
    private static final String[] OPERATIONS = {"add_value", "add_multiplied_base", "add_multiplied_total"};

    private EntityFields() {
    }

    // ---- today's to 1.12.2's

    static void toLegacy(NBTTagCompound modern, NBTTagCompound out) {
        NBTTagCompound forge = out.getCompoundTag("ForgeData");
        for (String[] n : NUMBERS) {
            if (modern.hasKey(n[0], 99)) {
                for (int i = 1; i < n.length; i++) {
                    out.setTag(n[i], modern.getTag(n[0]).copy());
                }
            }
        }
        for (String[] n : XYZ) {
            int[] p = modern.getIntArray(n[0]);
            if (p.length == 3) {
                for (int i = 0; i < 3; i++) {
                    out.setInteger(n[i + 1], p[i]);
                }
            }
        }
        for (String[] n : POSITIONS) {
            int[] p = modern.getIntArray(n[0]);
            if (p.length == 3) {
                out.setTag(n[1], position(p));
            }
        }
        for (String[] n : UUIDS) {
            UUID id = uuid(modern.getIntArray(n[0]));
            if (id != null) {
                out.setUniqueId(n[1], id);
            }
        }
        UUID owner = uuid(modern.getIntArray("Owner"));
        if (owner != null) {
            out.setString("OwnerUUID", owner.toString()); // pets and horses keep it as text
        }
        for (String[] n : STATES) {
            if (modern.hasKey(n[0], 10)) {
                state(modern.getCompoundTag(n[0]), n, out);
            }
        }
        if (modern.hasKey("DisplayState", 10)) {
            out.setBoolean("CustomDisplayTile", true);
        }
        for (String[] n : FORGE) {
            if (modern.hasKey(n[0])) {
                forge.setTag(n[1], modern.getTag(n[0]).copy());
            }
        }
        if (modern.hasKey("RaidId", 99) || modern.hasKey("Wave", 99)) {
            NBTTagCompound raider = forge.getCompoundTag(RAIDER);
            for (String[] n : RAID) {
                if (modern.hasKey(n[0], 99)) {
                    raider.setInteger(n[1], modern.getInteger(n[0]));
                }
            }
            forge.setTag(RAIDER, raider);
        }
        if (modern.getInteger("TicksFrozen") > 0) {
            NBTTagCompound freeze = forge.getCompoundTag(FREEZE);
            freeze.setInteger("Ticks", modern.getInteger("TicksFrozen"));
            forge.setTag(FREEZE, freeze);
        }
        leash(modern, out);
        for (String key : new String[] {"LootTable", "DeathLootTable"}) {
            if (modern.hasKey(key, 8)) {
                out.setString(key, ModernPalette.lootTable(modern.getString(key)));
            }
        }
        if (modern.hasKey("variant", 8)) {
            String v = com.exiledradio.backportcore.util.ResourceIds.of(modern.getString("variant")).toString();
            for (int i = 0; i < CATS.length; i++) {
                if (("minecraft:" + CATS[i]).equals(v)) {
                    out.setInteger("CatType", i);
                }
            }
        }
        if (modern.hasKey("Type", 8) && ("brown".equals(modern.getString("Type")) || "red".equals(modern.getString("Type")))) {
            forge.setBoolean(BROWN, "brown".equals(modern.getString("Type")));
        }
        stew(modern, forge);
        if (modern.hasKey("Trusted", 9)) {
            NBTTagList trusted = new NBTTagList();
            NBTTagList in = modern.getTagList("Trusted", 11);
            for (int i = 0; i < in.tagCount(); i++) {
                UUID id = uuid(in.getIntArrayAt(i));
                if (id != null) {
                    trusted.appendTag(net.minecraft.nbt.NBTUtil.createUUIDTag(id));
                }
            }
            out.setTag("TrustedUUIDs", trusted);
        }
        if (modern.hasKey("anger_end_time", 99)) {
            out.setInteger("AngerTime", (int) Math.max(0, Math.min(Integer.MAX_VALUE, modern.getLong("anger_end_time") - time())));
        }
        if (modern.hasKey("equipment", 10)) {
            NBTTagCompound worn = modern.getCompoundTag("equipment");
            if (worn.hasKey("body", 10)) {
                NBTTagCompound body = item(worn.getCompoundTag("body"));
                for (String key : new String[] {"ArmorItem", "DecorItem", "body_armor_item"}) {
                    out.setTag(key, body.copy());
                }
            }
            if (worn.hasKey("saddle", 10)) {
                NBTTagCompound saddle = item(worn.getCompoundTag("saddle"));
                out.setTag("SaddleItem", saddle.copy());
                out.setTag("saddle", saddle);
                out.setBoolean("Saddle", !saddle.isEmpty());
            }
        }
        potion(modern, out);
        if (modern.hasKey("LastOutput")) {
            out.setString("LastOutput", Texts.toJson(Texts.ofNbt(modern.getTag("LastOutput"))));
        }
        if (modern.hasKey("SpawnData", 10) || modern.hasKey("SpawnPotentials", 9)) {
            for (String key : new String[] {"SpawnData", "SpawnPotentials"}) {
                if (modern.hasKey(key)) {
                    out.setTag(key, modern.getTag(key).copy());
                }
            }
            ModernTileData.spawner(out);
        }
        if (!forge.isEmpty()) {
            out.setTag("ForgeData", forge);
        }
    }

    private static NBTTagCompound item(NBTTagCompound modern) {
        return modern.isEmpty() ? new NBTTagCompound() : EntityNbt.itemToLegacy(modern);
    }

    private static NBTTagCompound position(int[] p) {
        NBTTagCompound pos = new NBTTagCompound();
        pos.setInteger("X", p[0]);
        pos.setInteger("Y", p[1]);
        pos.setInteger("Z", p[2]);
        return pos;
    }

    @Nullable
    private static UUID uuid(int[] a) {
        return a.length != 4 ? null : new UUID((long) a[0] << 32 | a[1] & 0xFFFFFFFFL, (long) a[2] << 32 | a[3] & 0xFFFFFFFFL);
    }

    private static long time() {
        net.minecraft.world.WorldServer world = DimensionManager.getWorld(0);
        return world == null ? 0L : world.getTotalWorldTime();
    }

    private static void state(NBTTagCompound modern, String[] names, NBTTagCompound out) {
        Map<String, String> props = new LinkedHashMap<String, String>();
        String at = modern.hasKey("Properties") ? "Properties" : "properties";
        for (String k : modern.getCompoundTag(at).getKeySet()) {
            props.put(k, modern.getCompoundTag(at).getString(k));
        }
        IBlockState s = ModernPalette.resolve(modern.getString(modern.hasKey("Name") ? "Name" : "id"), props, Integer.MAX_VALUE).state;
        if (s != null) {
            out.setString(names[1], String.valueOf(s.getBlock().getRegistryName()));
            int meta = s.getBlock().getMetaFromState(s);
            if ("carriedData".equals(names[2])) {
                out.setShort(names[2], (short) meta);
            } else if ("DisplayData".equals(names[2])) {
                out.setInteger(names[2], meta);
            } else {
                out.setByte(names[2], (byte) meta);
            }
        }
    }

    /** 1.20.5's {@code leash} (a knot's place, or the holder) and 1.13's {@code Leash}. */
    private static void leash(NBTTagCompound modern, NBTTagCompound out) {
        NBTTagCompound leash = null;
        int[] knot = modern.getIntArray("leash");
        UUID holder = uuid(modern.getIntArray(modern.hasKey("leash", 11) ? "leash" : "none"));
        if (holder == null && modern.hasKey("leash", 10)) {
            holder = uuid(modern.getCompoundTag("leash").getIntArray("UUID"));
        }
        if (holder == null && modern.hasKey("Leash", 10)) {
            holder = uuid(modern.getCompoundTag("Leash").getIntArray("UUID"));
        }
        if (holder != null) {
            leash = new NBTTagCompound();
            leash.setUniqueId("UUID", holder);
        } else if (knot.length == 3) {
            leash = position(knot);
        }
        if (leash != null) {
            out.setTag("Leash", leash);
        }
        if (leash != null || modern.hasKey("Leash", 10)) {
            out.setBoolean("Leashed", true);
        }
    }

    /** A brown mooshroom's flower: 1.20.2's list, of which the backport keeps one. */
    private static void stew(NBTTagCompound modern, NBTTagCompound forge) {
        NBTTagList effects = modern.getTagList("stew_effects", 10);
        if (effects.tagCount() > 0) {
            NBTTagCompound fx = effects.getCompoundTagAt(0);
            net.minecraft.potion.Potion p = net.minecraft.potion.Potion.REGISTRY.getObject(
                    com.exiledradio.backportcore.util.ResourceIds.of(fx.getString("id")));
            if (p != null) {
                forge.setInteger(STEW, net.minecraft.potion.Potion.getIdFromPotion(p));
                forge.setInteger(STEW_TIME, fx.hasKey("duration", 99) ? fx.getInteger("duration") : 160);
            }
        }
    }

    /** A cloud's potion and particle, and a tipped arrow's potion. */
    private static void potion(NBTTagCompound modern, NBTTagCompound out) {
        NBTTagCompound tag = null;
        if (modern.hasKey("potion_contents")) {
            NBTTagCompound components = new NBTTagCompound();
            components.setTag("minecraft:potion_contents", modern.getTag("potion_contents").copy());
            NBTTagCompound stack = new NBTTagCompound();
            stack.setString("id", "minecraft:potion");
            stack.setTag("components", components);
            tag = EntityNbt.stack(stack).getTagCompound();
        } else if (modern.hasKey("item", 10) && modern.getCompoundTag("item").getString("id").endsWith("tipped_arrow")) {
            tag = EntityNbt.stack(modern.getCompoundTag("item")).getTagCompound();
        }
        if (tag != null) {
            if (tag.hasKey("Potion")) {
                out.setString("Potion", tag.getString("Potion"));
            }
            if (tag.hasKey("CustomPotionColor")) {
                out.setInteger("Color", tag.getInteger("CustomPotionColor"));
            }
            if (tag.hasKey("CustomPotionEffects")) {
                out.setTag("Effects", tag.getTag("CustomPotionEffects").copy());
                out.setTag("CustomPotionEffects", tag.getTag("CustomPotionEffects").copy());
            }
        }
        if (modern.hasKey("custom_particle", 10)) {
            EnumParticleTypes type = WorldCommands.particleType(
                    com.exiledradio.backportcore.util.ResourceIds.of(modern.getCompoundTag("custom_particle").getString("type")).getPath());
            if (type != null) {
                out.setString("Particle", type.getParticleName());
            }
        }
    }

    /** Today's attribute modifiers as 1.12.2's, each with the UUID every other part of Core makes from the same id. */
    static NBTTagList modifiers(NBTTagList modern) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < modern.tagCount(); i++) {
            NBTTagCompound m = modern.getCompoundTagAt(i);
            NBTTagCompound l = new NBTTagCompound();
            String id = com.exiledradio.backportcore.util.ResourceIds.of(m.getString("id")).toString();
            l.setString("Name", id);
            l.setDouble("Amount", m.getDouble("amount"));
            int op = java.util.Arrays.asList(OPERATIONS).indexOf(m.getString("operation"));
            l.setInteger("Operation", Math.max(0, op));
            l.setUniqueId("UUID", UUID.nameUUIDFromBytes(id.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            out.appendTag(l);
        }
        return out;
    }

    // ---- 1.12.2's to today's

    static void toModern(NBTTagCompound raw, NBTTagCompound out) {
        NBTTagCompound forge = raw.getCompoundTag("ForgeData");
        for (String[] n : NUMBERS) {
            for (int i = 1; i < n.length; i++) {
                if (raw.hasKey(n[i], 99) && !out.hasKey(n[0])) {
                    out.setTag(n[0], raw.getTag(n[i]).copy());
                }
            }
        }
        for (String[] n : XYZ) {
            if (raw.hasKey(n[1], 99) && !out.hasKey(n[0])) {
                out.setTag(n[0], new NBTTagIntArray(new int[] {raw.getInteger(n[1]), raw.getInteger(n[2]), raw.getInteger(n[3])}));
            }
        }
        for (String[] n : POSITIONS) {
            if (raw.hasKey(n[1], 10) && !out.hasKey(n[0])) {
                out.setTag(n[0], position(raw.getCompoundTag(n[1])));
            }
        }
        for (String[] n : UUIDS) {
            if (raw.hasUniqueId(n[1]) && !out.hasKey(n[0], 11)) {
                out.setTag(n[0], Snbt.uuidTag(raw.getUniqueId(n[1])));
            }
        }
        if (raw.hasKey("OwnerUUID", 8) && !out.hasKey("Owner", 11)) {
            try {
                out.setTag("Owner", Snbt.uuidTag(UUID.fromString(raw.getString("OwnerUUID"))));
            } catch (IllegalArgumentException none) {
                // not owned
            }
        }
        for (String[] n : STATES) {
            if (raw.hasKey(n[1]) && !out.hasKey(n[0]) && (!"DisplayState".equals(n[0]) || raw.getBoolean("CustomDisplayTile"))) {
                Block b = raw.hasKey(n[1], 8) ? Block.getBlockFromName(raw.getString(n[1])) : Block.getBlockById(raw.getInteger(n[1]));
                if (b != null && (b != net.minecraft.init.Blocks.AIR || "BlockState".equals(n[0]))) {
                    out.setTag(n[0], state(b.getStateFromMeta(raw.getInteger(n[2]) & 15)));
                }
            }
        }
        for (String[] n : FORGE) {
            if (forge.hasKey(n[1])) {
                out.setTag(n[0], forge.getTag(n[1]).copy());
            }
        }
        if (forge.hasKey(RAIDER, 10)) {
            for (String[] n : RAID) {
                if (forge.getCompoundTag(RAIDER).hasKey(n[1], 99)) {
                    out.setTag(n[0], forge.getCompoundTag(RAIDER).getTag(n[1]).copy());
                }
            }
        }
        if (forge.hasKey(FREEZE, 10)) {
            out.setInteger("TicksFrozen", forge.getCompoundTag(FREEZE).getInteger("Ticks"));
        }
        if (raw.getBoolean("Leashed") && raw.hasKey("Leash", 10)) {
            NBTTagCompound leash = raw.getCompoundTag("Leash");
            if (leash.hasUniqueId("UUID")) {
                NBTTagCompound holder = new NBTTagCompound();
                holder.setTag("UUID", Snbt.uuidTag(leash.getUniqueId("UUID")));
                out.setTag("leash", holder);
            } else {
                out.setTag("leash", position(leash));
            }
        }
        for (String key : new String[] {"LootTable", "DeathLootTable"}) {
            if (raw.hasKey(key, 8)) {
                out.setString(key, ModernPalette.modernLootTable(raw.getString(key)));
            }
        }
        if (raw.hasKey("CatType", 99) && raw.hasKey("CollarColor", 99)) {
            int cat = raw.getInteger("CatType");
            out.setString("variant", "minecraft:" + CATS[cat < 0 || cat >= CATS.length ? 0 : cat]);
        }
        if (forge.hasKey(BROWN)) {
            out.setString("Type", forge.getBoolean(BROWN) ? "brown" : "red");
        }
        if (forge.hasKey(STEW, 99)) {
            net.minecraft.potion.Potion p = net.minecraft.potion.Potion.getPotionById(forge.getInteger(STEW));
            if (p != null) {
                NBTTagCompound fx = new NBTTagCompound();
                fx.setString("id", String.valueOf(p.getRegistryName()));
                fx.setInteger("duration", forge.getInteger(STEW_TIME));
                NBTTagList effects = new NBTTagList();
                effects.appendTag(fx);
                out.setTag("stew_effects", effects);
            }
        }
        if (raw.hasKey("TrustedUUIDs", 9)) {
            NBTTagList trusted = new NBTTagList();
            NBTTagList in = raw.getTagList("TrustedUUIDs", 10);
            for (int i = 0; i < in.tagCount(); i++) {
                trusted.appendTag(Snbt.uuidTag(net.minecraft.nbt.NBTUtil.getUUIDFromTag(in.getCompoundTagAt(i))));
            }
            out.setTag("Trusted", trusted);
        }
        if (raw.hasKey("AngerTime", 99)) {
            out.setLong("anger_end_time", raw.getInteger("AngerTime") <= 0 ? -1L : time() + raw.getInteger("AngerTime"));
        }
        if (raw.hasKey("Attributes", 9)) {
            attributes(raw.getTagList("Attributes", 10), out);
        }
        if (raw.hasKey("ArmorDropChances", 9) && raw.hasKey("HandDropChances", 9)) {
            NBTTagCompound chances = new NBTTagCompound();
            chances(raw.getTagList("ArmorDropChances", 5), chances, "feet", "legs", "chest", "head");
            chances(raw.getTagList("HandDropChances", 5), chances, "mainhand", "offhand");
            out.setTag("drop_chances", chances);
        }
        gear(raw, out);
        cloud(raw, out);
        if (raw.hasKey("LastOutput", 8)) {
            out.setTag("LastOutput", Texts.ofLegacy(Texts.parse(raw.getString("LastOutput")).getFormattedText().replaceAll("§r$", "")));
        }
    }

    private static NBTTagIntArray position(NBTTagCompound pos) {
        return new NBTTagIntArray(new int[] {pos.getInteger("X"), pos.getInteger("Y"), pos.getInteger("Z")});
    }

    private static NBTTagCompound state(IBlockState s) {
        String text = ModernExport.modernStateText(s, s);
        NBTTagCompound out = new NBTTagCompound();
        int open = text.indexOf('[');
        out.setString("Name", open < 0 ? text : text.substring(0, open));
        if (open >= 0) {
            NBTTagCompound props = new NBTTagCompound();
            for (String pair : text.substring(open + 1, text.length() - 1).split(",")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    props.setString(pair.substring(0, eq), pair.substring(eq + 1));
                }
            }
            out.setTag("Properties", props);
        }
        return out;
    }

    private static void attributes(NBTTagList legacy, NBTTagCompound out) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound a = legacy.getCompoundTagAt(i);
            NBTTagCompound m = new NBTTagCompound();
            m.setString("id", com.exiledradio.backportcore.datapack.component.StandardComponents.modernAttribute(a.getString("Name")));
            m.setDouble("base", a.getDouble("Base"));
            NBTTagList in = a.getTagList("Modifiers", 10);
            if (in.tagCount() > 0) {
                NBTTagList modifiers = new NBTTagList();
                for (int j = 0; j < in.tagCount(); j++) {
                    NBTTagCompound l = in.getCompoundTagAt(j);
                    NBTTagCompound o = new NBTTagCompound();
                    o.setString("id", modifierId(l.getString("Name")));
                    o.setDouble("amount", l.getDouble("Amount"));
                    o.setString("operation", OPERATIONS[Math.max(0, Math.min(2, l.getInteger("Operation")))]);
                    modifiers.appendTag(o);
                }
                m.setTag("modifiers", modifiers);
            }
            list.appendTag(m);
        }
        out.setTag("attributes", list);
    }

    /** @return today's id for a modifier 1.12.2 has under a name ({@code Random spawn bonus}) */
    static String modifierId(String name) {
        return name.indexOf(':') > 0 ? name : "minecraft:" + name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
    }

    /** Today's map leaves out the chances nobody changed. */
    private static void chances(NBTTagList legacy, NBTTagCompound out, String... slots) {
        for (int i = 0; i < slots.length && i < legacy.tagCount(); i++) {
            if (legacy.getFloatAt(i) != 0.085F) {
                out.setFloat(slots[i], legacy.getFloatAt(i));
            }
        }
    }

    /** What a mount wears, in today's {@code equipment}. */
    private static void gear(NBTTagCompound raw, NBTTagCompound out) {
        NBTTagCompound worn = out.getCompoundTag("equipment");
        for (String key : new String[] {"ArmorItem", "DecorItem", "body_armor_item"}) {
            if (raw.getCompoundTag(key).hasKey("id", 8) && !worn.hasKey("body")) {
                worn.setTag("body", EntityNbt.itemToModern(raw.getCompoundTag(key)));
            }
        }
        for (String key : new String[] {"SaddleItem", "saddle"}) {
            if (raw.getCompoundTag(key).hasKey("id", 8) && !worn.hasKey("saddle")) {
                worn.setTag("saddle", EntityNbt.itemToModern(raw.getCompoundTag(key)));
            }
        }
        if (raw.getBoolean("Saddle") && !worn.hasKey("saddle")) {
            worn.setTag("saddle", EntityNbt.itemView(new ItemStack(net.minecraft.init.Items.SADDLE)));
        }
        if (!worn.isEmpty()) {
            out.setTag("equipment", worn);
        }
    }

    private static void cloud(NBTTagCompound raw, NBTTagCompound out) {
        if (!raw.hasKey("RadiusPerTick")) {
            return;
        }
        NBTTagCompound tag = new NBTTagCompound();
        if (raw.hasKey("Potion", 8)) {
            tag.setString("Potion", raw.getString("Potion"));
        }
        if (raw.hasKey("Color", 99)) {
            tag.setInteger("CustomPotionColor", raw.getInteger("Color"));
        }
        if (raw.hasKey("Effects", 9)) {
            tag.setTag("CustomPotionEffects", raw.getTag("Effects").copy());
        }
        if (!tag.isEmpty()) {
            ItemStack potion = new ItemStack(net.minecraft.init.Items.POTIONITEM);
            potion.setTagCompound(tag);
            NBTTagCompound components = ItemComponents.get().read(potion);
            if (components.hasKey("minecraft:potion_contents")) {
                out.setTag("potion_contents", components.getTag("minecraft:potion_contents"));
            }
        }
        String particle = WorldCommands.modernParticle(raw.getString("Particle"));
        if (particle != null) {
            NBTTagCompound p = new NBTTagCompound();
            p.setTag("type", new NBTTagString(particle));
            out.setTag("custom_particle", p);
        }
    }
}
