package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.NetworkModHolder;
import net.minecraftforge.fml.common.versioning.ArtifactVersion;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Patch P202: what a player reads when this server's mods really cannot do without them on the client. Forge names no
 * mod at all to a vanilla client, and to others gives each mod's version rule; this lists what to install.
 *
 * @since 1.9.0
 */
public final class Refusals {

    /** Lines that fit a disconnect screen. */
    private static final int MOST = 12;

    private Refusals() {
    }

    /** {@code FMLCommonHandler.handleServerHandshake}: a client without Forge. */
    public static String vanilla(String forge) {
        try {
            Map<String, String> none = new LinkedHashMap<String, String>();
            List<String> mods = mods(none);
            if (mods.isEmpty()) {
                return forge;
            }
            return "This server needs mods that your game does not have.\nInstall Forge (or Cleanroom) for Minecraft 1.12.2, then " + these(mods);
        } catch (RuntimeException e) {
            return forge;
        }
    }

    /** {@code FMLNetworkHandler.checkModList}: a client with Forge, its mods and versions. */
    public static String modded(String forge, Map<String, String> client, Side side) {
        if (forge == null || side != Side.CLIENT) {
            return forge;
        }
        try {
            List<String> mods = mods(client);
            return mods.isEmpty() ? forge : "This server needs mods that your game does not have.\nInstall " + these(mods);
        } catch (RuntimeException e) {
            return forge;
        }
    }

    private static String these(List<String> mods) {
        StringBuilder out = new StringBuilder(mods.size() == 1 ? "this mod:" : "these mods:");
        for (int i = 0; i < mods.size() && i < MOST; i++) {
            out.append('\n').append(mods.get(i));
        }
        if (mods.size() > MOST) {
            out.append("\nand ").append(mods.size() - MOST).append(" more");
        }
        return out.toString();
    }

    /** @return each mod the client must have and lacks, or has in a version the server does not take, with what those need */
    private static List<String> mods(Map<String, String> client) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (Map.Entry<ModContainer, NetworkModHolder> e : NetworkRegistry.INSTANCE.registry().entrySet()) {
            if (e.getValue().checkCompatible(client, Side.CLIENT) != null) {
                add(e.getKey(), client, out, 0);
            }
        }
        List<String> lines = new ArrayList<String>(out.values());
        Collections.sort(lines, String.CASE_INSENSITIVE_ORDER);
        return lines;
    }

    private static void add(ModContainer mod, Map<String, String> client, Map<String, String> out, int depth) {
        String id = mod.getModId();
        if (out.containsKey(id) || depth > 8 || "minecraft".equals(id) || "forge".equals(id) || "fml".equals(id) || "mcp".equals(id.toLowerCase(Locale.ROOT))) {
            return;
        }
        String has = client.get(id);
        out.put(id, mod.getName() + " " + mod.getVersion() + (has == null ? "" : " (you have " + has + ")"));
        for (ArtifactVersion need : mod.getRequirements()) {
            ModContainer other = Loader.instance().getIndexedModList().get(need.getLabel());
            if (other != null && !client.containsKey(need.getLabel())) {
                add(other, client, out, depth + 1);
            }
        }
    }

    /** For the self-test: the list for a client with these mods, as if {@code needed} were refused. */
    public static String sample(Map<String, String> client, String needed) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        ModContainer mod = Loader.instance().getIndexedModList().get(needed);
        if (mod == null) {
            mod = Loader.instance().getIndexedModList().get(BackportCore.MOD_ID);
        }
        add(mod, client, out, 0);
        return these(new ArrayList<String>(out.values()));
    }
}
