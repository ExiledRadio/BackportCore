package com.exiledradio.backportcore.render.client;

import com.exiledradio.backportcore.CoreConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;

import java.util.Arrays;
import java.util.Set;

/** What patch P139 calls from OptiFine's {@code RenderGlobal.setupTerrain}: the build queue, nearest the camera first. */
@SideOnly(Side.CLIENT)
public final class OptiFineQueueHooks {

    /** The one OptiFine build whose queue was read for this ({@code Config.VERSION}). */
    static final String SUPPORTED = "OptiFine_1.12.2_HD_U_G5";
    private static int supported;
    private static RenderChunk[] scratch = new RenderChunk[256];
    private static long[] keys = new long[256];

    private OptiFineQueueHooks() {
    }

    @SuppressWarnings("unchecked")
    public static void sort(Set<?> queue) {
        if (!CoreConfig.rendering.fillNearbyFirst || queue.size() < 2 || !supported()) {
            return;
        }
        Entity view = Minecraft.getMinecraft().getRenderViewEntity();
        if (view == null) {
            return;
        }
        int n = queue.size();
        if (scratch.length < n) {
            scratch = new RenderChunk[Math.max(n, scratch.length * 2)];
            keys = new long[scratch.length];
        }
        int i = 0;
        for (Object o : queue) {
            RenderChunk rc = (RenderChunk) o;
            BlockPos p = rc.getPosition();
            double dx = p.getX() + 8 - view.posX;
            double dy = p.getY() + 8 - view.posY;
            double dz = p.getZ() + 8 - view.posZ;
            // distance in the high bits, the index in the low 20: one long sort keeps equal distances in order
            keys[i] = ((long) Math.min(dx * dx + dy * dy + dz * dz, 1L << 42) << 20) | i;
            scratch[i++] = rc;
        }
        Arrays.sort(keys, 0, n);
        RenderChunk[] order = new RenderChunk[n];
        for (int k = 0; k < n; k++) {
            order[k] = scratch[(int) (keys[k] & 0xFFFFF)];
        }
        Arrays.fill(scratch, 0, n, null);
        Set<RenderChunk> set = (Set<RenderChunk>) queue;
        set.clear();
        set.addAll(Arrays.asList(order));
    }

    /** @return whether OptiFine HD U G5 is installed (checked once) */
    static boolean supported() {
        if (supported == 0) {
            String version = null;
            try {
                version = String.valueOf(Class.forName("Config").getField("VERSION").get(null));
            } catch (ReflectiveOperationException | LinkageError e) {
                // no OptiFine Config class: not the build this was written for
            }
            supported = SUPPORTED.equals(version) ? 1 : -1;
            LogManager.getLogger("Backport Core").info("P139 OptiFine nearest-first queue: OptiFine {} {}", version,
                    supported == 1 ? "supported" : "not supported, the queue is left as it is");
        }
        return supported == 1;
    }
}
