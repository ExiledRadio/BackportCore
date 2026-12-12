package com.exiledradio.backportcore.mcfunction.client;

import com.exiledradio.backportcore.mcfunction.text.ModernKeys;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;

/**
 * Today's translation keys again after each resource or language load, which empties the language table.
 *
 * @since 1.9.0
 */
public final class ModernKeysClient {

    private ModernKeysClient() {
    }

    /** Registering runs the listener once. The language manager registered first, so its table is loaded by then. */
    public static void loadComplete() {
        ((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager())
                .registerReloadListener((IResourceManagerReloadListener) manager -> ModernKeys.apply());
    }
}
