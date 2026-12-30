package com.exiledradio.backportcore.selftest.structure;

import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.DecorationRegion;
import com.exiledradio.backportcore.structure.JigsawElement;
import com.exiledradio.backportcore.structure.JigsawPools;
import com.exiledradio.backportcore.structure.ScatteredStructure;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.structure.TemplateBlock;
import com.exiledradio.backportcore.structure.TreePaths;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.StructureSteps;

import com.google.gson.JsonParser;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs' structures in 26.4's order ({@link StructureSteps}) and their pieces as 26.4 places them
 * (docs/STRUCTURE_PARITY.md). Each fails on what Core did before: after the trees, capped processors and loot left out.
 */
public final class StructureOrderTests {

    private static final String TOWER = "bcst_data:tiny_tower";

    private StructureOrderTests() {
    }

    /** Chunks being decorated, held in maps: stone to y 63, air above, unless set. */
    private static final class MapTarget implements DecorationRegion.Target {
        final Map<BlockPos, IBlockState> blocks = new HashMap<BlockPos, IBlockState>();
        final Map<BlockPos, NBTTagCompound> tiles = new HashMap<BlockPos, NBTTagCompound>();
        final Set<BlockPos> water = new HashSet<BlockPos>();
        final List<String> randoms = new ArrayList<String>();

        @Override
        public int minY() {
            return 0;
        }

        @Override
        public int maxYExclusive() {
            return 256;
        }

        @Override
        public boolean readable(int x, int z) {
            return true;
        }

        @Override
        public IBlockState get(int x, int y, int z) {
            IBlockState s = this.blocks.get(new BlockPos(x, y, z));
            return s != null ? s : (y < 64 ? Blocks.STONE : Blocks.AIR).getDefaultState();
        }

        @Override
        public boolean water(int x, int y, int z) {
            return this.water.contains(new BlockPos(x, y, z));
        }

        @Override
        public boolean set(int x, int y, int z, IBlockState state, boolean wet, NBTTagCompound tile) {
            BlockPos p = new BlockPos(x, y, z);
            this.blocks.put(p, state);
            if (wet || state == Blocks.WATER.getDefaultState()) {
                this.water.add(p);
            } else {
                this.water.remove(p);
            }
            if (tile != null) {
                this.tiles.put(p, tile);
            }
            return true;
        }

        /** The ground; under a lake, its floor; and a tree standing on it. */
        @Override
        public int height(String heightmap, int x, int z) {
            return heightmap.startsWith("OCEAN_FLOOR") ? 50 : heightmap.endsWith("_WG") ? 64 : 80;
        }

        @Override
        public Random random(int index, int step) {
            this.randoms.add(step + ":" + index);
            return new Random(31L * step + index);
        }

        int count(Block block, StructureBoundingBox inside) {
            int n = 0;
            for (Map.Entry<BlockPos, IBlockState> e : this.blocks.entrySet()) {
                if (e.getValue().getBlock() == block && inside.isVecInside(e.getKey())) {
                    n++;
                }
            }
            return n;
        }

        int count(Block block) {
            int n = 0;
            for (IBlockState s : this.blocks.values()) {
                if (s.getBlock() == block) {
                    n++;
                }
            }
            return n;
        }
    }

    private static JigsawElement element(String processors, String projection, String more) {
        return JigsawPools.element(new JsonParser().parse(("{'element_type':'minecraft:single_pool_element','location':"
                + "'bcst_data:parity','projection':'" + projection + "'" + more + ",'processors':{'processors':[" + processors + "]}}")
                .replace('\'', '"')).getAsJsonObject());
    }

    /** Places the parity piece at 0, 64, 0 with these processors and other fields of its element. */
    private static MapTarget piece(WorldServer world, String processors, String projection, String more, MapTarget target) {
        JigsawElement e = element(processors, projection, more);
        BlockPos at = new BlockPos(0, 64, 0);
        DataStructures.Piece p = new DataStructures.Piece(e, at, 1, Rotation.NONE, e.box(at, Rotation.NONE), true);
        DecorationRegion region = new DecorationRegion(world, target);
        p.addComponentParts(region, new Random(1L), new StructureBoundingBox(0, 1, 0, 15, 255, 15));
        region.flush();
        return target;
    }

    private static String rule(String input, String location, String output, String more) {
        return "{'processor_type':'minecraft:rule','rules':[{'input_predicate':" + input + ",'location_predicate':" + location
                + ",'output_state':{'Name':'minecraft:" + output + "'}" + more + "}]}";
    }

    private static final String ANY = "{'predicate_type':'minecraft:always_true'}";

    private static String block(String name) {
        return "{'predicate_type':'minecraft:block_match','block':'minecraft:" + name + "'}";
    }

    public static void schedule() {
        then(1, "structure order: steps and numbers", world -> {
            check("structure order: 26.4's eleven steps", StructureSteps.COUNT == 11 && StructureSteps.step("surface_structures") == 4
                    && StructureSteps.step("minecraft:underground_structures") == 3 && StructureSteps.step("vegetal_decoration") == 9
                    && "top_layer_modification".equals(StructureSteps.name(10)));
            DataStructures.JigsawDef tower = DataStructures.structures().get(new ResourceLocation(TOWER));
            check("structure order: a structure's step is read", tower != null && tower.step == 4);
            // Registry order: path, then namespace; 26.4's own structures count.
            int village = StructureSteps.index(new ResourceLocation("minecraft:village_desert"));
            int hut = StructureSteps.index(new ResourceLocation("minecraft:swamp_hut"));
            int tiny = StructureSteps.index(new ResourceLocation(TOWER));
            check("structure order: registry order, 26.4's own structures counted", hut < tiny && tiny < village
                    && StructureSteps.index(new ResourceLocation("minecraft:abandoned_camp_bamboo_jungle")) == 0, hut + " " + tiny + " " + village);
        });
        then(1, "structure order: processors over a piece", world -> {
            String cap = "{'processor_type':'minecraft:capped','limit':3,'delegate':" + rule(block("stone"), ANY, "gold_block", "") + "}";
            MapTarget t = piece(world, cap, "rigid", "", new MapTarget());
            check("structure order: capped changes its limit", t.count(Blocks.GOLD_BLOCK) == 3 && t.count(Blocks.STONE) == 22,
                    t.count(Blocks.GOLD_BLOCK));
            MapTarget again = piece(world, cap, "rigid", "", new MapTarget());
            check("structure order: capped picks the same blocks again", again.blocks.equals(t.blocks));

            t = piece(world, rule(block("chest"), ANY, "chest", ",'block_entity_modifier':{'type':'minecraft:append_loot',"
                    + "'loot_table':'minecraft:chests/simple_dungeon'}"), "rigid", "", new MapTarget());
            NBTTagCompound chest = t.tiles.get(new BlockPos(2, 65, 2));
            check("structure order: append_loot fills the chest", chest != null && "minecraft:chests/simple_dungeon".equals(chest.getString("LootTable")), chest);

            // Towns and Towers' streets are 1.16 files: grass_path there, dirt_path in their rules.
            net.minecraft.nbt.NBTTagCompound street = new net.minecraft.nbt.NBTTagCompound();
            street.setInteger("DataVersion", 2576);
            net.minecraft.nbt.NBTTagList size = new net.minecraft.nbt.NBTTagList();
            for (int i = 0; i < 3; i++) {
                size.appendTag(new net.minecraft.nbt.NBTTagInt(1));
            }
            street.setTag("size", size);
            net.minecraft.nbt.NBTTagCompound path = new net.minecraft.nbt.NBTTagCompound();
            path.setString("Name", "minecraft:grass_path");
            net.minecraft.nbt.NBTTagList palette = new net.minecraft.nbt.NBTTagList();
            palette.appendTag(path);
            street.setTag("palette", palette);
            net.minecraft.nbt.NBTTagCompound only = new net.minecraft.nbt.NBTTagCompound();
            net.minecraft.nbt.NBTTagList zero = new net.minecraft.nbt.NBTTagList();
            for (int i = 0; i < 3; i++) {
                zero.appendTag(new net.minecraft.nbt.NBTTagInt(0));
            }
            only.setTag("pos", zero);
            only.setInteger("state", 0);
            net.minecraft.nbt.NBTTagList blocks = new net.minecraft.nbt.NBTTagList();
            blocks.appendTag(only);
            street.setTag("blocks", blocks);
            TemplateBlock old = ModernTemplate.read(new net.minecraft.util.ResourceLocation("bcst", "old_street"), street)
                    .blockAt(BlockPos.ORIGIN, 0);
            check("structure order: an older file's block has today's name for the rules", old != null && old.is("dirt_path")
                    && old.state() != null && old.state().getBlock() == Blocks.GRASS_PATH, old);

            // A second piece over the first one's chest, in the same chunk: it must not roll the chest's loot.
            MapTarget twice = new MapTarget();
            String loot = rule(block("chest"), ANY, "chest", ",'block_entity_modifier':{'type':'minecraft:append_loot',"
                    + "'loot_table':'minecraft:chests/simple_dungeon'}");
            JigsawElement over = element(loot, "rigid", "");
            BlockPos at = new BlockPos(0, 64, 0);
            DecorationRegion both = new DecorationRegion(world, twice);
            String failed = null;
            try {
                for (int i = 0; i < 2; i++) {
                    new DataStructures.Piece(over, at, 1, Rotation.NONE, over.box(at, Rotation.NONE), true)
                            .addComponentParts(both, new Random(1L), new StructureBoundingBox(0, 1, 0, 15, 255, 15));
                }
                both.flush();
            } catch (RuntimeException e) {
                failed = e.toString();
            }
            check("structure order: a piece over another's loot chest", failed == null
                    && twice.tiles.get(new BlockPos(2, 65, 2)) != null, failed);

            MapTarget leaves = new MapTarget();
            leaves.blocks.put(new BlockPos(1, 64, 1), Blocks.LEAVES.getDefaultState());
            t = piece(world, rule(block("stone"), "{'predicate_type':'minecraft:tag_match','tag':'minecraft:leaves'}", "emerald_block", ""),
                    "rigid", "", leaves);
            check("structure order: tag_match reads the world", t.count(Blocks.EMERALD_BLOCK) == 1
                    && t.get(1, 64, 1).getBlock() == Blocks.EMERALD_BLOCK, t.count(Blocks.EMERALD_BLOCK));

            t = piece(world, rule("{'predicate_type':'minecraft:all_of','rules':[" + block("stone") + ",{'predicate_type':'minecraft:height_match',"
                    + "'min_inclusive':64,'max_inclusive':64}]}", ANY, "gold_block", ""), "rigid", "", new MapTarget());
            check("structure order: all_of and height_match", t.count(Blocks.GOLD_BLOCK) == 25, t.count(Blocks.GOLD_BLOCK));

            // Today's name for 1.12.2's stonebrick: the tag is looked up by the file's names.
            String rot = rule(block("stone"), ANY, "stone_bricks", "") + ",{'processor_type':'minecraft:block_rot','integrity':0.0,'rottable_blocks':";
            t = piece(world, rot + "'#minecraft:stone_bricks'}", "rigid", "", new MapTarget());
            check("structure order: block_rot wears a vanilla tag's blocks", t.count(Blocks.STONEBRICK) == 0, t.count(Blocks.STONEBRICK));
            t = piece(world, rot + "'#minecraft:ancient_city_replaceable'}", "rigid", "", new MapTarget());
            check("structure order: block_rot leaves others", t.count(Blocks.STONEBRICK) == 25, t.count(Blocks.STONEBRICK));

            t = piece(world, "{'processor_type':'minecraft:gravity','heightmap':'OCEAN_FLOOR_WG','offset':-1}", "rigid", "", new MapTarget());
            check("structure order: gravity follows its own heightmap", t.get(0, 49, 0).getBlock() == Blocks.STONE
                    && t.blocks.containsKey(new BlockPos(0, 49, 0)) && !t.blocks.containsKey(new BlockPos(0, 64, 0)));
            t = piece(world, "", "terrain_matching", "", new MapTarget());
            check("structure order: terrain_matching lies on the ground, not on a tree", t.blocks.containsKey(new BlockPos(0, 63, 0))
                    && !t.blocks.containsKey(new BlockPos(0, 79, 0)));
        });
        then(1, "structure order: paths under trees", world -> {
            MapTarget t = new MapTarget();
            DecorationRegion region = new DecorationRegion(world, t);
            for (int x = 0; x < 3; x++) {
                t.set(x, 63, 0, Blocks.GRASS_PATH.getDefaultState(), false, null);
            }
            t.set(0, 64, 0, Blocks.LEAVES.getDefaultState(), false, null);
            TreePaths.during(region, new BlockPos(1, 64, 0), () -> t.set(1, 64, 0, Blocks.LEAVES.getDefaultState(), false, null));
            check("structure order: a village tree makes the path under it dirt", t.get(0, 63, 0).getBlock() == Blocks.GRASS_PATH
                    && t.get(1, 63, 0).getBlock() == Blocks.DIRT && t.get(2, 63, 0).getBlock() == Blocks.GRASS_PATH);
            Paths paths = new Paths(world, 520, 520);
            MinecraftForge.EVENT_BUS.register(paths);
            MinecraftForge.TERRAIN_GEN_BUS.register(paths);
            try {
                for (int dx = 0; dx < 3; dx++) {
                    for (int dz = 0; dz < 3; dz++) {
                        world.getChunk(520 + dx, 520 + dz);
                    }
                }
            } finally {
                MinecraftForge.EVENT_BUS.unregister(paths);
                MinecraftForge.TERRAIN_GEN_BUS.unregister(paths);
            }
            StringBuilder got = new StringBuilder();
            for (int x = 0; paths.at != null && x < 5; x++) {
                got.append(world.getBlockState(paths.at.add(x, 0, 0)).getBlock() == Blocks.DIRT ? 'd'
                        : world.getBlockState(paths.at.add(x, 0, 0)).getBlock() == Blocks.GRASS_PATH ? 'p' : '?');
            }
            // Leaves before the path's chunk grew its trees; new leaves; a new log; a huge mushroom; nothing.
            check("structure order: a chunk's new trees make the paths under them dirt", "pddpp".contentEquals(got), got);
        });
        then(1, "structure order: a spawner's tile", world -> {
            BlockPos far = new BlockPos(-9000, 40, 9000);
            NBTTagCompound pig = new NBTTagCompound();
            NBTTagCompound entity = new NBTTagCompound();
            entity.setString("id", "minecraft:pig");
            pig.setTag("SpawnData", entity);
            boolean before = world.getChunkProvider().chunkExists(far.getX() >> 4, far.getZ() >> 4);
            net.minecraft.tileentity.TileEntity te = StructureSteps.tile(world, far, Blocks.MOB_SPAWNER.getDefaultState(), pig);
            check("structure order: a spawner's tile loads no chunk (it would be made inside itself)", !before && te != null
                    && "minecraft:pig".equals(te.writeToNBT(new NBTTagCompound()).getCompoundTag("SpawnData").getString("id"))
                    && !world.getChunkProvider().chunkExists(far.getX() >> 4, far.getZ() >> 4));
        });
        then(1, "structure order: water", world -> {
            if (!com.exiledradio.backportcore.waterlog.Waterlogging.isAvailable()) {
                return;
            }
            BlockPos slab = new BlockPos(4, 65, 2);
            MapTarget sea = new MapTarget();
            sea.set(5, 65, 2, Blocks.WATER.getDefaultState(), true, null);
            check("structure order: water beside a piece fills its slab", piece(world, "", "rigid", "", sea).water.contains(slab));
            sea = new MapTarget();
            sea.set(5, 65, 2, Blocks.WATER.getDefaultState(), true, null);
            check("structure order: override_liquid_settings keeps it dry", !piece(world, "", "rigid",
                    ",'override_liquid_settings':'ignore_waterlogging'", sea).water.contains(slab));
        });
        then(1, "structure order: before the trees", world -> {
            boolean now = towerBeforeTrees(world, new BlockPos(4000, 64, 4000));
            check("structure order: a structure stands before its chunk's trees grow", now);
            StructureSteps.setEarly(false);
            boolean old;
            try {
                old = towerBeforeTrees(world, new BlockPos(-4000, 64, 4000));
            } finally {
                StructureSteps.setEarly(true);
            }
            check("structure order: (the check fails on the order before 1.9.0)", !old);
        });
        then(1, "structure order: stamped once", world -> {
            StructureLocate.Found f = StructureLocate.nearest(world, new BlockPos(4000, 64, -4000), TOWER);
            DataStructures.Start start = ((DataStructures.Generator) ScatteredStructure.of(world, TOWER)).startAt(world, f.chunk.x, f.chunk.z);
            StructureBoundingBox box = start.getBoundingBox();
            MapTarget t = new MapTarget();
            for (int cx = box.minX >> 4; cx <= box.maxX >> 4; cx++) {
                for (int cz = box.minZ >> 4; cz <= box.maxZ >> 4; cz++) {
                    for (int k = 0; k < StructureSteps.COUNT; k++) {
                        int before = t.blocks.size();
                        StructureSteps.stamp(world, cx, cz, k, t);
                        if (k != 4 && t.blocks.size() != before) {
                            check("structure order: built in its own step only", false, StructureSteps.name(k));
                        }
                    }
                }
            }
            // Only inside this tower: another set of the test pack has the same tower, and one of those may stand in the same chunks.
            check("structure order: a decorating generator gets the whole tower", t.count(Blocks.LAPIS_BLOCK, box) == 10
                    && t.count(Blocks.GOLD_BLOCK, box) == 3 && t.count(Blocks.EMERALD_BLOCK, box) == 1,
                    t.count(Blocks.LAPIS_BLOCK, box) + " of " + t.count(Blocks.LAPIS_BLOCK));
            for (int cx = box.minX >> 4; cx <= box.maxX >> 4; cx++) {
                for (int k = 0; k < StructureSteps.COUNT; k++) {
                    StructureSteps.stamp(world, cx, box.minZ >> 4, k, new MapTarget());
                }
            }
            check("structure order: one region serves every chunk", StructureSteps.regionsMade(world) == 1, StructureSteps.regionsMade(world));
            check("structure order: its random is the step's and the structure's", t.randoms.contains("4:"
                    + StructureSteps.index(new ResourceLocation(TOWER))), t.randoms);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    world.getChunk(f.chunk.x + dx, f.chunk.z + dz);
                }
            }
            check("structure order: and populate does not build it again", count(world, box, Blocks.LAPIS_BLOCK) == 0);
        });
    }

    private static int count(World world, StructureBoundingBox box, Block block) {
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBox(new BlockPos(box.minX, box.minY, box.minZ), new BlockPos(box.maxX, box.maxY, box.maxZ))) {
            if (world.getBlockState(p).getBlock() == block) {
                n++;
            }
        }
        return n;
    }

    /** Counts the tower's blocks in a chunk's columns at the moment its biome starts to decorate. */
    public static final class Paths {
        final World world;
        final int cx;
        final int cz;
        BlockPos at;

        Paths(World world, int cx, int cz) {
            this.world = world;
            this.cx = cx;
            this.cz = cz;
        }

        private boolean here(World w, int x, int z) {
            return w == this.world && x == this.cx && z == this.cz;
        }

        private void put(int dx, int dy, Block block) {
            this.world.setBlockState(this.at.add(dx, dy, 0), block.getDefaultState(), 2 | 16);
        }

        /** The structure: five paths, above any tree of the chunk. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void build(PopulateChunkEvent.Populate event) {
            if (this.at == null && event.getType() == PopulateChunkEvent.Populate.EventType.DUNGEON
                    && here(event.getWorld(), event.getChunkX(), event.getChunkZ())) {
                BlockPos column = new BlockPos((this.cx << 4) + 12, 0, (this.cz << 4) + 12);
                this.at = new BlockPos(column.getX(), this.world.getHeight(column).getY() + 60, column.getZ());
                for (int x = 0; x < 5; x++) {
                    put(x, 0, Blocks.GRASS_PATH);
                }
                put(0, 1, Blocks.LEAVES);
                TreePaths.placed(this.world, this.at.getX() >> 4, this.at.getZ() >> 4);
            }
        }

        /** The trees. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void grow(DecorateBiomeEvent.Pre event) {
            if (this.at != null && here(event.getWorld(), event.getChunkPos().x, event.getChunkPos().z)) {
                put(1, 1, Blocks.LEAVES);
                put(2, 1, Blocks.LOG);
                put(3, 1, Blocks.BROWN_MUSHROOM_BLOCK);
            }
        }
    }

    public static final class Probe {
        final World world;
        final StructureBoundingBox box;
        int seen;

        Probe(World world, StructureBoundingBox box) {
            this.world = world;
            this.box = box;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void trees(DecorateBiomeEvent.Pre event) {
            ChunkPos c = event.getChunkPos();
            int x0 = (c.x << 4) + 8;
            int z0 = (c.z << 4) + 8;
            if (event.getWorld() == this.world && this.box.intersectsWith(x0, z0, x0 + 15, z0 + 15)) {
                this.seen += count(this.world, new StructureBoundingBox(Math.max(x0, this.box.minX), this.box.minY, Math.max(z0, this.box.minZ),
                        Math.min(x0 + 15, this.box.maxX), this.box.maxY, Math.min(z0 + 15, this.box.maxZ)), Blocks.LAPIS_BLOCK);
            }
        }
    }

    private static boolean towerBeforeTrees(WorldServer world, BlockPos near) throws Exception {
        StructureLocate.Found f = StructureLocate.nearest(world, near, TOWER);
        DataStructures.Start start = ((DataStructures.Generator) ScatteredStructure.of(world, TOWER)).startAt(world, f.chunk.x, f.chunk.z);
        StructureBoundingBox box = start.getBoundingBox();
        Probe probe = new Probe(world, box);
        MinecraftForge.EVENT_BUS.register(probe);
        try {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    world.getChunk(f.chunk.x + dx, f.chunk.z + dz);
                }
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(probe);
        }
        int all = count(world, box, Blocks.LAPIS_BLOCK);
        check("structure order: the tower is there after populate", all == 10, all);
        return probe.seen == 10;
    }
}
