package com.exiledradio.backportcore.supply.tile.client;

import org.lwjgl.opengl.GL11;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.supply.tile.SuppliedArchaeology;
import com.exiledradio.backportcore.supply.tile.SuppliedBell;
import com.exiledradio.backportcore.supply.tile.SuppliedContainers;
import com.exiledradio.backportcore.supply.tile.SuppliedLectern;
import com.exiledradio.backportcore.supply.tile.SuppliedShelf;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBook;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Renderers of Core's supplied tile blocks, the family's own ported here: Tricky Trials' copper chest (1.21's chest
 * model and 1.15+ texture layout, each half a model of its own), Trails &amp; Tales' decorated pot, Village &amp;
 * Pillage's bell body and lectern book, and Tricky Trials' shelf items, simplified. Textures are 26.3's.
 *
 * @since 1.6.0
 */
@SideOnly(Side.CLIENT)
public final class SuppliedTileRenderers {

    private SuppliedTileRenderers() {
    }

    private static ResourceLocation tex(String path) {
        return new ResourceLocation(BackportCore.MOD_ID, "textures/" + path + ".png");
    }

    private static void destroyTexture(boolean begin, float sx, float sy) {
        GlStateManager.matrixMode(GL11.GL_TEXTURE);
        if (begin) {
            GlStateManager.pushMatrix();
            GlStateManager.scale(sx, sy, 1.0F);
            GlStateManager.translate(0.0625F, 0.0625F, 0.0625F);
        } else {
            GlStateManager.popMatrix();
        }
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    // ---- copper chests

    enum Half {
        SINGLE, LEFT, RIGHT
    }

    /** 1.21.11's {@code ChestModel}, 64x64 per half. */
    static final class ChestModel extends ModelBase {
        final ModelRenderer bottom;
        final ModelRenderer lid;
        final ModelRenderer lock;

        ChestModel(Half half) {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.bottom = new ModelRenderer(this, 0, 19);
            this.lid = new ModelRenderer(this, 0, 0);
            this.lock = new ModelRenderer(this, 0, 0);
            this.lid.setRotationPoint(0.0F, 9.0F, 1.0F);
            this.lock.setRotationPoint(0.0F, 9.0F, 1.0F);
            switch (half) {
                case RIGHT:
                    this.bottom.addBox(1.0F, 0.0F, 1.0F, 15, 10, 14);
                    this.lid.addBox(1.0F, 0.0F, 0.0F, 15, 5, 14);
                    this.lock.addBox(15.0F, -2.0F, 14.0F, 1, 4, 1);
                    break;
                case LEFT:
                    this.bottom.addBox(0.0F, 0.0F, 1.0F, 15, 10, 14);
                    this.lid.addBox(0.0F, 0.0F, 0.0F, 15, 5, 14);
                    this.lock.addBox(0.0F, -2.0F, 14.0F, 1, 4, 1);
                    break;
                default:
                    this.bottom.addBox(1.0F, 0.0F, 1.0F, 14, 10, 14);
                    this.lid.addBox(1.0F, 0.0F, 0.0F, 14, 5, 14);
                    this.lock.addBox(7.0F, -2.0F, 14.0F, 2, 4, 1);
                    break;
            }
        }

        void render(float open) {
            this.lid.rotateAngleX = -(open * (float) (Math.PI / 2.0D));
            this.lock.rotateAngleX = this.lid.rotateAngleX;
            this.bottom.render(0.0625F);
            this.lid.render(0.0625F);
            this.lock.render(0.0625F);
        }
    }

    private static final String[] CHEST_STAGES = {"copper", "copper_exposed", "copper_weathered", "copper_oxidized"};
    private static final Map<Half, ChestModel> CHESTS = new EnumMap<Half, ChestModel>(Half.class);

    static {
        for (Half h : Half.values()) {
            CHESTS.put(h, new ChestModel(h));
        }
    }

    static ResourceLocation chestTexture(int stage, Half half) {
        return tex("entity/chest/" + CHEST_STAGES[stage] + (half == Half.LEFT ? "_left" : half == Half.RIGHT ? "_right" : ""));
    }

    /** 1.21's lid easing. */
    static float ease(float open) {
        float f = 1.0F - open;
        return 1.0F - f * f * f;
    }

    static void drawChest(ChestModel model, EnumFacing facing, float open, double x, double y, double z) {
        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(true);
        GlStateManager.pushMatrix();
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.translate(x + 0.5D, y + 0.5D, z + 0.5D);
        GlStateManager.rotate(-facing.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        GlStateManager.disableCull();
        model.render(open);
        GlStateManager.enableCull();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static final class CopperChest extends TileEntitySpecialRenderer<SuppliedContainers.CopperChestTile> {
        @Override
        public void render(SuppliedContainers.CopperChestTile te, double x, double y, double z, float partialTicks, int destroyStage,
                           float alpha) {
            EnumFacing facing = EnumFacing.SOUTH;
            int stage = 0;
            Half half = Half.SINGLE;
            float open = te.prevLidAngle + (te.lidAngle - te.prevLidAngle) * partialTicks;
            if (te.hasWorld()) {
                IBlockState state = te.getWorld().getBlockState(te.getPos());
                if (!(state.getBlock() instanceof SuppliedContainers.CopperChest)) {
                    return;
                }
                stage = ((SuppliedContainers.CopperChest) state.getBlock()).stage;
                facing = state.getValue(BlockChest.FACING);
                te.checkForAdjacentChests();
                TileEntityChest other = null;
                EnumFacing side = null;
                if (te.adjacentChestXNeg != null) {
                    other = te.adjacentChestXNeg;
                    side = EnumFacing.WEST;
                } else if (te.adjacentChestXPos != null) {
                    other = te.adjacentChestXPos;
                    side = EnumFacing.EAST;
                } else if (te.adjacentChestZNeg != null) {
                    other = te.adjacentChestZNeg;
                    side = EnumFacing.NORTH;
                } else if (te.adjacentChestZPos != null) {
                    other = te.adjacentChestZPos;
                    side = EnumFacing.SOUTH;
                }
                if (side != null) {
                    // 1.21: the left half has its partner clockwise of its facing, the right half counterclockwise.
                    half = side == facing.rotateY() ? Half.LEFT : side == facing.rotateYCCW() ? Half.RIGHT : Half.SINGLE;
                    open = Math.max(open, other.prevLidAngle + (other.lidAngle - other.prevLidAngle) * partialTicks);
                }
            }
            if (destroyStage >= 0) {
                bindTexture(DESTROY_STAGES[destroyStage]);
                destroyTexture(true, 4.0F, 4.0F);
            } else {
                bindTexture(chestTexture(stage, half));
            }
            drawChest(CHESTS.get(half), facing, ease(open), x, y, z);
            if (destroyStage >= 0) {
                destroyTexture(false, 0, 0);
            }
        }
    }

    // ---- the decorated pot (Trails & Tales' PotModel)

    static final class PotModel {
        private static final float PI = (float) Math.PI;
        private static final ResourceLocation BASE = tex("entity/decorated_pot/decorated_pot_base");
        private static final ResourceLocation SIDE = tex("entity/decorated_pot/decorated_pot_side");
        private static final Map<String, ResourceLocation> PATTERNS = new HashMap<String, ResourceLocation>();

        final ModelRenderer neck;
        final ModelRenderer top;
        final ModelRenderer bottom;
        final ModelRenderer[] sides = new ModelRenderer[4];

        PotModel() {
            ModelBase base = new ModelBase() {
            };
            base.textureWidth = 32;
            base.textureHeight = 32;
            this.neck = new ModelRenderer(base, 0, 0);
            this.neck.addBox(4.0F, 17.0F, 4.0F, 8, 3, 8, -0.1F);
            this.neck.setTextureOffset(0, 5);
            this.neck.addBox(5.0F, 20.0F, 5.0F, 6, 1, 6, 0.2F);
            this.neck.setRotationPoint(0.0F, 37.0F, 16.0F);
            this.neck.rotateAngleX = PI;
            this.top = new ModelRenderer(base, -14, 13);
            this.top.addBox(0.0F, 0.0F, 0.0F, 14, 0, 14);
            this.top.setRotationPoint(1.0F, 16.0F, 1.0F);
            this.bottom = new ModelRenderer(base, -14, 13);
            this.bottom.addBox(0.0F, 0.0F, 0.0F, 14, 0, 14);
            this.bottom.setRotationPoint(1.0F, 0.0F, 1.0F);
            ModelBase sideBase = new ModelBase() {
            };
            sideBase.textureWidth = 16;
            sideBase.textureHeight = 16;
            this.sides[0] = side(sideBase, 15.0F, 16.0F, 1.0F, 0.0F, 0.0F, PI);
            this.sides[1] = side(sideBase, 1.0F, 16.0F, 1.0F, 0.0F, -PI / 2.0F, PI);
            this.sides[2] = side(sideBase, 15.0F, 16.0F, 15.0F, 0.0F, PI / 2.0F, PI);
            this.sides[3] = side(sideBase, 1.0F, 16.0F, 15.0F, PI, 0.0F, 0.0F);
        }

        private static ModelRenderer side(ModelBase base, float x, float y, float z, float rx, float ry, float rz) {
            ModelRenderer r = new ModelRenderer(base, 1, 0);
            r.cubeList.add(new NorthFace(r, 1, 0, 14, 16));
            r.setRotationPoint(x, y, z);
            r.rotateAngleX = rx;
            r.rotateAngleY = ry;
            r.rotateAngleZ = rz;
            return r;
        }

        void render(String[] sherds) {
            float scale = 1.0F / 16.0F;
            Minecraft mc = Minecraft.getMinecraft();
            mc.getTextureManager().bindTexture(BASE);
            this.neck.render(scale);
            this.top.render(scale);
            this.bottom.render(scale);
            for (int i = 0; i < 4; i++) {
                mc.getTextureManager().bindTexture(pattern(sherds[i]));
                this.sides[i].render(scale);
            }
        }

        /** A sherd's pattern by its name ({@code minecraft:archer_pottery_sherd} is the archer pattern), whoever's sherd it is. */
        static ResourceLocation pattern(String sherd) {
            ResourceLocation cached = PATTERNS.get(sherd);
            if (cached != null) {
                return cached;
            }
            ResourceLocation out = SIDE;
            String path = new ResourceLocation(sherd).getPath();
            if (path.endsWith("_pottery_sherd")) {
                ResourceLocation candidate = tex("entity/decorated_pot/" + path.substring(0, path.length() - "_sherd".length()) + "_pattern");
                try {
                    Minecraft.getMinecraft().getResourceManager().getResource(candidate).close();
                    out = candidate;
                } catch (Exception missing) {
                    out = SIDE; // no such picture: a sherd without a pattern
                }
            }
            PATTERNS.put(sherd, out);
            return out;
        }

        private static final class NorthFace extends ModelBox {
            private final TexturedQuad quad;

            NorthFace(ModelRenderer renderer, int texU, int texV, int dx, int dy) {
                super(renderer, texU, texV, 0.0F, 0.0F, 0.0F, dx, dy, 0, 0.0F);
                PositionTextureVertex v0 = new PositionTextureVertex(0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                PositionTextureVertex v1 = new PositionTextureVertex(dx, 0.0F, 0.0F, 0.0F, 8.0F);
                PositionTextureVertex v2 = new PositionTextureVertex(dx, dy, 0.0F, 8.0F, 8.0F);
                PositionTextureVertex v3 = new PositionTextureVertex(0.0F, dy, 0.0F, 8.0F, 0.0F);
                this.quad = new TexturedQuad(new PositionTextureVertex[] {v1, v0, v3, v2}, texU, texV, texU + dx, texV + dy,
                        renderer.textureWidth, renderer.textureHeight);
            }

            @Override
            public void render(BufferBuilder buffer, float scale) {
                this.quad.draw(buffer, scale);
            }
        }
    }

    static final PotModel POT = new PotModel();

    public static final class Pot extends TileEntitySpecialRenderer<SuppliedArchaeology.PotTile> {
        @Override
        public void render(SuppliedArchaeology.PotTile pot, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.translate(0.5F, 0.0F, 0.5F);
            GlStateManager.rotate(180.0F - pot.facing().getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(-0.5F, 0.0F, -0.5F);
            if (pot.wobble >= 0 && pot.getWorld() != null) {
                int duration = pot.wobble == 0 ? 10 : 7;
                float progress = (pot.getWorld().getTotalWorldTime() - pot.wobbleStart + partialTicks) / duration;
                if (progress >= 0.0F && progress <= 1.0F) {
                    GlStateManager.translate(0.5F, 0.0F, 0.5F);
                    if (pot.wobble == 0) {
                        float t = progress * ((float) Math.PI * 2F);
                        float tiltX = -1.5F * (MathHelper.cos(t) + 0.5F) * MathHelper.sin(t / 2.0F);
                        GlStateManager.rotate((float) Math.toDegrees(tiltX * 0.015625F), 1.0F, 0.0F, 0.0F);
                        GlStateManager.rotate((float) Math.toDegrees(MathHelper.sin(t) * 0.015625F), 0.0F, 0.0F, 1.0F);
                    } else {
                        float turn = MathHelper.sin(-progress * 3.0F * (float) Math.PI) * 0.125F;
                        GlStateManager.rotate((float) Math.toDegrees(turn * (1.0F - progress)), 0.0F, 1.0F, 0.0F);
                    }
                    GlStateManager.translate(-0.5F, 0.0F, -0.5F);
                }
            }
            POT.render(pot.sherds);
            GlStateManager.popMatrix();
        }
    }

    // ---- items drawn by these models

    public static final class Items extends TileEntityItemStackRenderer {
        @Override
        public void renderByItem(ItemStack stack) {
            renderByItem(stack, 1.0F);
        }

        @Override
        public void renderByItem(ItemStack stack, float partialTicks) {
            Block block = stack.getItem() instanceof ItemBlock ? ((ItemBlock) stack.getItem()).getBlock() : null;
            if (block instanceof SuppliedArchaeology.Pot) {
                GlStateManager.pushMatrix();
                POT.render(SuppliedArchaeology.sherds(stack));
                GlStateManager.popMatrix();
            } else if (block instanceof SuppliedContainers.CopperChest) {
                Minecraft.getMinecraft().getTextureManager().bindTexture(chestTexture(((SuppliedContainers.CopperChest) block).stage, Half.SINGLE));
                drawChest(CHESTS.get(Half.SINGLE), EnumFacing.SOUTH, 0.0F, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    // ---- the bell (Village & Pillage's)

    static final class BellModel extends ModelBase {
        private final ModelRenderer body;

        BellModel() {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.body = new ModelRenderer(this, 0, 0);
            this.body.addBox(-3.0F, -6.0F, -3.0F, 6, 7, 6);
            this.body.setRotationPoint(8.0F, 12.0F, 8.0F);
            ModelRenderer lip = new ModelRenderer(this, 0, 13);
            lip.addBox(4.0F, 4.0F, 4.0F, 8, 2, 8);
            lip.setRotationPoint(-8.0F, -12.0F, -8.0F);
            this.body.addChild(lip);
        }

        void render(float rotateX, float rotateZ) {
            this.body.rotateAngleX = rotateX;
            this.body.rotateAngleZ = rotateZ;
            this.body.render(0.0625F);
        }
    }

    public static final class Bell extends TileEntitySpecialRenderer<SuppliedBell.Tile> {
        private static final ResourceLocation TEXTURE = tex("entity/bell/bell_body");
        private final BellModel model = new BellModel();

        @Override
        public void render(SuppliedBell.Tile bell, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
            float swing = bell.ringing ? bell.ringTicks + partialTicks : 0.0F;
            float amount = swing > 0.0F ? MathHelper.sin(swing / (float) Math.PI) / (4.0F + swing / 3.0F) : 0.0F;
            float rx = 0.0F;
            float rz = 0.0F;
            switch (bell.struckFrom) {
                case NORTH:
                    rx = -amount;
                    break;
                case SOUTH:
                    rx = amount;
                    break;
                case EAST:
                    rz = -amount;
                    break;
                case WEST:
                    rz = amount;
                    break;
                default:
                    break;
            }
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            bindTexture(TEXTURE);
            this.model.render(rx, rz);
            GlStateManager.popMatrix();
        }
    }

    // ---- the lectern's book (Village & Pillage's)

    public static final class LecternBook extends TileEntitySpecialRenderer<SuppliedLectern.Tile> {
        private static final ResourceLocation TEXTURE = tex("entity/enchanting_table_book");
        private final ModelBook model = new ModelBook();

        @Override
        public void render(SuppliedLectern.Tile lectern, double x, double y, double z, float partialTicks, int destroyStage,
                           float alpha) {
            if (!lectern.hasWorld()) {
                return;
            }
            IBlockState state = lectern.getWorld().getBlockState(lectern.getPos());
            if (!(state.getBlock() instanceof SuppliedLectern) || !state.getValue(SuppliedLectern.HAS_BOOK)) {
                return;
            }
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x + 0.5F, (float) y + 1.0625F, (float) z + 0.5F);
            float angle = state.getValue(SuppliedLectern.FACING).rotateY().getHorizontalAngle();
            GlStateManager.rotate(-angle, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(67.5F, 0.0F, 0.0F, 1.0F);
            GlStateManager.translate(0.0F, -0.125F, 0.0F);
            bindTexture(TEXTURE);
            GlStateManager.enableCull();
            this.model.render(null, 0.0F, 0.1F, 0.9F, 1.2F, 0.0F, 0.0625F);
            GlStateManager.popMatrix();
        }
    }

    // ---- shelf items (Tricky Trials' places, simplified: centered, blocks turned to the front)

    public static final class Shelf extends TileEntitySpecialRenderer<SuppliedShelf.Tile> {
        @Override
        public void render(SuppliedShelf.Tile shelf, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
            if (!shelf.hasWorld()) {
                return;
            }
            IBlockState state = shelf.getWorld().getBlockState(shelf.getPos());
            if (!(state.getBlock() instanceof SuppliedShelf)) {
                return;
            }
            boolean any = false;
            for (ItemStack s : shelf.items) {
                any |= !s.isEmpty();
            }
            if (!any) {
                return;
            }
            EnumFacing facing = state.getValue(SuppliedShelf.FACING);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5D, y + 0.5D, z + 0.5D);
            GlStateManager.rotate(-facing.getHorizontalAngle() + 180.0F, 0.0F, 1.0F, 0.0F);
            RenderHelper.enableStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            for (int i = 0; i < shelf.items.size(); i++) {
                ItemStack stack = shelf.items.get(i);
                if (stack.isEmpty()) {
                    continue;
                }
                GlStateManager.pushMatrix();
                GlStateManager.translate((1 - i) * 0.3125F, shelf.alignToBottom ? -0.25F : 0.0F, 0.25F);
                GlStateManager.scale(0.25F, 0.25F, 0.25F);
                if (stack.getItem() instanceof ItemBlock) {
                    GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
                }
                Minecraft.getMinecraft().getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.NONE);
                GlStateManager.popMatrix();
            }
            GlStateManager.disableRescaleNormal();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
        }
    }
}
