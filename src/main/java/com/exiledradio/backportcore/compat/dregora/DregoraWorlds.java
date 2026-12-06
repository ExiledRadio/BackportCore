package com.exiledradio.backportcore.compat.dregora;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;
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

    /** From init. */
    public static void init() {
        if (!installed()) {
            return;
        }
        if (Loader.isModLoaded("iceandfire")) {
            DregoraLairs.register();
        }
    }

    /** The world's overworld is not OTG's: Dregora's preset content is missing from it. */
    public static boolean otherWorldType(World world) {
        WorldType type = world.getWorldType();
        return type != null && !"OTG".equalsIgnoreCase(type.getName());
    }
}
