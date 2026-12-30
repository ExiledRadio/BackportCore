package com.exiledradio.backportcore.selftest.structure;

import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.structure.ChunkMarks;
import com.exiledradio.backportcore.structure.ConcentricRings;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.StructureOverrides;
import com.exiledradio.backportcore.worldgen.ModernTemples;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStronghold;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.WoodlandMansion;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Vanilla structure overrides from data packs (structure/StructureOverrides): the {@code selftest_overrides} drop-in
 * pack replaces {@code minecraft:desert_pyramid} (no set of its own: 26.3's set) and {@code minecraft:stronghold}
 * (concentric rings), removes {@code minecraft:mansion} (an empty vanilla set), and leaves {@code minecraft:igloo} to
 * 1.12.2 (a hardcoded type). Only with {@code -PselftestOnly=overrides}: the pack changes vanilla structures the rest
 * of the suite checks, so any other run deletes it before Core reads its data.
 */
public final class OverrideTests {

    private static final String PACK = "selftest_overrides";
    private static final String RES = "/assets/" + SelfTestMod.MOD_ID + "/overrides/";
    private static final String[] FILES = {"pack.mcmeta", "data/minecraft/worldgen/structure/desert_pyramid.json",
            "data/minecraft/worldgen/structure/stronghold.json", "data/minecraft/worldgen/structure/igloo.json",
            "data/minecraft/worldgen/structure_set/strongholds.json", "data/minecraft/worldgen/structure_set/woodland_mansions.json"};
    /**
     * 26.3's ring positions for seed 12345, distance 32, spread 3, count 12, no biome search
     * (tools/vanilla-oracle/concentric_rings.py).
     */
    private static final int[][] RINGS_12345 = {{-105, 124}, {-39, -107}, {114, 21}, {293, 0}, {178, 308}, {-172, 299},
            {-307, 0}, {-177, -306}, {144, -249}, {437, 329}, {-296, 393}, {-380, -286}};

    private static final String DESERT = "minecraft:desert_pyramid";
    private static final String STRONGHOLD = "minecraft:stronghold";
    private static final String MANSION = "minecraft:mansion";

    private OverrideTests() {
    }

    static boolean wanted() {
        return Arrays.asList(System.getProperty("backportcore.selftest.only", "").split(",")).contains("overrides");
    }

    /** Before Core reads its data: the pack, only for this group. */
    public static void preInit() {
        File dir = new File(DataPacks.dropInFolder(), PACK);
        try {
            if (!wanted()) {
                delete(dir);
                return;
            }
            for (String f : FILES) {
                File out = new File(dir, f);
                out.getParentFile().mkdirs();
                try (InputStream in = OverrideTests.class.getResourceAsStream(RES + f)) {
                    Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (Exception e) {
            SelfTestRunner.fail("overrides: the test pack written", e);
        }
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                delete(c);
            }
        }
        if (f.exists() && !f.delete()) {
            SelfTestRunner.fail("overrides: an old test pack deleted", f);
        }
    }

    private static final Field WORLD = ReflectionHelper.findField(MapGenBase.class, "world", "field_75039_c");

    private static <T extends MapGenStructure> T inWorld(T generator, WorldServer world) {
        try {
            WORLD.set(generator, world);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return generator;
    }

    /** Calls a P160-wrapped method's original (renamed) body, or the wrapper. */
    private static Object call(Object target, Class<?> owner, String name, Class<?>[] types, Object... args) throws Exception {
        Method m = owner.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(target, args);
    }

    private static Method wrapped(Class<?> owner, String mcp, String srg, Class<?>... types) {
        for (String n : new String[] {mcp, srg}) {
            try {
                Method m = owner.getDeclaredMethod(n, types);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                // the other name
            }
        }
        throw new IllegalStateException(mcp + " not found on " + owner);
    }

    public static void schedule() {
        then(1, "overrides: loading", world -> {
            check("overrides: P160 applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P160")),
                    com.exiledradio.backportcore.asm.Asm.state("P160"));
            check("overrides: the pack replaces the desert pyramid and the stronghold",
                    StructureOverrides.replaced().equals(new java.util.TreeSet<String>(Arrays.asList(DESERT, STRONGHOLD))),
                    StructureOverrides.describe());
            check("overrides: an empty vanilla set removes the mansion", StructureOverrides.removed().contains(MANSION)
                    && StructureOverrides.overridden(MANSION), StructureOverrides.describe());
            String skipped = DataStructures.skipped().toString();
            check("overrides: a hardcoded type keeps 1.12.2's igloo", !StructureOverrides.overridden("minecraft:igloo")
                    && skipped.contains("minecraft:igloo: the pack's minecraft:igloo keeps"), skipped);
            DataStructures.SetDef desert = DataStructures.sets().get(new ResourceLocation("minecraft:desert_pyramids"));
            check("overrides: a replacing structure with no set goes on 26.3's", desert != null && desert.placement.grid().spacing() == 32
                    && desert.placement.grid().separation() == 8 && desert.placement.grid().salt() == 14357617
                    && desert.structures.size() == 1 && desert.structures.get(0).replaces(), desert);
            DataStructures.SetDef rings = DataStructures.sets().get(new ResourceLocation("minecraft:strongholds"));
            check("overrides: the pack's stronghold set is concentric rings", rings != null && rings.placement.rings() != null
                    && rings.placement.rings().count == 12 && rings.kind.equals("minecraft:strongholds")
                    && rings.placement.rings().preferredBiomes.contains("minecraft:plains"), rings);
            check("overrides: /locate knows them", StructureLocate.known(STRONGHOLD) && StructureLocate.known(DESERT));
        });

        then(1, "overrides: 26.3's ring positions", world -> {
            ConcentricRings plain = new ConcentricRings(32, 3, 12, Collections.<String>emptySet());
            List<ChunkPos> got = plain.generate(12345L, (qx, qz, size) -> new String[size * size]);
            List<ChunkPos> want = new ArrayList<ChunkPos>();
            for (int[] p : RINGS_12345) {
                want.add(new ChunkPos(p[0], p[1]));
            }
            check("overrides: ring positions by hand (no biome search)", got.equals(want), got);
            // A preferred biome everywhere: the search keeps a random quart of the square, within 112 blocks.
            ConcentricRings biased = new ConcentricRings(32, 3, 12, Collections.singleton("minecraft:plains"));
            List<ChunkPos> moved = biased.generate(12345L, (qx, qz, size) -> {
                String[] all = new String[size * size];
                Arrays.fill(all, "minecraft:plains");
                return all;
            });
            boolean near = moved.size() == 12;
            for (int i = 0; near && i < 12; i++) {
                near = Math.abs(moved.get(i).x - want.get(i).x) <= 8 && Math.abs(moved.get(i).z - want.get(i).z) <= 8;
            }
            check("overrides: the biome search moves each position by at most 112 blocks", near && !moved.equals(want), moved);
            DataStructures.SetDef set = DataStructures.sets().get(new ResourceLocation("minecraft:strongholds"));
            if (set == null || set.placement.rings() == null) {
                return;
            }
            ConcentricRings.Positions p = set.placement.rings().positions(world);
            boolean ring1 = p.chunks.size() == 12;
            for (int i = 0; ring1 && i < 3; i++) {
                double d = Math.sqrt(p.chunks.get(i).x * (double) p.chunks.get(i).x + p.chunks.get(i).z * (double) p.chunks.get(i).z);
                ring1 = d >= 80 && d <= 176;
            }
            check("overrides: the world's first ring is 88 to 168 chunks out (and a biome search)", ring1, p.chunks);
            check("overrides: the positions are kept per world", set.placement.rings().positions(world) == p);
        });

        then(1, "overrides: 1.12.2's generators stop", world -> {
            try {
                MapGenStronghold sh = inWorld(new MapGenStronghold(), world);
                BlockPos old = (BlockPos) call(sh, MapGenStronghold.class, "backportcore$nearest",
                        new Class<?>[] {net.minecraft.world.World.class, BlockPos.class, boolean.class}, world, world.getSpawnPoint(), false);
                check("overrides: 1.12.2's own stronghold search still runs underneath", old != null, old);
                if (old != null) {
                    int cx = old.getX() >> 4;
                    int cz = old.getZ() >> 4;
                    boolean raw = (Boolean) call(sh, MapGenStronghold.class, "backportcore$canSpawn", new Class<?>[] {int.class, int.class}, cx, cz);
                    boolean gated = (Boolean) wrapped(MapGenStronghold.class, "canSpawnStructureAtCoords", "func_75047_a", int.class, int.class)
                            .invoke(sh, cx, cz);
                    check("overrides: P160 stops 1.12.2's stronghold start in a new chunk", raw && !gated, raw + " " + gated);
                }
                WoodlandMansion mansion = inWorld(new WoodlandMansion(null), world);
                check("overrides: a removed id starts nothing", !StructureOverrides.canSpawn(true, mansion, 6000, 6000));
                MapGenScatteredFeature temples = inWorld(new MapGenScatteredFeature(), world);
                int[] desert = null;
                int[] other = null;
                for (int r = 0; r < 200 && (desert == null || other == null); r++) {
                    int cx = (r % 20) * 37 - 300;
                    int cz = (r / 20) * 41 - 300;
                    Biome b = world.getBiomeProvider().getBiome(new BlockPos((cx << 4) + 8, 0, (cz << 4) + 8));
                    String id = ModernTemples.templeId(b);
                    if (DESERT.equals(id) && desert == null && world.getChunkProvider().getLoadedChunk(cx, cz) == null
                            && !world.getChunkProvider().isChunkGeneratedAt(cx, cz)) {
                        desert = new int[] {cx, cz};
                    } else if (id != null && !DESERT.equals(id) && other == null) {
                        other = new int[] {cx, cz};
                    }
                }
                if (desert != null) {
                    check("overrides: 1.12.2's desert temple stops", !StructureOverrides.canSpawn(true, temples, desert[0], desert[1]));
                }
                if (other != null) {
                    check("overrides: 1.12.2's other temples stay (seed parity)", StructureOverrides.canSpawn(true, temples, other[0], other[1]));
                }
                check("overrides: the jungle temple is not overridden", !StructureOverrides.overridden("minecraft:jungle_pyramid")
                        && StructureOverrides.idsOf(temples).contains("minecraft:jungle_pyramid"));
                // An old chunk (made before the pack) keeps 1.12.2's: the spawn chunk, its mark emptied for a moment.
                BlockPos spawn = world.getSpawnPoint();
                Chunk c = world.getChunk(spawn);
                String[] was = ChunkMarks.markOf(c);
                ChunkMarks.set(c);
                boolean oldMay = StructureOverrides.oldMayStart(world, STRONGHOLD, c.x, c.z)
                        && StructureOverrides.canSpawn(true, sh, c.x, c.z);
                ChunkMarks.set(c, STRONGHOLD);
                boolean newStops = !StructureOverrides.oldMayStart(world, STRONGHOLD, c.x, c.z);
                ChunkMarks.set(c, was == null ? StructureOverrides.current() : was);
                check("overrides: an old chunk keeps the old generator's starts; a marked one does not", oldMay && newStops);
            } catch (Exception e) {
                SelfTestRunner.fail("overrides: 1.12.2's generators stop", e);
            }
        });

        then(1, "overrides: locate and the eye of ender", world -> {
            BlockPos spawn = world.getSpawnPoint();
            StructureLocate.Found found = null;
            try {
                found = StructureLocate.nearest(world, spawn, STRONGHOLD);
            } catch (StructureLocate.Unavailable e) {
                SelfTestRunner.fail("overrides: /locate stronghold", e.getMessage());
            }
            DataStructures.SetDef set = DataStructures.sets().get(new ResourceLocation("minecraft:strongholds"));
            boolean onRing = found != null && set != null
                    && set.placement.rings().positions(world).contains(found.pos.getX() >> 4, found.pos.getZ() >> 4);
            check("overrides: /locate finds the pack's stronghold on a ring", onRing, found);
            BlockPos eye = world.findNearestStructure("Stronghold", spawn, false);
            check("overrides: an eye of ender leads to it (1.12.2's name, P160)", eye != null && found != null
                    && eye.getX() >> 4 == found.pos.getX() >> 4 && eye.getZ() >> 4 == found.pos.getZ() >> 4, eye + " vs " + found);
            if (found != null && set != null) {
                // A fresh layout: the world may keep a start an earlier run saved there under other packs.
                DataStructures.Choice choice = DataStructures.choose(set, world, found.pos.getX() >> 4, found.pos.getZ() >> 4);
                java.util.List<?> pieces = choice == null ? null : DataStructures.assemble(choice, world);
                check("overrides: the pack's stronghold lays out", choice != null && STRONGHOLD.equals(choice.def.id.toString())
                        && pieces != null && pieces.size() == 3, pieces);
            }
            StructureLocate.Found desert = null;
            try {
                desert = StructureLocate.nearest(world, spawn, DESERT);
            } catch (StructureLocate.Unavailable e) {
                SelfTestRunner.fail("overrides: /locate desert pyramid", e.getMessage());
            }
            check("overrides: /locate finds the pack's desert pyramid on 26.3's grid", desert != null && desert.chunk != null
                    && com.exiledradio.backportcore.structure.VanillaPlacements.V1_16_5.DESERT_PYRAMID != null
                    && new com.exiledradio.backportcore.structure.ScatteredPlacement(32, 8, 14357617)
                    .candidate(world.getSeed(), desert.chunk.x, desert.chunk.z).equals(desert.chunk), desert);
            StructureLocate.Found mansion = null;
            try {
                mansion = StructureLocate.nearest(world, spawn, MANSION, 4, false);
            } catch (StructureLocate.Unavailable e) {
                // fine: none
            }
            check("overrides: a removed mansion is not found in new land", mansion == null, mansion);
        });

        then(1, "overrides: chunk marks", world -> {
            Chunk spawn = world.getChunk(world.getSpawnPoint());
            // The test world can outlive a run without the pack: make a chunk that is new to this run.
            int nx = 3000;
            while (world.getChunkProvider().isChunkGeneratedAt(nx, 3000)) {
                nx += 7;
            }
            Chunk fresh = world.getChunk(nx, 3000);
            check("overrides: a chunk made under the pack carries its ids", Arrays.equals(ChunkMarks.markOf(fresh), StructureOverrides.current()),
                    Arrays.toString(ChunkMarks.markOf(fresh)));
            String[] was = ChunkMarks.markOf(spawn);
            ChunkMarks.set(spawn, STRONGHOLD);
            NBTTagCompound root = new NBTTagCompound();
            root.setTag("Level", new NBTTagCompound());
            MinecraftForge.EVENT_BUS.post(new ChunkDataEvent.Save(spawn, root));
            Chunk other = new Chunk(world, 99999, 99999);
            MinecraftForge.EVENT_BUS.post(new ChunkDataEvent.Load(other, root));
            check("overrides: the mark is saved and read back", Arrays.equals(ChunkMarks.markOf(other), new String[] {STRONGHOLD}),
                    root + " " + Arrays.toString(ChunkMarks.markOf(other)));
            NBTTagCompound legacy = new NBTTagCompound();
            legacy.setTag("Level", new NBTTagCompound());
            Chunk old = new Chunk(world, 99998, 99998);
            MinecraftForge.EVENT_BUS.post(new ChunkDataEvent.Load(old, legacy));
            check("overrides: a chunk saved without a mark carries none", ChunkMarks.markOf(old) != null && ChunkMarks.markOf(old).length == 0);
            ChunkMarks.set(spawn, was == null ? new String[0] : was);
            check("overrides: a chunk not made yet will be made under the pack", ChunkMarks.markAt(world, 50000, 50000) == null
                    && ChunkMarks.generatedUnder(world, 50000, 50000, DESERT));
        });
    }
}
