package com.exiledradio.backportcore.block.client;

import com.exiledradio.backportcore.block.WallRules;
import com.exiledradio.backportcore.block.WallState;

import net.minecraft.block.Block;
import net.minecraft.block.BlockWall;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.BlockStateMapper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;

/**
 * Draws the tall sides of 1.12.2's walls and of mods' walls built on them ({@link WallRules}). No pack has a model for
 * them, so the wall's own low side is drawn two pixels higher with its texture carried on, whatever the pack.
 */
public final class WallModels {

    /** The top of a low side in vanilla's {@code wall_side} model. A pack's model of another height is left as it is. */
    private static final float LOW_TOP = 14 / 16.0F;
    private static final float NEAR = 1.0E-3F;

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new WallModels());
    }

    /** Last, so that a model another mod puts in is the one raised. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void bake(ModelBakeEvent event) {
        BlockStateMapper mapper = event.getModelManager().getBlockModelShapes().getBlockStateMapper();
        Set<Block> raised = new HashSet<Block>();
        for (Block block : ForgeRegistries.BLOCKS) {
            if (!(block instanceof BlockWall)) {
                continue;
            }
            for (ModelResourceLocation name : new HashSet<ModelResourceLocation>(mapper.getVariants(block).values())) {
                IBakedModel model = event.getModelRegistry().getObject(name);
                // CTM looks for its own class in the registry to choose the layers, and joins the texture itself.
                if (model != null && !model.getClass().getName().startsWith("team.chisel.ctm.")) {
                    event.getModelRegistry().putObject(name, model instanceof Raised ? model : new Raised(model));
                    raised.add(block);
                }
            }
        }
        WallRules.setRaised(raised);
    }

    /** A wall's model that raises the sides {@link WallState} names. */
    private static final class Raised implements IBakedModel {

        private final IBakedModel base;

        Raised(IBakedModel base) {
            this.base = base;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            if (!(state instanceof WallState)) {
                return this.base.getQuads(state, side, rand);
            }
            WallState wall = (WallState) state;
            List<BakedQuad> quads = this.base.getQuads(wall.plain, side, rand);
            if (quads.isEmpty()) {
                return quads;
            }
            List<BakedQuad> out = new ArrayList<BakedQuad>(quads.size());
            for (BakedQuad quad : quads) {
                out.add(raise(quad, wall));
            }
            return out;
        }

        @Override
        public boolean isAmbientOcclusion() {
            return this.base.isAmbientOcclusion();
        }

        @Override
        public boolean isAmbientOcclusion(IBlockState state) {
            return this.base.isAmbientOcclusion(state instanceof WallState ? ((WallState) state).plain : state);
        }

        @Override
        public boolean isGui3d() {
            return this.base.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return this.base.isBuiltInRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return this.base.getParticleTexture();
        }

        @SuppressWarnings("deprecation")
        @Override
        public ItemCameraTransforms getItemCameraTransforms() {
            return this.base.getItemCameraTransforms();
        }

        @Override
        public Pair<? extends IBakedModel, Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type) {
            return this.base.handlePerspective(type);
        }

        @Override
        public ItemOverrideList getOverrides() {
            return this.base.getOverrides();
        }
    }

    /** @return the quad with its top at the block's, if it belongs to a tall side; otherwise the quad itself */
    private static BakedQuad raise(BakedQuad quad, WallState wall) {
        int[] data = quad.getVertexData();
        int size = quad.getFormat().getIntegerSize();
        if (data.length < size * 4 || !quad.getFormat().hasUvOffset(0)) {
            return quad;
        }
        float top = max(data, size, 1);
        if (Math.abs(top - LOW_TOP) > NEAR || !allTall(data, size, wall)) {
            return quad;
        }
        int[] out = data.clone();
        int uv = quad.getFormat().getUvOffsetById(0) / 4;
        TextureAtlasSprite sprite = quad.getSprite();
        for (int v = 0; v < 4; v++) {
            int at = v * size;
            if (Math.abs(get(data, at + 1) - top) > NEAR) {
                continue;
            }
            put(out, at + 1, 1.0F);
            int below = below(data, size, at);
            if (below >= 0) { // a side's face: the texture goes on at the same scale (the top's keeps its own)
                float more = (1.0F - top) / (top - get(data, below + 1));
                float u = get(data, at + uv);
                float w = get(data, at + uv + 1);
                put(out, at + uv, clamp(u + (u - get(data, below + uv)) * more, sprite.getMinU(), sprite.getMaxU()));
                put(out, at + uv + 1, clamp(w + (w - get(data, below + uv + 1)) * more, sprite.getMinV(), sprite.getMaxV()));
            }
        }
        return new BakedQuad(out, quad.getTintIndex(), quad.getFace(), sprite, quad.shouldApplyDiffuseLighting(), quad.getFormat());
    }

    /** @return true if every side this quad reaches into is tall (one at the very middle reaches into none) */
    private static boolean allTall(int[] data, int size, WallState wall) {
        return (min(data, size, 2) >= 0.25F || wall.tall(EnumFacing.NORTH)) && (max(data, size, 2) <= 0.75F || wall.tall(EnumFacing.SOUTH))
                && (min(data, size, 0) >= 0.25F || wall.tall(EnumFacing.WEST)) && (max(data, size, 0) <= 0.75F || wall.tall(EnumFacing.EAST));
    }

    /** @return where the vertex straight below this one starts, or -1 */
    private static int below(int[] data, int size, int at) {
        for (int v = 0; v < 4; v++) {
            int other = v * size;
            if (Math.abs(get(data, other) - get(data, at)) < NEAR && Math.abs(get(data, other + 2) - get(data, at + 2)) < NEAR
                    && get(data, other + 1) < get(data, at + 1) - NEAR) {
                return other;
            }
        }
        return -1;
    }

    private static float max(int[] data, int size, int axis) {
        return Math.max(Math.max(get(data, axis), get(data, size + axis)), Math.max(get(data, 2 * size + axis), get(data, 3 * size + axis)));
    }

    private static float min(int[] data, int size, int axis) {
        return Math.min(Math.min(get(data, axis), get(data, size + axis)), Math.min(get(data, 2 * size + axis), get(data, 3 * size + axis)));
    }

    private static float get(int[] data, int at) {
        return Float.intBitsToFloat(data[at]);
    }

    private static void put(int[] data, int at, float value) {
        data[at] = Float.floatToRawIntBits(value);
    }

    private static float clamp(float value, float lo, float hi) {
        return Math.max(Math.min(lo, hi), Math.min(Math.max(lo, hi), value));
    }
}
