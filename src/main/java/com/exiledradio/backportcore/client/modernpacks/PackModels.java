package com.exiledradio.backportcore.client.modernpacks;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonObject;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The blocks and items a pack draws its own way, and their block states and models translated to 1.12.2's.
 */
@SideOnly(Side.CLIENT)
final class PackModels {

    /** Block state files (1.12.2's) -> whether the pack draws a block of it its own way. */
    private final Map<String, Boolean> customizes = new ConcurrentHashMap<>();
    /** Models ({@link ModernBlockModels#ref}) -> whether the pack has it or a parent of it. */
    private final Map<String, Boolean> modelOwned = new ConcurrentHashMap<>();
    /** Items (today's ids) -> whether the pack draws it its own way. */
    private final Map<String, Boolean> customizesItem = new ConcurrentHashMap<>();

    private final ModernPack pack;
    private final PackModelFiles files;
    private final PackFlatModels flat;

    PackModels(ModernPack pack, PackModelFiles files, PackFlatModels flat) {
        this.pack = pack;
        this.files = files;
        this.flat = flat;
    }

    /** @return whether the pack draws a block of 1.12.2's block state file {@code file} its own way */
    boolean customizes(String file) {
        if (!ModernBlockModels.ready()) {
            return false;
        }
        Boolean c = customizes.get(file);
        if (c == null) {
            // The cauldron's water is today's gray water, tinted on today's models only.
            c = "cauldron".equals(file) && pack.find("minecraft", "textures/block/water_still.png") != null;
            for (ModernBlockModels.State s : ModernBlockModels.states("minecraft", file)) {
                if (c) {
                    break;
                }
                int colon = s.modern.indexOf(':');
                if (pack.find(s.modern.substring(0, colon), "blockstates/" + s.modern.substring(colon + 1) + ".json") != null) {
                    c = Boolean.TRUE;
                    break;
                }
                JsonObject state = ModernBlockModels.vanillaState(s.modern);
                if (state != null) {
                    for (String m : ModernBlockModels.models(state)) {
                        if (ownsModel(m, 0)) {
                            c = Boolean.TRUE;
                            break;
                        }
                    }
                }
                if (c) {
                    break;
                }
            }
            customizes.put(file, c);
        }
        return c;
    }

    /** @return whether the pack draws item {@code id} (today's) its own way, with textures that are somewhere */
    boolean customizesItem(String id) {
        Boolean c = customizesItem.get(id);
        if (c == null) {
            c = Boolean.FALSE;
            JsonObject def = files.itemDefinition(id);
            if (def != null && ModernItemModels.itemModel(def, id) != null) {
                c = pack.find("minecraft", "items/" + id + ".json") != null;
                for (String m : ModernItemModels.models(def, id)) {
                    if (c) {
                        break;
                    }
                    c = ownsModel(m, 0);
                }
                if (c && !flat.texturesFound(def, id)) {
                    BackportCore.LOGGER.debug("Modern resource packs: {} draws {} with a texture no pack has; it keeps its 1.12.2 model",
                            pack.getPackName(), id);
                    c = false;
                }
            }
            customizesItem.put(id, c);
        }
        return c;
    }

    /** 1.12.2's block state file {@code path}, put together from those of today's blocks. */
    InputStream blockState(String path) throws IOException {
        String file = path.substring("blockstates/".length(), path.length() - ".json".length());
        JsonObject out = ModernBlockModels.blockState(ModernBlockModels.states("minecraft", file), files::modernState);
        if (out == null) {
            throw new FileNotFoundException(path);
        }
        return ModernPack.asStream(out);
    }

    /** 1.12.2's item model {@code path}, from today's item definition. */
    InputStream itemModel(String path) throws IOException {
        String id = ModernItemModels.modern(path.substring(ModernPack.ITEM_MODELS.length(), path.length() - ".json".length()));
        JsonObject def = id == null ? null : files.itemDefinition(id);
        JsonObject out = def == null ? null : ModernItemModels.itemModel(def, id);
        if (out == null) {
            throw new FileNotFoundException(path);
        }
        return ModernPack.asStream(out);
    }

    /** Block model {@code path} translated: vanilla's newest one, or the pack's own. */
    InputStream model(String path, boolean vanilla) throws IOException {
        String model = path.substring(ModernPack.MODELS.length(), path.length() - ".json".length());
        JsonObject in;
        if (vanilla) {
            in = ModernBlockModels.vanillaModel(model);
        } else {
            in = pack.json(files.own(model)).getAsJsonObject();
        }
        if (in == null) {
            throw new FileNotFoundException(path);
        }
        JsonObject merged = flat.flat(model);
        if (merged != null && flat.square(merged)) {
            in = merged;
        }
        return ModernPack.asStream(ModernBlockModels.model(in, pack.textures::modelTexture));
    }

    /** @return whether the pack has model {@code m} ({@link ModernBlockModels#ref}) or one of its parents */
    private boolean ownsModel(String m, int depth) {
        Boolean o = modelOwned.get(m);
        if (o != null) {
            return o;
        }
        o = Boolean.FALSE;
        if (files.own(m) != null) {
            o = Boolean.TRUE;
        } else if (depth < 16) {
            JsonObject v = ModernBlockModels.vanillaModel(m);
            if (v != null && v.has("parent")) {
                String p = v.get("parent").getAsString();
                o = !p.contains("builtin/") && ownsModel(ModernBlockModels.ref(p), depth + 1);
            }
        }
        modelOwned.put(m, o);
        return o;
    }
}
