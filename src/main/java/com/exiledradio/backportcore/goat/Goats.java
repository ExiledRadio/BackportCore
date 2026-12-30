package com.exiledradio.backportcore.goat;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.creative.CreativePlacement;
import com.exiledradio.backportcore.recipe.PackRecipes;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.util.BackportCheck;
import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.advancements.Advancement;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The goat and the screaming goat (1.17), supplied by Core since 1.6.0 for the backports that have it.
 *
 * <p>Caves &amp; Cliffs owns goats (family rule 1) and Wild Update needs them for goat horns. Until Core 1.6.0 each
 * carried the goat's code ({@code cavesandcliffsbackport:goat}, and {@code wildupdatebackport:goat}, a copy registered
 * only without Caves &amp; Cliffs), and the copy drifted. Now the one goat is here, {@code backportcore:goat}, and a
 * backport that has goats only asks for it ({@link #request}) in its pre-init, with its own settings. Nothing is
 * registered unless a backport asks: Core alone has no goats.
 *
 * <ul>
 *   <li><b>Settings:</b> each backport keeps its own goat settings and hands them over. With Caves &amp; Cliffs, the
 *       owner, its settings are used (as before, when Wild Update's copy stood aside for its goat).</li>
 *   <li><b>Worlds:</b> a goat saved under either old name, and a spawn egg naming one, loads as Core's with its tags
 *       unchanged ({@code IsScreamingGoat}, {@code HasLeftHorn}, {@code HasRightHorn}, {@code Brain} cooldowns): the
 *       remap is a rename, and Forge keeps the old name as an alias. The 17 sound events, which Forge also saves, are
 *       renamed the same way.</li>
 *   <li><b>Older backports:</b> a Caves &amp; Cliffs or Wild Update that did not ask (older than 1.3.0) registers its
 *       own goat; Core then registers nothing, logs a {@code Backport check:} line, and points its own names back to
 *       that goat, so a world saved with Core's goat keeps its goats.</li>
 *   <li><b>Horns:</b> 1.19's goat loses a horn ramming a {@code #snaps_goat_horn} block. The update that owns goat horns
 *       (Wild Update) hands in the rule ({@link #setHornSnapping}); without it the goat is 1.17's and keeps its horns.</li>
 *   <li><b>Advancement:</b> <i>Whatever Floats Your Goat!</i> stays each asking backport's own
 *       ({@code <modid>:husbandry/ride_a_boat_with_a_goat}), so progress in old worlds is kept; Core grants every one
 *       of them that is loaded.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class Goats {

    public static final String CAVES_AND_CLIFFS = ModIds.CAVES_AND_CLIFFS;
    public static final String WILD_UPDATE = ModIds.WILD_UPDATE;

    /** {@code backportcore:goat}, Core's entity id 3 (the boats have 0 and 1, the falling speleothem 2). */
    public static final ResourceLocation GOAT = new ResourceLocation(BackportCore.MOD_ID, "goat");
    public static final int ENTITY_ID = 3;
    /** The goat's names before Core 1.6.0. */
    public static final ResourceLocation CAVES_AND_CLIFFS_GOAT = new ResourceLocation(CAVES_AND_CLIFFS, "goat");
    public static final ResourceLocation WILD_UPDATE_GOAT = new ResourceLocation(WILD_UPDATE, "goat");

    /** Granted in code: a player and a goat in the same boat, under each asking backport's id. */
    public static final String BOAT_ADVANCEMENT = "husbandry/ride_a_boat_with_a_goat";

    /** A backport's goat settings, read from the registry events on. */
    public interface Settings {
        /** @return false: no goat (nor its sounds) is registered */
        boolean enabled();

        /** @return the spawn weight in {@link #spawnBiomes}; 0: goats never spawn on their own */
        int spawnWeight();

        String[] spawnBiomes();

        /** @return false: goats never ram */
        boolean ramming();
    }

    /** 1.19's horn snapping, from the update that owns goat horns. */
    public interface HornSnapping {
        /** @return true for a block in 1.19's {@code #snaps_goat_horn} */
        boolean snapsHorn(IBlockState state);

        /** @return true when goat horns exist in this game (a goat only loses a horn it can drop) */
        boolean hornsOn();

        /** Throws the goat's horn as 1.19's {@code dropHorn}. */
        void dropHorn(EntityGoat goat, boolean screaming);

        /** @return 1.19's {@code entity.goat.horn_break}, or null */
        @Nullable
        SoundEvent hornBreak();
    }

    /** Sounds that have a screaming version: index 0 the normal goat's, 1 the screaming goat's. */
    static final SoundEvent[] AMBIENT = new SoundEvent[2], DEATH = new SoundEvent[2], EAT = new SoundEvent[2],
            HURT = new SoundEvent[2], LONG_JUMP = new SoundEvent[2], MILK = new SoundEvent[2],
            PREPARE_RAM = new SoundEvent[2], RAM_IMPACT = new SoundEvent[2];
    static final SoundEvent STEP;

    /** Every sound event path of the goat (17), the same under the old names. */
    public static final List<String> SOUND_PATHS;

    private static final List<SoundEvent> SOUNDS = new ArrayList<SoundEvent>();

    static {
        pair(AMBIENT, "ambient");
        pair(DEATH, "death");
        pair(EAT, "eat");
        pair(HURT, "hurt");
        pair(LONG_JUMP, "long_jump");
        pair(MILK, "milk");
        pair(PREPARE_RAM, "prepare_ram");
        pair(RAM_IMPACT, "ram_impact");
        STEP = sound("entity.goat.step");
        List<String> paths = new ArrayList<String>();
        for (SoundEvent s : SOUNDS) {
            paths.add(s.getRegistryName().getPath());
        }
        SOUND_PATHS = Collections.unmodifiableList(paths);
    }

    private static final Map<String, Settings> REQUESTS = new LinkedHashMap<String, Settings>();
    @Nullable
    private static volatile HornSnapping hornSnapping;
    /** Decided at the first registry event that asks; null before. */
    @Nullable
    private static Boolean wanted;
    /** The older backport whose own goat is in this game instead of ours, or null. */
    @Nullable
    private static String legacy;
    private static boolean registered;

    private Goats() {
    }

    private static SoundEvent sound(String path) {
        ResourceLocation id = new ResourceLocation(BackportCore.MOD_ID, path);
        SoundEvent event = new SoundEvent(id);
        // Made when whichever backport asks first is the active mod: named directly, so FML doesn't warn.
        PackRecipes.forceName(event, id);
        SOUNDS.add(event);
        return event;
    }

    private static void pair(SoundEvent[] into, String name) {
        into[0] = sound("entity.goat." + name);
        into[1] = sound("entity.goat.screaming." + name);
    }

    // ------------------------------------------------------------------------------------------
    // The API
    // ------------------------------------------------------------------------------------------

    /**
     * Asks for the goat, from the backport's pre-init (or constructor), with its settings. Every version that has
     * goats asks, even with its goats switched off: a backport that is installed and did not ask is an older one with
     * its own goat.
     */
    public static synchronized void request(String modId, Settings settings) {
        if (wanted != null) {
            BackportCore.LOGGER.warn("Goats: {} asked for the goat after the registry events; ignored.", modId);
            return;
        }
        REQUESTS.put(modId, settings);
    }

    /** Hands in 1.19's horn snapping, from the update that owns goat horns. */
    public static void setHornSnapping(@Nullable HornSnapping rule) {
        hornSnapping = rule;
    }

    @Nullable
    public static HornSnapping hornSnapping() {
        return hornSnapping;
    }

    /** @return true once Core's goat is registered in this game */
    public static boolean registered() {
        return registered;
    }

    /** @return the mod ids that asked, in the order they asked */
    public static synchronized List<String> requesters() {
        return new ArrayList<String>(REQUESTS.keySet());
    }

    /** @return the settings in use: the owner's (Caves &amp; Cliffs) when it asked, else the first asker's; null when none asked */
    @Nullable
    public static synchronized Settings settings() {
        Settings owner = REQUESTS.get(CAVES_AND_CLIFFS);
        if (owner != null) {
            return owner;
        }
        return REQUESTS.isEmpty() ? null : REQUESTS.values().iterator().next();
    }

    /** @return the older backport whose own goat is in this game, or null */
    @Nullable
    public static synchronized String legacy() {
        decide();
        return legacy;
    }

    /** @return true when ramming is on in the settings in use */
    public static boolean ramming() {
        Settings s = settings();
        return s == null || s.ramming();
    }

    /** @return the event of the goat's 17 sounds with this path, for tests */
    @Nullable
    public static SoundEvent soundEvent(String path) {
        for (SoundEvent s : SOUNDS) {
            if (s.getRegistryName().getPath().equals(path)) {
                return s;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------
    // Registration
    // ------------------------------------------------------------------------------------------

    /** Whether Core registers its goat: someone asked with goats on, and no older backport has its own. */
    private static synchronized boolean decide() {
        if (wanted == null) {
            Settings s = settings();
            // An older Caves & Cliffs registers its goat in any game; an older Wild Update only without Caves & Cliffs.
            if (Loader.isModLoaded(CAVES_AND_CLIFFS) && !REQUESTS.containsKey(CAVES_AND_CLIFFS)) {
                legacy = CAVES_AND_CLIFFS;
            } else if (Loader.isModLoaded(WILD_UPDATE) && !REQUESTS.containsKey(WILD_UPDATE) && !Loader.isModLoaded(CAVES_AND_CLIFFS)) {
                legacy = WILD_UPDATE;
            }
            wanted = s != null && s.enabled() && legacy == null;
            if (legacy != null) {
                BackportCheck.log(Level.INFO, "goat-legacy", "an older " + legacy + " has its own goat, so Backport Core "
                        + "registers none. Update it to 1.3.0 or newer for the shared goat.");
            }
        }
        return wanted;
    }

    @SubscribeEvent
    public static void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        if (decide()) {
            event.getRegistry().registerAll(SOUNDS.toArray(new SoundEvent[0]));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        if (!decide()) {
            return;
        }
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityGoat.class)
                .id(GOAT, ENTITY_ID)
                .name(BackportCore.MOD_ID + ".goat")
                .tracker(80, 3, true)
                .egg(0xA59B8E, 0x55493E)
                .build());
        registered = true;
        // Caves & Cliffs used to place this egg with placeSpawnEggs(its id). Core's goat is
        // backportcore:goat, so Core must place it or the Spawn Eggs tab leaves it at the end
        // and the 1.21.5 look has no modern texture for it.
        CreativePlacement.placeSpawnEgg(GOAT);
        BackportCore.LOGGER.info("Goats: registered {} for {}.", GOAT, requesters());
    }

    /**
     * The goat's old names become Core's: {@code cavesandcliffsbackport:goat} and {@code wildupdatebackport:goat}. With an
     * older backport's goat in the game instead, Core's name becomes that goat's.
     */
    @SubscribeEvent
    public static void missingEntities(RegistryEvent.MissingMappings<EntityEntry> event) {
        for (RegistryEvent.MissingMappings.Mapping<EntityEntry> m : event.getAllMappings()) {
            ResourceLocation to = entityTarget(m.key);
            EntityEntry entry = to == null ? null : ForgeRegistries.ENTITIES.getValue(to);
            if (entry != null && to.equals(entry.getRegistryName())) {
                m.remap(entry);
                BackportCore.LOGGER.info("Goats: {} is now {}.", m.key, to);
            }
        }
    }

    @SubscribeEvent
    public static void missingSounds(RegistryEvent.MissingMappings<SoundEvent> event) {
        for (RegistryEvent.MissingMappings.Mapping<SoundEvent> m : event.getAllMappings()) {
            if (!SOUND_PATHS.contains(m.key.getPath())) {
                continue;
            }
            ResourceLocation to = target(m.key.getNamespace(), m.key.getPath());
            SoundEvent sound = to == null ? null : ForgeRegistries.SOUND_EVENTS.getValue(to);
            if (sound != null && to.equals(sound.getRegistryName())) {
                m.remap(sound);
            }
        }
    }

    /** @return the name a missing goat entity name now has, or null to leave it */
    @Nullable
    static ResourceLocation entityTarget(ResourceLocation missing) {
        return "goat".equals(missing.getPath()) ? target(missing.getNamespace(), "goat") : null;
    }

    @Nullable
    private static ResourceLocation target(String namespace, String path) {
        if (CAVES_AND_CLIFFS.equals(namespace) || WILD_UPDATE.equals(namespace)) {
            return registered ? new ResourceLocation(BackportCore.MOD_ID, path) : null;
        }
        if (BackportCore.MOD_ID.equals(namespace)) {
            String older = legacy();
            return older == null ? null : new ResourceLocation(older, path);
        }
        return null;
    }

    /** From Core's init, after every registry: natural spawning, with the settings in use. */
    public static void init() {
        Settings s = settings();
        if (!registered || s == null || s.spawnWeight() <= 0) {
            return;
        }
        List<Biome> biomes = new ArrayList<Biome>();
        for (String name : s.spawnBiomes()) {
            ResourceLocation id = new ResourceLocation(name.trim());
            Biome biome = ForgeRegistries.BIOMES.getValue(id);
            if (biome != null && id.equals(biome.getRegistryName())) {
                biomes.add(biome);
            } else {
                BackportCore.LOGGER.warn("Goats: no biome named {}; skipped.", name);
            }
        }
        if (!biomes.isEmpty()) {
            // 1.18's group size (1-3). Its weight of 5 is out of a list of 9; here goats join the hills' sheep,
            // pigs, chickens, cows and llamas, so the weight is a setting.
            EntityRegistry.addSpawn(EntityGoat.class, s.spawnWeight(), 1, 3, EnumCreatureType.CREATURE, biomes.toArray(new Biome[0]));
        }
        BackportCore.LOGGER.info("Goats spawn in {} biomes.", biomes.size());
    }

    // ------------------------------------------------------------------------------------------
    // For the goat
    // ------------------------------------------------------------------------------------------

    /** Grants every asking backport's boat advancement that is loaded ({@code code} criterion). */
    static void grantBoat(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP) || player instanceof FakePlayer) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        for (String mod : requesters()) {
            Advancement adv = server.getAdvancementManager().getAdvancement(new ResourceLocation(mod, BOAT_ADVANCEMENT));
            if (adv != null) {
                ((EntityPlayerMP) player).getAdvancements().grantCriterion(adv, "code");
            }
        }
    }

    /** @return the block registered under exactly this name, or null */
    @Nullable
    static Block block(String namespace, String path) {
        ResourceLocation id = new ResourceLocation(namespace, path);
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        return block == null || block == Blocks.AIR || !id.equals(block.getRegistryName()) ? null : block;
    }

    /** @return true for a honey block: Buzzy Bees' or Core's supplied one */
    static boolean isHoney(Block block) {
        return block != Blocks.AIR && (block == block(ModIds.BUZZY_BEES, "honey_block") || block == SuppliedBlocks.block("honey_block"));
    }
}
