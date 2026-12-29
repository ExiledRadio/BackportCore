package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs: the item components codec ({@code datapack.component.Components}). Golden tests on Mojang's own
 * files (1.20.3's nbt, 1.20.5's and 1.21.5's components give the same 1.12.2 stack; a 1.21.5 recipe result, loot
 * function and item sub-predicate; 1.20.5 component tests), then each common component into 1.12.2 NBT, read back
 * and written again unchanged. Group {@code components} (also in {@code datapacks}).
 */
public final class ComponentTests {

    private static final PackFormat F1203 = PackFormat.of(26);
    private static final PackFormat F1205 = PackFormat.of(41);
    private static final PackFormat F1215 = PackFormat.of(71);

    /** The ominous banner's tag as 1.12.2 keeps it: dye damage colors, hash names, LocName, the "other" hide bit. */
    private static final String OMINOUS = "{BlockEntityTag:{Patterns:[{Pattern:\"mr\",Color:6},{Pattern:\"bs\",Color:7},"
            + "{Pattern:\"cs\",Color:8},{Pattern:\"bo\",Color:7},{Pattern:\"ms\",Color:0},{Pattern:\"hh\",Color:7},"
            + "{Pattern:\"mc\",Color:7},{Pattern:\"bo\",Color:0}]},HideFlags:32,display:{LocName:\"block.minecraft.ominous_banner\"}}";

    private ComponentTests() {
    }

    /** A trim pattern and material named as the vanilla ones, for Mojang's trial chamber equipment (Core alone has none). */
    public static void preInit() {
        ArmorTrims.registerPattern(new ResourceLocation("bcst_trim", "bolt"), () -> Item.getItemFromBlock(Blocks.BARRIER),
                new ResourceLocation("bcst_trim", "bolt"), false);
        ArmorTrims.registerMaterial(new ResourceLocation("bcst_trim", "copper"), s -> false, Collections::emptyList,
                new ResourceLocation("bcst_trim", "copper"), 0xB4684D);
    }

    public static void schedule() {
        then(1, "components: Mojang's files", world -> {
            mojang();
        });
        then(1, "components: each component, both ways", world -> {
            each();
            oldTag();
        });
    }

    // ---- Mojang's files

    private static void mojang() {
        JsonObject v1203 = file("1.20.3/voluntary_exile.json");
        JsonObject v1205 = file("1.20.5/voluntary_exile.json");
        JsonObject v1215 = file("1.21.5/voluntary_exile.json");
        ItemStack b1203 = Components.stack(v1203.getAsJsonObject("display").get("icon"), F1203);
        ItemStack b1205 = Components.stack(v1205.getAsJsonObject("display").get("icon"), F1205);
        ItemStack b1215 = Components.stack(v1215.getAsJsonObject("display").get("icon"), F1215);
        NBTTagCompound want = snbt(OMINOUS);
        for (Object[] c : new Object[][] {{"1.20.3 nbt", b1203}, {"1.20.5 components", b1205}, {"1.21.5 components", b1215}}) {
            ItemStack s = (ItemStack) c[1];
            NBTTagCompound tag = s.hasTagCompound() ? s.getTagCompound().copy() : new NBTTagCompound();
            tag.removeTag(Components.BAG);
            check("components: ominous banner from " + c[0], s.getItem() == Items.BANNER && s.getMetadata() == 15 && want.equals(tag),
                    s.getItem().getRegistryName() + "@" + s.getMetadata() + " " + s.getTagCompound());
        }
        NBTTagCompound bag = b1215.getSubCompound(Components.BAG);
        check("components: 1.21.5's rarity kept in the bag", bag != null && "uncommon".equals(bag.getString("minecraft:rarity")), bag);

        // The predicate on the raider's head: an exact components test.
        JsonObject head = v1205.getAsJsonObject("criteria").getAsJsonObject("voluntary_exile").getAsJsonObject("conditions")
                .getAsJsonArray("entity").get(0).getAsJsonObject().getAsJsonObject("predicate").getAsJsonObject("equipment")
                .getAsJsonObject("head");
        check("components: voluntary_exile head test takes the ominous banner", ModernLoot.itemMatches(head, b1205, F1205), head);
        check("components: voluntary_exile head test takes the 1.20.3 banner", ModernLoot.itemMatches(head, b1203, F1205));
        check("components: voluntary_exile head test refuses a plain white banner",
                !ModernLoot.itemMatches(head, new ItemStack(Items.BANNER, 1, 15), F1205));

        // 1.20.5: a wolf's body armor with no damage.
        JsonObject body = file("1.20.5/repair_wolf_armor.json").getAsJsonObject("criteria").getAsJsonObject("repair_wolf_armor")
                .getAsJsonObject("conditions").getAsJsonArray("entity").get(0).getAsJsonObject().getAsJsonObject("predicate")
                .getAsJsonObject("equipment").getAsJsonObject("body");
        JsonObject damageOnly = body.getAsJsonObject("components");
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = new ItemStack(Items.DIAMOND_SWORD, 1, 5);
        check("components: damage 0 test takes an undamaged item", Components.matches(sword, damageOnly, F1205));
        check("components: damage 0 test refuses a damaged one", !Components.matches(worn, damageOnly, F1205));

        // pot_decorations as a list of ids and as today's object by side: the same pot.
        JsonObject potList = new JsonParser().parse("{\"pot_decorations\":[\"minecraft:brick\",\"minecraft:diamond\",\"minecraft:brick\","
                + "\"minecraft:emerald\"]}").getAsJsonObject();
        JsonObject potSides = new JsonParser().parse("{\"pot_decorations\":{\"front\":{\"id\":\"minecraft:emerald\"},"
                + "\"left\":{\"id\":\"minecraft:diamond\"}}}").getAsJsonObject();
        NBTTagCompound fromList = Components.apply(new ItemStack(Items.BRICK), potList, F1215).getTagCompound();
        NBTTagCompound fromSides = Components.apply(new ItemStack(Items.BRICK), potSides, F1215).getTagCompound();
        check("components: pot_decorations by side reads as the list", fromList != null && fromList.equals(fromSides) && fromSides.toString().contains("minecraft:emerald"), fromSides);

        // 1.21.5: suspicious stew's recipe result.
        JsonElement result = file("1.21.5/suspicious_stew_from_allium.json").get("result");
        ItemStack stew = Components.stack(result, F1215);
        if (stew.isEmpty()) {
            // No suspicious stew without Village & Pillage: the same components on mushroom stew.
            stew = Components.apply(new ItemStack(Items.MUSHROOM_STEW), result.getAsJsonObject().getAsJsonObject("components"), F1215);
        }
        check("components: allium stew's effect as 1.14's Effects", snbt("{Effects:[{EffectId:12b,EffectDuration:60}]}").equals(stew.getTagCompound()),
                stew.getTagCompound());

        // 1.21.5: the trial chamber's bolt-trimmed armor, through the loot function.
        JsonObject fn = file("1.21.5/trial_chamber.json").getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries")
                .get(0).getAsJsonObject().getAsJsonObject("value").getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries")
                .get(0).getAsJsonObject().getAsJsonArray("functions").get(0).getAsJsonObject();
        ItemStack helmet = Components.apply(new ItemStack(Items.CHAINMAIL_HELMET), fn.getAsJsonObject("components"), F1215);
        check("components: trial chamber trim onto the registered pattern", snbt("{Trim:{pattern:\"bcst_trim:bolt\",material:\"bcst_trim:copper\"}}")
                .equals(helmet.getTagCompound()), fn + " -> " + helmet.getTagCompound());
        JsonObject back = Components.encode(helmet);
        check("components: trim reads back as today's ids", back.has("minecraft:trim")
                && "minecraft:bolt".equals(back.getAsJsonObject("minecraft:trim").get("pattern").getAsString())
                && "minecraft:copper".equals(back.getAsJsonObject("minecraft:trim").get("material").getAsString()), back);

        // 1.21.5: match_tool with the jukebox_playable sub-predicate.
        JsonObject tool = file("1.21.5/play_jukebox_in_meadows.json").getAsJsonObject("criteria").getAsJsonObject("play_jukebox_in_meadows")
                .getAsJsonObject("conditions").getAsJsonArray("location").get(1).getAsJsonObject().getAsJsonObject("predicate");
        check("components: jukebox_playable takes a music disc", ModernLoot.itemMatches(tool, new ItemStack(Items.RECORD_13), F1215));
        check("components: jukebox_playable refuses stone", !ModernLoot.itemMatches(tool, new ItemStack(Blocks.STONE), F1215));
    }

    // ---- each component

    private static void each() {
        // {component JSON, format major (0: today's), item, the 1.12.2 tag (SNBT), metadata or -1}
        Object[][] cases = {
                {"{\"minecraft:enchantments\":{\"minecraft:sharpness\":3}}", 71, Items.DIAMOND_SWORD, "{ench:[{id:16s,lvl:3s}]}", -1},
                {"{\"enchantments\":{\"levels\":{\"sweeping_edge\":2},\"show_in_tooltip\":false}}", 41, Items.DIAMOND_SWORD,
                        "{ench:[{id:22s,lvl:2s}],HideFlags:1}", -1},
                {"{\"minecraft:stored_enchantments\":{\"minecraft:mending\":1}}", 71, Items.ENCHANTED_BOOK, "{StoredEnchantments:[{id:70s,lvl:1s}]}", -1},
                {"{\"minecraft:damage\":12}", 71, Items.IRON_SWORD, null, 12},
                {"{\"minecraft:unbreakable\":{}}", 71, Items.IRON_SWORD, "{Unbreakable:1b}", -1},
                {"{\"minecraft:custom_name\":\"{\\\"text\\\":\\\"Hi\\\",\\\"color\\\":\\\"red\\\"}\"}", 41, Items.STICK, "{display:{Name:\"\u00a7cHi\"}}", -1},
                {"{\"minecraft:custom_name\":\"{not json\"}", 71, Items.STICK, "{display:{Name:\"{not json\"}}", -1},
                {"{\"minecraft:custom_name\":{\"text\":\"Plain\"}}", 71, Items.STICK, "{display:{Name:\"Plain\"}}", -1},
                {"{\"minecraft:lore\":[\"one\",{\"text\":\"two\"}]}", 71, Items.STICK, "{display:{Lore:[\"one\",\"two\"]}}", -1},
                {"{\"minecraft:dyed_color\":16711680}", 71, Items.LEATHER_HELMET, "{display:{color:16711680}}", -1},
                {"{\"minecraft:dyed_color\":{\"rgb\":255,\"show_in_tooltip\":true}}", 41, Items.LEATHER_HELMET, "{display:{color:255}}", -1},
                {"{\"minecraft:potion_contents\":{\"potion\":\"minecraft:strong_healing\"}}", 71, Items.POTIONITEM, "{Potion:\"minecraft:strong_healing\"}", -1},
                {"{\"minecraft:potion_contents\":{\"custom_color\":255,\"custom_effects\":[{\"id\":\"minecraft:speed\",\"amplifier\":1,\"duration\":200}]}}",
                        71, Items.POTIONITEM, "{CustomPotionColor:255,CustomPotionEffects:[{Id:1b,Amplifier:1b,Duration:200,Ambient:0b,ShowParticles:1b}]}", -1},
                {"{\"minecraft:attribute_modifiers\":[{\"type\":\"minecraft:attack_damage\",\"id\":\"bcst:hit\",\"amount\":4.0,\"operation\":\"add_value\",\"slot\":\"mainhand\"}]}",
                        71, Items.STICK, null, -1},
                {"{\"minecraft:custom_data\":{\"bcst\":{\"n\":3,\"s\":\"x\"}}}", 71, Items.STICK, "{bcst:{n:3b,s:\"x\"}}", -1},
                {"{\"minecraft:custom_data\":\"{bcst:1b}\"}", 41, Items.STICK, "{bcst:1b}", -1},
                {"{\"minecraft:written_book_content\":{\"title\":{\"raw\":\"T\"},\"author\":\"A\",\"pages\":[{\"raw\":{\"text\":\"p1\"}},\"p2\"]}}", 71,
                        Items.WRITTEN_BOOK, "{title:\"T\",author:\"A\",generation:0,pages:[\"{\\\"text\\\":\\\"p1\\\"}\",\"{\\\"text\\\":\\\"p2\\\"}\"]}", -1},
                {"{\"minecraft:writable_book_content\":{\"pages\":[\"a\",{\"raw\":\"b\"}]}}", 71, Items.WRITABLE_BOOK, "{pages:[\"a\",\"b\"]}", -1},
                {"{\"minecraft:fireworks\":{\"flight_duration\":2,\"explosions\":[{\"shape\":\"star\",\"colors\":[1],\"has_trail\":true}]}}", 71,
                        Items.FIREWORKS, "{Fireworks:{Flight:2b,Explosions:[{Type:2b,Colors:[I;1],FadeColors:[I;],Trail:1b,Flicker:0b}]}}", -1},
                {"{\"minecraft:firework_explosion\":{\"shape\":\"creeper\",\"colors\":[5]}}", 71, Items.FIREWORK_CHARGE,
                        "{Explosion:{Type:3b,Colors:[I;5],FadeColors:[I;],Trail:0b,Flicker:0b}}", -1},
                {"{\"minecraft:container\":[{\"slot\":3,\"item\":{\"id\":\"minecraft:diamond\",\"count\":2}}]}", 71, Item.getItemFromBlock(Blocks.CHEST),
                        "{BlockEntityTag:{Items:[{id:\"minecraft:diamond\",Count:2b,Damage:0s,Slot:3b}]}}", -1},
                {"{\"minecraft:banner_patterns\":[{\"pattern\":\"minecraft:creeper\",\"color\":\"light_gray\"}],\"minecraft:base_color\":\"red\"}", 71,
                        Items.SHIELD, "{BlockEntityTag:{Patterns:[{Pattern:\"cre\",Color:7}],Base:1}}", -1},
                {"{\"minecraft:profile\":{\"name\":\"Notch\"}}", 71, Items.SKULL, "{SkullOwner:{Name:\"Notch\"}}", -1},
                {"{\"minecraft:painting/variant\":\"minecraft:kebab\"}", 71, Items.PAINTING, "{EntityTag:{variant:\"minecraft:kebab\"}}", -1},
                {"{\"minecraft:repair_cost\":3}", 71, Items.IRON_SWORD, "{RepairCost:3}", -1},
                {"{\"minecraft:custom_model_data\":7}", 41, Items.STICK, "{CustomModelData:7}", -1},
                {"{\"minecraft:instrument\":\"minecraft:sing_goat_horn\"}", 71, Items.STICK, "{instrument:\"minecraft:sing_goat_horn\"}", -1},
                {"{\"minecraft:can_break\":{\"predicates\":[{\"blocks\":\"minecraft:stone\"}],\"show_in_tooltip\":false}}", 41, Items.IRON_PICKAXE,
                        "{CanDestroy:[\"minecraft:stone\"],HideFlags:8}", -1},
                {"{\"minecraft:tooltip_display\":{\"hidden_components\":[\"minecraft:enchantments\",\"minecraft:unbreakable\"]}}", 71, Items.STICK,
                        "{HideFlags:5}", -1},
                {"{\"minecraft:food\":{\"nutrition\":3,\"saturation\":1.5}}", 71, Items.STICK,
                        "{BCComponents:{\"minecraft:food\":{nutrition:3b,saturation:1.5f}}}", -1},
                {"{\"minecraft:recipes\":[\"minecraft:bread\"]}", 71, Items.KNOWLEDGE_BOOK, "{Recipes:[\"minecraft:bread\"]}", -1},
        };
        int roundTrips = 0;
        List<String> lost = new ArrayList<String>();
        for (Object[] c : cases) {
            JsonObject comps = new JsonParser().parse((String) c[0]).getAsJsonObject();
            int major = (Integer) c[1];
            PackFormat format = major == 0 ? null : PackFormat.of(major);
            ItemStack s = Components.apply(new ItemStack((Item) c[2]), comps, format);
            boolean ok = true;
            if (c[3] != null) {
                ok = snbt((String) c[3]).equals(s.getTagCompound());
            }
            if ((Integer) c[4] >= 0) {
                ok &= s.getMetadata() == (Integer) c[4];
            }
            if (c[3] == null && (Integer) c[4] < 0) {
                ok = s.hasTagCompound();
            }
            check("components: " + c[0], ok, s.getItem().getRegistryName() + "@" + s.getMetadata() + " " + s.getTagCompound());
            // Read back in today's shape, written again: the same stack.
            JsonObject today = Components.encode(s);
            ItemStack again = Components.apply(new ItemStack(s.getItem(), 1, 0), today, null);
            boolean same = again.getMetadata() == s.getMetadata()
                    && (s.getTagCompound() == null ? again.getTagCompound() == null : s.getTagCompound().equals(again.getTagCompound()));
            if (same) {
                roundTrips++;
            } else {
                lost.add(c[0] + " -> " + today + " -> " + again.getTagCompound());
            }
            check("components: exact test takes its own stack " + c[0], Components.matches(s, comps, format), today);
        }
        check("components: every case reads back and writes again the same", lost.isEmpty(), roundTrips + "/" + cases.length + " " + lost);

        // Arrows with a potion become tipped arrows; a book with stored enchantments an enchanted book.
        ItemStack arrow = Components.apply(new ItemStack(Items.ARROW, 4), json("{\"minecraft:potion_contents\":\"minecraft:swiftness\"}"), null);
        check("components: an arrow with a potion is a tipped arrow", arrow.getItem() == Items.TIPPED_ARROW && arrow.getCount() == 4, arrow);
        ItemStack book = Components.apply(new ItemStack(Items.BOOK), json("{\"minecraft:stored_enchantments\":{\"minecraft:mending\":1}}"), null);
        check("components: a book with stored enchantments is an enchanted book", book.getItem() == Items.ENCHANTED_BOOK, book);

        // Attribute modifiers: 1.12.2's names, the UUID from the id, the slot.
        ItemStack attr = Components.apply(new ItemStack(Items.STICK), json("{\"attribute_modifiers\":{\"modifiers\":[{\"type\":\"generic.attack_damage\","
                + "\"uuid\":[0,1,0,2],\"name\":\"n\",\"amount\":2,\"operation\":\"add_multiplied_base\",\"slot\":\"hand\"}]}}"), F1205);
        NBTTagCompound m0 = attr.getTagCompound().getTagList("AttributeModifiers", 10).getCompoundTagAt(0);
        check("components: 1.20.5 attribute modifier as 1.12.2's", attr.getTagCompound().getTagList("AttributeModifiers", 10).tagCount() == 2
                && "generic.attackDamage".equals(m0.getString("AttributeName")) && m0.getInteger("Operation") == 1
                && "mainhand".equals(m0.getString("Slot")) && m0.getLong("UUIDMost") == 1L && m0.getLong("UUIDLeast") == 2L, attr.getTagCompound());

        // A patch takes components off.
        ItemStack named = new ItemStack(Items.STICK);
        named.setStackDisplayName("x");
        named = Components.apply(named, json("{\"!minecraft:custom_name\":{}}"), null);
        check("components: !custom_name takes the name off", !named.hasDisplayName(), named.getTagCompound());

        // Sub-predicates.
        ItemStack ench = Components.apply(new ItemStack(Items.DIAMOND_SWORD), json("{\"enchantments\":{\"sharpness\":3}}"), null);
        check("components: enchantments sub-predicate", Components.matchesPredicates(ench,
                json("{\"minecraft:enchantments\":[{\"enchantments\":\"minecraft:sharpness\",\"levels\":{\"min\":2}}]}"), null));
        check("components: enchantments sub-predicate refuses a lower level", !Components.matchesPredicates(ench,
                json("{\"minecraft:enchantments\":[{\"enchantments\":\"minecraft:sharpness\",\"levels\":{\"min\":4}}]}"), null));
        check("components: custom_data sub-predicate", Components.matchesPredicates(
                Components.apply(new ItemStack(Items.STICK), json("{\"custom_data\":{\"a\":1,\"b\":2}}"), null), json("{\"custom_data\":\"{a:1b}\"}"), null));
        check("components: unknown sub-predicate fails", !Components.matchesPredicates(ench, json("{\"minecraft:bcst_nothing\":{}}"), null));
    }

    // ---- 1.13-1.20.4 NBT

    private static void oldTag() {
        ItemStack s = Components.applyOldTag(new ItemStack(Items.IRON_SWORD), snbt("{Damage:5,Enchantments:[{id:\"minecraft:unbreaking\",lvl:2s}],"
                + "display:{Name:'{\"text\":\"Old\"}',Lore:['\"line\"']},AttributeModifiers:[{AttributeName:\"minecraft:generic.max_health\",Name:\"h\","
                + "Amount:1.0d,Operation:0,UUID:[I;0,3,0,4]}],bcst:1b}"), F1203);
        NBTTagCompound tag = s.getTagCompound();
        NBTTagCompound mod = tag == null ? new NBTTagCompound() : tag.getTagList("AttributeModifiers", 10).getCompoundTagAt(0);
        check("components: 1.20.3 nbt as 1.12.2's", s.getMetadata() == 5 && tag != null && !tag.hasKey("Damage") && !tag.hasKey("Enchantments")
                && snbt("{ench:[{id:34s,lvl:2s}]}").getTag("ench").equals(tag.getTag("ench"))
                && "Old".equals(s.getDisplayName()) && "line".equals(tag.getCompoundTag("display").getTagList("Lore", 8).getStringTagAt(0))
                && "generic.maxHealth".equals(mod.getString("AttributeName")) && mod.getLong("UUIDMost") == 3L && tag.getBoolean("bcst"), tag);
        NBTTagCompound quotes = snbt("{a:\"it's\",b:'x\"y',c:'d\\'e'}");
        check("components: single-quoted SNBT strings", "it's".equals(quotes.getString("a")) && "x\"y".equals(quotes.getString("b"))
                && "d'e".equals(quotes.getString("c")), quotes);
        ItemStack legacy = Components.applyOldTag(new ItemStack(Items.IRON_SWORD), snbt("{ench:[{id:16s,lvl:1s}],display:{Name:\"{x\"}}"), PackFormat.of(3));
        check("components: 1.12.2 nbt passes through", snbt("{ench:[{id:16s,lvl:1s}],display:{Name:\"{x\"}}").equals(legacy.getTagCompound()),
                legacy.getTagCompound());
        ItemStack chest = Components.stack(json("{\"item\":\"minecraft:chest\",\"nbt\":\"{BlockEntityTag:{id:\\\"minecraft:chest\\\",Items:[{Slot:0b,id:\\\"minecraft:white_wool\\\",Count:1b}]}}\"}"), F1203);
        NBTTagCompound item0 = chest.getSubCompound("BlockEntityTag") == null ? new NBTTagCompound()
                : chest.getSubCompound("BlockEntityTag").getTagList("Items", 10).getCompoundTagAt(0);
        check("components: 1.20.3 container items as 1.12.2 stacks", "minecraft:wool".equals(item0.getString("id")) && item0.getShort("Damage") == 0
                && !chest.getSubCompound("BlockEntityTag").hasKey("id"), chest.getTagCompound());
    }

    // ---- helpers

    private static JsonObject file(String path) {
        String full = "/data/bcst_data/components/mojang/" + path;
        try (InputStream in = ComponentTests.class.getResourceAsStream(full); Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("golden file " + full + ": " + e, e);
        }
    }

    private static JsonObject json(String s) {
        return new JsonParser().parse(s).getAsJsonObject();
    }

    private static NBTTagCompound snbt(String s) {
        // Through the codec's reader, which takes 1.14's single-quoted strings too.
        NBTTagCompound t = Components.nbt(new com.google.gson.JsonPrimitive(s));
        if (t == null) {
            throw new IllegalStateException("bad SNBT in the test: " + s);
        }
        return t;
    }
}
