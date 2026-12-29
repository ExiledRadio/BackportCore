package com.exiledradio.backportcore.render.client;

import com.exiledradio.backportcore.CoreConfig;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** What patch P138 calls from {@code CompiledChunk.DUMMY.isVisible}: whether the terrain search passes unbuilt render chunks. */
@SideOnly(Side.CLIENT)
public final class ChunkSearchHooks {

    private ChunkSearchHooks() {
    }

    /**
     * {@code DUMMY.isVisible}: {@code rendering.fillNearbyFirst} (on by default), with OptiFine HD U G5 only (without
     * it, measured, the search past unbuilt chunks drew more holes): true lets the search go on past a render chunk not
     * built yet.
     */
    public static boolean unbuiltVisible() {
        return CoreConfig.rendering.fillNearbyFirst && OptiFineQueueHooks.supported();
    }
}
