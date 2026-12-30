package com.exiledradio.backportcore.light;

import java.util.ArrayList;
import java.util.List;

import com.exiledradio.backportcore.asm.LightTakeover;

import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;

/** The light engine mods Core's light engine takes the place of: Alfheim, and Phosphor with its fork Hesperus. */
final class OtherLightEngines {

    private OtherLightEngines() {
    }

    /** The light engine mod whose mixins changed {@code World}, if any (their interfaces are on it). */
    static String running() {
        for (Class<?> i : World.class.getInterfaces()) {
            String n = i.getName();
            if (n.startsWith("dev.redstudio.alfheim.")) {
                return "Alfheim";
            }
            if (n.startsWith("me.jellysquid.mods.phosphor.")) {
                return Loader.isModLoaded("phosphor-lighting") ? phosphorName() : "Phosphor";
            }
        }
        return null;
    }

    /** The mods whose mixins {@code asm.LightTakeover} switched off (P127), by name. */
    static List<String> switchedOff() {
        List<String> taken = new ArrayList<String>();
        if (Loader.isModLoaded("alfheim") && LightTakeover.OFF.contains("mixins.alfheim.json")) {
            taken.add("Alfheim");
        }
        if (Loader.isModLoaded("phosphor-lighting") && LightTakeover.OFF.contains("mixins.phosphor.json")) {
            taken.add(phosphorName());
        }
        return taken;
    }

    /** Hesperus has Phosphor's mod id. */
    private static String phosphorName() {
        return Loader.instance().getIndexedModList().get("phosphor-lighting").getName().contains("Hesperus") ? "Hesperus" : "Phosphor";
    }
}
