package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.datapack.registry.BannerPatterns;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 1.12.2's tile entity, item stack and entity NBT in today's form (26.3), for {@link ModernExport}. Since 1.6.0.
 *
 * <p>What changes, with the version that changed it:
 * <ul>
 * <li>item stacks: {@code Count} byte to {@code count} int, metadata into the id (1.13), the {@code tag} into
 * {@code components} (1.20.5): {@code damage}, {@code custom_name}, {@code lore}, {@code enchantments} (a plain map,
 * 1.21.5), {@code stored_enchantments}, {@code unbreakable}, {@code repair_cost}, {@code dyed_color},
 * {@code potion_contents}, {@code written_book_content}, {@code writable_book_content}, {@code profile},
 * {@code banner_patterns}, {@code base_color}, {@code map_id}; spawn eggs by entity (1.13). Everything else in
 * {@code tag} goes into {@code custom_data};</li>
 * <li>text: 1.12.2's JSON strings to NBT text (1.21.5), {@code clickEvent} and {@code hoverEvent} to
 * {@code click_event} and {@code hover_event};</li>
 * <li>signs: {@code Text1}..{@code Text4} to {@code front_text} (1.20); banners: {@code Patterns} to {@code patterns}
 * with pattern and color names (1.20.5), the base color into the block name (1.13); skulls: {@code Owner} to
 * {@code profile}; spawners: {@code SpawnData} and {@code SpawnPotentials} as 1.18 has them; furnaces' timers (1.21.4);
 * beacons' effects by name (1.20.2); end gateways' {@code exit_portal}; locks as item predicates (1.21.2);
 * tile positions dropped, as today's templates drop them;</li>
 * <li>entities: renamed ids (1.13's and later), {@code UUID} as four ints (1.16), {@code equipment} (1.21.5), a
 * painting's {@code variant}, {@code facing} and {@code block_pos}, villager professions (1.14).</li>
 * </ul>
 */
public final class ModernNbt {

    static final Map<String, String> ENTITY_RENAMES = new HashMap<String, String>();
    private static final Map<String, String> BANNER_PATTERNS = new HashMap<String, String>();
    private static final Map<String, String> TILE_RENAMES = new HashMap<String, String>();
    private static final String[][] VILLAGERS = {
            {"farmer", "fisherman", "shepherd", "fletcher"}, {"librarian", "cartographer"}, {"cleric"},
            {"armorer", "weaponsmith", "toolsmith"}, {"butcher", "leatherworker"}, {"nitwit"}};

    static {
        String[][] entities = {
                {"zombie_pigman", "zombified_piglin"}, {"snowman", "snow_golem"}, {"villager_golem", "iron_golem"},
                {"evocation_illager", "evoker"}, {"vindication_illager", "vindicator"}, {"illusion_illager", "illusioner"},
                {"ender_crystal", "end_crystal"}, {"xp_orb", "experience_orb"}, {"xp_bottle", "experience_bottle"},
                {"eye_of_ender_signal", "eye_of_ender"}, {"fireworks_rocket", "firework_rocket"},
                {"commandblock_minecart", "command_block_minecart"}, {"evocation_fangs", "evoker_fangs"},
                {"potion", "splash_potion"}, {"boat", "oak_boat"}};
        for (String[] e : entities) {
            ENTITY_RENAMES.put("minecraft:" + e[0], "minecraft:" + e[1]);
        }
        String[][] patterns = {
                {"b", "base"}, {"bl", "square_bottom_left"}, {"br", "square_bottom_right"}, {"tl", "square_top_left"},
                {"tr", "square_top_right"}, {"bs", "stripe_bottom"}, {"ts", "stripe_top"}, {"ls", "stripe_left"},
                {"rs", "stripe_right"}, {"cs", "stripe_center"}, {"ms", "stripe_middle"}, {"drs", "stripe_downright"},
                {"dls", "stripe_downleft"}, {"ss", "small_stripes"}, {"cr", "cross"}, {"sc", "straight_cross"},
                {"bt", "triangle_bottom"}, {"tt", "triangle_top"}, {"bts", "triangles_bottom"}, {"tts", "triangles_top"},
                {"ld", "diagonal_left"}, {"rd", "diagonal_up_right"}, {"lud", "diagonal_up_left"}, {"rud", "diagonal_right"},
                {"mc", "circle"}, {"mr", "rhombus"}, {"vh", "half_vertical"}, {"hh", "half_horizontal"},
                {"vhr", "half_vertical_right"}, {"hhb", "half_horizontal_bottom"}, {"bo", "border"}, {"cbo", "curly_border"},
                {"gra", "gradient"}, {"gru", "gradient_up"}, {"bri", "bricks"}, {"sku", "skull"}, {"cre", "creeper"},
                {"flo", "flower"}, {"moj", "mojang"}, {"glb", "globe"}, {"pig", "piglin"}};
        for (String[] p : patterns) {
            BANNER_PATTERNS.put(p[0], "minecraft:" + p[1]);
        }
        TILE_RENAMES.put("minecraft:noteblock", null);
        TILE_RENAMES.put("minecraft:flower_pot", null);
        TILE_RENAMES.put("minecraft:bed", null);
        TILE_RENAMES.put("backportcore:jigsaw", "minecraft:jigsaw");
    }

    private ModernNbt() {
    }

    /** @return today's type of an entity ({@code minecraft:player}); a backport's mob goes by vanilla's name. Since 1.9.0. */
    public static String todayEntity(Entity entity) {
        if (entity instanceof EntityPlayer) {
            return "minecraft:player";
        }
        ResourceLocation id = EntityList.getKey(entity);
        if (id == null) {
            return "minecraft:pig";
        }
        String today = ENTITY_RENAMES.get(id.toString());
        if (today != null) {
            return today;
        }
        String back = ModernPalette.entity("minecraft:" + id.getPath());
        return id.toString().equals(back) ? "minecraft:" + id.getPath() : id.toString();
    }

    /** Today's color name: {@code silver} is {@code light_gray}. */
    static String color(EnumDyeColor color) {
        return color == EnumDyeColor.SILVER ? "light_gray" : color.getName();
    }

    /**
     * @param modernBlock today's name of the block the tile entity sits in
     * @return today's block entity NBT, or null for a block that has none today (note blocks, flower pots, beds)
     */
    @Nullable
    static NBTTagCompound blockEntity(String modernBlock, NBTTagCompound legacy, ModernExport.Notes notes) {
        String legacyId = ResourceIds.full(legacy.getString("id"));
        String id = blockEntityId(modernBlock, legacyId);
        if (id == null) {
            return null;
        }
        NBTTagCompound t = legacy.copy();
        t.removeTag("x");
        t.removeTag("y");
        t.removeTag("z");
        t.removeTag("id");
        t.removeTag("ForgeData");
        t.removeTag("ForgeCaps");
        if (t.getCompoundTag("Items").hasKey("Items", Constants.NBT.TAG_LIST)) {
            t.setTag("Items", t.getCompoundTag("Items").getTag("Items")); // a backport's slots (chiseled bookshelf)
        }
        ItemNbt.convertItems(t, notes);
        lock(t);
        if (t.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
            t.setString("LootTable", ModernPalette.modernLootTable(t.getString("LootTable")));
        }
        switch (id) {
            case "minecraft:sign":
                sign(t);
                break;
            case "minecraft:banner":
                t.removeTag("Base");
                if (t.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
                    t.setTag("patterns", patterns(t.getTagList("Patterns", Constants.NBT.TAG_COMPOUND)));
                    t.removeTag("Patterns");
                }
                break;
            case "minecraft:skull":
                skull(t);
                break;
            case "minecraft:mob_spawner":
                spawner(t, notes);
                break;
            case "minecraft:furnace":
                renameInt(t, "BurnTime", "lit_time_remaining");
                renameInt(t, "CookTime", "cooking_time_spent");
                renameInt(t, "CookTimeTotal", "cooking_total_time");
                t.setInteger("lit_total_time", t.getInteger("lit_time_remaining"));
                break;
            case "minecraft:brewing_stand":
                renameInt(t, "BrewTime", "BrewTime");
                renameInt(t, "Fuel", "Fuel");
                break;
            case "minecraft:beacon":
                effect(t, "Primary", "primary_effect");
                effect(t, "Secondary", "secondary_effect");
                break;
            case "minecraft:end_gateway":
                if (t.hasKey("ExitPortal", Constants.NBT.TAG_COMPOUND)) {
                    NBTTagCompound e = t.getCompoundTag("ExitPortal");
                    t.setTag("exit_portal", new NBTTagIntArray(new int[] {e.getInteger("X"), e.getInteger("Y"), e.getInteger("Z")}));
                    t.removeTag("ExitPortal");
                }
                break;
            case "minecraft:jukebox":
                t.removeTag("Record");
                break;
            case "minecraft:command_block":
                t.removeTag("CommandStats");
                if (t.hasKey("LastOutput", Constants.NBT.TAG_STRING)) {
                    t.setTag("LastOutput", TextNbt.text(t.getString("LastOutput")));
                }
                break;
            case "minecraft:jigsaw":
                if (t.hasKey("final_state", Constants.NBT.TAG_STRING)) {
                    t.setString("final_state", ModernExport.stateText(t.getString("final_state")));
                }
                if (!t.hasKey("joint", Constants.NBT.TAG_STRING)) {
                    t.setString("joint", "rollable");
                }
                break;
            default:
                break;
        }
        // Today's tag is written with its id first; NBT compounds keep no order, so only the id is set here.
        t.setString("id", id);
        return t;
    }

    /** 1.12.2's lock is the name of the key; today's is a test of the item. */
    private static void lock(NBTTagCompound t) {
        if (t.hasKey("Lock", Constants.NBT.TAG_STRING)) {
            String lock = t.getString("Lock");
            t.removeTag("Lock");
            if (!lock.isEmpty()) {
                NBTTagCompound components = new NBTTagCompound();
                components.setString("minecraft:custom_name", lock);
                NBTTagCompound predicate = new NBTTagCompound();
                predicate.setTag("components", components);
                t.setTag("lock", predicate);
            }
        }
    }

    /** A head's owner as today's {@code profile}. */
    private static void skull(NBTTagCompound t) {
        NBTBase profile = profile(t.hasKey("Owner", Constants.NBT.TAG_COMPOUND) ? t.getCompoundTag("Owner") : null,
                t.getString("ExtraType"));
        t.removeTag("SkullType");
        t.removeTag("Rot");
        t.removeTag("Owner");
        t.removeTag("ExtraType");
        if (profile != null) {
            t.setTag("profile", profile);
        }
    }

    @Nullable
    private static String blockEntityId(String modernBlock, String legacyId) {
        if (TILE_RENAMES.containsKey(legacyId)) {
            return TILE_RENAMES.get(legacyId);
        }
        String path = new ResourceLocation(legacyId).getPath();
        boolean vanillaBlock = modernBlock.startsWith("minecraft:");
        if ("minecraft:trapped_chest".equals(modernBlock)) {
            return "minecraft:trapped_chest";
        }
        if (vanillaBlock && ModernIds.has("block_entity", "minecraft:" + path)) {
            return "minecraft:" + path;
        }
        String blockPath = new ResourceLocation(modernBlock).getPath();
        if (vanillaBlock && ModernIds.has("block_entity", "minecraft:" + blockPath)) {
            return "minecraft:" + blockPath;
        }
        if (vanillaBlock && legacyId.startsWith("minecraft:")) {
            // A 1.12.2 tile entity today's block no longer has.
            return null;
        }
        return legacyId;
    }

    /** {@code Text1}..{@code Text4} to today's {@code front_text}; the back is empty, the sign unwaxed. */
    private static void sign(NBTTagCompound t) {
        NBTBase[] lines = new NBTBase[4];
        boolean compound = false;
        for (int i = 0; i < 4; i++) {
            lines[i] = TextNbt.text(t.getString("Text" + (i + 1)));
            compound |= lines[i] instanceof NBTTagCompound;
            t.removeTag("Text" + (i + 1));
        }
        t.removeTag("CommandStats");
        NBTTagList messages = new NBTTagList();
        for (NBTBase line : lines) {
            messages.appendTag(compound ? TextNbt.asCompound(line) : line);
        }
        t.setTag("front_text", signText(messages));
        t.setTag("back_text", signText(ModernExport.strings("", "", "", "")));
        t.setByte("is_waxed", (byte) 0);
    }

    private static NBTTagCompound signText(NBTTagList messages) {
        NBTTagCompound side = new NBTTagCompound();
        side.setTag("messages", messages);
        side.setString("color", "black");
        side.setByte("has_glowing_text", (byte) 0);
        return side;
    }

    static NBTTagList patterns(NBTTagList legacy) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound p = legacy.getCompoundTagAt(i);
            String pattern = BANNER_PATTERNS.get(p.getString("Pattern"));
            if (pattern == null) {
                pattern = BannerPatterns.idOfHash(p.getString("Pattern"));
            }
            if (pattern == null) {
                continue;
            }
            NBTTagCompound layer = new NBTTagCompound();
            layer.setString("pattern", pattern);
            layer.setString("color", color(EnumDyeColor.byDyeDamage(p.getInteger("Color"))));
            out.appendTag(layer);
        }
        return out;
    }

    /** 1.12.2's {@code Owner} (or {@code SkullOwner}) to today's {@code profile}: a bare name, or name, id and properties. */
    @Nullable
    static NBTBase profile(@Nullable NBTTagCompound owner, String extraType) {
        if (owner == null) {
            return extraType.isEmpty() ? null : new NBTTagString(extraType);
        }
        String name = owner.getString("Name");
        boolean hasId = owner.hasKey("Id", Constants.NBT.TAG_STRING) && !owner.getString("Id").isEmpty();
        NBTTagCompound props = owner.getCompoundTag("Properties");
        if (!hasId && props.getKeySet().isEmpty()) {
            return name.isEmpty() ? null : new NBTTagString(name);
        }
        NBTTagCompound out = new NBTTagCompound();
        if (!name.isEmpty()) {
            out.setString("name", name);
        }
        if (hasId) {
            try {
                out.setTag("id", uuid(UUID.fromString(owner.getString("Id"))));
            } catch (IllegalArgumentException ignored) {
                // A malformed id: the name finds the player.
            }
        }
        NBTTagList list = new NBTTagList();
        for (String key : props.getKeySet()) {
            NBTTagList values = props.getTagList(key, Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < values.tagCount(); i++) {
                NBTTagCompound v = values.getCompoundTagAt(i);
                NBTTagCompound p = new NBTTagCompound();
                p.setString("name", key);
                p.setString("value", v.getString("Value"));
                if (v.hasKey("Signature")) {
                    p.setString("signature", v.getString("Signature"));
                }
                list.appendTag(p);
            }
        }
        if (list.tagCount() > 0) {
            out.setTag("properties", list);
        }
        return out;
    }

    /** A spawner's 1.12.2 data under today's names, in place. Since 1.9.0. */
    public static void spawner(NBTTagCompound t) {
        spawner(t, new ModernExport.Notes());
    }

    static void spawner(NBTTagCompound t, ModernExport.Notes notes) {
        if (t.hasKey("SpawnData", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound entity = spawnEntity(t.getCompoundTag("SpawnData"), notes);
            NBTTagCompound data = new NBTTagCompound();
            data.setTag("entity", entity);
            rules(t.getCompoundTag("SpawnData"), data);
            t.setTag("SpawnData", data);
        }
        if (t.hasKey("SpawnPotentials", Constants.NBT.TAG_LIST)) {
            NBTTagList legacy = t.getTagList("SpawnPotentials", Constants.NBT.TAG_COMPOUND);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < legacy.tagCount(); i++) {
                NBTTagCompound p = legacy.getCompoundTagAt(i);
                NBTTagCompound data = new NBTTagCompound();
                data.setTag("entity", spawnEntity(p.getCompoundTag("Entity"), notes));
                rules(p.getCompoundTag("Entity"), data);
                NBTTagCompound entry = new NBTTagCompound();
                entry.setTag("data", data);
                entry.setInteger("weight", Math.max(1, p.getInteger("Weight")));
                out.appendTag(entry);
            }
            t.setTag("SpawnPotentials", out);
        }
    }

    private static void rules(NBTTagCompound mob, NBTTagCompound data) {
        NBTTagCompound rules = SpawnRules.of(mob);
        if (rules != null) {
            data.setTag("custom_spawn_rules", rules);
        }
    }

    private static NBTTagCompound spawnEntity(NBTTagCompound legacy, ModernExport.Notes notes) {
        NBTTagCompound e = entity(legacy, notes);
        if (e != null) {
            return e;
        }
        NBTTagCompound pig = new NBTTagCompound();
        pig.setString("id", "minecraft:pig");
        return pig;
    }

    private static void effect(NBTTagCompound t, String from, String to) {
        effect(t, from, to, false);
    }

    static void effect(NBTTagCompound t, String from, String to, boolean keep) {
        if (!t.hasKey(from)) {
            return;
        }
        Potion p = Potion.getPotionById(t.getInteger(from));
        if (!keep) {
            t.removeTag(from);
        }
        if (p != null && p.getRegistryName() != null) {
            t.setString(to, p.getRegistryName().toString());
        }
    }

    private static void renameInt(NBTTagCompound t, String from, String to) {
        if (t.hasKey(from, Constants.NBT.TAG_ANY_NUMERIC)) {
            int v = t.getInteger(from);
            t.removeTag(from);
            t.setInteger(to, v);
        }
    }

    /** Today's potted plant for a 1.12.2 flower pot's {@code Item} and {@code Data}; {@code minecraft:flower_pot} if empty or unknown. */
    static String pottedName(NBTTagCompound tile) {
        Item item = tile.hasKey("Item", Constants.NBT.TAG_STRING) ? Item.getByNameOrId(tile.getString("Item"))
                : Item.getItemById(tile.getInteger("Item"));
        if (item == null || item.getRegistryName() == null) {
            return "minecraft:flower_pot";
        }
        String path = item.getRegistryName().getPath();
        int data = tile.getInteger("Data");
        String plant;
        switch (path) {
            case "sapling":
                plant = new String[] {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"}[Math.max(0, Math.min(5, data))] + "_sapling";
                break;
            case "tallgrass":
                plant = data == 2 ? "fern" : null;
                break;
            case "yellow_flower":
                plant = "dandelion";
                break;
            case "red_flower":
                plant = new String[] {"poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip",
                        "pink_tulip", "oxeye_daisy"}[Math.max(0, Math.min(8, data))];
                break;
            case "deadbush":
                plant = "dead_bush";
                break;
            case "red_mushroom":
            case "brown_mushroom":
            case "cactus":
                plant = path;
                break;
            default:
                plant = null;
                break;
        }
        return plant == null ? "minecraft:flower_pot" : "minecraft:potted_" + plant;
    }

    /** @return today's id of a 1.12.2 entity id ({@code villager_golem} is {@code iron_golem}) */
    static String entityId(String legacy) {
        String id = ResourceIds.full(legacy);
        return ENTITY_RENAMES.containsKey(id) ? ENTITY_RENAMES.get(id) : id;
    }

    /** @return today's entity NBT, or null for an entity today's game does not have (logged) */
    @Nullable
    static NBTTagCompound entity(NBTTagCompound legacy, ModernExport.Notes notes) {
        if (legacy.getString("id").isEmpty()) {
            // Nothing 1.12.2 could spawn again either (an entity saved without its id).
            return null;
        }
        String legacyId = ResourceIds.full(legacy.getString("id"));
        String id = ENTITY_RENAMES.containsKey(legacyId) ? ENTITY_RENAMES.get(legacyId) : legacyId;
        if ("minecraft:oak_boat".equals(id) && legacy.hasKey("Type", Constants.NBT.TAG_STRING)) {
            String wood = legacy.getString("Type");
            id = "minecraft:" + wood + "_boat";
        }
        if (!ModernIds.has("entity", id)) {
            notes.add("Entity " + legacyId + " has no counterpart in " + ModernIds.version() + ": left out");
            return null;
        }
        NBTTagCompound t = legacy.copy();
        t.setString("id", id);
        t.removeTag("ForgeData");
        t.removeTag("ForgeCaps");
        t.removeTag("Attributes");
        t.removeTag("Dimension");
        if (t.hasKey("UUIDMost") && t.hasKey("UUIDLeast")) {
            t.setTag("UUID", uuid(new UUID(t.getLong("UUIDMost"), t.getLong("UUIDLeast"))));
            t.removeTag("UUIDMost");
            t.removeTag("UUIDLeast");
        }
        t.removeTag("Type");
        ItemNbt.convertItems(t, notes);
        equipment(t, notes);
        effects(t);
        if (t.hasKey("TileX")) {
            t.setTag("block_pos", new NBTTagIntArray(new int[] {t.getInteger("TileX"), t.getInteger("TileY"), t.getInteger("TileZ")}));
            t.removeTag("TileX");
            t.removeTag("TileY");
            t.removeTag("TileZ");
        }
        switch (id) {
            case "minecraft:painting":
                if (t.hasKey("Motive", Constants.NBT.TAG_STRING)) {
                    t.setString("variant", "minecraft:" + snake(t.getString("Motive")));
                    t.removeTag("Motive");
                }
                if (t.hasKey("Facing")) {
                    t.setByte("facing", t.getByte("Facing"));
                    t.removeTag("Facing");
                }
                break;
            case "minecraft:item_frame":
                if (t.hasKey("Facing")) {
                    // 1.12.2's frames hang on walls only, by horizontal index; today's by 3D index.
                    int[] to3d = {3, 4, 2, 5};
                    t.setByte("Facing", (byte) to3d[t.getByte("Facing") & 3]);
                }
                break;
            case "minecraft:villager":
                villager(t, notes);
                break;
            default:
                break;
        }
        if (t.hasKey("Passengers", Constants.NBT.TAG_LIST)) {
            NBTTagList passengers = t.getTagList("Passengers", Constants.NBT.TAG_COMPOUND);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < passengers.tagCount(); i++) {
                NBTTagCompound p = entity(passengers.getCompoundTagAt(i), notes);
                if (p != null) {
                    out.appendTag(p);
                }
            }
            t.setTag("Passengers", out);
        }
        return t;
    }

    private static void equipment(NBTTagCompound t, ModernExport.Notes notes) {
        NBTTagCompound equipment = new NBTTagCompound();
        String[][] slots = {{"ArmorItems", "feet", "legs", "chest", "head"}, {"HandItems", "mainhand", "offhand"}};
        for (String[] slot : slots) {
            if (!t.hasKey(slot[0], Constants.NBT.TAG_LIST)) {
                continue;
            }
            NBTTagList list = t.getTagList(slot[0], Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < list.tagCount() && i + 1 < slot.length; i++) {
                NBTTagCompound s = ItemNbt.item(list.getCompoundTagAt(i), notes);
                if (s != null) {
                    equipment.setTag(slot[i + 1], s);
                }
            }
            t.removeTag(slot[0]);
        }
        t.removeTag("ArmorDropChances");
        t.removeTag("HandDropChances");
        if (!equipment.getKeySet().isEmpty()) {
            t.setTag("equipment", equipment);
        }
    }

    private static void effects(NBTTagCompound t) {
        if (!t.hasKey("ActiveEffects", Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList legacy = t.getTagList("ActiveEffects", Constants.NBT.TAG_COMPOUND);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound e = legacy.getCompoundTagAt(i);
            Potion p = Potion.getPotionById(e.getByte("Id") & 255);
            if (p == null || p.getRegistryName() == null) {
                continue;
            }
            NBTTagCompound m = new NBTTagCompound();
            m.setString("id", p.getRegistryName().toString());
            m.setByte("amplifier", e.getByte("Amplifier"));
            m.setInteger("duration", e.getInteger("Duration"));
            m.setByte("ambient", (byte) (e.getBoolean("Ambient") ? 1 : 0));
            m.setByte("show_particles", (byte) (!e.hasKey("ShowParticles") || e.getBoolean("ShowParticles") ? 1 : 0));
            out.appendTag(m);
        }
        t.removeTag("ActiveEffects");
        t.setTag("active_effects", out);
    }

    /**
     * 1.14's VillagerData from a 1.12.2 villager's NBT: profession from profession and career, level from career
     * level, type from Villager Backport's data when it has one (else plains). Since 1.9.0.
     */
    public static NBTTagCompound villagerData(NBTTagCompound t) {
        int profession = t.getInteger("Profession");
        int career = Math.max(1, t.getInteger("Career"));
        String name = "none";
        if (profession >= 0 && profession < VILLAGERS.length) {
            String[] careers = VILLAGERS[profession];
            name = careers[Math.min(careers.length, career) - 1];
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setString("profession", "minecraft:" + name);
        data.setInteger("level", Math.max(1, Math.min(5, t.getInteger("CareerLevel"))));
        String type = t.getCompoundTag("ForgeData").getCompoundTag(ModIds.VILLAGE_AND_PILLAGE).getString("Type");
        data.setString("type", "minecraft:" + (type.isEmpty() ? "plains" : type));
        return data;
    }

    /**
     * {@link #villagerData} read backwards: today's {@code VillagerData} as 1.12.2's profession, career and level, and
     * Village &amp; Pillage's type, written into {@code out}. A mason is no 1.12.2 villager, nor are data packs' own
     * professions: they, and {@code none}, are a farmer with no career. Since 1.9.0.
     */
    public static void legacyVillager(NBTTagCompound data, NBTTagCompound out) {
        String name = ResourceIds.of(data.getString("profession")).getPath();
        int profession = 0;
        int career = 0;
        for (int p = 0; p < VILLAGERS.length; p++) {
            for (int c = 0; c < VILLAGERS[p].length; c++) {
                if (VILLAGERS[p][c].equals(name)) {
                    profession = p;
                    career = c + 1;
                }
            }
        }
        out.removeTag("VillagerData");
        out.setInteger("Profession", profession);
        out.setString("ProfessionName", new String[] {"minecraft:farmer", "minecraft:librarian", "minecraft:priest",
                "minecraft:smith", "minecraft:butcher", "minecraft:nitwit"}[profession]);
        out.setInteger("Career", career);
        out.setInteger("CareerLevel", career == 0 ? 0 : Math.max(1, Math.min(5, data.getInteger("level"))));
        String type = ResourceIds.of(data.getString("type")).getPath();
        if (!type.isEmpty()) {
            NBTTagCompound forge = out.getCompoundTag("ForgeData");
            NBTTagCompound own = forge.getCompoundTag(ModIds.VILLAGE_AND_PILLAGE);
            own.setString("Type", type);
            forge.setTag(ModIds.VILLAGE_AND_PILLAGE, own);
            out.setTag("ForgeData", forge);
        }
    }

    /** 1.14's VillagerData from 1.12.2's profession and career; trades' stacks converted. */
    private static void villager(NBTTagCompound t, ModernExport.Notes notes) {
        t.setTag("VillagerData", villagerData(t));
        t.removeTag("Profession");
        t.removeTag("Career");
        t.removeTag("CareerLevel");
        t.removeTag("ProfessionName");
        t.removeTag("Riches");
        if (t.hasKey("Offers", Constants.NBT.TAG_COMPOUND)) {
            NBTTagList recipes = t.getCompoundTag("Offers").getTagList("Recipes", Constants.NBT.TAG_COMPOUND);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < recipes.tagCount(); i++) {
                NBTTagCompound r = recipes.getCompoundTagAt(i).copy();
                boolean ok = true;
                for (String key : new String[] {"buy", "buyB", "sell"}) {
                    if (r.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                        NBTTagCompound s = ItemNbt.item(r.getCompoundTag(key), notes);
                        if (s == null) {
                            r.removeTag(key);
                            ok &= "buyB".equals(key);
                        } else {
                            r.setTag(key, s);
                        }
                    }
                }
                if (ok) {
                    out.appendTag(r);
                }
            }
            NBTTagCompound offers = new NBTTagCompound();
            offers.setTag("Recipes", out);
            t.setTag("Offers", offers);
        }
    }

    /** {@code SkullAndRoses} to {@code skull_and_roses}. */
    static String snake(String camel) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < camel.length(); i++) {
            char ch = camel.charAt(i);
            if (Character.isUpperCase(ch) && i > 0) {
                b.append('_');
            }
            b.append(Character.toLowerCase(ch));
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    static NBTTagIntArray uuid(UUID id) {
        long most = id.getMostSignificantBits();
        long least = id.getLeastSignificantBits();
        return new NBTTagIntArray(new int[] {(int) (most >> 32), (int) most, (int) (least >> 32), (int) least});
    }
}
