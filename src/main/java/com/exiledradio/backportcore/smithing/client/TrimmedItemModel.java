package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.smithing.ArmorTrims;

import com.google.common.collect.ImmutableList;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.common.model.TRSRTransformation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.lang3.tuple.Pair;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * An armor item's model that takes trims: untrimmed it is the item's own; trimmed, 1.20's {@code <item>_<material>_trim}
 * model, which is the same layers with the trim's item overlay above them ({@code layer1}, or {@code layer2} on
 * leather), untinted.
 */
@SideOnly(Side.CLIENT)
final class TrimmedItemModel implements IBakedModel {

    private final IBakedModel base;
    private final EntityEquipmentSlot slot;
    /** Another mod's armor in vanilla's shape ({@link IconShapes}): its trim shows only with Trims on Modded Armor. */
    private final boolean modded;
    /** The overlay fitted to this icon ({@link TrimIcons}), or null for the slot's own. */
    @Nullable
    private final String fitted;
    /** The overlay pixels kept on another mod's icon with no fitted overlay ({@link IconShapes#clip}), or null for all. */
    @Nullable
    private final boolean[] clip;
    private final Overrides overrides;

    TrimmedItemModel(IBakedModel base, EntityEquipmentSlot slot, boolean modded, @Nullable String fitted) {
        this(base, slot, modded, fitted, null);
    }

    TrimmedItemModel(IBakedModel base, EntityEquipmentSlot slot, boolean modded, @Nullable String fitted, @Nullable boolean[] clip) {
        this.base = base;
        this.slot = slot;
        this.modded = modded;
        this.fitted = fitted;
        this.clip = clip;
        this.overrides = new Overrides();
    }

    /** The item's own model this one wraps. */
    IBakedModel base() {
        return this.base;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
        return this.base.getQuads(state, side, rand);
    }

    @Override
    public boolean isAmbientOcclusion() {
        return this.base.isAmbientOcclusion();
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
        Pair<? extends IBakedModel, Matrix4f> p = this.base.handlePerspective(type);
        return Pair.of(p.getLeft() == this.base ? this : p.getLeft(), p.getRight());
    }

    @Override
    public ItemOverrideList getOverrides() {
        return this.overrides;
    }

    /** Picks the base's own override first (as vanilla would), then adds the trim to whatever it picked. */
    private final class Overrides extends ItemOverrideList {

        /** (picked model, palette) to the trimmed model; few combinations, built on first use. */
        private final Map<Pair<IBakedModel, ResourceLocation>, IBakedModel> cache = new HashMap<Pair<IBakedModel, ResourceLocation>, IBakedModel>();

        Overrides() {
            super(ImmutableList.of());
        }

        @Override
        public IBakedModel handleItemState(IBakedModel original, ItemStack stack, @Nullable World world, @Nullable EntityLivingBase entity) {
            IBakedModel picked = TrimmedItemModel.this.base.getOverrides().handleItemState(TrimmedItemModel.this.base, stack, world, entity);
            ArmorTrims.Trim trim = ArmorTrims.get(stack);
            if (trim == null || TrimmedItemModel.this.modded && !ArmorTrimsClient.moddedArmor(stack.getItem())) {
                return picked;
            }
            ResourceLocation palette = trim.material.paletteFor(stack);
            Pair<IBakedModel, ResourceLocation> key = Pair.of(picked, palette);
            IBakedModel out = this.cache.get(key);
            if (out == null) {
                out = new Layered(picked, overlay(palette, trim.material.color));
                this.cache.put(key, out);
            }
            return out;
        }
    }

    /**
     * The trim overlay in this palette. A palette the item atlas did not stitch (a material known only after the
     * stitch) is never the missing texture: the white overlay, drawn in the material's color by vertex color.
     */
    List<BakedQuad> overlay(ResourceLocation palette, int color) {
        TextureAtlasSprite sprite = ArmorTrimsClient.stitched(spriteName(palette));
        int argb = -1;
        if (sprite == null) {
            sprite = ArmorTrimsClient.stitched(spriteName(Palettes.WHITE));
            argb = 0xFF000000 | color;
        }
        if (sprite == null) {
            return java.util.Collections.emptyList();
        }
        List<BakedQuad> quads = this.clip != null ? pixelQuads(sprite, this.clip)
                : ItemLayerModel.getQuadsForSprite(-1, sprite, DefaultVertexFormats.ITEM, Optional.<TRSRTransformation>empty());
        return argb == -1 ? quads : colored(quads, argb);
    }

    private ResourceLocation spriteName(ResourceLocation palette) {
        return this.fitted != null ? TrimIcons.sprite(this.fitted, palette) : ArmorTrimsClient.iconSprite(this.slot, palette);
    }

    /** Copies of the quads with every vertex in this color (Forge's item renderer multiplies it by the tint, white here). */
    static List<BakedQuad> colored(List<BakedQuad> quads, int argb) {
        List<BakedQuad> out = new ArrayList<BakedQuad>(quads.size());
        for (BakedQuad q : quads) {
            net.minecraft.client.renderer.vertex.VertexFormat f = q.getFormat();
            int color = -1;
            for (int e = 0; e < f.getElementCount(); e++) {
                if (f.getElement(e).getUsage() == net.minecraft.client.renderer.vertex.VertexFormatElement.EnumUsage.COLOR) {
                    color = e;
                    break;
                }
            }
            if (color < 0 || f.getElement(color).getType() != net.minecraft.client.renderer.vertex.VertexFormatElement.EnumType.UBYTE) {
                out.add(q);
                continue;
            }
            int[] data = q.getVertexData().clone();
            int stride = f.getIntegerSize();
            int offset = f.getOffset(color) / 4;
            // RGBA bytes in memory order: little-endian ints hold them as ABGR.
            int abgr = (argb >>> 24) << 24 | (argb & 0xFF) << 16 | (argb >> 8 & 0xFF) << 8 | (argb >> 16 & 0xFF);
            for (int v = 0; v < 4; v++) {
                data[v * stride + offset] = abgr;
            }
            out.add(new BakedQuad(data, q.getTintIndex(), q.getFace(), q.getSprite(), q.shouldApplyDiffuseLighting(), f));
        }
        return out;
    }

    /**
     * The overlay as one front and one back square per kept pixel, at the item layer's own depths (Forge's
     * {@code ItemLayerModel}: 7.5 and 8.5 sixteenths), each showing that pixel of the sprite.
     */
    static List<BakedQuad> pixelQuads(TextureAtlasSprite sprite, boolean[] keep) {
        List<BakedQuad> out = new ArrayList<BakedQuad>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (!keep[y * 16 + x]) {
                    continue;
                }
                float x0 = x / 16F, x1 = (x + 1) / 16F;
                float y0 = 1F - (y + 1) / 16F, y1 = 1F - y / 16F;
                float u0 = sprite.getInterpolatedU(x), u1 = sprite.getInterpolatedU(x + 1);
                float v0 = sprite.getInterpolatedV(y), v1 = sprite.getInterpolatedV(y + 1);
                out.add(quad(sprite, EnumFacing.NORTH, x0, y0, 7.5F / 16F, u0, v1, x0, y1, 7.5F / 16F, u0, v0,
                        x1, y1, 7.5F / 16F, u1, v0, x1, y0, 7.5F / 16F, u1, v1));
                out.add(quad(sprite, EnumFacing.SOUTH, x0, y0, 8.5F / 16F, u0, v1, x1, y0, 8.5F / 16F, u1, v1,
                        x1, y1, 8.5F / 16F, u1, v0, x0, y1, 8.5F / 16F, u0, v0));
            }
        }
        return out;
    }

    private static BakedQuad quad(TextureAtlasSprite sprite, EnumFacing side,
                                  float x0, float y0, float z0, float u0, float v0, float x1, float y1, float z1, float u1, float v1,
                                  float x2, float y2, float z2, float u2, float v2, float x3, float y3, float z3, float u3, float v3) {
        net.minecraftforge.client.model.pipeline.UnpackedBakedQuad.Builder b =
                new net.minecraftforge.client.model.pipeline.UnpackedBakedQuad.Builder(DefaultVertexFormats.ITEM);
        b.setQuadTint(-1);
        b.setQuadOrientation(side);
        b.setTexture(sprite);
        vertex(b, side, x0, y0, z0, u0, v0);
        vertex(b, side, x1, y1, z1, u1, v1);
        vertex(b, side, x2, y2, z2, u2, v2);
        vertex(b, side, x3, y3, z3, u3, v3);
        return b.build();
    }

    private static void vertex(net.minecraftforge.client.model.pipeline.UnpackedBakedQuad.Builder b, EnumFacing side,
                               float x, float y, float z, float u, float v) {
        net.minecraft.client.renderer.vertex.VertexFormat f = DefaultVertexFormats.ITEM;
        for (int e = 0; e < f.getElementCount(); e++) {
            switch (f.getElement(e).getUsage()) {
                case POSITION:
                    b.put(e, x, y, z, 1F);
                    break;
                case COLOR:
                    b.put(e, 1F, 1F, 1F, 1F);
                    break;
                case NORMAL:
                    b.put(e, side.getXOffset(), side.getYOffset(), side.getZOffset(), 0F);
                    break;
                case UV:
                    if (f.getElement(e).getIndex() == 0) {
                        b.put(e, u, v, 0F, 1F);
                        break;
                    }
                    b.put(e);
                    break;
                default:
                    b.put(e);
                    break;
            }
        }
    }

    /** A model with more quads drawn after its own. */
    private static final class Layered implements IBakedModel {

        private final IBakedModel base;
        private final List<BakedQuad> quads;

        Layered(IBakedModel base, List<BakedQuad> extra) {
            this.base = base;
            List<BakedQuad> own = base.getQuads(null, null, 0);
            List<BakedQuad> q = own == null ? new ArrayList<BakedQuad>() : new ArrayList<BakedQuad>(own);
            q.addAll(extra);
            this.quads = ImmutableList.copyOf(q);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            return side == null ? this.quads : this.base.getQuads(state, side, rand);
        }

        @Override
        public boolean isAmbientOcclusion() {
            return this.base.isAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return this.base.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return false;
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
            Pair<? extends IBakedModel, Matrix4f> p = this.base.handlePerspective(type);
            return Pair.of(this, p.getRight());
        }

        @Override
        public ItemOverrideList getOverrides() {
            return ItemOverrideList.NONE;
        }
    }
}
