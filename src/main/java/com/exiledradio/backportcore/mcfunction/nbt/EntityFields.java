package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.boat.BoatLeash;
import com.exiledradio.backportcore.boat.Boats;
import com.exiledradio.backportcore.datapack.component.AttributeComponents;
import com.exiledradio.backportcore.mcfunction.cmd.WorldCommands;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernExport;
import com.exiledradio.backportcore.structure.ModernNbt;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.supply.tile.ModernTileData;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worn.AnimalGear;
import com.mojang.authlib.GameProfile;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
            {"life_ticks", "LifeTicks"}, {"has_egg", "HasEgg"}, {"size", "Size"}, {"age", "Age"}};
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
            {"Trusting", "villagerbackport:Trusting"}, {"age_locked", "AgeLocked"},
            {"home_radius", EntityExtras.HOME_RADIUS}, {"explosion_power", EntityExtras.POWER},
            {"explosion_speed_factor", EntityExtras.SPEED_FACTOR}, {"dangerous", EntityExtras.DANGEROUS}, {"invulnerable_time", EntityExtras.INVULNERABLE}};
    /** The clocks of a zombie drowning and a skeleton freezing; -1 is not running, which the backports save as nothing. */
    private static final String[][] CLOCKS = {{"InWaterTime", "updateaquaticbackport:InWaterTime"},
            {"DrownedConversionTime", "updateaquaticbackport:DrownedConversionTime"}};
    /** A villager's numbers in Village &amp; Pillage Backport's compound; a zombie villager's are in {@link #CARRIED}'s. */
    private static final String[] TRADER = {"Xp", "RestocksToday", "FoodLevel", "LastRestock", "LastGossipDecay"};
    /** Village &amp; Pillage Backport's record of who a zombie villager was, for its cure. */
    private static final String CARRIED = "CarriedVillager";
    private static final String ZOMBIE_DATA = "backportcore:VillagerData";
    /** Village &amp; Pillage Backport's compound of a raider, and its fields. */
    private static final String RAIDER = ModIds.VILLAGE_AND_PILLAGE;
    /** Nether Update Backport's anger of zombified piglins, wolves, endermen and polar bears ({@code AngerTime}, {@code AngryAt}). */
    private static final String ANGER = "netherupdatebackport:anger";
    private static final String[][] RAID = {{"RaidId", "RaidId"}, {"Wave", "RaidWave"}, {"PatrolLeader", "RaidLeader"}};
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
        tablesToLegacy(modern, out);
        forgeToLegacy(modern, forge);
        if (modern.getIntArray("home_pos").length == 3 && modern.hasKey("home_radius", 99)) {
            forge.setIntArray(EntityExtras.HOME, modern.getIntArray("home_pos"));
        }
        trader(modern, out, forge);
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
        kindToLegacy(modern, out, forge);
        stew(modern, forge);
        trustedToLegacy(modern, out);
        angerToLegacy(modern, out);
        if (modern.getBoolean("FromBucket") && ResourceIds.of(modern.getString("id")).getPath().equals("tadpole")) {
            out.setBoolean("PersistenceRequired", true); // all it does to one
        }
        if (modern.hasKey("ChestedHorse", 99) && modern.hasKey("Items", 9)) {
            // Today's slots start at the chest; 1.12.2's after the saddle and armor.
            NBTTagList items = out.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                items.getCompoundTagAt(i).setByte("Slot", (byte) (items.getCompoundTagAt(i).getByte("Slot") + 2));
            }
        }
        animalGearToLegacy(modern, out);
        potion(modern, out);
        if (modern.hasKey("item", 10) && "minecraft:trident".equals(
                ResourceIds.of(modern.getCompoundTag("item").getString("id")).toString())) {
            out.setTag("Trident", item(modern.getCompoundTag("item"))); // Update Aquatic Backport's, thrown
        }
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

    /** The fields of the tables above that both games keep in the entity itself. */
    private static void tablesToLegacy(NBTTagCompound modern, NBTTagCompound out) {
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
    }

    /** What the backports keep in Forge's data: the tables, raids, clocks and a stray's conversion. */
    private static void forgeToLegacy(NBTTagCompound modern, NBTTagCompound forge) {
        for (String[] n : FORGE) {
            if (modern.hasKey(n[0])) {
                forge.setTag(n[1], modern.getTag(n[0]).copy());
            }
        }
        NBTTagCompound raider = forge.getCompoundTag(RAIDER);
        for (String[] n : RAID) {
            if (modern.hasKey(n[0], 99) && (modern.getInteger(n[0]) != 0 || raider.hasKey(n[1]))) {
                raider.setInteger(n[1], modern.getInteger(n[0]));
            }
        }
        if (!raider.isEmpty()) {
            forge.setTag(RAIDER, raider);
        }
        for (String[] n : CLOCKS) {
            if (modern.hasKey(n[0], 99)) {
                forge.removeTag(n[1]);
                if (modern.getInteger(n[0]) >= 0) {
                    forge.setInteger(n[1], modern.getInteger(n[0]));
                }
            }
        }
        if (modern.hasKey("StrayConversionTime", 99)) {
            NBTTagCompound freeze = forge.getCompoundTag(FREEZE);
            freeze.removeTag("Convert");
            if (modern.getInteger("StrayConversionTime") >= 0) {
                freeze.setInteger("Convert", modern.getInteger("StrayConversionTime"));
            }
            if (!freeze.isEmpty() || forge.hasKey(FREEZE)) {
                forge.setTag(FREEZE, freeze);
            }
        }
    }

    /** A cat's {@code variant} and a mooshroom's {@code Type}. */
    private static void kindToLegacy(NBTTagCompound modern, NBTTagCompound out, NBTTagCompound forge) {
        if (modern.hasKey("variant", 8)) {
            String v = ResourceIds.of(modern.getString("variant")).toString();
            for (int i = 0; i < CATS.length; i++) {
                if (("minecraft:" + CATS[i]).equals(v)) {
                    out.setInteger("CatType", i);
                }
            }
        }
        if (modern.hasKey("Type", 8) && ("brown".equals(modern.getString("Type")) || "red".equals(modern.getString("Type")))) {
            forge.setBoolean(BROWN, "brown".equals(modern.getString("Type")));
        }
    }

    /** Whom a fox trusts. */
    private static void trustedToLegacy(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("Trusted", 9)) {
            NBTTagList trusted = new NBTTagList();
            NBTTagList in = modern.getTagList("Trusted", 11);
            for (int i = 0; i < in.tagCount(); i++) {
                UUID id = uuid(in.getIntArrayAt(i));
                if (id != null) {
                    trusted.appendTag(NBTUtil.createUUIDTag(id));
                }
            }
            out.setTag("TrustedUUIDs", trusted);
        }
    }

    /** At whom it is angry and for how long. */
    private static void angerToLegacy(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("anger_end_time", 99)) {
            out.setInteger("AngerTime", (int) Math.max(0, Math.min(Integer.MAX_VALUE, modern.getLong("anger_end_time") - time())));
        }
        UUID angryAt = uuid(modern.getIntArray("angry_at"));
        if (angryAt != null && out.getInteger("AngerTime") > 0) {
            // A zombie pigman's and a wolf's. Angry at no one is calm today; 1.12.2's would go for anybody.
            out.setShort("Anger", (short) Math.min(Short.MAX_VALUE, out.getInteger("AngerTime")));
            out.setString("HurtBy", angryAt.toString());
            out.setBoolean("Angry", true);
        }
        if (modern.hasKey("anger_end_time", 99) || modern.hasKey("AngerTime", 99)) {
            NBTTagCompound caps = out.getCompoundTag("ForgeCaps");
            NBTTagCompound anger = new NBTTagCompound();
            anger.setInteger("AngerTime", out.getInteger("AngerTime"));
            if (angryAt != null) {
                anger.setUniqueId("AngryAt", angryAt);
            }
            caps.setTag(ANGER, anger);
            out.setTag("ForgeCaps", caps);
        }
    }

    /** {@code equipment}'s {@code body} and {@code saddle}. */
    private static void animalGearToLegacy(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("equipment", 10)) {
            NBTTagCompound worn = modern.getCompoundTag("equipment");
            if (worn.hasKey("body", 10)) {
                NBTTagCompound body = item(worn.getCompoundTag("body"));
                for (String key : new String[] {"ArmorItem", "DecorItem", "body_armor_item"}) {
                    out.setTag(key, body.copy());
                }
                AnimalGear.save(out, "body", body, chance(modern, "body"));
            }
            if (worn.hasKey("saddle", 10)) {
                NBTTagCompound saddle = item(worn.getCompoundTag("saddle"));
                out.setTag("SaddleItem", saddle.copy());
                out.setTag("saddle", saddle);
                out.setBoolean("Saddle", !saddle.isEmpty());
                AnimalGear.save(out, "saddle", saddle, chance(modern, "saddle"));
            }
        }
    }

    /** A villager's experience, restocks, food and gossip, and the villager inside a zombie villager. */
    private static void trader(NBTTagCompound modern, NBTTagCompound out, NBTTagCompound forge) {
        boolean zombie = modern.hasKey("ConversionTime", 99) || modern.getString("id").endsWith("zombie_villager");
        NBTTagCompound carried = zombie ? forge.getCompoundTag(CARRIED) : null;
        NBTTagCompound own = (zombie ? carried : forge).getCompoundTag(RAIDER);
        for (String key : TRADER) {
            if (modern.hasKey(key, 99) && (modern.getLong(key) != 0 || own.hasKey(key))) {
                if (key.startsWith("Last")) {
                    own.setLong(key, modern.getLong(key));
                } else {
                    own.setInteger(key, modern.getInteger(key));
                }
            }
        }
        if (modern.hasKey("Gossips", 9)) {
            NBTTagCompound gossip = new NBTTagCompound();
            NBTTagList in = modern.getTagList("Gossips", 10);
            for (int i = 0; i < in.tagCount(); i++) {
                UUID about = uuid(in.getCompoundTagAt(i).getIntArray("Target"));
                if (about != null) {
                    NBTTagCompound said = gossip.getCompoundTag(about.toString());
                    said.setInteger(in.getCompoundTagAt(i).getString("Type"), in.getCompoundTagAt(i).getInteger("Value"));
                    gossip.setTag(about.toString(), said);
                }
            }
            own.removeTag("Gossip");
            if (!gossip.isEmpty()) {
                own.setTag("Gossip", gossip);
            }
        }
        if (!zombie) {
            if (!own.isEmpty()) {
                forge.setTag(RAIDER, own);
            }
            return;
        }
        if (modern.hasKey("VillagerData", 10)) {
            forge.setTag(ZOMBIE_DATA, modern.getCompoundTag("VillagerData").copy());
        }
        if (modern.getCompoundTag("Offers").hasKey("Recipes", 9)) {
            carried.setTag("Offers", out.getCompoundTag("Offers").copy());
        }
        if (!own.isEmpty() || carried.hasKey("Offers")) {
            if (!own.isEmpty()) {
                carried.setTag(RAIDER, own);
            }
            if (out.hasKey("Career", 99)) {
                carried.setInteger("CareerId", Math.max(1, out.getInteger("Career")));
                carried.setInteger("CareerLevel", Math.max(1, out.getInteger("CareerLevel")));
            }
            forge.setTag(CARRIED, carried);
        }
    }

    private static float chance(NBTTagCompound modern, String slot) {
        NBTTagCompound chances = modern.getCompoundTag("drop_chances");
        return chances.hasKey(slot, 99) ? chances.getFloat(slot) : 0.085F;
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
        WorldServer world = DimensionManager.getWorld(0);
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
        byId(modern, out, leash);
    }

    private static final Set<String> FIREBALLS = new HashSet<String>(Arrays.asList(
            "fireball", "small_fireball", "dragon_fireball", "wither_skull"));

    /** Null for a player this server never saw. */
    private static String playerName(UUID id) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return null;
        }
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(id);
        GameProfile known = online != null ? online.getGameProfile() : server.getPlayerProfileCache().getProfileByUUID(id);
        return known == null ? null : known.getName();
    }

    /** What today's id alone says: a boat's wood, which potion is thrown. Fireballs need their way and push here, or they go at once. */
    private static void byId(NBTTagCompound modern, NBTTagCompound out, NBTTagCompound leash) {
        String id = modern.hasKey("id", 8) ? ResourceIds.of(modern.getString("id")).toString() : "";
        String[] boat = Boats.ofToday(id);
        if (boat != null) {
            out.setString(boat[0].equals("minecraft:boat") ? "Type" : "Wood", boat[1]);
            if (leash != null) {
                NBTTagCompound forge = out.getCompoundTag("ForgeData");
                forge.setTag(BoatLeash.KEY, leash.copy());
                out.setTag("ForgeData", forge);
            }
        } else if ((id.equals("minecraft:splash_potion") || id.equals("minecraft:lingering_potion")) && !modern.hasKey("Item", 10)) {
            NBTTagCompound water = new NBTTagCompound();
            water.setString("id", id);
            water.setByte("Count", (byte) 1);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Potion", "minecraft:water");
            water.setTag("tag", tag);
            out.setTag("Potion", water);
        }
        boolean potion = id.equals("minecraft:splash_potion") || id.equals("minecraft:lingering_potion") || modern.hasKey("Potion", 10);
        if (potion && modern.hasKey("Item", 10)) {
            out.setTag("Potion", item(modern.getCompoundTag("Item")));
        }
        if (id.equals("minecraft:item") || modern.hasKey("PickupDelay", 99)) {
            // Whose item it is: a player by UUID today, by name here.
            for (String key : new String[] {"Owner", "Thrower"}) {
                UUID player = uuid(modern.getIntArray(key));
                if (player != null) {
                    String name = playerName(player);
                    out.setString(key, name == null ? "" : name);
                }
            }
        }
        boolean fireball = id.startsWith("minecraft:") && FIREBALLS.contains(id.substring("minecraft:".length()));
        if (fireball || modern.hasKey("direction", 9) && modern.hasKey("acceleration_power", 99)) {
            NBTTagList motion = modern.getTagList("Motion", 6);
            double x = motion.getDoubleAt(0);
            double y = motion.getDoubleAt(1);
            double z = motion.getDoubleAt(2);
            double speed = Math.sqrt(x * x + y * y + z * z);
            double push = speed < 1.0E-7D ? 0.0D : (modern.hasKey("acceleration_power", 99) ? modern.getDouble("acceleration_power") : 0.1D) / speed;
            NBTTagList direction = new NBTTagList();
            NBTTagList power = new NBTTagList();
            for (double d : new double[] {x, y, z}) {
                direction.appendTag(new NBTTagDouble(d));
                power.appendTag(new NBTTagDouble(d * push));
            }
            out.setTag("direction", direction);
            out.setTag("power", power);
        }
    }

    /** A brown mooshroom's flower: 1.20.2's list, of which the backport keeps one. */
    private static void stew(NBTTagCompound modern, NBTTagCompound forge) {
        NBTTagList effects = modern.getTagList("stew_effects", 10);
        if (effects.tagCount() > 0) {
            NBTTagCompound fx = effects.getCompoundTagAt(0);
            Potion p = Potion.REGISTRY.getObject(
                    ResourceIds.of(fx.getString("id")));
            if (p != null) {
                forge.setInteger(STEW, Potion.getIdFromPotion(p));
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
                    ResourceIds.of(modern.getCompoundTag("custom_particle").getString("type")).getPath());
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
            String id = ResourceIds.of(m.getString("id")).toString();
            l.setString("Name", id);
            l.setDouble("Amount", m.getDouble("amount"));
            int op = Arrays.asList(OPERATIONS).indexOf(m.getString("operation"));
            l.setInteger("Operation", Math.max(0, op));
            l.setUniqueId("UUID", UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)));
            out.appendTag(l);
        }
        return out;
    }

    // ---- 1.12.2's to today's

    static void toModern(NBTTagCompound raw, NBTTagCompound out) {
        NBTTagCompound forge = raw.getCompoundTag("ForgeData");
        tablesToModern(raw, out);
        forgeToModern(raw, forge, out);
        if (forge.hasKey(EntityExtras.HOME_RADIUS) && forge.hasKey(EntityExtras.HOME, 11)) {
            out.setTag("home_pos", forge.getTag(EntityExtras.HOME).copy());
        }
        traderView(raw, forge, out);
        if (raw.hasKey("ChestedHorse", 99) && raw.hasKey("Items", 9)) {
            NBTTagList items = out.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                items.getCompoundTagAt(i).setByte("Slot", (byte) (items.getCompoundTagAt(i).getByte("Slot") - 2));
            }
        }
        if (raw.hasKey("Trident", 10)) {
            out.setTag("item", EntityNbt.itemToModern(raw.getCompoundTag("Trident")));
        }
        spawnerToModern(raw, out);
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
        angerToModern(raw, out);
        dropperToModern(raw, out);
        if (raw.hasKey("Potion", 10)) {
            out.setTag("Item", EntityNbt.itemToModern(raw.getCompoundTag("Potion")));
        }
        if (raw.hasKey("power", 9) && raw.hasKey("direction", 9)) {
            NBTTagList power = raw.getTagList("power", 6);
            out.setDouble("acceleration_power", Math.sqrt(power.getDoubleAt(0) * power.getDoubleAt(0)
                    + power.getDoubleAt(1) * power.getDoubleAt(1) + power.getDoubleAt(2) * power.getDoubleAt(2)));
        }
        leashToModern(raw, forge, out);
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
        stewToModern(forge, out);
        if (raw.hasKey("TrustedUUIDs", 9)) {
            NBTTagList trusted = new NBTTagList();
            NBTTagList in = raw.getTagList("TrustedUUIDs", 10);
            for (int i = 0; i < in.tagCount(); i++) {
                trusted.appendTag(Snbt.uuidTag(NBTUtil.getUUIDFromTag(in.getCompoundTagAt(i))));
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

    /** The fields of the tables above that both games keep in the entity itself. */
    private static void tablesToModern(NBTTagCompound raw, NBTTagCompound out) {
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
                if (b != null && (b != Blocks.AIR || "BlockState".equals(n[0]))) {
                    out.setTag(n[0], state(b.getStateFromMeta(raw.getInteger(n[2]) & 15)));
                }
            }
        }
    }

    /** What the backports keep in Forge's data: the table, clocks and a stray's conversion. */
    private static void forgeToModern(NBTTagCompound raw, NBTTagCompound forge, NBTTagCompound out) {
        for (String[] n : FORGE) {
            if (forge.hasKey(n[1])) {
                out.setTag(n[0], forge.getTag(n[1]).copy());
            }
        }
        if (!raw.hasKey("AX")) {
            out.removeTag("size"); // a phantom's; a slime's is Size today too
        }
        if (!raw.hasKey("ForcedAge")) {
            out.removeTag("age");
        }
        for (String[] n : CLOCKS) {
            if (forge.hasKey(n[1], 99)) {
                out.setInteger(n[0], forge.getInteger(n[1]));
            } else if (raw.hasKey("CanBreakDoors") && !raw.hasKey(n[0])) {
                out.setInteger(n[0], -1);
            }
        }
        if (forge.getCompoundTag(FREEZE).hasKey("Convert", 99)) {
            out.setInteger("StrayConversionTime", forge.getCompoundTag(FREEZE).getInteger("Convert"));
        }
    }

    /** A spawner minecart's mobs. */
    private static void spawnerToModern(NBTTagCompound raw, NBTTagCompound out) {
        if (raw.hasKey("SpawnData", 10) || raw.hasKey("SpawnPotentials", 9)) {
            NBTTagCompound spawner = new NBTTagCompound();
            for (String key : new String[] {"SpawnData", "SpawnPotentials"}) {
                if (raw.hasKey(key)) {
                    spawner.setTag(key, raw.getTag(key).copy());
                }
            }
            ModernNbt.spawner(spawner);
            out.merge(spawner);
            if (spawner.hasKey("SpawnData")) {
                out.setTag("SpawnData", spawner.getTag("SpawnData"));
            }
        }
    }

    /** At whom it is angry and until when. */
    private static void angerToModern(NBTTagCompound raw, NBTTagCompound out) {
        NBTTagCompound anger = raw.getCompoundTag("ForgeCaps").getCompoundTag(ANGER);
        if (anger.hasKey("AngerTime", 99)) {
            int left = anger.getInteger("AngerTime");
            out.setInteger("AngerTime", left);
            out.setLong("anger_end_time", left <= 0 ? -1L : time() + left);
            if (anger.hasUniqueId("AngryAt")) {
                out.setTag("angry_at", Snbt.uuidTag(anger.getUniqueId("AngryAt")));
            }
        } else if (raw.hasKey("Anger", 99)) {
            out.setInteger("AngerTime", raw.getInteger("Anger"));
            out.setLong("anger_end_time", raw.getInteger("Anger") <= 0 ? -1L : time() + raw.getInteger("Anger"));
            if (!raw.getString("HurtBy").isEmpty()) {
                try {
                    out.setTag("angry_at", Snbt.uuidTag(UUID.fromString(raw.getString("HurtBy"))));
                } catch (IllegalArgumentException none) {
                    // angry at no one
                }
            }
        }
    }

    /** An item's {@code Owner} and {@code Thrower}: names in 1.12.2, ids today. */
    private static void dropperToModern(NBTTagCompound raw, NBTTagCompound out) {
        if (raw.hasKey("PickupDelay", 99)) {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            for (String key : new String[] {"Owner", "Thrower"}) {
                EntityPlayerMP player = server == null || raw.getString(key).isEmpty() ? null
                        : server.getPlayerList().getPlayerByUsername(raw.getString(key));
                if (player != null) {
                    out.setTag(key, Snbt.uuidTag(player.getUniqueID()));
                }
            }
        }
    }

    /** What it is tied to. */
    private static void leashToModern(NBTTagCompound raw, NBTTagCompound forge, NBTTagCompound out) {
        String lead = forge.hasKey(BoatLeash.KEY, 10) ? BoatLeash.KEY : EntityExtras.LEASH;
        boolean tied = forge.hasKey(lead, 10) && !raw.hasKey("Leash");
        if (raw.getBoolean("Leashed") && raw.hasKey("Leash", 10) || tied) {
            NBTTagCompound leash = tied ? forge.getCompoundTag(lead) : raw.getCompoundTag("Leash");
            if (leash.hasUniqueId("UUID")) {
                NBTTagCompound holder = new NBTTagCompound();
                holder.setTag("UUID", Snbt.uuidTag(leash.getUniqueId("UUID")));
                out.setTag("leash", holder);
            } else {
                out.setTag("leash", position(leash));
            }
        }
    }

    /** The stew a brown mooshroom gives next. */
    private static void stewToModern(NBTTagCompound forge, NBTTagCompound out) {
        if (forge.hasKey(STEW, 99)) {
            Potion p = Potion.getPotionById(forge.getInteger(STEW));
            if (p != null) {
                NBTTagCompound fx = new NBTTagCompound();
                fx.setString("id", String.valueOf(p.getRegistryName()));
                fx.setInteger("duration", forge.getInteger(STEW_TIME));
                NBTTagList effects = new NBTTagList();
                effects.appendTag(fx);
                out.setTag("stew_effects", effects);
            }
        }
    }

    private static void traderView(NBTTagCompound raw, NBTTagCompound forge, NBTTagCompound out) {
        boolean villager = raw.hasKey("Riches", 99);
        boolean zombie = raw.hasKey("ConversionTime", 99) && raw.hasKey("ProfessionName");
        if (!villager && !zombie) {
            return;
        }
        NBTTagCompound own = (zombie ? forge.getCompoundTag(CARRIED) : forge).getCompoundTag(RAIDER);
        for (String key : TRADER) {
            if (zombie && !"Xp".equals(key)) {
                continue;
            }
            if (key.startsWith("Last")) {
                out.setLong(key, Math.max(0, own.getLong(key)));
            } else {
                out.setInteger(key, own.getInteger(key));
            }
        }
        NBTTagList gossips = new NBTTagList();
        NBTTagCompound gossip = own.getCompoundTag("Gossip");
        for (String about : gossip.getKeySet()) {
            for (String type : gossip.getCompoundTag(about).getKeySet()) {
                NBTTagCompound g = new NBTTagCompound();
                g.setString("Type", type);
                g.setInteger("Value", gossip.getCompoundTag(about).getInteger(type));
                try {
                    g.setTag("Target", Snbt.uuidTag(UUID.fromString(about)));
                } catch (IllegalArgumentException odd) {
                    continue;
                }
                gossips.appendTag(g);
            }
        }
        out.setTag("Gossips", gossips);
        if (!zombie) {
            return;
        }
        if (forge.hasKey(ZOMBIE_DATA, 10)) {
            out.setTag("VillagerData", forge.getCompoundTag(ZOMBIE_DATA).copy());
        } else {
            NBTTagCompound as = raw.copy();
            NBTTagCompound carried = forge.getCompoundTag(CARRIED);
            as.setInteger("Career", carried.getInteger("CareerId"));
            as.setInteger("CareerLevel", carried.getInteger("CareerLevel"));
            out.setTag("VillagerData", ModernNbt.villagerData(as));
        }
        if (forge.getCompoundTag(CARRIED).hasKey("Offers", 10)) {
            out.setTag("Offers", EntityNbt.blockToModern(forge.getCompoundTag(CARRIED).getCompoundTag("Offers")));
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
            m.setString("id", AttributeComponents.modernAttribute(a.getString("Name")));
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
        return name.indexOf(':') > 0 ? name : "minecraft:" + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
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
        NBTTagCompound kept = AnimalGear.saved(raw);
        for (String key : kept == null ? new String[0] : new String[] {"body", "saddle"}) {
            if (kept.getCompoundTag(key).hasKey("id", 8) && !worn.hasKey(key)
                    && (key.equals("body") || !raw.hasKey("Saddle", 99) || raw.getBoolean("Saddle"))) {
                worn.setTag(key, EntityNbt.itemToModern(kept.getCompoundTag(key)));
            }
        }
        if (raw.getBoolean("Saddle") && !worn.hasKey("saddle")) {
            worn.setTag("saddle", EntityNbt.itemView(new ItemStack(Items.SADDLE)));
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
            ItemStack potion = new ItemStack(Items.POTIONITEM);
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
