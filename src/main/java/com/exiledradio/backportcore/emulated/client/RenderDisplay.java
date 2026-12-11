package com.exiledradio.backportcore.emulated.client;

import com.exiledradio.backportcore.emulated.EntityDisplay;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * Draws the display entities as today's game does: at the entity, turned by its billboard (fixed: the entity's yaw
 * and pitch; vertical, horizontal, center: toward the camera on those axes), then by its transformation matrix, lit
 * by its brightness override or the light where it stands. A block display draws its block with its corner at the
 * origin, an item display its item centered and turned to face north in the chosen model transform, a text display
 * its lines 0.025 blocks per pixel above the origin on its background.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public class RenderDisplay extends Render<EntityDisplay> {

    private static final FloatBuffer MATRIX = GLAllocation.createDirectFloatBuffer(16);

    public RenderDisplay(RenderManager manager) {
        super(manager);
    }

    @Override
    public void doRender(EntityDisplay entity, double x, double y, double z, float yaw, float partialTicks) {
        NBTTagCompound d = entity.drawn;
        if (d == null) {
            return;
        }
        this.shadowSize = d.getFloat("shadow");
        this.shadowOpaque = d.getFloat("shadowStrength");
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        billboard(entity, d.getString("billboard"), partialTicks);
        float[] m = entity.currentMatrix(partialTicks);
        MATRIX.clear();
        MATRIX.put(m);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);
        int light = entity.getBrightnessForRender();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        if (entity instanceof EntityDisplay.BlockDisplay) {
            block(d);
        } else if (entity instanceof EntityDisplay.ItemDisplay) {
            item(d);
        } else if (entity instanceof EntityDisplay.TextDisplay) {
            text(d);
        }
        GlStateManager.popMatrix();
        super.doRender(entity, x, y, z, yaw, partialTicks);
    }

    /** Today's {@code DisplayRenderer.calculateOrientation}: rotationYXZ(-yaw, pitch, 0) of the entity or the camera. */
    private void billboard(EntityDisplay entity, String mode, float partialTicks) {
        float entityYaw = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * partialTicks;
        float entityPitch = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partialTicks;
        // Facing the camera: its yaw turned round, its pitch the other way.
        float cameraYaw = this.renderManager.playerViewY - 180.0F;
        float cameraPitch = -this.renderManager.playerViewX;
        float y;
        float p;
        switch (mode) {
            case "vertical":
                y = cameraYaw;
                p = entityPitch;
                break;
            case "horizontal":
                y = entityYaw;
                p = cameraPitch;
                break;
            case "center":
                y = cameraYaw;
                p = cameraPitch;
                break;
            default:
                y = entityYaw;
                p = entityPitch;
                break;
        }
        GlStateManager.rotate(-y, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(p, 1.0F, 0.0F, 0.0F);
    }

    private void block(NBTTagCompound d) {
        IBlockState state = Block.getStateById(d.getInteger("state"));
        if (state.getBlock() == Blocks.AIR) {
            return;
        }
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableRescaleNormal();
        RenderHelper.disableStandardItemLighting();
        // The model's own 0-1 box: its corner at the origin, as today's block display draws it.
        Minecraft.getMinecraft().getBlockRendererDispatcher().renderBlockBrightness(state, 1.0F);
        GlStateManager.disableRescaleNormal();
    }

    private void item(NBTTagCompound d) {
        ItemStack stack = new ItemStack(d.getCompoundTag("item"));
        if (stack.isEmpty()) {
            return;
        }
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        // Today's item display turns the item to face north.
        GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.enableRescaleNormal();
        RenderHelper.enableStandardItemLighting();
        Minecraft.getMinecraft().getRenderItem().renderItem(stack, transform(d.getString("mode")));
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
    }

    static ItemCameraTransforms.TransformType transform(String mode) {
        switch (mode) {
            case "thirdperson_lefthand":
                return ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND;
            case "thirdperson_righthand":
                return ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND;
            case "firstperson_lefthand":
                return ItemCameraTransforms.TransformType.FIRST_PERSON_LEFT_HAND;
            case "firstperson_righthand":
                return ItemCameraTransforms.TransformType.FIRST_PERSON_RIGHT_HAND;
            case "head":
                return ItemCameraTransforms.TransformType.HEAD;
            case "gui":
                return ItemCameraTransforms.TransformType.GUI;
            case "ground":
                return ItemCameraTransforms.TransformType.GROUND;
            case "fixed":
                return ItemCameraTransforms.TransformType.FIXED;
            default:
                return ItemCameraTransforms.TransformType.NONE;
        }
    }

    private void text(NBTTagCompound d) {
        FontRenderer font = getFontRendererFromRenderManager();
        ITextComponent component;
        try {
            component = ITextComponent.Serializer.jsonToComponent(d.getString("text"));
        } catch (RuntimeException e) {
            component = null;
        }
        String formatted = component == null ? "" : component.getFormattedText();
        List<String> lines = font.listFormattedStringToWidth(formatted, Math.max(1, d.getInteger("width")));
        int lineHeight = font.FONT_HEIGHT;
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.getStringWidth(line));
        }
        int height = lineHeight * lines.size();
        GlStateManager.scale(0.025F, -0.025F, 0.025F);
        GlStateManager.translate(1.0F - width / 2.0F, -height, 0.0F);
        boolean seeThrough = d.getBoolean("seeThrough");
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        if (seeThrough) {
            GlStateManager.disableDepth();
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        int background = d.getBoolean("defaultBackground") ? 0x40000000 : d.getInteger("background");
        if ((background >>> 24) != 0) {
            quad(-1, -1, width + 1, height, background);
        }
        int opacity = d.getInteger("opacity");
        // FontRenderer reads an alpha under 4 as opaque.
        int color = (Math.max(4, opacity) << 24) | 0xFFFFFF;
        String alignment = d.getString("alignment");
        int y = 0;
        // Drawn a little in front of the background so the two never fight.
        GlStateManager.translate(0.0F, 0.0F, -0.01F);
        for (String line : lines) {
            int w = font.getStringWidth(line);
            int x = "left".equals(alignment) ? 0 : "right".equals(alignment) ? width - w : (width - w) / 2;
            font.drawString(line, x, y, color, d.getBoolean("shadow"));
            y += lineHeight;
        }
        if (seeThrough) {
            GlStateManager.enableDepth();
        }
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
    }

    private static void quad(float x0, float y0, float x1, float y1, int argb) {
        GlStateManager.disableTexture2D();
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        float a = (argb >>> 24) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float bl = (argb & 255) / 255.0F;
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        b.pos(x0, y0, 0.0D).color(r, g, bl, a).endVertex();
        b.pos(x0, y1, 0.0D).color(r, g, bl, a).endVertex();
        b.pos(x1, y1, 0.0D).color(r, g, bl, a).endVertex();
        b.pos(x1, y0, 0.0D).color(r, g, bl, a).endVertex();
        t.draw();
        GlStateManager.enableTexture2D();
    }

    @Override
    @Nullable
    protected ResourceLocation getEntityTexture(EntityDisplay entity) {
        return TextureMap.LOCATION_BLOCKS_TEXTURE;
    }
}
