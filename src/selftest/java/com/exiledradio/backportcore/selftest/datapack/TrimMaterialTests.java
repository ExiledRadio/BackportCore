package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.datapack.registry.PackTrims;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.ModernFunctions;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionTests;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.SmithingTemplates;
import com.exiledradio.backportcore.smithing.TrimRecipes;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 1.21.5's {@code provides_trim_material} item component (Color Splash): a 26.3 trim material with no ingredient
 * loads (the base folder, not the 1.21.11 overlay), the pack's tick lines put the component on an item entity's
 * {@code contents} and a player's {@code player.cursor} and {@code weapon.mainhand}, and the smithing table trims with
 * what the component names. Group {@code trimmaterials} (also in {@code datapacks}).
 */
public final class TrimMaterialTests {

    private static final String NS = "bcst_tm";
    private static final String TAG = "bcst_tm_item";
    private static final String BLAZE = NS + ":blaze";

    private static EntityPlayerMP player;
    private static EntityItem item;

    private TrimMaterialTests() {
    }

    private static File pack() {
        return new File(PackRepository.globalFolder(), "bcst_dp_trim_materials");
    }

    private static void write(String path, String text) throws IOException {
        File f = new File(pack(), path);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static void reload() {
        PackRepository.reload();
        DataPacks.scanDropIns();
        Tags.filesChanged();
        DataRegistries.load();
        ModernFunctions.reloadFunctions();
    }

    private static int run(String line) {
        Engine e = Engine.get();
        return e == null ? Integer.MIN_VALUE : e.run(Source.server(FunctionTests.server()), line);
    }

    private static int runAs(String line) {
        Engine e = Engine.get();
        return e == null ? Integer.MIN_VALUE : e.run(Source.entity(player, 2), line);
    }

    /** Color Splash's line for one item, as its material_converter / cursor_converter / hand_converter write it. */
    private static String convert(String slot, String item, String material, boolean ret) {
        return "execute if items entity @s " + slot + " " + item + " run " + (ret ? "return run " : "") + "item modify entity @s " + slot
                + " [{type:\"minecraft:set_components\",components:{\"minecraft:provides_trim_material\":\"" + NS + ":" + material + "\"}},"
                + "{type:\"minecraft:set_custom_data\",tag:\"{converted:1b}\"}]";
    }

    private static ArmorTrims.Pattern pattern() {
        return ArmorTrims.pattern(new ResourceLocation("bcst_trim", "bolt"));
    }

    private static ItemStack template() {
        return new ItemStack(Item.getItemFromBlock(Blocks.BARRIER));
    }

    private static String describe(ItemStack s) {
        return s + " " + s.getTagCompound();
    }

    public static void schedule() {
        then(1, "trim materials: setup", world -> {
            write("pack.mcmeta", "{\"pack\":{\"min_format\":[94,1],\"max_format\":[121,0],\"description\":\"trim materials\"},"
                    + "\"overlays\":{\"entries\":[{\"directory\":\"old\",\"min_format\":94.1,\"max_format\":107.1}]}}");
            // 26.3: no ingredient, a palette_id.
            write("data/" + NS + "/trim_material/blaze.json", "{\"description\":{\"color\":\"#F7A21B\",\"translate\":\"trim_material."
                    + NS + ".blaze\"},\"palette_id\":\"" + NS + ":trim/blaze\"}");
            // 1.21.11's copy in the overlay: Core claims no format in its range, so the base file wins.
            write("old/data/" + NS + "/trim_material/blaze.json", "{\"description\":{\"color\":\"#F7A21B\",\"translate\":\"trim_material."
                    + NS + ".blaze\"},\"asset_name\":\"blaze_old\"}");
            // 1.20's form: an ingredient, so quartz is this material without the component.
            write("data/" + NS + "/trim_material/quartzy.json", "{\"description\":{\"color\":\"#E3D4C4\",\"translate\":\"trim_material."
                    + NS + ".quartzy\"},\"asset_name\":\"quartzy\",\"ingredient\":\"minecraft:quartz\","
                    + "\"override_armor_assets\":{\"minecraft:iron\":\"quartzy_darker\"}}");
            write("data/" + NS + "/tags/item/new_materials.json", "{\"values\":[\"minecraft:blaze_rod\"]}");
            write("data/" + NS + "/function/check.mcfunction",
                    "execute as @e[type=item,tag=" + TAG + "] if items entity @s contents #" + NS + ":new_materials[!custom_data~{converted:true}]"
                            + " run function " + NS + ":material_converter\n");
            write("data/" + NS + "/function/material_converter.mcfunction", convert("contents", "blaze_rod", "blaze", true) + "\n");
            write("data/" + NS + "/function/cursor_converter.mcfunction", convert("player.cursor", "blaze_rod", "blaze", false) + "\n");
            write("data/" + NS + "/function/hand_converter.mcfunction", convert("weapon.mainhand", "blaze_rod", "blaze", false) + "\n");
            // Other ways a pack gives an item the component, for the recipe viewer's material items (TrimRecipes).
            write("data/" + NS + "/function/give.mcfunction", "give @s minecraft:sugar[minecraft:provides_trim_material=\"" + BLAZE + "\"]\n"
                    + "give @s bone[provides_trim_material=\"" + NS + ":nope\"]\n");
            write("data/" + NS + "/recipe/blaze_flint.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[\"minecraft:barrier\"],"
                    + "\"result\":{\"id\":\"minecraft:flint\",\"components\":{\"minecraft:provides_trim_material\":\"" + BLAZE + "\"}}}");
            write("data/" + NS + "/loot_table/clay.json", "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:clay_ball\","
                    + "\"functions\":[{\"function\":\"minecraft:set_components\",\"components\":{\"minecraft:provides_trim_material\":\""
                    + NS + ":quartzy\"}}]}]}]}");
            reload();
            WorldServer ws = (WorldServer) world;
            player = PoseTests.player(ws, "Tm");
            item = new EntityItem(ws, ws.getSpawnPoint().getX() + 0.5, 250, ws.getSpawnPoint().getZ() + 0.5, new ItemStack(Items.BLAZE_ROD, 3));
            item.setNoGravity(true);
            item.setInfinitePickupDelay();
            item.addTag(TAG);
            ws.spawnEntity(item);
        });

        then(1, "trim materials: registry", world -> {
            ArmorTrims.Material blaze = ArmorTrims.material(new ResourceLocation(NS, "blaze"));
            check("trim materials: a 26.3 material with no ingredient loads", blaze != null, PackTrims.MATERIALS.notes());
            check("trim materials: from the base folder, not the 1.21.11 overlay", blaze != null
                    && new ResourceLocation(NS, "blaze").equals(blaze.palette), blaze == null ? null : blaze.palette);
            check("trim materials: its color is the description's", blaze != null && blaze.color == 0xF7A21B, blaze == null ? null : blaze.color);
            boolean warned = false;
            for (String n : PackTrims.MATERIALS.notes()) {
                warned |= n.contains(NS) && n.contains("blaze");
            }
            check("trim materials: no left-out note for it", !warned, PackTrims.MATERIALS.notes());
            // The client stitches its item atlas before load complete registers these: it reads their palettes from the files.
            java.util.Map<ResourceLocation, Integer> palettes = PackTrims.packPalettes();
            check("trim materials: the atlas stitch finds a pack palette and its color", Integer.valueOf(0xF7A21B).equals(
                    palettes.get(new ResourceLocation(NS, "blaze"))), palettes);
            check("trim materials: an asset_name palette and its darker one", palettes.containsKey(new ResourceLocation("minecraft", "quartzy"))
                    && palettes.containsKey(new ResourceLocation("minecraft", "quartzy_darker")), palettes);
            check("trim materials: not the overlay's copy Core does not read", !palettes.containsKey(new ResourceLocation("minecraft", "blaze_old")),
                    palettes);
            check("trim materials: the same palettes the registered materials use", blaze != null && palettes.containsKey(blaze.palette)
                    && ArmorTrims.palettes().containsAll(palettes.keySet()), ArmorTrims.palettes());
            check("trim materials: a plain blaze rod is no material", ArmorTrims.material(new ItemStack(Items.BLAZE_ROD)) == null, "");
        });

        then(1, "trim materials: tick function", world -> {
            int r = run("function " + NS + ":check");
            ItemStack ground = item.getItem();
            check("trim materials: contents of an item entity get the component", BLAZE.equals(ArmorTrims.providedMaterial(ground))
                    && ground.getCount() == 3, describe(ground) + ", r " + r);
            check("trim materials: and the custom data", ground.hasTagCompound() && ground.getTagCompound().getByte("converted") == 1,
                    describe(ground));
            check("trim materials: the converted check stops a second pass", run("execute as @e[type=item,tag=" + TAG + "] if items entity @s contents #"
                    + NS + ":new_materials[!custom_data~{converted:true}]") == 0, "");

            player.inventory.setItemStack(new ItemStack(Items.BLAZE_ROD, 2));
            r = runAs("function " + NS + ":cursor_converter");
            ItemStack cursor = player.inventory.getItemStack();
            check("trim materials: player.cursor gets the component", BLAZE.equals(ArmorTrims.providedMaterial(cursor))
                    && cursor.getCount() == 2, describe(cursor) + ", r " + r);
            player.inventory.setItemStack(ItemStack.EMPTY);

            player.inventory.clear();
            player.inventory.currentItem = 0;
            player.inventory.setInventorySlotContents(0, new ItemStack(Items.BLAZE_ROD));
            r = runAs("function " + NS + ":hand_converter");
            ItemStack hand = player.getHeldItemMainhand();
            check("trim materials: weapon.mainhand gets the component", BLAZE.equals(ArmorTrims.providedMaterial(hand)),
                    describe(hand) + ", r " + r);
            check("trim materials: if items reads the component", runAs("execute if items entity @s weapon.mainhand *[minecraft:provides_trim_material=\""
                    + NS + ":blaze\"]") == 1 && runAs("execute if items entity @s weapon.mainhand *[provides_trim_material=\"" + NS + ":quartzy\"]") == 0, "");
            player.inventory.clear();
        });

        then(1, "trim materials: smithing", world -> {
            ArmorTrims.Pattern pattern = pattern();
            check("trim materials: a test pattern is there", pattern != null, ArmorTrims.patterns().size());
            if (pattern == null) {
                return;
            }
            ItemStack addition = item.getItem().copy();
            ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
            check("trim materials: the addition slot takes it", SmithingTemplates.isAddition(addition), describe(addition));
            SmithingTemplates.Result made = SmithingTemplates.find(template(), armor, addition);
            ArmorTrims.Trim trim = made == null ? null : ArmorTrims.get(made.result());
            check("trim materials: smithing trims in the component's material", trim != null && trim.pattern == pattern
                    && new ResourceLocation(NS, "blaze").equals(trim.material.id), made == null ? null : describe(made.result()));
            SmithingTemplates.Result plain = SmithingTemplates.find(template(), armor, new ItemStack(Items.BLAZE_ROD));
            check("trim materials: a blaze rod without the component trims nothing", plain == null && !SmithingTemplates.isAddition(new ItemStack(Items.BLAZE_ROD)),
                    plain == null ? null : describe(plain.result()));

            ItemStack quartz = new ItemStack(Items.QUARTZ);
            ArmorTrims.Material q = ArmorTrims.material(quartz);
            check("trim materials: an ingredient is its material without the component", q != null && new ResourceLocation(NS, "quartzy").equals(q.id),
                    q == null ? null : q.id);
            player.inventory.setInventorySlotContents(0, quartz);
            check("trim materials: and has it as a default component", runAs("execute if items entity @s weapon.mainhand quartz[provides_trim_material=\""
                    + NS + ":quartzy\"]") == 1 && runAs("execute if items entity @s weapon.mainhand quartz[provides_trim_material]") == 1, "");
            int r = runAs("give @s quartz[provides_trim_material=\"" + NS + ":blaze\"]");
            ItemStack given = ItemStack.EMPTY;
            for (ItemStack s : player.inventory.mainInventory) {
                if (s.getItem() == Items.QUARTZ && ArmorTrims.providedMaterial(s) != null) {
                    given = s;
                }
            }
            ArmorTrims.Material g = ArmorTrims.material(given);
            check("trim materials: /give with the component; it wins over the ingredient", g != null && new ResourceLocation(NS, "blaze").equals(g.id),
                    describe(given) + ", r " + r);
            ItemStack unknown = new ItemStack(Items.BLAZE_ROD);
            com.exiledradio.backportcore.datapack.component.Components.apply(unknown, new com.google.gson.JsonParser()
                    .parse("{\"provides_trim_material\":\"" + NS + ":nope\"}").getAsJsonObject(), null);
            check("trim materials: a material not loaded trims nothing", ArmorTrims.material(unknown) == null
                    && SmithingTemplates.find(template(), armor, unknown) == null, describe(unknown));
            player.inventory.clear();
        });

        viewer();

        then(1, "trim materials: cleanup", world -> {
            if (item != null) {
                item.setDead();
            }
            item = null;
            player = null;
            FunctionTests.deleteTree(pack());
            reload();
            ArmorTrims.Material blaze = ArmorTrims.material(new ResourceLocation(NS, "blaze"));
            boolean listed = false;
            for (ArmorTrims.Material m : TrimRecipes.materials()) {
                listed |= m.id.getNamespace().equals(NS) && (blaze == null || TrimRecipes.items(m).isEmpty());
            }
            check("trim recipes: with the pack gone its items are gone", !listed && (blaze == null || TrimRecipes.items(blaze).isEmpty()),
                    TrimRecipes.materials().size());
        });
    }

    /** @return the item ids of a material's items in the recipe viewer, each checked to make that material */
    private static java.util.Set<String> viewerItems(ArmorTrims.Material m, StringBuilder bad) {
        java.util.Set<String> out = new java.util.TreeSet<String>();
        for (ItemStack s : TrimRecipes.items(m)) {
            out.add(String.valueOf(s.getItem().getRegistryName()));
            if (ArmorTrims.material(s) != m || !SmithingTemplates.isAddition(s)) {
                bad.append(describe(s)).append(' ');
            }
        }
        return out;
    }

    /** The recipe viewer's trim pages (TrimRecipes): pack materials, their items, every combination and its result. */
    private static void viewer() {
        then(1, "trim recipes: materials and items", world -> {
            ArmorTrims.Material blaze = ArmorTrims.material(new ResourceLocation(NS, "blaze"));
            ArmorTrims.Material quartzy = ArmorTrims.material(new ResourceLocation(NS, "quartzy"));
            java.util.List<ArmorTrims.Material> shown = TrimRecipes.materials();
            check("trim recipes: a pack's 26.3 material is listed", blaze != null && shown.contains(blaze), shown.size());
            check("trim recipes: a pack's 1.20 material is listed", quartzy != null && shown.contains(quartzy), shown.size());
            check("trim recipes: a material no item makes is not", !shown.contains(ArmorTrims.material(new ResourceLocation("bcst_trim", "copper"))),
                    shown.size());
            if (blaze == null || quartzy == null) {
                return;
            }
            StringBuilder bad = new StringBuilder();
            java.util.Set<String> b = viewerItems(blaze, bad);
            check("trim recipes: the component's items from functions, give, a recipe result",
                    b.equals(new java.util.TreeSet<String>(java.util.Arrays.asList("minecraft:blaze_rod", "minecraft:sugar", "minecraft:flint"))), b);
            java.util.Set<String> q = viewerItems(quartzy, bad);
            check("trim recipes: the ingredient, then a loot table's set_components item",
                    q.equals(new java.util.TreeSet<String>(java.util.Arrays.asList("minecraft:quartz", "minecraft:clay_ball")))
                            && TrimRecipes.items(quartzy).get(0).getItem() == Items.QUARTZ, q);
            check("trim recipes: each item carries its material and fits the addition slot", bad.length() == 0, bad);
            boolean bone = false;
            for (ArmorTrims.Material m : shown) {
                for (ItemStack s : TrimRecipes.items(m)) {
                    bone |= s.getItem() == Items.BONE;
                }
            }
            check("trim recipes: a material not loaded gives no item", !bone, "");
            check("trim recipes: a plain blaze rod looks up the pack's material",
                    TrimRecipes.materialsOf(new ItemStack(Items.BLAZE_ROD)).equals(java.util.Collections.singletonList(blaze)),
                    TrimRecipes.materialsOf(new ItemStack(Items.BLAZE_ROD)));
            check("trim recipes: quartz its ingredient's", TrimRecipes.materialsOf(new ItemStack(Items.QUARTZ))
                    .equals(java.util.Collections.singletonList(quartzy)), "");
            check("trim recipes: a stick none", TrimRecipes.materialsOf(new ItemStack(Items.STICK)).isEmpty(), "");
        });

        then(1, "trim recipes: combinations", world -> {
            ArmorTrims.Pattern pattern = pattern();
            ArmorTrims.Material blaze = ArmorTrims.material(new ResourceLocation(NS, "blaze"));
            java.util.List<ItemStack> armor = TrimRecipes.armor();
            java.util.List<ArmorTrims.Material> mats = TrimRecipes.materials();
            check("trim recipes: the test pattern has a page", pattern != null && TrimRecipes.patterns().contains(pattern),
                    TrimRecipes.patterns().size());
            boolean chest = false;
            for (ItemStack a : armor) {
                chest |= a.getItem() == Items.IRON_CHESTPLATE;
            }
            check("trim recipes: vanilla armor is trimmable", chest && armor.size() >= 20, armor.size());
            if (pattern == null || blaze == null || armor.isEmpty() || mats.isEmpty()) {
                return;
            }
            int size = TrimRecipes.size(armor, mats);
            java.util.Set<String> pairs = new java.util.HashSet<String>();
            int wrong = 0;
            String first = null;
            for (int i = 0; i < size; i++) {
                TrimRecipes.Combination c = TrimRecipes.combination(pattern, armor, mats, null, i);
                pairs.add(c.base.getItem().getRegistryName() + "/" + c.base.getMetadata() + "/" + c.material.id);
                ArmorTrims.Trim t = ArmorTrims.get(c.result);
                SmithingTemplates.Result table = SmithingTemplates.find(c.template, c.base, c.addition);
                boolean ok = t != null && t.pattern == pattern && t.material == c.material && ArmorTrims.material(c.addition) == c.material
                        && c.result.getItem() == c.base.getItem() && table != null && ItemStack.areItemStacksEqual(table.result(), c.result);
                if (!ok) {
                    wrong++;
                    if (first == null) {
                        first = i + ": " + describe(c.base) + " + " + describe(c.addition) + " = " + describe(c.result);
                    }
                }
            }
            check("trim recipes: a round shows every piece in every material once", pairs.size() == size && size == armor.size() * mats.size(),
                    pairs.size() + " of " + size);
            check("trim recipes: every result is what the table makes", wrong == 0, wrong + " wrong, first " + first);

            java.util.List<ItemStack> one = java.util.Collections.singletonList(new ItemStack(Items.IRON_CHESTPLATE));
            java.util.List<ArmorTrims.Material> onlyBlaze = java.util.Collections.singletonList(blaze);
            TrimRecipes.Combination rod = TrimRecipes.combination(pattern, one, onlyBlaze, new ItemStack(Items.BLAZE_ROD), 0);
            check("trim recipes: a looked-up plain blaze rod shows as the blaze rod with the component", rod.addition.getItem() == Items.BLAZE_ROD
                    && BLAZE.equals(ArmorTrims.providedMaterial(rod.addition)), describe(rod.addition));
            TrimRecipes.Combination sugar = TrimRecipes.combination(pattern, one, onlyBlaze, new ItemStack(Items.SUGAR), 0);
            check("trim recipes: a looked-up sugar as the sugar", sugar.addition.getItem() == Items.SUGAR, describe(sugar.addition));
            ArmorTrims.Trim t = ArmorTrims.get(rod.result);
            check("trim recipes: the result is the iron chestplate in the pack's material", rod.result.getItem() == Items.IRON_CHESTPLATE
                    && t != null && t.material == blaze && rod.result.getTagCompound().getCompoundTag(ArmorTrims.TAG).getString(ArmorTrims.MATERIAL)
                    .equals(BLAZE), describe(rod.result));
        });

        then(1, "trim recipes: /reload", world -> {
            int before = TrimRecipes.generation();
            try {
                write("data/" + NS + "/function/give.mcfunction", "give @s minecraft:sugar[minecraft:provides_trim_material=\"" + BLAZE + "\"]\n"
                        + "give @s minecraft:paper[minecraft:provides_trim_material=\"" + BLAZE + "\"]\n");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            FunctionTests.server().getCommandManager().executeCommand(FunctionTests.server(), "reload");
            ArmorTrims.Material blaze = ArmorTrims.material(new ResourceLocation(NS, "blaze"));
            boolean paper = false;
            if (blaze != null) {
                for (ItemStack s : TrimRecipes.items(blaze)) {
                    paper |= s.getItem() == Items.PAPER;
                }
            }
            check("trim recipes: /reload reads the items again", TrimRecipes.generation() != before && paper,
                    before + " -> " + TrimRecipes.generation());
            check("trim recipes: and keeps the materials", blaze != null && TrimRecipes.materials().contains(blaze), "");
        });
    }
}
