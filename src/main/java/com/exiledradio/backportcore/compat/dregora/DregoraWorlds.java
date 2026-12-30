package com.exiledradio.backportcore.compat.dregora;

import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;

/**
 * RLCraft Dregora made as another world type than its OTG preset (Caves & Cliffs, through the Preset button on OTG's
 * world settings screen): what its OTG overworld would have given and the world type does not is supplied here
 * (compat/dregora/).
 */
public final class DregoraWorlds {
    private DregoraWorlds() {
    }

    /** RLCraft Dregora's preset mod is installed. */
    public static boolean installed() {
        return Loader.isModLoaded("dregorarl");
    }

    /** From preInit: the blight biomes register, the sites build in generated chunks. */
    public static void preInit() {
        if (!installed()) {
            return;
        }
        DregoraBiomes.preInit();
        MinecraftForge.EVENT_BUS.register(new DregoraSites.Events());
        DregoraSites.registerTerrainAdaptation();
    }

    /** From init. */
    public static void init() {
        if (!installed()) {
            return;
        }
        if (Loader.isModLoaded(ModIds.ICE_AND_FIRE)) {
            DregoraLairs.register();
        }
    }

    /** From postInit. */
    public static void postInit() {
        if (installed()) {
            DregoraBiomes.spawns();
        }
    }

    /** From server started: the quests are loaded. */
    public static void serverStarted() {
        if (installed() && Loader.isModLoaded("betterquesting")) {
            DregoraQuests.retarget();
        }
    }

    /** The world's overworld is not OTG's: Dregora's preset content is missing from it. */
    public static boolean otherWorldType(World world) {
        WorldType type = world.getWorldType();
        return type != null && !"OTG".equalsIgnoreCase(type.getName());
    }
}
