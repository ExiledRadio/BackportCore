package com.exiledradio.backportcore.client.modernpacks;

import java.io.IOException;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonObject;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The block states, item definitions and models a pack has under today's names, and vanilla's newest for those it does not have.
 */
@SideOnly(Side.CLIENT)
final class PackModelFiles {

    private final ModernPack pack;

    PackModelFiles(ModernPack pack) {
        this.pack = pack;
    }

    /** @return the pack's file of today's model {@code ns/path}, or null */
    @Nullable
    String own(String model) {
        int slash = model.indexOf('/');
        return slash < 0 ? null : pack.find(model.substring(0, slash), "models/" + model.substring(slash + 1) + ".json");
    }

    /** @return the pack's definition of item {@code id} (1.21.4's {@code items/}), else vanilla's newest */
    @Nullable
    JsonObject itemDefinition(String id) {
        String f = pack.find("minecraft", "items/" + id + ".json");
        if (f != null) {
            try {
                return pack.json(f).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Modern resource packs: {} has an item model definition 1.12.2 cannot read ({}): {}", pack.getPackName(), f,
                        e.toString());
            }
        }
        return ModernItemModels.vanilla(id);
    }

    /** @return the pack's block state of today's block {@code name}, else vanilla's newest */
    @Nullable
    JsonObject modernState(String name) {
        int colon = name.indexOf(':');
        String f = pack.find(name.substring(0, colon), "blockstates/" + name.substring(colon + 1) + ".json");
        if (f != null) {
            try {
                return pack.json(f).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Modern resource packs: {} has a block state 1.12.2 cannot read ({}): {}", pack.getPackName(), f, e.toString());
            }
        }
        return ModernBlockModels.vanillaState(name);
    }

    /** @return model {@code ref} ({@link ModernBlockModels#ref}), the pack's own or vanilla's newest, as written */
    @Nullable
    JsonObject raw(String ref) {
        String f = own(ref);
        if (f != null) {
            try {
                return pack.json(f).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                return null; // the pack's model is broken; whoever asked keeps what 1.12.2 draws
            }
        }
        return ModernBlockModels.vanillaModel(ref);
    }
}
