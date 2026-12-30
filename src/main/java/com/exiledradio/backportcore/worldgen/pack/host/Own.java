package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.structure.StructureRandoms;
import com.exiledradio.backportcore.worldgen.pack.gen.Beard;
import com.exiledradio.backportcore.worldgen.pack.world.Level;

import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.ChunkGeneratorEnd;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.structure.MapGenEndCity;
import com.exiledradio.backportcore.terrain.WorldHeights;
import net.minecraft.world.gen.structure.MapGenMineshaft;
import net.minecraft.world.gen.structure.MapGenNetherBridge;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStronghold;
import net.minecraft.world.gen.structure.MapGenStructureIO;
import net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureEndCityPieces;
import net.minecraft.world.gen.structure.StructureMineshaftStart;
import net.minecraft.world.gen.structure.StructureOceanMonument;
import net.minecraft.world.gen.structure.StructureOceanMonumentPieces;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.world.gen.structure.StructureStrongholdPieces;
import net.minecraft.world.gen.structure.StructureVillagePieces;
import net.minecraft.world.gen.structure.WoodlandMansion;
import net.minecraft.world.gen.structure.WoodlandMansionPieces;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

/** 1.12.2's own structures where today's sets put them in a pack's world, each laid out with today's random numbers. */
final class Own {

    private Own() {
    }

    /** The names these starts are saved by. */
    static void register() {
        MapGenStructureIO.registerStructure(MonumentStart.class, "BackportCoreMonument");
        MapGenStructureIO.registerStructure(EndStart.class, "BackportCoreEndCity");
        MapGenStructureIO.registerStructure(MansionStart.class, "BackportCoreMansion");
    }

    /** Today's numbers, and what they were before the last draw below a bound: 1.12.2 places a finished layout with it. */
    private static final class Steps extends Random {
        private static final long MASK = (1L << 48) - 1L;
        private long state;
        private long before;

        Steps(long seed, int x, int z) {
            super(0L);
            // As StructureRandoms.start.
            this.setSeed(seed);
            long a = this.nextLong();
            long b = this.nextLong();
            this.setSeed((long) x * a ^ (long) z * b ^ seed);
        }

        @Override
        public void setSeed(long seed) {
            this.state = (seed ^ 0x5DEECE66DL) & MASK;
        }

        @Override
        protected int next(int bits) {
            this.state = this.state * 0x5DEECE66DL + 0xBL & MASK;
            return (int) (this.state >>> 48 - bits);
        }

        @Override
        public int nextInt(int bound) {
            this.before = this.state;
            return super.nextInt(bound);
        }
    }

    /** Puts a finished layout ten blocks or more under the sea, down to the world's floor: 1.12.2 stops at y 0. */
    private static void under(StructureStart start, Level level, int minY, int sea, Steps random) {
        StructureBoundingBox b = start.getBoundingBox();
        if (b.getYSize() + 1 < sea - 10) {
            random.state = random.before;
        }
        below(start, level, minY, random);
    }

    private static void below(StructureStart start, Level level, int minY, Random random) {
        StructureBoundingBox b = start.getBoundingBox();
        int top = b.getYSize() + minY + 1;
        int most = level.seaLevel() - 10;
        if (top < most) {
            top += random.nextInt(most - top);
        }
        shift(start, top - b.maxY);
    }

    private static void shift(StructureStart start, int dy) {
        if (dy == 0) {
            return;
        }
        for (StructureComponent c : start.getComponents()) {
            c.offset(0, dy, 0);
        }
        start.getBoundingBox().offset(0, dy, 0);
    }

    /** What lays its starts out when asked. */
    private interface Layouts {
        StructureStart laid(long key);

        void lay(World world, int x, int z);
    }

    /** A start, laid out now if it is not yet, or null where it came to nothing or does not reach the chunk. */
    private static StructureStart laid(Layouts gen, World world, ChunkPos at, int x, int z) {
        long key = ChunkPos.asLong(at.x, at.z);
        StructureStart s = gen.laid(key);
        if (s == null) {
            gen.lay(world, at.x, at.z);
            s = gen.laid(key);
        }
        if (s == null || !s.isSizeableStructure()) {
            return null;
        }
        StructureBoundingBox b = s.getBoundingBox();
        boolean near = b != null && b.maxX + 12 >= x << 4 && b.minX - 12 <= (x << 4) + 15 && b.maxZ + 12 >= z << 4 && b.minZ - 12 <= (z << 4) + 15;
        return near ? s : null;
    }

    // ---- villages

    /**
     * 1.12.2's villages, each house put on the ground as the village is laid out: 1.12.2 measures it as it builds, from
     * whatever part of the house is there, and the ground could not follow.
     */
    static final class Village extends MapGenVillage implements Layouts {
        /** How far a house's box reaches above its ground. */
        private static final Map<Class<?>, Integer> TOPS = new HashMap<Class<?>, Integer>();
        private static final Field GROUND = ReflectionHelper.findField(StructureVillagePieces.Village.class, "averageGroundLvl", "field_143015_k");

        static {
            TOPS.put(StructureVillagePieces.Church.class, 11);
            TOPS.put(StructureVillagePieces.Field1.class, 3);
            TOPS.put(StructureVillagePieces.Field2.class, 3);
            TOPS.put(StructureVillagePieces.Hall.class, 6);
            TOPS.put(StructureVillagePieces.House1.class, 8);
            TOPS.put(StructureVillagePieces.House2.class, 5);
            TOPS.put(StructureVillagePieces.House3.class, 6);
            TOPS.put(StructureVillagePieces.House4Garden.class, 5);
            TOPS.put(StructureVillagePieces.Torch.class, 3);
            TOPS.put(StructureVillagePieces.Well.class, 3);
            TOPS.put(StructureVillagePieces.Start.class, 3);
            TOPS.put(StructureVillagePieces.WoodHut.class, 5);
        }

        private final Starts.Kind kind;
        private final Level level;

        Village(Starts starts, Level level) {
            this.kind = starts.kind("village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga");
            this.level = level;
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            StructureStart start = super.getStructureStart(x, z);
            int floor = this.world.provider.getAverageGroundLevel() - 1;
            StructureBoundingBox all = null;
            for (StructureComponent c : start.getComponents()) {
                Integer top = TOPS.get(c.getClass());
                StructureBoundingBox b = c.getBoundingBox();
                if (top != null && ground(c) < 0) {
                    int sum = 0;
                    for (int bz = b.minZ; bz <= b.maxZ; bz++) {
                        for (int bx = b.minX; bx <= b.maxX; bx++) {
                            sum += Math.max(this.level.bare(bx, bz)[0], floor);
                        }
                    }
                    int average = sum / (b.getXSize() * b.getZSize());
                    try {
                        GROUND.setInt(c, average);
                        c.offset(0, average - b.maxY + top, 0);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }
                if (all == null) {
                    all = new StructureBoundingBox(b);
                } else {
                    all.expandTo(b);
                }
            }
            if (all != null) {
                StructureBoundingBox box = start.getBoundingBox();
                box.minY = all.minY;
                box.maxY = all.maxY;
            }
            return start;
        }

        private static int ground(StructureComponent c) {
            try {
                return GROUND.getInt(c);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        void beard(World world, int x, int z, Beard beard) {
            for (ChunkPos at : this.kind.near(x, z, 8)) {
                StructureStart s = Own.laid(this, world, at, x, z);
                if (s == null) {
                    continue;
                }
                for (StructureComponent c : s.getComponents()) {
                    StructureBoundingBox b = c.getBoundingBox();
                    int ground = TOPS.containsKey(c.getClass()) ? ground(c) : -1;
                    if (ground >= 0 && beard.near(b.minX, b.minZ, b.maxX, b.maxZ)) {
                        beard.box(Beard.THIN, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, ground - b.minY);
                    }
                }
            }
        }

        @Override
        public StructureStart laid(long key) {
            return this.structureMap.get(key);
        }

        @Override
        public void lay(World world, int x, int z) {
            this.generate(world, x, z, null);
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    // ---- strongholds and mineshafts

    /** 1.12.2 builds every right turn of a stronghold as a left one, and the rest goes another way than today's: turns them back. */
    private static final class Turns {
        private static Field kind;
        private final World world;
        private final StructureStrongholdPieces.Stairs2 first;
        private StructureComponent was;
        private StructureComponent is;

        Turns(World world, StructureStrongholdPieces.Stairs2 first) {
            this.world = world;
            this.first = first;
        }

        List<StructureComponent> list() {
            return new ArrayList<StructureComponent>() {
                private static final long serialVersionUID = 1L;

                @Override
                public boolean add(StructureComponent c) {
                    StructureBoundingBox b = c.getBoundingBox();
                    if (c instanceof StructureStrongholdPieces.Corridor && Math.min(b.getXSize(), b.getZSize()) == 1) {
                        // 1.12.2 closes a gap of one block with a corridor too, today's game leaves it.
                        return false;
                    }
                    return super.add(Turns.this.turned(c));
                }
            };
        }

        private StructureComponent turned(StructureComponent c) {
            if (c.getClass() != StructureStrongholdPieces.LeftTurn.class || picked() != StructureStrongholdPieces.RightTurn.class) {
                return c;
            }
            if (c != this.was) {
                this.was = c;
                this.is = new StructureStrongholdPieces.RightTurn();
                this.is.readStructureBaseNBT(this.world, c.createStructureBaseNBT());
            }
            return this.is;
        }

        /** What was drawn for the last piece. */
        private Object picked() {
            Object weight = this.first.lastPlaced;
            try {
                if (kind == null && weight != null) {
                    for (Class<?> c = weight.getClass(); kind == null && c != Object.class; c = c.getSuperclass()) {
                        for (Field f : c.getDeclaredFields()) {
                            if (f.getType() == Class.class) {
                                f.setAccessible(true);
                                kind = f;
                            }
                        }
                    }
                }
                return weight == null ? null : kind.get(weight);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static final class Stronghold extends MapGenStronghold implements Layouts {
        private final Starts.Kind kind;
        private final Level level;

        Stronghold(Starts starts, Level level) {
            this.kind = starts.kind("stronghold");
            this.level = level;
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            for (int i = 0; ; i++) {
                Random random = StructureRandoms.start(this.world.getSeed() + i, x, z);
                StructureStrongholdPieces.prepareStructurePieces();
                StructureStrongholdPieces.Stairs2 first = new StructureStrongholdPieces.Stairs2(0, random, (x << 4) + 2, (z << 4) + 2);
                Turns turns = new Turns(this.world, first);
                List<StructureComponent> all = turns.list();
                first.pendingChildren = turns.list();
                all.add(first);
                first.buildComponent(first, all, random);
                while (!first.pendingChildren.isEmpty()) {
                    first.pendingChildren.remove(random.nextInt(first.pendingChildren.size())).buildComponent(first, all, random);
                }
                if (first.strongholdPortalRoom == null) {
                    continue;
                }
                // 1.12.2's own layout only gives the start its class and place.
                StructureStart start = new MapGenStronghold.Start(this.world, new Random(0L), x, z);
                start.getComponents().clear();
                start.getComponents().addAll(all);
                StructureBoundingBox box = start.getBoundingBox();
                StructureBoundingBox b = StructureBoundingBox.getNewBoundingBox();
                for (StructureComponent c : all) {
                    b.expandTo(c.getBoundingBox());
                }
                box.minX = b.minX;
                box.minY = b.minY;
                box.minZ = b.minZ;
                box.maxX = b.maxX;
                box.maxY = b.maxY;
                box.maxZ = b.maxZ;
                below(start, this.level, Math.max(this.level.minY, WorldHeights.minY(this.world)), random);
                return start;
            }
        }

        void near(World world, int x, int z, Consumer<StructureStart> out) {
            for (ChunkPos at : this.kind.near(x, z, 8)) {
                StructureStart s = Own.laid(this, world, at, x, z);
                if (s != null) {
                    out.accept(s);
                }
            }
        }

        @Override
        public StructureStart laid(long key) {
            return this.structureMap.get(key);
        }

        @Override
        public void lay(World world, int x, int z) {
            this.generate(world, x, z, null);
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    static final class Mineshaft extends MapGenMineshaft {
        private final Starts.Kind kind;
        private final Level level;

        Mineshaft(Starts starts, Level level) {
            this.kind = starts.kind("mineshaft", "mineshaft_mesa");
            this.level = level;
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            StructureStart start = lay(this.world, this.level, Math.max(this.level.minY, WorldHeights.minY(this.world)),
                    "mineshaft_mesa".equals(this.kind.at(x, z)), x, z);
            if (start.getComponents().isEmpty()) {
                return start;
            }
            // Read back from their names, the pieces are Caves & Cliffs Backport's where it is installed: today's supports and floors.
            StructureStart read = MapGenStructureIO.getStructureStart(start.writeStructureComponentsToNBT(x, z), this.world);
            return read != null && read.getComponents().size() == start.getComponents().size() ? read : start;
        }

        /** The shafts of a chunk, at today's height; the first piece is the room, which begins at y 50. */
        static StructureStart lay(World world, Level level, int minY, boolean mesa, int x, int z) {
            Steps random = new Steps(world.getSeed(), x, z);
            random.nextDouble();
            StructureStart start = new StructureMineshaftStart(world, random, x, z, mesa ? Type.MESA : Type.NORMAL);
            if (start.getComponents().isEmpty()) {
                return start;
            }
            if (!mesa) {
                under(start, level, minY, level.seaLevel(), random);
                return start;
            }
            StructureBoundingBox b = start.getBoundingBox();
            int top = level.bare(b.minX + (b.maxX - b.minX + 1) / 2, b.minZ + (b.maxZ - b.minZ + 1) / 2)[0];
            int sea = level.seaLevel();
            int middle = top <= sea ? sea : sea + random.nextInt(top - sea + 1);
            shift(start, middle - (b.minY + (b.maxY - b.minY + 1) / 2));
            return start;
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    // ---- temples

    static final class Temple extends MapGenScatteredFeature {
        private final Starts.Kind kind;
        private final Level level;

        Temple(Starts starts, Level level) {
            this.kind = starts.kind("desert_pyramid", "jungle_pyramid", "swamp_hut", "igloo");
            this.level = level;
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            String id = String.valueOf(this.kind.at(x, z));
            Biome style = id.equals("desert_pyramid") ? Biomes.DESERT : id.equals("jungle_pyramid") ? Biomes.JUNGLE
                    : id.equals("igloo") ? Biomes.ICE_PLAINS : Biomes.SWAMPLAND;
            StructureStart start = new MapGenScatteredFeature.Start(this.world, StructureRandoms.start(this.world.getSeed(), x, z), x, z, style);
            if (style == Biomes.DESERT) {
                // 1.12.2's stands at y 64, today's one block into the lowest corner of its ground.
                int bx = x << 4;
                int bz = z << 4;
                int y = Math.min(Math.min(this.level.bare(bx, bz)[0], this.level.bare(bx + 20, bz)[0]),
                        Math.min(this.level.bare(bx, bz + 20)[0], this.level.bare(bx + 20, bz + 20)[0]));
                shift(start, y - 65);
            }
            return start;
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    // ---- monuments

    static final class Monument extends StructureOceanMonument {
        private final Starts.Kind kind;

        Monument(Starts starts) {
            this.kind = starts.kind("monument");
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            return new MonumentStart(this.world, x, z);
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    /** A monument at today's corner, eight blocks from 1.12.2's. Its rooms are laid out again from the seed after a load. */
    public static final class MonumentStart extends StructureStart {
        private final Set<ChunkPos> done = new HashSet<ChunkPos>();
        private boolean laid;

        public MonumentStart() {
        }

        MonumentStart(World world, int x, int z) {
            super(x, z);
            this.lay(world);
        }

        private void lay(World world) {
            int x = this.getChunkPosX();
            int z = this.getChunkPosZ();
            Random random = StructureRandoms.start(world.getSeed(), x, z);
            EnumFacing facing = EnumFacing.Plane.HORIZONTAL.random(random);
            this.components.clear();
            this.components.add(new StructureOceanMonumentPieces.MonumentBuilding(random, (x << 4) - 29, (z << 4) - 29, facing));
            this.updateBoundingBox();
            this.laid = true;
        }

        @Override
        public void generateStructure(World world, Random rand, StructureBoundingBox box) {
            if (!this.laid) {
                this.lay(world);
            }
            super.generateStructure(world, rand, box);
        }

        @Override
        public boolean isValidForPostProcess(ChunkPos at) {
            return !this.done.contains(at) && super.isValidForPostProcess(at);
        }

        @Override
        public void notifyPostProcessAt(ChunkPos at) {
            super.notifyPostProcessAt(at);
            this.done.add(at);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            NBTTagList list = new NBTTagList();
            for (ChunkPos p : this.done) {
                NBTTagCompound c = new NBTTagCompound();
                c.setInteger("X", p.x);
                c.setInteger("Z", p.z);
                list.appendTag(c);
            }
            tag.setTag("Processed", list);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            NBTTagList list = tag.getTagList("Processed", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound c = list.getCompoundTagAt(i);
                this.done.add(new ChunkPos(c.getInteger("X"), c.getInteger("Z")));
            }
        }
    }

    // ---- mansions, fortresses, end cities

    static final class Mansion extends WoodlandMansion {
        private final Starts starts;
        private final Starts.Kind kind;

        Mansion(Starts starts, ChunkGeneratorOverworld ground) {
            super(ground);
            this.starts = starts;
            this.kind = starts.kind("mansion");
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            return new MansionStart(this.world, this.starts, x, z);
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    /** A mansion where today's stands: 1.12.2's is a block further east, south and up. */
    public static final class MansionStart extends StructureStart {

        public MansionStart() {
        }

        MansionStart(World world, Starts starts, int x, int z) {
            super(x, z);
            Random random = StructureRandoms.start(world.getSeed(), x, z);
            int facing = random.nextInt(4);
            int bx = (x << 4) + 7;
            int bz = (z << 4) + 7;
            int y = starts.five(facing, bx, bz);
            if (y >= 60) {
                List<WoodlandMansionPieces.MansionTemplate> rooms = new LinkedList<WoodlandMansionPieces.MansionTemplate>();
                WoodlandMansionPieces.generateMansion(world.getSaveHandler().getStructureTemplateManager(), new BlockPos(bx, y, bz),
                        Rotation.values()[facing], rooms, random);
                this.components.addAll(rooms);
                this.updateBoundingBox();
            }
        }

        /** The rooms, then cobblestone from the lowest floor down to the ground. */
        @Override
        public void generateStructure(World world, Random random, StructureBoundingBox area) {
            super.generateStructure(world, random, area);
            int bottom = WorldHeights.minY(world);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int x = area.minX; x <= area.maxX; x++) {
                for (int z = area.minZ; z <= area.maxZ; z++) {
                    p.setPos(x, this.boundingBox.minY, z);
                    if (world.isAirBlock(p) || !this.boundingBox.isVecInside(p) || !this.room(p)) {
                        continue;
                    }
                    for (int y = this.boundingBox.minY - 1; y > bottom; y--) {
                        p.setPos(x, y, z);
                        if (!world.isAirBlock(p) && !world.getBlockState(p).getMaterial().isLiquid()) {
                            break;
                        }
                        world.setBlockState(p.toImmutable(), Blocks.COBBLESTONE.getDefaultState(), 2);
                    }
                }
            }
        }

        private boolean room(BlockPos p) {
            for (StructureComponent c : this.components) {
                if (c.getBoundingBox().isVecInside(p)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean isSizeableStructure() {
            return !this.components.isEmpty();
        }
    }

    static final class Fortress extends MapGenNetherBridge {
        private final Starts.Kind kind;

        Fortress(Starts starts) {
            this.kind = starts.kind("fortress");
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            return new MapGenNetherBridge.Start(this.world, StructureRandoms.start(this.world.getSeed(), x, z), x, z);
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    static final class EndCity extends MapGenEndCity {
        private final Starts starts;
        private final Starts.Kind kind;

        EndCity(Starts starts, ChunkGeneratorEnd ground) {
            super(ground);
            this.starts = starts;
            this.kind = starts.kind("end_city");
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int x, int z) {
            return this.kind.at(x, z) != null;
        }

        @Override
        protected StructureStart getStructureStart(int x, int z) {
            return new EndStart(this.world, this.starts, x, z);
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean unexplored) {
            this.world = world;
            return this.kind.nearest(pos, unexplored);
        }
    }

    /** An end city facing the way today's does. */
    public static final class EndStart extends StructureStart {

        public EndStart() {
        }

        EndStart(World world, Starts starts, int x, int z) {
            super(x, z);
            Random random = StructureRandoms.start(world.getSeed(), x, z);
            int facing = random.nextInt(4);
            int bx = (x << 4) + 7;
            int bz = (z << 4) + 7;
            BlockPos at = new BlockPos(bx, starts.five(facing, bx, bz), bz);
            StructureEndCityPieces.startHouseTower(world.getSaveHandler().getStructureTemplateManager(), at, Rotation.values()[facing], this.components,
                    random);
            this.updateBoundingBox();
        }

        @Override
        public boolean isSizeableStructure() {
            return !this.components.isEmpty();
        }
    }
}
