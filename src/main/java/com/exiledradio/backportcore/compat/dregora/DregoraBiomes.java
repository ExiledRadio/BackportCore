package com.exiledradio.backportcore.compat.dregora;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * RLCraft Dregora's four endgame biomes, for its worlds of another world type (Caves &amp; Cliffs): Abyssal Rift and
 * the three city ruins. In its OTG preset they are OTG's own biomes, which only an OTG overworld has, and four of its
 * quests ask the player to stand in them. Here they are real biomes with the preset's names, colors and tags, offered
 * to other world types through Forge's biome lists (Caves &amp; Cliffs puts them in its other mods' region), and
 * {@link DregoraSites} builds the Brutal Tower and the ruined cities in them.
 */
public final class DregoraBiomes {
    /** Namespace of these biomes: not Backport Core's, whose biomes Caves &amp; Cliffs places by their 1.18 names. */
    static final String NAMESPACE = "dregorablight";

    static Blight abyssalRift;
    static Blight ruinsOfBlight;
    static Blight lairOfTheThing;
    static Blight nuclearRuins;

    private DregoraBiomes() {
    }

    static final class Blight extends Biome {
        final String otgId;
        final int sky;
        final int grass;
        final int foliage;
        /** The preset's biome config, once read (postInit). */
        @Nullable
        DregoraDecor.Config config;

        Blight(String name, String otgId, float height, float variation, float temp, float rain, int water, int sky,
               int grass, int foliage, boolean snow) {
            super(props(name, height, variation, temp, rain, water, snow));
            this.otgId = otgId;
            this.sky = sky;
            this.grass = grass;
            this.foliage = foliage;
            this.spawnableCreatureList.clear();
            this.spawnableWaterCreatureList.clear();
            this.spawnableCaveCreatureList.clear();
            this.decorator.treesPerChunk = -999;
            this.decorator.flowersPerChunk = 0;
            this.decorator.grassPerChunk = 0;
        }

        private static BiomeProperties props(String name, float height, float variation, float temp, float rain, int water, boolean snow) {
            BiomeProperties p = new BiomeProperties(name).setBaseHeight(height).setHeightVariation(variation)
                    .setTemperature(temp).setRainfall(rain).setWaterColor(water);
            if (snow) {
                p.setSnowEnabled();
            }
            if (rain <= 0.0F) {
                p.setRainDisabled();
            }
            return p;
        }

        @Override
        public void decorate(World world, Random rand, BlockPos pos) {
            super.decorate(world, rand, pos);
            if (this.config != null) {
                DregoraDecor.decorate(world, rand, pos, this.config);
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getSkyColorByTemp(float temperature) {
            return this.sky;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getGrassColorAtPos(BlockPos pos) {
            return getModdedBiomeGrassColor(this.grass);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getFoliageColorAtPos(BlockPos pos) {
            return getModdedBiomeFoliageColor(this.foliage);
        }
    }

    /** From preInit, with Dregora installed. */
    static void preInit() {
        MinecraftForge.EVENT_BUS.register(new DregoraBiomes.Events());
        DregoraOverlay.register();
    }

    public static final class Events {
        @SubscribeEvent
        public void biomes(RegistryEvent.Register<Biome> event) {
            // The preset's .bc settings: BiomeHeight is OTG's scale, about 1.12's base height here.
            abyssalRift = new Blight("Abyssal Rift", "overworld_abyssal_rift", -0.2F, 0.3F, 0.7F, 0.8F, 0xFF0000,
                    0x2F0000, 0x3EA100, 0xD43939, false);
            ruinsOfBlight = new Blight("Ruins of Blight", "overworld_ruins_of_blight", 0.1F, 0.05F, 1.3F, 1.0F, 0x3F76E4,
                    0x7BA5FF, 0x91BD59, 0x77AB2F, false);
            lairOfTheThing = new Blight("Lair of the Thing", "overworld_lair_of_the_thing", 0.1F, 0.05F, -0.5F, 0.0F,
                    0x3F76E4, 0x7BA5FF, 0x91BD59, 0x77AB2F, true);
            nuclearRuins = new Blight("Nuclear Ruins", "overworld_nuclear_ruins", 0.1F, 0.05F, 2.0F, 0.0F, 0xFF0000,
                    0x420E3E, 0x3EA100, 0xD43939, false);
            register(event, abyssalRift, "abyssal_rift");
            register(event, ruinsOfBlight, "ruins_of_blight");
            register(event, lairOfTheThing, "lair_of_the_thing");
            register(event, nuclearRuins, "nuclear_ruins");
            surface(abyssalRift, "biomesoplenty:grass", "biomesoplenty:dirt", Blocks.GRASS, Blocks.DIRT);
            nuclearRuins.topBlock = Blocks.SAND.getDefaultState();
            nuclearRuins.fillerBlock = Blocks.SAND.getDefaultState();
            lairOfTheThing.topBlock = Blocks.SNOW.getDefaultState();
            lairOfTheThing.fillerBlock = Blocks.SNOW.getDefaultState();

            // The preset's dictionary types, less OTG's own (PARASITE, CITY, ...) and VOID (no other world type places one).
            types(abyssalRift, "DEAD", "WASTELAND", "SPOOKY");
            types(ruinsOfBlight, "RARE", "SWAMP", "JUNGLE", "DEAD", "WET", "HOT");
            types(lairOfTheThing, "PLAINS", "COLD", "SNOWY", "WASTELAND", "DEAD");
            types(nuclearRuins, "HOT", "DRY", "SANDY", "SPOOKY", "DEAD");
        }
    }

    private static void register(RegistryEvent.Register<Biome> event, Biome b, String path) {
        b.setRegistryName(new ResourceLocation(NAMESPACE, path));
        event.getRegistry().register(b);
    }

    private static void surface(Biome b, String top, String filler, Block topFallback, Block fillerFallback) {
        Block t = Block.getBlockFromName(top);
        Block f = Block.getBlockFromName(filler);
        b.topBlock = (t != null && t != Blocks.AIR ? t : topFallback).getDefaultState();
        b.fillerBlock = (f != null && f != Blocks.AIR ? f : fillerFallback).getDefaultState();
    }

    private static void types(Biome b, String... names) {
        List<BiomeDictionary.Type> types = new ArrayList<>();
        for (String n : names) {
            types.add(BiomeDictionary.Type.getType(n));
        }
        BiomeDictionary.addTypes(b, types.toArray(new BiomeDictionary.Type[0]));
    }

    /** The four, or none before registration. */
    static Blight[] all() {
        return abyssalRift == null ? new Blight[0] : new Blight[] {abyssalRift, ruinsOfBlight, lairOfTheThing, nuclearRuins};
    }

    /** This biome's id for an OTG overworld biome id of the preset (openterraingenerator:overworld_...), or null. */
    @Nullable
    static String replacement(String otgId) {
        if (otgId == null || !otgId.startsWith("openterraingenerator:")) {
            return null;
        }
        String path = otgId.substring("openterraingenerator:".length());
        for (Blight b : all()) {
            if (b.otgId.equals(path)) {
                return b.getRegistryName().toString();
            }
        }
        return null;
    }

    /** From postInit: the Abyssal Rift's monsters, from the preset (entities are registered by now). */
    static void spawns() {
        if (abyssalRift == null) {
            return;
        }
        String[] files = {"abyssal rift.bc", "ruins of blight.bc", "lair of the thing.bc", "nuclear ruins.bc"};
        Blight[] all = all();
        for (int i = 0; i < all.length; i++) {
            all[i].config = DregoraDecor.read(files[i]);
            if (all[i].config != null) {
                BackportCore.LOGGER.info("Dregora: {} has {} resources from the preset.", files[i], all[i].config.resources.size());
            }
        }
        String[][] monsters = {{"defiledlands:host", "100"}, {"minecraft:wither_skeleton", "90"}, {"minecraft:enderman", "30"},
                {"defiledlands:shambler", "60"}, {"lycanitesmobs:morock", "1"}};
        abyssalRift.getSpawnableList(EnumCreatureType.MONSTER).clear();
        for (String[] m : monsters) {
            EntityEntry e = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(m[0]));
            if (e != null && EntityLiving.class.isAssignableFrom(e.getEntityClass())) {
                @SuppressWarnings("unchecked")
                Class<? extends EntityLiving> c = (Class<? extends EntityLiving>) e.getEntityClass();
                abyssalRift.getSpawnableList(EnumCreatureType.MONSTER).add(new Biome.SpawnListEntry(c, Integer.parseInt(m[1]), 1, 1));
            }
        }
        BackportCore.LOGGER.info("Dregora: Abyssal Rift has {} monster spawns.", abyssalRift.getSpawnableList(EnumCreatureType.MONSTER).size());
    }

    static boolean isAbyssal(@Nullable Biome b) {
        return b != null && b == abyssalRift;
    }

    static boolean isCity(@Nullable Biome b) {
        return b != null && (b == ruinsOfBlight || b == lairOfTheThing || b == nuclearRuins);
    }
}
