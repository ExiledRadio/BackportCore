package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.tag.BlockTag;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.tag.ItemTag;
import com.exiledradio.backportcore.tag.Tag;
import com.exiledradio.backportcore.tag.TagRegistry;
import com.exiledradio.backportcore.tag.Tags;

import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockStone;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityStray;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.oredict.OreDictionary;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Today's tags (tag/Tags): Core's shipped vanilla tags, the self-test's tag files in {@code data/bcst_tags}, a drop-in
 * pack written into {@code config/backportcore/structures} before Core reads it, code's entries, and the Ore
 * Dictionary bridge.
 */
public final class TagTests {

    private static final String RES = "/assets/" + SelfTestMod.MOD_ID + "/tags_dropin/";
    private static final String[] DROP_IN_FILES = {"data/bcst_tags/tags/block/replaced.json",
            "data/bcst_tags/tags/block/merged.json", "data/bcst_tags/tags/block/code_replaced.json",
            "data/forge/tags/item/ingots/gold.json"};
    private static final String PACK = "selftest_tags";

    private TagTests() {
    }

    /** Before Core reads its data (load complete): the drop-in pack, and entries from code. */
    public static void preInit() {
        File dir = new File(DataPacks.dropInFolder(), PACK);
        try {
            for (String f : DROP_IN_FILES) {
                File out = new File(dir, f);
                out.getParentFile().mkdirs();
                try (InputStream in = TagTests.class.getResourceAsStream(RES + f)) {
                    Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            // Written by the reload test; left over from an earlier run, it would be read at startup.
            Files.deleteIfExists(late().toPath());
        } catch (Exception e) {
            SelfTestRunner.fail("tags: drop-in pack written", e);
        }
        Tags.add(TagRegistry.BLOCK, "bcst_tags:code", "minecraft:sponge", "nomod:not_here");
        Tags.add(TagRegistry.BLOCK, "bcst_tags:code_replaced", "minecraft:sponge");
    }

    private static File late() {
        return new File(DataPacks.dropInFolder(), PACK + "/data/bcst_tags/tags/block/late.json");
    }

    private static boolean has(BlockTag tag, net.minecraft.block.state.IBlockState state) {
        return tag.contains(state);
    }

    public static void schedule() {
        then(1, "tags: vanilla", world -> {
            BlockTag logs = Tags.block("minecraft:logs");
            check("tags: #minecraft:logs has oak and acacia logs, every axis",
                    has(logs, Blocks.LOG.getDefaultState().withProperty(BlockLog.LOG_AXIS, BlockLog.EnumAxis.X))
                            && has(logs, Blocks.LOG2.getDefaultState()) && !has(logs, Blocks.PLANKS.getDefaultState()), logs.values());
            BlockTag oak = Tags.block("#oak_logs");
            check("tags: #oak_logs is oak only (log[variant=oak])", has(oak, Blocks.LOG.getDefaultState())
                    && !has(oak, Blocks.LOG.getDefaultState().withProperty(net.minecraft.block.BlockOldLog.VARIANT, BlockPlanks.EnumType.BIRCH)),
                    oak.metadata(Blocks.LOG));
            check("tags: #minecraft:wool has every color", Tags.block("minecraft:wool").containsAll(Blocks.WOOL));
            check("tags: #mineable/pickaxe has stone, not dirt",
                    has(Tags.block("minecraft:mineable/pickaxe"), Blocks.STONE.getDefaultState())
                            && !has(Tags.block("minecraft:mineable/pickaxe"), Blocks.DIRT.getDefaultState()));
            check("tags: #mineable/axe has planks; #mineable/shovel dirt",
                    has(Tags.block("minecraft:mineable/axe"), Blocks.PLANKS.getDefaultState())
                            && has(Tags.block("minecraft:mineable/shovel"), Blocks.DIRT.getDefaultState()));
            check("tags: #needs_iron_tool has diamond ore, not iron ore; #needs_stone_tool has iron ore",
                    Tags.block("minecraft:needs_iron_tool").contains(Blocks.DIAMOND_ORE)
                            && !Tags.block("minecraft:needs_iron_tool").contains(Blocks.IRON_ORE)
                            && Tags.block("minecraft:needs_stone_tool").contains(Blocks.IRON_ORE));
            check("tags: #infiniburn_overworld has netherrack; #climbable ladder and vine",
                    Tags.block("minecraft:infiniburn_overworld").contains(Blocks.NETHERRACK)
                            && Tags.block("minecraft:climbable").contains(Blocks.LADDER) && Tags.block("minecraft:climbable").contains(Blocks.VINE));
            check("tags: #flowers has poppies and dandelions; #saplings saplings; #leaves both leaves",
                    Tags.block("minecraft:flowers").contains(Blocks.RED_FLOWER) && Tags.block("minecraft:flowers").contains(Blocks.YELLOW_FLOWER)
                            && Tags.block("minecraft:saplings").contains(Blocks.SAPLING)
                            && Tags.block("minecraft:leaves").contains(Blocks.LEAVES) && Tags.block("minecraft:leaves").contains(Blocks.LEAVES2));
            ItemTag woolItems = Tags.item("minecraft:wool");
            ItemTag planks = Tags.item("minecraft:planks");
            check("tags: item #wool and #planks with metadata", woolItems.contains(new ItemStack(Blocks.WOOL, 1, 14))
                    && planks.contains(new ItemStack(Blocks.PLANKS, 1, 5)) && !planks.contains(new ItemStack(Blocks.LOG)), planks.stacks());
            check("tags: item #oak_logs has the oak log item only", Tags.item("minecraft:oak_logs").contains(new ItemStack(Blocks.LOG, 1, 0))
                    && !Tags.item("minecraft:oak_logs").contains(new ItemStack(Blocks.LOG, 1, 2)));
            EntityTypeTag skeletons = Tags.entityType("minecraft:skeletons");
            check("tags: #skeletons has skeletons and strays, not creepers", skeletons.contains(EntitySkeleton.class)
                    && skeletons.contains(EntityStray.class) && !skeletons.contains(EntityCreeper.class), skeletons.values());
            check("tags: #undead has zombie pigmen (1.12.2's id)",
                    Tags.entityType("minecraft:undead").contains(net.minecraft.entity.monster.EntityPigZombie.class));
            check("tags: fluid #water is water, still or flowing; #lava lava",
                    Tags.fluid("minecraft:water").contains(Blocks.FLOWING_WATER.getDefaultState())
                            && Tags.fluid("minecraft:water").contains(FluidRegistry.WATER) && !Tags.fluid("minecraft:water").contains(FluidRegistry.LAVA)
                            && Tags.fluid("minecraft:lava").contains(Blocks.LAVA.getDefaultState()));
            check("tags: biome #is_ocean has the ocean, not plains", Tags.biome("minecraft:is_ocean").contains(Biomes.OCEAN)
                    && Tags.biome("minecraft:is_ocean").contains(Biomes.DEEP_OCEAN) && !Tags.biome("minecraft:is_ocean").contains(Biomes.PLAINS));
            check("tags: DataTags still answers biome tags", DataTags.members("worldgen/biome", "#minecraft:is_ocean").contains("minecraft:ocean"));
            // Every shipped tag loads with nothing missing: the generator wrote only ids 1.12.2 has, or optional ones.
            List<String> failed = new ArrayList<String>();
            int count = 0;
            for (TagRegistry r : new TagRegistry[] {TagRegistry.BLOCK, TagRegistry.ITEM, TagRegistry.ENTITY_TYPE, TagRegistry.FLUID}) {
                for (String id : Tags.ids(r)) {
                    if (!id.startsWith("minecraft:")) {
                        continue;
                    }
                    count++;
                    Tag<Object> t = Tags.get(r, id);
                    if (t.failed()) {
                        failed.add(r + " #" + id + " " + t.missing());
                    }
                }
            }
            check("tags: every shipped vanilla tag loads, nothing missing", count > 500 && failed.isEmpty(), count + " " + failed);
        });
        then(1, "tags: files", world -> {
            check("tags: a jar's tag loads", Tags.block("bcst_tags:base").contains(Blocks.STONE) && Tags.block("bcst_tags:base").contains(Blocks.DIRT)
                    && Tags.block("bcst_tags:base").exists());
            check("tags: an unknown tag is empty, not there", Tags.block("bcst_tags:nothing").isEmpty() && !Tags.block("bcst_tags:nothing").exists());
            check("tags: an empty file's tag is there", Tags.block("bcst_tags:empty").exists() && Tags.block("bcst_tags:empty").isEmpty());
            check("tags: a drop-in's \"replace\" drops the jar's entries", Tags.block("bcst_tags:replaced").contains(Blocks.GOLD_BLOCK)
                    && !Tags.block("bcst_tags:replaced").contains(Blocks.STONE), Tags.block("bcst_tags:replaced").values());
            check("tags: a drop-in without replace adds to the jar's", Tags.block("bcst_tags:merged").contains(Blocks.STONE)
                    && Tags.block("bcst_tags:merged").contains(Blocks.DIRT));
            BlockTag deep = Tags.block("bcst_tags:nested_deep");
            check("tags: nested tags resolve, two deep", deep.contains(Blocks.STONE) && deep.contains(Blocks.DIRT) && deep.contains(Blocks.GLASS)
                    && deep.values().size() == 3, deep.values());
            BlockTag optional = Tags.block("bcst_tags:optional");
            check("tags: optional entries and tags that are missing are skipped", optional.contains(Blocks.STONE) && !optional.failed());
            BlockTag broken = Tags.block("bcst_tags:broken");
            check("tags: a missing required entry is reported, and the tag keeps the entries this game has", broken.failed()
                    && broken.contains(Blocks.STONE) && broken.missing().size() == 1,
                    broken.missing());
            check("tags: a missing required tag reference leaves the tag empty", Tags.block("bcst_tags:broken_ref").failed());
            check("tags: an optional reference to a failed tag is skipped", Tags.block("bcst_tags:uses_broken").contains(Blocks.GLASS)
                    && !Tags.block("bcst_tags:uses_broken").failed());
            check("tags: a loop fails, without overflowing", (Tags.block("bcst_tags:loop_a").failed() || Tags.block("bcst_tags:loop_b").failed())
                    && Tags.block("bcst_tags:loop_a").isEmpty() && Tags.block("bcst_tags:loop_b").isEmpty());
            boolean both = true;
            for (String n : new String[] {"bcst_tags:name", "bcst_tags:names"}) {
                both &= Tags.block(n).contains(Blocks.STONE) && Tags.block(n).contains(Blocks.DIRT) && !Tags.block(n).failed();
            }
            check("tags: two names that name each other, one of them only if it is there, hold the same", both);
            BlockTag props = Tags.block("bcst_tags:props");
            check("tags: [properties] and @metadata narrow block entries",
                    props.contains(Blocks.STONE.getDefaultState().withProperty(BlockStone.VARIANT, BlockStone.EnumType.GRANITE))
                            && !props.contains(Blocks.STONE.getDefaultState()) && props.contains(Blocks.WOOL.getStateFromMeta(1))
                            && !props.contains(Blocks.WOOL.getStateFromMeta(2)) && props.contains(Blocks.STONE)
                            && props.contains(Blocks.LOG.getStateFromMeta(2 | 4)) && !props.contains(Blocks.LOG.getStateFromMeta(2))
                            && !props.containsAll(Blocks.STONE), props.metadata(Blocks.STONE));
            check("tags: the 1.13-1.20 plural folder is read too", Tags.block("bcst_tags:plural").contains(Blocks.STONE)
                    && Tags.block("bcst_tags:plural").contains(Blocks.DIRT));
            ItemTag meta = Tags.item("bcst_tags:meta");
            check("tags: item @metadata, @* and no suffix", meta.contains(new ItemStack(Blocks.WOOL, 1, 14))
                    && !meta.contains(new ItemStack(Blocks.WOOL, 1, 13)) && meta.contains(new ItemStack(Items.DYE, 1, 9))
                    && meta.contains(new ItemStack(Blocks.PLANKS, 1, 3)) && !meta.contains(ItemStack.EMPTY), meta.stacks());
            ItemStack worn = new ItemStack(Items.DIAMOND_SWORD);
            worn.setItemDamage(200);
            check("tags: a damaged tool is still in its tag", meta.contains(worn));
            check("tags: entity tag with a vanilla tag inside", Tags.entityType("bcst_tags:test").contains(EntityZombie.class)
                    && Tags.entityType("bcst_tags:test").contains(EntityStray.class));
            check("tags: fluid tag by Forge name", Tags.fluid("bcst_tags:test").contains(FluidRegistry.LAVA));
            check("tags: code's entries load, missing ones skipped", Tags.block("bcst_tags:code").contains(Blocks.SPONGE)
                    && !Tags.block("bcst_tags:code").failed());
            check("tags: a file's replace drops code's entries", Tags.block("bcst_tags:code_replaced").contains(Blocks.GLASS)
                    && !Tags.block("bcst_tags:code_replaced").contains(Blocks.SPONGE));
            check("tags: the same id is the same object", Tags.block("BCST_TAGS:base") == Tags.block("#bcst_tags:base"));
            check("tags: ids lists the files' tags", Tags.ids(TagRegistry.BLOCK).contains("bcst_tags:nested")
                    && Tags.ids(TagRegistry.BLOCK).contains("bcst_tags:code") && Tags.ids(TagRegistry.BLOCK).contains("minecraft:logs"));
        });
        then(1, "tags: Ore Dictionary", world -> {
            check("tags: the bridge is on by default", CoreConfig.tags.oreDictionaryTags);
            ItemTag iron = Tags.item("forge:ingots/iron");
            check("tags: #forge:ingots/iron and #c:ingots/iron have the iron ingot", iron.contains(new ItemStack(Items.IRON_INGOT))
                    && Tags.item("c:ingots/iron").contains(new ItemStack(Items.IRON_INGOT))
                    && "c".equals(Tags.item("c:ingots/iron").id().getNamespace()),
                    iron.stacks() + " " + iron.metadata(Items.IRON_INGOT) + " c: " + Tags.item("c:ingots/iron").stacks()
                            + " ore: " + OreDictionary.getOres("ingotIron"));
            check("tags: #forge:ingots has every ingot", Tags.item("forge:ingots").contains(new ItemStack(Items.IRON_INGOT))
                    && Tags.item("forge:ingots").contains(new ItemStack(Items.GOLD_INGOT)));
            check("tags: #ore:<name> mirrors one name", Tags.item("ore:ingotiron").contains(new ItemStack(Items.IRON_INGOT))
                    && Tags.item("ore:gemdiamond").contains(new ItemStack(Items.DIAMOND)));
            check("tags: ore blocks are block tags too", Tags.block("forge:ores/iron").contains(Blocks.IRON_ORE)
                    && Tags.block("forge:storage_blocks/gold").contains(Blocks.GOLD_BLOCK) && Tags.block("c:ores").contains(Blocks.DIAMOND_ORE));
            check("tags: dyeLightBlue is #forge:dyes/light_blue, with its metadata",
                    Tags.item("forge:dyes/light_blue").contains(new ItemStack(Items.DYE, 1, 12))
                            && !Tags.item("forge:dyes/light_blue").contains(new ItemStack(Items.DYE, 1, 11)));
            check("tags: a drop-in's replace drops the bridge's entries", Tags.item("forge:ingots/gold").contains(new ItemStack(Items.GOLD_NUGGET))
                    && !Tags.item("forge:ingots/gold").contains(new ItemStack(Items.GOLD_INGOT)));
            ItemTag late = Tags.item("forge:ingots/bcst_test");
            boolean before = late.isEmpty();
            OreDictionary.registerOre("ingotBcstTest", new ItemStack(Items.BRICK));
            check("tags: a name registered later shows up", before && late.contains(new ItemStack(Items.BRICK)));
            CoreConfig.tags.oreDictionaryTags = false;
            Tags.invalidate();
            boolean off = !iron.contains(new ItemStack(Items.IRON_INGOT)) && !iron.exists();
            CoreConfig.tags.oreDictionaryTags = true;
            Tags.invalidate();
            check("tags: the bridge off, its tags are gone", off && iron.contains(new ItemStack(Items.IRON_INGOT)));
        });
        then(1, "tags: reload", world -> {
            BlockTag lateTag = Tags.block("bcst_tags:late");
            boolean before = !lateTag.exists();
            File f = late();
            try (OutputStream out = new java.io.FileOutputStream(f)) {
                out.write("{\"values\": [\"minecraft:bedrock\"]}".getBytes(StandardCharsets.UTF_8));
            }
            boolean notYet = !lateTag.contains(Blocks.BEDROCK);
            MinecraftServer server = world.getMinecraftServer();
            server.getCommandManager().executeCommand(server, "reload");
            check("tags: /reload reads a new drop-in file into the same tag object", before && notYet && lateTag.contains(Blocks.BEDROCK)
                    && Tags.block("bcst_tags:late") == lateTag);
            Files.deleteIfExists(f.toPath());
            Tags.reload();
            check("tags: and drops it again once it is gone", !lateTag.exists() && Tags.block("minecraft:logs").contains(Blocks.LOG));
        });
        then(1, "tags: speed", world -> {
            BlockTag logs = Tags.block("minecraft:logs");
            ItemTag planks = Tags.item("minecraft:planks");
            net.minecraft.block.state.IBlockState state = Blocks.LOG2.getDefaultState();
            ItemStack stack = new ItemStack(Blocks.PLANKS, 1, 2);
            long start = System.nanoTime();
            int hits = 0;
            for (int i = 0; i < 1000000; i++) {
                if (logs.contains(state) && planks.contains(stack)) {
                    hits++;
                }
            }
            long ms = (System.nanoTime() - start) / 1000000L;
            check("tags: a million block and item lookups take well under a second", hits == 1000000 && ms < 1000, ms + " ms");
        });
    }
}
