package com.exiledradio.backportcore.client.modernpacks;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** What the resource packs that are on have, for code outside this package. */
@SideOnly(Side.CLIENT)
public final class PackLookup {

    private PackLookup() {
    }

    /** @return whether {@code item_model} {@code id} ({@code ns:path}) has a definition, or a model of that name (1.21.2 and 1.21.3) */
    public static boolean hasItemModel(String id) {
        ResourceLocation r = new ResourceLocation(id);
        return PackItems.defined(id) || has(r.getNamespace(), "items/" + r.getPath() + ".json")
                || has(r.getNamespace(), "models/item/" + r.getPath() + ".json");
    }

    /** @return whether any has the file {@code ns:path} (its path under {@code assets/<ns>/}) */
    public static boolean hasFile(String id) {
        int c = id.indexOf(':');
        return has(id.substring(0, c), id.substring(c + 1));
    }

    private static boolean has(String ns, String path) {
        for (ModernPack p : ModernPacks.topDown()) {
            if (p.find(ns, path) != null) {
                return true;
            }
        }
        return ModernPacks.exists(new ResourceLocation(ns, path));
    }
}
