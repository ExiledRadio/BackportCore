package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.datapack.component.BannerComponents;
import com.exiledradio.backportcore.datapack.registry.BannerPatterns;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.supply.tile.ModernTileData;
import com.exiledradio.backportcore.supply.tile.SuppliedSigns;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.potion.Potion;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.tileentity.TileEntityEndGateway;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.block.BlockJukebox.TileEntityJukebox;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.tileentity.TileEntityPiston;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Block entity data as today's game writes it, into a 1.12.2 tile entity and back: what a structure file,
 * {@code /setblock}, {@code /fill}, {@code /data} and block predicates all use.
 *
 * <p>The view keeps 1.12.2's own keys beside today's, since a pack of 1.13 to 1.21 reads many of them
 * ({@code BurnTime}, {@code Text1}). A field 1.12.2 and the backports have no place for (a block's {@code components},
 * a lock that asks for more than a name) is kept with the tile entity, so a pack that wrote it can read it.
 *
 * @since 1.9.0
 */
public final class BlockNbt {

    /** Today's fields kept as given, in the tile's Forge data, when nothing here reads them. */
    private static final String KEPT = "backportcore:kept";

    private static final String[] KEEPABLE = {"components", "lock", "speed_multiplier", "RecipesUsed", "total_brew_time",
            "total_fuel", "allow_op_features", "back_text", "is_waxed", "note_block_sound", "strict", "creaking",
            "lit_total_time", "patterns", "errors", "CustomName", "LootTable", "LootTableSeed", "last_vibration_frequency", "cursors",
            "warning_level", "hit_direction", "Target", "UpdateLastExecution", "LastExecution"};

    /** Vaults' and trial spawners' own data, which their tiles read in today's form. */
    private static final String[] AS_IS = {"config", "shared_data", "server_data", "normal_config", "ominous_config"};

    /** Update Aquatic Backport's smelted items of a furnace: {@code {id, Damage, Count}}, and here the {@code recipe}. */
    private static final String SMELTED = "updateaquaticbackport:RecipesUsed";
    /** Tricky Trials Backport's name of a placed head. */
    private static final String HEAD_NAME = "trickytrialsbackport:custom_name";
    /** Wild Update Backport's jukebox clock, and Game Drops Backport's place in a playlist. */
    private static final String JUKEBOX = "wildupdatebackport:jukebox";
    private static final String PLAYLIST = "gamedropsbackport:playlist_position";
    /** Caves &amp; Cliffs Backport's glowing sign. */
    private static final String GLOWING = "GlowingText";

    private BlockNbt() {
    }

    // ---- today's data into a tile

    /**
     * Reads today's data into a tile, its position and id kept.
     *
     * @param legacy data already in 1.12.2's form that goes under it (a banner's color, a head's kind), or null
     * @param version the file's DataVersion; 0 or less for a command, whose texts may be of any version
     * @param merge true to keep what the tile has for keys the data does not name ({@code /setblock})
     */
    public static void load(TileEntity te, NBTTagCompound modern, @Nullable NBTTagCompound legacy, int version, boolean merge) {
        NBTTagCompound now = te.writeToNBT(new NBTTagCompound());
        NBTTagCompound out = toLegacy(modern, te, version);
        if (legacy != null) {
            out.merge(legacy);
        }
        if (now.hasKey("Items", Constants.NBT.TAG_COMPOUND) && out.hasKey("Items", Constants.NBT.TAG_LIST)) {
            // A backport's tile with Forge's slots (the chiseled bookshelf): {Size, Items}.
            NBTTagCompound slots = new NBTTagCompound();
            slots.setInteger("Size", now.getCompoundTag("Items").getInteger("Size"));
            slots.setTag("Items", out.getTag("Items"));
            out.setTag("Items", slots);
        }
        if (now.hasKey("disabled_slots", Constants.NBT.TAG_INT) && modern.hasKey("disabled_slots", Constants.NBT.TAG_INT_ARRAY)) {
            int mask = 0; // the crafter's, one bit a slot here
            for (int slot : modern.getIntArray("disabled_slots")) {
                mask |= 1 << slot;
            }
            out.setInteger("disabled_slots", mask);
        }
        if (merge) {
            NBTTagCompound all = now.copy();
            all.merge(out);
            out = all;
        }
        out.setInteger("x", te.getPos().getX());
        out.setInteger("y", te.getPos().getY());
        out.setInteger("z", te.getPos().getZ());
        out.setString("id", now.getString("id"));
        NBTTagCompound forge = out.getCompoundTag("ForgeData");
        forge.removeTag(KEPT);
        out.setTag("ForgeData", forge);
        te.readFromNBT(out);
        if (te instanceof TileEntityFurnace && modern.hasKey("lit_total_time", Constants.NBT.TAG_ANY_NUMERIC)) {
            ((TileEntityFurnace) te).setField(1, modern.getInteger("lit_total_time"));
        }
        keep(te, modern);
        te.markDirty();
    }

    /** Today's fields the tile does not show again go into its Forge data. */
    private static void keep(TileEntity te, NBTTagCompound modern) {
        NBTTagCompound shown = null;
        NBTTagCompound kept = new NBTTagCompound();
        for (String key : KEEPABLE) {
            if (modern.hasKey(key)) {
                if (shown == null) {
                    shown = shown(te);
                }
                if (!shown.hasKey(key)) {
                    kept.setTag(key, modern.getTag(key).copy());
                }
            }
        }
        if (!kept.isEmpty()) {
            te.getTileData().setTag(KEPT, kept);
        }
    }

    /** Today's data in 1.12.2's terms, today's keys beside them for a tile that reads those. */
    private static NBTTagCompound toLegacy(NBTTagCompound modern, TileEntity te, int version) {
        NBTTagCompound out = EntityNbt.blockToLegacy(modern);
        if (te instanceof TileEntitySign && modern.hasKey("front_text", Constants.NBT.TAG_COMPOUND)) {
            // A view of the sign carries its old lines too: today's are the ones that count.
            for (int i = 1; i <= 4; i++) {
                out.removeTag("Text" + i);
            }
            out.getCompoundTag("ForgeCaps").removeTag(SuppliedSigns.SIDES_KEY);
            out.getCompoundTag("ForgeData").removeTag(SuppliedSigns.COLOR_KEY);
            glow(out, modern.getCompoundTag("front_text").getBoolean("has_glowing_text"));
        } else if (te instanceof TileEntitySign && modern.hasKey("GlowingText", Constants.NBT.TAG_ANY_NUMERIC)) {
            glow(out, modern.getBoolean("GlowingText"));
        }
        if (modern.hasKey("bees", Constants.NBT.TAG_LIST)) {
            out.removeTag("Bees");
        }
        if (modern.hasKey("flower_pos")) {
            out.removeTag("FlowerPos");
        }
        for (String key : AS_IS) {
            if (modern.hasKey(key)) {
                out.setTag(key, modern.getTag(key).copy());
            }
        }
        ModernTileData.upgrade(out, te, version);
        lock(modern, out);
        if (te instanceof TileEntityFurnace || modern.hasKey("cooking_time_spent") || modern.hasKey("lit_time_remaining")) {
            number(modern, "lit_time_remaining", out, "BurnTime");
            number(modern, "cooking_time_spent", out, "CookTime");
            number(modern, "cooking_total_time", out, "CookTimeTotal");
            recipes(modern, out);
        }
        if (te instanceof TileEntityBeacon) {
            effect(modern, "primary_effect", out, "Primary");
            effect(modern, "secondary_effect", out, "Secondary");
        }
        if (te instanceof TileEntityEndGateway && modern.hasKey("exit_portal", Constants.NBT.TAG_INT_ARRAY)) {
            int[] p = modern.getIntArray("exit_portal");
            if (p.length == 3) {
                NBTTagCompound pos = new NBTTagCompound();
                pos.setInteger("X", p[0]);
                pos.setInteger("Y", p[1]);
                pos.setInteger("Z", p[2]);
                out.setTag("ExitPortal", pos);
            }
        }
        if (te instanceof TileEntityBanner) {
            patterns(modern, out);
        }
        if (te instanceof TileEntitySkull) {
            skull(modern, out);
        }
        if (te instanceof TileEntityJukebox) {
            jukebox(modern, out);
        }
        if (te instanceof TileEntityPiston && modern.hasKey("blockState", Constants.NBT.TAG_COMPOUND)) {
            piston(modern.getCompoundTag("blockState"), out);
        }
        if (modern.hasKey("LastOutput")) {
            out.setString("LastOutput", Texts.toJson(Texts.ofNbt(modern.getTag("LastOutput"))));
        }
        return out;
    }

    private static void glow(NBTTagCompound out, boolean glowing) {
        NBTTagCompound forge = out.getCompoundTag("ForgeData");
        if (glowing) {
            forge.setBoolean(GLOWING, true);
        } else {
            forge.removeTag(GLOWING);
        }
        out.setTag("ForgeData", forge);
    }

    private static void number(NBTTagCompound modern, String key, NBTTagCompound out, String legacy) {
        if (modern.hasKey(key, Constants.NBT.TAG_ANY_NUMERIC)) {
            out.setInteger(legacy, modern.getInteger(key));
        }
    }

    /** Today's lock is an item test; 1.12.2's is the key's name. */
    private static void lock(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("lock", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound components = modern.getCompoundTag("lock").getCompoundTag("components");
            NBTBase name = components.hasKey("minecraft:custom_name") ? components.getTag("minecraft:custom_name") : components.getTag("custom_name");
            // Any other test has no 1.12.2 form. It stays locked to players, as with a key nobody has.
            out.setString("Lock", name == null ? modern.getCompoundTag("lock").isEmpty() ? "" : "\u0000" : Texts.legacyText(name));
        }
    }

    /** What a furnace smelted since its output was last taken, as Update Aquatic Backport pays its experience. */
    private static void recipes(NBTTagCompound modern, NBTTagCompound out) {
        if (!modern.hasKey("RecipesUsed", Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        NBTTagCompound used = modern.getCompoundTag("RecipesUsed");
        NBTTagList list = new NBTTagList();
        for (String recipe : used.getKeySet()) {
            // Today's smelting recipes are named for what they make: iron_ingot_from_smelting_iron_ore, cooked_beef.
            String made = ResourceIds.of(recipe).toString();
            int from = made.indexOf("_from_");
            ItemStack stack = ModernItems.stack(from < 0 ? made : made.substring(0, from));
            if (stack.isEmpty() || stack.getItem().getRegistryName() == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("id", stack.getItem().getRegistryName().toString());
            entry.setInteger("Damage", stack.getMetadata());
            entry.setInteger("Count", used.getInteger(recipe));
            entry.setString("recipe", recipe);
            list.appendTag(entry);
        }
        NBTTagCompound forge = out.getCompoundTag("ForgeData");
        forge.setTag(SMELTED, list);
        out.setTag("ForgeData", forge);
    }

    private static void effect(NBTTagCompound modern, String key, NBTTagCompound out, String legacy) {
        if (modern.hasKey(key, Constants.NBT.TAG_STRING)) {
            Potion p = Potion.REGISTRY.getObject(ResourceIds.of(modern.getString(key)));
            out.setInteger(legacy, p == null ? 0 : Potion.getIdFromPotion(p));
        }
    }

    /** 1.20.5's {@code patterns} and 1.13's {@code Patterns} (today's dye numbers) as 1.12.2's (its dye damages). */
    private static void patterns(NBTTagCompound modern, NBTTagCompound out) {
        NBTTagList legacy = new NBTTagList();
        if (modern.hasKey("patterns", Constants.NBT.TAG_LIST)) {
            NBTTagList in = modern.getTagList("patterns", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < in.tagCount(); i++) {
                NBTTagCompound p = in.getCompoundTagAt(i);
                String hash = BannerPatterns.hash(p.getString("pattern"));
                EnumDyeColor color = BannerComponents.dye(p.getString("color"));
                if (hash != null && color != null) {
                    legacy.appendTag(layer(hash, color));
                }
            }
        } else if (modern.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
            NBTTagList in = modern.getTagList("Patterns", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < in.tagCount(); i++) {
                NBTTagCompound p = in.getCompoundTagAt(i);
                legacy.appendTag(layer(p.getString("Pattern"), EnumDyeColor.byMetadata(p.getInteger("Color"))));
            }
        } else {
            return;
        }
        out.setTag("Patterns", legacy);
    }

    private static NBTTagCompound layer(String hash, EnumDyeColor color) {
        NBTTagCompound layer = new NBTTagCompound();
        layer.setString("Pattern", hash);
        layer.setInteger("Color", color.getDyeDamage());
        return layer;
    }

    /** A head's {@code profile} (1.20.5), {@code SkullOwner} (1.16) or {@code Owner}, and its name. */
    private static void skull(NBTTagCompound modern, NBTTagCompound out) {
        NBTBase owner = modern.hasKey("profile") ? modern.getTag("profile")
                : modern.hasKey("SkullOwner") ? modern.getTag("SkullOwner") : modern.getTag("Owner");
        if (owner != null) {
            NBTTagCompound legacy = owner(owner);
            if (legacy != null) {
                out.setTag("Owner", legacy);
                out.removeTag("ExtraType");
            }
        }
        if (modern.hasKey("custom_name")) {
            NBTTagCompound forge = out.getCompoundTag("ForgeData");
            forge.setString(HEAD_NAME, Texts.legacyText(modern.getTag("custom_name")));
            out.setTag("ForgeData", forge);
        }
    }

    @Nullable
    private static NBTTagCompound owner(NBTBase tag) {
        NBTTagCompound out = new NBTTagCompound();
        if (tag instanceof NBTTagString) {
            out.setString("Name", ((NBTTagString) tag).getString());
            return out;
        }
        if (!(tag instanceof NBTTagCompound)) {
            return null;
        }
        NBTTagCompound in = (NBTTagCompound) tag;
        String name = in.hasKey("name") ? in.getString("name") : in.getString("Name");
        if (!name.isEmpty()) {
            out.setString("Name", name);
        }
        for (String key : new String[] {"id", "Id"}) {
            if (in.hasKey(key, Constants.NBT.TAG_INT_ARRAY) && in.getIntArray(key).length == 4) {
                int[] a = in.getIntArray(key);
                out.setString("Id", new UUID((long) a[0] << 32 | a[1] & 0xFFFFFFFFL, (long) a[2] << 32 | a[3] & 0xFFFFFFFFL).toString());
            } else if (in.hasKey(key, Constants.NBT.TAG_STRING)) {
                out.setString("Id", in.getString(key));
            }
        }
        if (in.hasKey("Properties", Constants.NBT.TAG_COMPOUND)) {
            out.setTag("Properties", in.getCompoundTag("Properties").copy());
        } else if (in.hasKey("properties", Constants.NBT.TAG_LIST)) {
            NBTTagCompound props = new NBTTagCompound();
            NBTTagList list = in.getTagList("properties", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound p = list.getCompoundTagAt(i);
                NBTTagCompound v = new NBTTagCompound();
                v.setString("Value", p.getString("value"));
                if (p.hasKey("signature")) {
                    v.setString("Signature", p.getString("signature"));
                }
                NBTTagList values = props.getTagList(p.getString("name"), Constants.NBT.TAG_COMPOUND);
                values.appendTag(v);
                props.setTag(p.getString("name"), values);
            }
            out.setTag("Properties", props);
        }
        return out;
    }

    private static void jukebox(NBTTagCompound modern, NBTTagCompound out) {
        NBTTagCompound forge = out.getCompoundTag("ForgeData");
        if (modern.hasKey("ticks_since_song_started", Constants.NBT.TAG_ANY_NUMERIC)) {
            NBTTagCompound clock = forge.getCompoundTag(JUKEBOX);
            clock.setBoolean("Started", true);
            clock.setBoolean("IsPlaying", true);
            clock.setLong("TickCount", modern.getLong("ticks_since_song_started"));
            clock.setLong("RecordStartTick", 0L);
            forge.setTag(JUKEBOX, clock);
        }
        if (modern.hasKey("playlist_position", Constants.NBT.TAG_ANY_NUMERIC)) {
            forge.setInteger(PLAYLIST, modern.getInteger("playlist_position"));
        }
        if (!forge.isEmpty()) {
            out.setTag("ForgeData", forge);
        }
    }

    private static void piston(NBTTagCompound state, NBTTagCompound out) {
        Map<String, String> props = new LinkedHashMap<String, String>();
        String at = state.hasKey("Properties") ? "Properties" : "properties";
        for (String k : state.getCompoundTag(at).getKeySet()) {
            props.put(k, state.getCompoundTag(at).getString(k));
        }
        IBlockState s = ModernPalette.resolve(state.getString(state.hasKey("Name") ? "Name" : "id"), props, Integer.MAX_VALUE).state;
        if (s != null) {
            out.setInteger("blockId", Block.getIdFromBlock(s.getBlock()));
            out.setInteger("blockData", s.getBlock().getMetaFromState(s));
        }
    }

    // ---- a tile as today's data

    /** A tile's data as today's game shows it, 1.12.2's keys beside today's: {@code /data get block}, block predicates. */
    public static NBTTagCompound view(TileEntity te) {
        NBTTagCompound out = shown(te);
        NBTTagCompound kept = te.getTileData().getCompoundTag(KEPT);
        for (String key : kept.getKeySet()) {
            if (!out.hasKey(key)) {
                out.setTag(key, kept.getTag(key).copy());
            }
        }
        if (te instanceof TileEntitySign) {
            if (!out.hasKey("back_text")) {
                out.setTag("back_text", side(new String[] {"", "", "", ""}, "", false));
            }
            if (!out.hasKey("is_waxed")) {
                out.setBoolean("is_waxed", false);
            }
        }
        return out;
    }

    private static NBTTagCompound shown(TileEntity te) {
        NBTTagCompound raw = te.writeToNBT(new NBTTagCompound());
        NBTTagCompound out = EntityNbt.blockToModern(raw);
        NBTTagCompound forge = raw.getCompoundTag("ForgeData");
        if (raw.hasKey("CustomName", Constants.NBT.TAG_STRING)) {
            out.setTag("CustomName", Texts.ofLegacy(raw.getString("CustomName")));
        }
        String lock = raw.getString("Lock");
        if (!lock.isEmpty() && !"\u0000".equals(lock)) {
            NBTTagCompound components = new NBTTagCompound();
            components.setTag("minecraft:custom_name", Texts.ofLegacy(lock));
            NBTTagCompound test = new NBTTagCompound();
            test.setTag("components", components);
            out.setTag("lock", test);
        }
        if (out.getCompoundTag("Items").hasKey("Items", Constants.NBT.TAG_LIST)) {
            out.setTag("Items", out.getCompoundTag("Items").getTag("Items"));
        }
        if (raw.hasKey("disabled_slots", Constants.NBT.TAG_INT)) {
            List<Integer> off = new ArrayList<Integer>();
            for (int slot = 0; slot < 9; slot++) {
                if ((raw.getInteger("disabled_slots") & 1 << slot) != 0) {
                    off.add(slot);
                }
            }
            int[] slots = new int[off.size()];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = off.get(i);
            }
            out.setTag("disabled_slots", new NBTTagIntArray(slots));
        }
        if (raw.hasKey("sherds", Constants.NBT.TAG_LIST)) {
            NBTTagList sherds = new NBTTagList();
            NBTTagList in = raw.getTagList("sherds", Constants.NBT.TAG_STRING);
            for (int i = 0; i < in.tagCount(); i++) {
                sherds.appendTag(new NBTTagString(today(in.getStringTagAt(i), 0)));
            }
            out.setTag("sherds", sherds);
        }
        for (String key : AS_IS) {
            if (out.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                todayNames(out.getCompoundTag(key));
            }
        }
        if (raw.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
            out.setString("LootTable", ModernPalette.modernLootTable(raw.getString("LootTable")));
        }
        if (raw.hasKey("BurnTime") && raw.hasKey("CookTime")) {
            out.setInteger("lit_time_remaining", raw.getInteger("BurnTime"));
            out.setInteger("cooking_time_spent", raw.getInteger("CookTime"));
            out.setInteger("cooking_total_time", raw.getInteger("CookTimeTotal"));
            if (te instanceof TileEntityFurnace) {
                out.setInteger("lit_total_time", ((TileEntityFurnace) te).getField(1));
            }
            if (forge.hasKey(SMELTED, Constants.NBT.TAG_LIST)) {
                out.setTag("RecipesUsed", smelted(forge.getTagList(SMELTED, Constants.NBT.TAG_COMPOUND)));
            }
        }
        ownFields(te, raw, forge, out);
        if (raw.hasKey("Bees", Constants.NBT.TAG_LIST)) {
            bees(raw, out);
        }
        if (raw.hasKey("LastOutput", Constants.NBT.TAG_STRING)) {
            out.setTag("LastOutput", TextNbt.text(raw.getString("LastOutput")));
        }
        return out;
    }

    /** The fields only one kind of block entity has. */
    private static void ownFields(TileEntity te, NBTTagCompound raw, NBTTagCompound forge, NBTTagCompound out) {
        if (te instanceof TileEntitySign) {
            sign(raw, out);
        } else if (te instanceof TileEntityBeacon) {
            ModernNbt.effect(out, "Primary", "primary_effect", true);
            ModernNbt.effect(out, "Secondary", "secondary_effect", true);
        } else if (te instanceof TileEntityEndGateway && raw.hasKey("ExitPortal", Constants.NBT.TAG_COMPOUND)) {
            out.setTag("exit_portal", position(raw.getCompoundTag("ExitPortal")));
        } else if (te instanceof TileEntityBanner && raw.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
            NBTTagList legacy = raw.getTagList("Patterns", Constants.NBT.TAG_COMPOUND);
            out.setTag("patterns", patternsView(legacy));
            // 1.13 to 1.20.4 number the colors the other way round.
            NBTTagList older = legacy.copy();
            for (int i = 0; i < older.tagCount(); i++) {
                NBTTagCompound p = older.getCompoundTagAt(i);
                p.setInteger("Color", EnumDyeColor.byDyeDamage(p.getInteger("Color") & 15).getMetadata());
            }
            out.setTag("Patterns", older);
        } else if (te instanceof TileEntitySkull) {
            NBTBase profile = ModernNbt.profile(raw.hasKey("Owner", Constants.NBT.TAG_COMPOUND) ? raw.getCompoundTag("Owner") : null,
                    raw.getString("ExtraType"));
            if (profile != null) {
                out.setTag("profile", profile);
            }
            if (forge.hasKey(HEAD_NAME, Constants.NBT.TAG_STRING)) {
                out.setTag("custom_name", Texts.ofLegacy(forge.getString(HEAD_NAME)));
            }
        } else if (te instanceof TileEntityJukebox) {
            NBTTagCompound clock = forge.getCompoundTag(JUKEBOX);
            if (clock.getBoolean("IsPlaying")) {
                out.setLong("ticks_since_song_started", clock.getLong("TickCount") - clock.getLong("RecordStartTick"));
            }
            if (forge.hasKey(PLAYLIST)) {
                out.setInteger("playlist_position", forge.getInteger(PLAYLIST));
            }
        } else if (te instanceof TileEntityMobSpawner) {
            ModernNbt.spawner(raw, new ModernExport.Notes());
            for (String key : new String[] {"SpawnData", "SpawnPotentials"}) {
                if (raw.hasKey(key)) {
                    out.setTag(key, raw.getTag(key));
                }
            }
        } else if (te instanceof TileEntityPiston) {
            IBlockState s = Block.getBlockById(raw.getInteger("blockId")).getStateFromMeta(raw.getInteger("blockData"));
            Map<String, String> props = new LinkedHashMap<String, String>();
            NBTTagCompound state = new NBTTagCompound();
            state.setString("Name", ResourceIds.full(Flattening.parse(ModernExport.modernStateText(s, s), props)));
            if (!props.isEmpty()) {
                NBTTagCompound p = new NBTTagCompound();
                for (Map.Entry<String, String> e : props.entrySet()) {
                    p.setString(e.getKey(), e.getValue());
                }
                state.setTag("Properties", p);
            }
            out.setTag("blockState", state);
        }
    }

    private static String today(String id, int meta) {
        Item item = Item.getByNameOrId(id);
        return item == null ? id : ResourceIds.full(ModernItems.todayName(item, meta));
    }

    /** The items and mobs in a vault's or trial spawner's data under today's names. */
    private static void todayNames(NBTTagCompound tag) {
        for (String key : new ArrayList<String>(tag.getKeySet())) {
            NBTBase value = tag.getTag(key);
            if (value instanceof NBTTagCompound) {
                todayNames((NBTTagCompound) value);
                NBTTagCompound c = (NBTTagCompound) value;
                if ("entity".equals(key) && c.hasKey("id", Constants.NBT.TAG_STRING)) {
                    c.setString("id", ModernNbt.entityId(c.getString("id")));
                } else if (c.hasKey("id", Constants.NBT.TAG_STRING) && c.hasKey("count")) {
                    c.setString("id", today(c.getString("id"), c.getInteger("Damage")));
                }
            } else if (value instanceof NBTTagList) {
                for (NBTBase e : (NBTTagList) value) {
                    if (e instanceof NBTTagCompound) {
                        todayNames((NBTTagCompound) e);
                        NBTTagCompound c = (NBTTagCompound) e;
                        if (c.hasKey("id", Constants.NBT.TAG_STRING) && c.hasKey("count")) {
                            c.setString("id", today(c.getString("id"), c.getInteger("Damage")));
                        }
                    }
                }
            }
        }
    }

    private static NBTTagIntArray position(NBTTagCompound pos) {
        return new NBTTagIntArray(new int[] {pos.getInteger("X"), pos.getInteger("Y"), pos.getInteger("Z")});
    }

    private static NBTTagCompound smelted(NBTTagList legacy) {
        NBTTagCompound out = new NBTTagCompound();
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound e = legacy.getCompoundTagAt(i);
            String recipe = e.getString("recipe");
            if (recipe.isEmpty()) {
                Item item = Item.getByNameOrId(e.getString("id"));
                recipe = item == null ? null : ModernItems.todayName(item, e.getInteger("Damage"));
            }
            if (recipe != null) {
                out.setInteger(recipe, e.getInteger("Count"));
            }
        }
        return out;
    }

    private static NBTTagList patternsView(NBTTagList legacy) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound p = legacy.getCompoundTagAt(i);
            String pattern = BannerPatterns.idOfHash(p.getString("Pattern"));
            if (pattern != null) {
                NBTTagCompound layer = new NBTTagCompound();
                layer.setString("pattern", pattern);
                layer.setString("color", ModernNbt.color(EnumDyeColor.byDyeDamage(p.getInteger("Color") & 15)));
                out.appendTag(layer);
            }
        }
        return out;
    }

    private static void sign(NBTTagCompound raw, NBTTagCompound out) {
        NBTTagCompound forge = raw.getCompoundTag("ForgeData");
        NBTTagCompound caps = raw.getCompoundTag("ForgeCaps");
        boolean both = caps.hasKey(SuppliedSigns.SIDES_KEY, Constants.NBT.TAG_COMPOUND);
        NBTTagCompound sides = caps.getCompoundTag(SuppliedSigns.SIDES_KEY);
        String[] front = new String[4];
        for (int i = 0; i < 4; i++) {
            front[i] = raw.getString("Text" + (i + 1));
        }
        out.setTag("front_text", side(front, forge.getString(SuppliedSigns.COLOR_KEY),
                forge.getBoolean(GLOWING) || sides.getCompoundTag("front_text").getBoolean("has_glowing_text")));
        if (both) {
            NBTTagCompound back = sides.getCompoundTag("back_text");
            NBTTagList messages = back.getTagList("messages", Constants.NBT.TAG_STRING);
            String[] lines = new String[4];
            for (int i = 0; i < 4; i++) {
                lines[i] = i < messages.tagCount() ? messages.getStringTagAt(i) : "";
            }
            out.setTag("back_text", side(lines, back.getString("color"), back.getBoolean("has_glowing_text")));
            out.setBoolean("is_waxed", sides.getBoolean("is_waxed"));
        }
    }

    /** One side of a sign; a list of texts and strings is written as texts, since a 1.12.2 list holds one type. */
    private static NBTTagCompound side(String[] json, String color, boolean glowing) {
        NBTBase[] lines = new NBTBase[4];
        boolean compound = false;
        for (int i = 0; i < 4; i++) {
            lines[i] = TextNbt.text(json[i]);
            compound |= lines[i] instanceof NBTTagCompound;
        }
        NBTTagList messages = new NBTTagList();
        for (NBTBase line : lines) {
            messages.appendTag(compound ? TextNbt.asCompound(line) : line);
        }
        NBTTagCompound side = new NBTTagCompound();
        side.setTag("messages", messages);
        side.setString("color", color.isEmpty() ? "black" : color);
        side.setBoolean("has_glowing_text", glowing);
        return side;
    }

    private static void bees(NBTTagCompound raw, NBTTagCompound out) {
        NBTTagList in = raw.getTagList("Bees", Constants.NBT.TAG_COMPOUND);
        NBTTagList bees = new NBTTagList();
        for (int i = 0; i < in.tagCount(); i++) {
            NBTTagCompound b = in.getCompoundTagAt(i);
            NBTTagCompound o = new NBTTagCompound();
            NBTTagCompound entity = EntityNbt.toModern(b.getCompoundTag("EntityData"));
            if (entity.hasKey("id", Constants.NBT.TAG_STRING)) {
                entity.setString("id", ModernNbt.entityId(entity.getString("id")));
            }
            o.setTag("entity_data", entity);
            o.setInteger("ticks_in_hive", b.getInteger("TicksInHive"));
            o.setInteger("min_ticks_in_hive", b.getInteger("MinOccupationTicks"));
            bees.appendTag(o);
        }
        out.setTag("bees", bees);
        if (raw.hasKey("FlowerPos", Constants.NBT.TAG_COMPOUND)) {
            out.setTag("flower_pos", position(raw.getCompoundTag("FlowerPos")));
        }
    }
}
