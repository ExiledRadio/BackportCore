package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.structure.Structures;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.FlatGeneratorInfo;
import net.minecraft.world.gen.FlatLayerInfo;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Superflat worlds generate only what their preset asks for, and the family follows it.
 *
 * <p>1.12.2's {@code ChunkGeneratorFlat} reads its preset's options ({@link FlatGeneratorInfo#getWorldFeatures}):
 * {@link #DECORATION} runs the biome's decorator (flowers, grass, trees, ores and every other feature),
 * {@link #VILLAGE}, {@link #STRONGHOLD}, {@link #MINESHAFT}, {@link #TEMPLES} ({@code biome_1}) and
 * {@link #MONUMENT} add those structures (only with structures turned on), and {@link #DUNGEON}, {@link #LAKE} and
 * {@link #LAVA_LAKE} add those. The default preset has {@code village} only.
 *
 * <p>Structures newer than 1.12 have an option here, by their kind's name ({@code pillager_outpost},
 * {@code ruined_portal}, {@code ocean_ruin}, {@code shipwreck}, {@code trial_chambers}, ...), and data packs' sets by
 * their id ({@code somepack:towers}); a pack that adds to a vanilla set follows that set's option. Nothing generates
 * unless the preset lists it, as today's {@code structure_overrides}. 1.12.2's own codes list none of them.
 *
 * <p>{@link #MODERN} marks a preset made for today's rules ({@link FlatPresets}): structures start where 26.4's
 * superflat starts them ({@link FlatStartRules}), strongholds ignore the seed and the world spawns at 0, 0. New worlds
 * get it; a world made before keeps its own code, and with it 1.12.2's rules.
 *
 * <p>For a backport:
 * <pre>
 * // an IWorldGenerator or PopulateChunkEvent handler for a feature (DecorateBiomeEvent only fires with decoration)
 * if (!FlatWorlds.decoration(world)) return;
 * // a structure of its own
 * if (!FlatWorlds.structure(world, Structures.TRIAL_CHAMBERS)) return;
 * </pre>
 * {@link com.exiledradio.backportcore.structure.ScatteredStructure} kinds, {@link Structures} locators and
 * {@code /locate structure} already ask. Only the Overworld's own superflat type counts: other dimensions and other
 * world types (Caves &amp; Cliffs Backport's, a mod's flat-looking one) are never superflat here.
 */
public final class FlatWorlds {

    public static final String DECORATION = "decoration";
    public static final String VILLAGE = "village";
    public static final String STRONGHOLD = "stronghold";
    public static final String MINESHAFT = "mineshaft";
    /** Desert and jungle temples, witch huts and igloos. */
    public static final String TEMPLES = "biome_1";
    public static final String MONUMENT = "oceanmonument";
    public static final String DUNGEON = "dungeon";
    public static final String LAKE = "lake";
    public static final String LAVA_LAKE = "lava_lake";

    /** Today's superflat lakes (26.4's {@code lakes}): lava only, rare. */
    public static final String LAKES = "lakes";
    /** Not a feature: the preset follows today's superflat rules. 1.12.2 skips it. */
    public static final String MODERN = "modern";

    /** A parameter of {@link #MODERN}: the y today that this world's y 0 stands for, -64 unless given. */
    static final String FLOOR = "floor";

    /** A data pack's structure kind and structure ids, to the set they belong to ({@link #packSet}). */
    private static final Map<String, String> PACK_SETS = new ConcurrentHashMap<String, String>();

    private static final Map<World, FlatGeneratorInfo> INFO = new WeakHashMap<World, FlatGeneratorInfo>();

    private FlatWorlds() {
    }

    /** @return true for the Overworld (or a copy of it) of a superflat world, unless data packs generate it */
    public static boolean isFlat(@Nullable World world) {
        return world != null && world.provider != null && world.getWorldInfo() != null
                && world.getWorldInfo().getTerrainType() == WorldType.FLAT
                && world.provider.getDimensionType() == DimensionType.OVERWORLD
                && !PackWorlds.makes(world);
    }

    /**
     * @return the superflat preset the world was made with, as its generator reads it; null for a world that is not
     * superflat
     */
    @Nullable
    public static synchronized FlatGeneratorInfo info(@Nullable World world) {
        if (!isFlat(world)) {
            return null;
        }
        FlatGeneratorInfo info = INFO.get(world);
        if (info == null) {
            info = FlatGeneratorInfo.createFlatGeneratorFromString(world.getWorldInfo().getGeneratorOptions());
            INFO.put(world, info);
        }
        return info;
    }

    /** @return true in a superflat world whose preset follows today's rules ({@link #MODERN}) */
    public static boolean modern(@Nullable World world) {
        FlatGeneratorInfo info = info(world);
        return info != null && info.getWorldFeatures().containsKey(MODERN);
    }

    /**
     * The height today's rules see: a {@link #MODERN} preset's bottom layer is at today's y -64, this world's at 0.
     *
     * @return y itself in any other world
     */
    public static int todaysY(World world, int y) {
        FlatGeneratorInfo info = info(world);
        Map<String, String> modern = info == null ? null : info.getWorldFeatures().get(MODERN);
        if (modern == null) {
            return y;
        }
        return y + MathHelper.getInt(modern.getOrDefault(FLOOR, "-64"), -64);
    }

    /**
     * Names the structure set a data pack's kind or structure belongs to, so a superflat preset that lists the set has
     * it.
     *
     * @since 1.9.0
     */
    public static void packSet(String kindOrId, String set) {
        PACK_SETS.put(kindOrId.toLowerCase(Locale.ROOT), set.toLowerCase(Locale.ROOT));
    }

    /**
     * @param option one of the preset's option names ({@link #DECORATION}, {@link #VILLAGE}, ...)
     * @return false only in a superflat world whose preset does not have the option (for a structure option, or
     * that has structures turned off); true in every other world
     */
    public static boolean allows(@Nullable World world, String option) {
        FlatGeneratorInfo info = info(world);
        if (info == null) {
            return true;
        }
        if (!info.getWorldFeatures().containsKey(option)) {
            return false;
        }
        return !structureOption(option) || world.getWorldInfo().isMapFeaturesEnabled();
    }

    /**
     * @return false only in a superflat world without {@link #DECORATION}: no flowers, grass, trees, ores or other
     * features. As 1.12's generator, a preset of air only decorates nothing unless its biome is The Void.
     */
    public static boolean decoration(@Nullable World world) {
        if (!allows(world, DECORATION)) {
            return false;
        }
        FlatGeneratorInfo info = info(world);
        if (info == null) {
            return true;
        }
        for (FlatLayerInfo layer : info.getFlatLayers()) {
            if (layer.getLayerMaterial().getBlock() != Blocks.AIR) {
                return true;
            }
        }
        return info.getBiome() == Biome.getIdForBiome(Biomes.VOID);
    }

    /**
     * @param kind today's structure name ({@link Structures#VILLAGE}, {@link Structures#SHIPWRECK}, ...)
     * @return whether a structure of this kind may generate in this world: everywhere but superflat; in superflat
     * only the kinds the preset lists ({@link #optionFor})
     */
    public static boolean structure(@Nullable World world, String kind) {
        if (!isFlat(world)) {
            return true;
        }
        String option = optionFor(kind);
        return allows(world, option);
    }

    /**
     * @param id today's structure id or tag ({@code minecraft:village_plains}, {@code #minecraft:village},
     *           {@code minecraft:trial_chambers})
     * @return whether {@code /locate} may find it in this world, by {@link #structure}'s rule
     */
    public static boolean structureId(@Nullable World world, String id) {
        if (!isFlat(world)) {
            return true;
        }
        String set = PACK_SETS.get(id.toLowerCase(Locale.ROOT));
        if (set != null) {
            return allows(world, setOption(set));
        }
        String bare = id.startsWith("#") ? id.substring(1) : id;
        bare = bare.toLowerCase(Locale.ROOT);
        if (bare.startsWith("minecraft:")) {
            bare = bare.substring("minecraft:".length());
        } else if (bare.indexOf(':') >= 0) {
            return allows(world, bare);
        }
        if (bare.equals("village") || bare.startsWith("village_")) {
            return structure(world, Structures.VILLAGE);
        }
        return structure(world, bare);
    }

    /**
     * @return the superflat option that turns a structure kind on: 1.12's option for its own structures, the kind's
     * name for a newer one, the set's option for a data pack's
     */
    public static String optionFor(String kind) {
        String name = kind.toLowerCase(Locale.ROOT);
        String set = PACK_SETS.get(name);
        if (set != null) {
            return setOption(set);
        }
        // A start's id is its kind's with the variant after it.
        for (String variants : new String[] {Structures.SHIPWRECK, Structures.OCEAN_RUIN, Structures.RUINED_PORTAL, "abandoned_camp"}) {
            if (name.startsWith(variants + "_")) {
                return variants;
            }
        }
        switch (name) {
            case Structures.VILLAGE:
                return VILLAGE;
            case "stronghold":
                return STRONGHOLD;
            case "mineshaft":
            case "mineshaft_mesa":
                return MINESHAFT;
            case "monument":
            case "ocean_monument":
                return MONUMENT;
            case "desert_pyramid":
            case "jungle_pyramid":
            case "jungle_temple":
            case "swamp_hut":
            case "igloo":
                return TEMPLES;
            default:
                return name;
        }
    }

    /** @return the option that turns a structure set on: a vanilla set's kind's, else the set's own id */
    static String setOption(String set) {
        if (!set.startsWith("minecraft:")) {
            return set;
        }
        String kind = FlatStartRules.kindOf(set.substring("minecraft:".length()));
        return kind == null ? set : optionFor(kind);
    }

    private static boolean structureOption(String option) {
        return !(option.equals(DECORATION) || option.equals(DUNGEON) || option.equals(LAKE) || option.equals(LAVA_LAKE)
                || option.equals(LAKES) || option.equals(MODERN));
    }

    /** For tests that make a world's preset change under it. */
    public static synchronized void forget(World world) {
        INFO.remove(world);
    }
}
