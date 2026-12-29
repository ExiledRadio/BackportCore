package com.exiledradio.backportcore.render.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.versions.BiomeBlend;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Patch P133 (docs/PATCHES.md): smooth water colors. 1.12.2's {@code BlockFluidRenderer.renderFluid} tints all of a
 * water block's corners with one color (the Biome Blend average at the block), so where two biomes' water colors
 * meet the color changes block by block and the 4 by 4 biome cells show as a staircase. Sodium (and Celeritas,
 * Embeddium) tint each corner with the average of the four blocks around it and let the GPU blend across the face,
 * which is what this does for the vanilla renderer: after the call, the water's new vertices get their color scaled
 * by (corner color / block color), so the side shading and any other tint in them stay.
 *
 * <p>On only while Video Settings shows Biome Blend and it is not OFF ({@link BiomeBlend#smooth}). OptiFine's
 * {@code renderFluid} has the same arguments and is patched the same way; its water color is OptiFine's own average
 * (given Biome Blend's radius by P68b), and the corner ratios here come from {@code BlockColors}, which for water
 * gives the same biome colors (a Custom Colors water colormap is scaled by the vanilla ratios). Vertex positions are
 * read through the buffer's translation, which OptiFine's render regions make region-relative. Celeritas, Vintagium
 * and Nothirium draw water with their own renderer, so this never runs there. Lava and blocks whose color handler
 * gives one color everywhere are untouched.
 */
@SideOnly(Side.CLIENT)
public final class SmoothWater {

    /** Chunk-sized block grid with a 1-block margin: the 18 by 18 by 18 blocks one chunk build can ask for. */
    private static final int SIDE = 18;

    private static final ThreadLocal<State> STATE = ThreadLocal.withInitial(State::new);

    private static MethodHandle xOffset;
    private static MethodHandle yOffset;
    private static MethodHandle zOffset;
    private static boolean broken;

    private SmoothWater() {
    }

    /**
     * At the start of {@code renderFluid}: the buffer's vertex count before the water, and the call's arguments for
     * {@link #finish}. They are kept here rather than read again at each return because the shipped class's
     * (ProGuard) stack map frames mark the arguments dead before the last return.
     */
    public static void begin(IBlockAccess world, IBlockState state, BlockPos pos, BufferBuilder buffer) {
        State s = STATE.get();
        s.start = buffer.getVertexCount();
        s.world = world;
        s.state = state;
        s.pos = pos;
        s.buffer = buffer;
    }

    /** At each return of {@code renderFluid}: recolors the vertices it added. Returns its result unchanged. */
    public static boolean finish(boolean drawn) {
        State s = STATE.get();
        IBlockAccess world = s.world;
        IBlockState state = s.state;
        BlockPos pos = s.pos;
        BufferBuilder buffer = s.buffer;
        s.world = null; // don't keep the chunk cache alive
        s.state = null;
        s.pos = null;
        s.buffer = null;
        if (!drawn || broken || !BiomeBlend.smooth || BiomeBlend.radius <= 0 || buffer == null) {
            return drawn;
        }
        try {
            recolor(s, world, state, pos, buffer);
        } catch (Throwable t) {
            broken = true;
            BackportCore.LOGGER.warn("Smooth water colors turned off: {}", t.toString());
        }
        return drawn;
    }

    private static void recolor(State s, IBlockAccess world, IBlockState state, BlockPos pos, BufferBuilder buffer) throws Throwable {
        int from = s.start;
        int to = buffer.getVertexCount();
        if (to <= from || state.getMaterial() == Material.LAVA) {
            return;
        }
        VertexFormat format = buffer.getVertexFormat();
        if (!format.hasColor() || !format.getElement(0).isPositionElement()) {
            return;
        }
        if (xOffset == null) {
            xOffset = getter("field_179004_l");
            yOffset = getter("field_179005_m");
            zOffset = getter("field_179002_n");
        }
        double ox = (double) xOffset.invokeExact(buffer);
        double oy = (double) yOffset.invokeExact(buffer);
        double oz = (double) zOffset.invokeExact(buffer);
        s.prepare(buffer, from, pos);

        // The 3 by 3 block colors around the water, at its height.
        int[] t = s.tints;
        int px = pos.getX();
        int py = pos.getY();
        int pz = pos.getZ();
        boolean same = true;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int c = s.tint(world, state, px + dx, py, pz + dz);
                t[(dz + 1) * 3 + dx + 1] = c;
                same &= c == t[0];
            }
        }
        if (same) {
            return;
        }
        int center = t[4];
        float cr = (center >> 16 & 255);
        float cg = (center >> 8 & 255);
        float cb = (center & 255);
        if (cr <= 0 || cg <= 0 || cb <= 0) {
            return;
        }
        // Corner colors: corner (i, j) lies between blocks i-1..i and j-1..j, as t's columns 0..2 are -1..1.
        float[] corner = s.corners;
        for (int j = 0; j < 2; j++) {
            for (int i = 0; i < 2; i++) {
                int a = t[j * 3 + i];
                int b = t[j * 3 + i + 1];
                int c = t[(j + 1) * 3 + i];
                int d = t[(j + 1) * 3 + i + 1];
                int k = (j * 2 + i) * 3;
                corner[k] = ((a >> 16 & 255) + (b >> 16 & 255) + (c >> 16 & 255) + (d >> 16 & 255)) / 4.0F / cr;
                corner[k + 1] = ((a >> 8 & 255) + (b >> 8 & 255) + (c >> 8 & 255) + (d >> 8 & 255)) / 4.0F / cg;
                corner[k + 2] = ((a & 255) + (b & 255) + (c & 255) + (d & 255)) / 4.0F / cb;
            }
        }

        ByteBuffer bytes = buffer.getByteBuffer();
        int size = format.getSize();
        int color = format.getColorOffset();
        for (int v = from; v < to; v++) {
            int at = v * size;
            float fx = clamp((float) (bytes.getFloat(at) - ox - px));
            float fz = clamp((float) (bytes.getFloat(at + 8) - oz - pz));
            for (int ch = 0; ch < 3; ch++) {
                float r00 = corner[ch];
                float r10 = corner[3 + ch];
                float r01 = corner[6 + ch];
                float r11 = corner[9 + ch];
                float ratio = (r00 + (r10 - r00) * fx) * (1 - fz) + (r01 + (r11 - r01) * fx) * fz;
                int idx = at + color + ch; // colors are stored R, G, B, A in either byte order
                int old = bytes.get(idx) & 255;
                bytes.put(idx, (byte) Math.min(255, Math.round(old * ratio)));
            }
        }
    }

    private static float clamp(float f) {
        return f < 0 ? 0 : f > 1 ? 1 : f;
    }

    private static MethodHandle getter(String srg) throws IllegalAccessException {
        Field f = ObfuscationReflectionHelper.findField(BufferBuilder.class, srg);
        return MethodHandles.lookup().unreflectGetter(f);
    }

    /** One chunk builder thread's block colors, kept for the chunk it is building. */
    private static final class State {
        int start;
        IBlockAccess world;
        IBlockState state;
        BlockPos pos;
        BufferBuilder buffer;
        final int[] tints = new int[9];
        final float[] corners = new float[12];
        final int[] grid = new int[SIDE * SIDE * SIDE];
        final int[] stamp = new int[SIDE * SIDE * SIDE];
        int generation = 1;
        BufferBuilder lastBuffer;
        int lastStart;
        int originX;
        int originY;
        int originZ;
        int radius;

        /**
         * A new chunk (or a new build of the same chunk, or a new blend) forgets the colors kept so far. The grid sits
         * on the water's 16-block section, not on the buffer's translation: OptiFine's render regions translate the
         * buffer to the region, not the section.
         */
        void prepare(BufferBuilder buffer, int from, BlockPos pos) {
            int x = pos.getX() >> 4 << 4;
            int y = pos.getY() >> 4 << 4;
            int z = pos.getZ() >> 4 << 4;
            if (buffer != lastBuffer || from < lastStart || x != originX || y != originY || z != originZ
                    || radius != BiomeBlend.radius) {
                lastBuffer = buffer;
                originX = x;
                originY = y;
                originZ = z;
                radius = BiomeBlend.radius;
                if (++generation == Integer.MAX_VALUE) {
                    Arrays.fill(stamp, 0);
                    generation = 1;
                }
            }
            lastStart = from;
        }

        int tint(IBlockAccess world, IBlockState state, int x, int y, int z) {
            int lx = x - originX + 1;
            int ly = y - originY + 1;
            int lz = z - originZ + 1;
            boolean kept = lx >= 0 && lx < SIDE && ly >= 0 && ly < SIDE && lz >= 0 && lz < SIDE;
            int i = kept ? (ly * SIDE + lz) * SIDE + lx : -1;
            if (kept && stamp[i] == generation) {
                return grid[i];
            }
            int c = Minecraft.getMinecraft().getBlockColors().colorMultiplier(state, world, new BlockPos(x, y, z), 0);
            if (kept) {
                grid[i] = c;
                stamp[i] = generation;
            }
            return c;
        }
    }
}
