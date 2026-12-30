package com.exiledradio.backportcore.compat.dregora;

import java.lang.reflect.Field;
import java.util.Random;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraft.world.gen.structure.template.PlacementSettings;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.gen.structure.template.TemplateManager;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;

/**
 * RLCraft Dregora turns off Ice and Fire's own gorgon temples and cyclops caves and places its own from its OTG preset
 * instead. A Dregora world made as another world type (Caves & Cliffs, through the Preset button) has no OTG overworld,
 * so it would have no gorgons and no cyclops caves at all. In such an overworld this generates Ice and Fire's own, as
 * Ice and Fire would with them on: its chances, its beach rule and its distance from spawn. Never in an OTG world, never
 * when Ice and Fire's own setting is on (it does them itself then), and only in the overworld.
 */
public final class DregoraLairs implements IWorldGenerator {
    private static final ResourceLocation GORGON_TEMPLE = new ResourceLocation(ModIds.ICE_AND_FIRE, "gorgon_temple");

    private final Object config;
    private final Field gorgonOn;
    private final Field gorgonChance;
    private final Field cyclopsOn;
    private final Field cyclopsChance;
    private final Field distance;
    @Nullable
    private final WorldGenerator cyclopsCave;
    @Nullable
    private BlockPos lastCyclopsCave;

    private DregoraLairs(Object config, Class<?> type, @Nullable WorldGenerator cyclopsCave) throws ReflectiveOperationException {
        this.config = config;
        this.gorgonOn = type.getField("generateGorgonTemple");
        this.gorgonChance = type.getField("generateGorgonChance");
        this.cyclopsOn = type.getField("generateCyclopsCaves");
        this.cyclopsChance = type.getField("generateCyclopsChance");
        this.distance = type.getField("dangerousWorldGenDistanceLimit");
        this.cyclopsCave = cyclopsCave;
    }

    /** From init, with Dregora and Ice and Fire installed. */
    public static void register() {
        try {
            Class<?> configClass = Class.forName("com.github.alexthe666.iceandfire.IceAndFireConfig");
            Object worldgen = configClass.getField("WORLDGEN").get(null);
            WorldGenerator cave = null;
            try {
                cave = (WorldGenerator) Class.forName("com.github.alexthe666.iceandfire.structures.WorldGenCyclopsCave")
                        .getConstructor().newInstance();
            } catch (ReflectiveOperationException | ClassCastException e) {
                BackportCore.LOGGER.warn("Dregora: Ice and Fire's cyclops cave not found; no cyclops caves in other world types.");
            }
            GameRegistry.registerWorldGenerator(
                    new DregoraLairs(worldgen, worldgen.getClass(), cave), 10);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCore.LOGGER.warn("Dregora: Ice and Fire's world generation settings not found; no gorgon temples or cyclops caves in other world types.",
                    e);
        }
    }

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
        if (world.provider.getDimension() != 0 || !DregoraWorlds.otherWorldType(world)) {
            return;
        }
        boolean gorgons;
        boolean caves;
        int gorgonOdds;
        int caveOdds;
        int limit;
        try {
            gorgons = !this.gorgonOn.getBoolean(this.config);
            caves = !this.cyclopsOn.getBoolean(this.config) && this.cyclopsCave != null;
            gorgonOdds = Math.max(1, this.gorgonChance.getInt(this.config));
            caveOdds = Math.max(1, this.cyclopsChance.getInt(this.config));
            limit = this.distance.getInt(this.config);
        } catch (IllegalAccessException e) {
            return;
        }
        if (!gorgons && !caves) {
            return;
        }
        BlockPos height = world.getHeight(new BlockPos(chunkX * 16 + 8, 0, chunkZ * 16 + 8));
        Biome biome = world.getBiome(height);
        if (!BiomeDictionary.hasType(biome, BiomeDictionary.Type.BEACH) || !farFromSpawn(world, height, limit)) {
            return;
        }
        // The same draws in the same order as Ice and Fire's StructureGenerator.
        if (gorgons && random.nextInt(gorgonOdds) == 0 && world.getBlockState(height.down()).isFullBlock()
                && world.isAirBlock(height.up())) {
            gorgonTemple(world, random, height);
        }
        if (caves && random.nextInt(caveOdds) == 0 && world.getBlockState(height.down()).isOpaqueCube()
                && (this.lastCyclopsCave == null || this.lastCyclopsCave.distanceSq(height) >= (double) limit * limit)) {
            this.cyclopsCave.generate(world, random, height);
            this.lastCyclopsCave = height;
        }
    }

    private static boolean farFromSpawn(World world, BlockPos pos, int limit) {
        if (limit == 0) {
            return true;
        }
        BlockPos spawn = world.getSpawnPoint();
        return new BlockPos(spawn.getX(), pos.getY(), spawn.getZ()).distanceSq(pos) > (double) limit * limit;
    }

    private static void gorgonTemple(World world, Random random, BlockPos height) {
        MinecraftServer server = world.getMinecraftServer();
        TemplateManager manager = world.getSaveHandler().getStructureTemplateManager();
        Template template = manager.getTemplate(server, GORGON_TEMPLE);
        BlockPos size = template.getSize();
        if (size.getX() == 0 || size.getZ() == 0) {
            return;
        }
        PlacementSettings settings = new PlacementSettings()
                .setRotation(Rotation.values()[random.nextInt(Rotation.values().length)])
                .setMirror(Mirror.values()[random.nextInt(Mirror.values().length)]);
        BlockPos center = height.add(size.getX() / 2, -9, size.getZ() / 2);
        BlockPos[] corners = {height.down(), height.add(size.getX(), -1, 0), height.add(size.getX(), -1, size.getZ()),
                height.add(0, -1, size.getZ())};
        if (!world.getBlockState(center).isOpaqueCube()) {
            return;
        }
        for (BlockPos c : corners) {
            if (!world.getBlockState(c).isOpaqueCube()) {
                return;
            }
        }
        template.addBlocksToWorld(world, center, settings);
    }
}
