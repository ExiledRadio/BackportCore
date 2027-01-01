package com.exiledradio.backportcore.client.modernpacks;

import java.lang.reflect.Method;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Stands in for vanilla's renderer of a mob a later version remodeled ({@link ModernModels}): a mob whose texture a
 * modern pack serves as the later file is drawn with the later model (1.12's {@link RenderLiving} pipeline, no extra
 * scale, as later renderers draw it); every other goes to vanilla's renderer untouched.
 *
 * <p>It is a {@link RenderLivingBase} as the one it stands for, with that one's model and layers: other mods look for
 * that (Techguns' gibs had no texture of their own without it).
 */
@SideOnly(Side.CLIENT)
final class LaterModelRender<T extends EntityLiving> extends RenderLivingBase<T> {

    private static Method getEntityTexture;
    private static Method preRenderCallback;
    private static boolean textureFailed;

    private final Render<T> vanilla;
    private final RenderLiving<T> later;

    LaterModelRender(RenderManager manager, Render<T> vanilla, ModelBase model, float shadow) {
        super(manager, vanilla instanceof RenderLivingBase ? ((RenderLivingBase<T>) vanilla).getMainModel() : model, 0.0F);
        this.vanilla = vanilla;
        shareLayers();
        this.later = new RenderLiving<T>(manager, model, shadow) {
            @Override
            protected ResourceLocation getEntityTexture(T entity) {
                return LaterModelRender.this.getEntityTexture(entity);
            }

            @Override
            protected void preRenderCallback(T entity, float partialTicks) {
                if (entity.isChild()) {
                    // No later baby model here (Game Drops draws those): the adult's, at half size.
                    GlStateManager.scale(0.5F, 0.5F, 0.5F);
                    GlStateManager.translate(0.0F, 1.5F, 0.0F);
                }
            }
        };
    }

    private boolean useLater(T entity) {
        ResourceLocation tex = getEntityTexture(entity);
        if (tex == null || !"minecraft".equals(tex.getNamespace())) {
            return false;
        }
        String path = tex.getPath();
        return path.startsWith("textures/") && path.endsWith(".png")
                && ModernModels.servedLater(path.substring("textures/".length(), path.length() - ".png".length()));
    }

    private Render<T> pick(T entity) {
        return useLater(entity) ? later : vanilla;
    }

    @Override
    public void doRender(T entity, double x, double y, double z, float entityYaw, float partialTicks) {
        this.mainModel = getMainModel();
        pick(entity).doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void doRenderShadowAndFire(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        pick((T) entity).doRenderShadowAndFire(entity, x, y, z, yaw, partialTicks);
    }

    @Override
    public boolean shouldRender(T entity, ICamera camera, double camX, double camY, double camZ) {
        return vanilla.shouldRender(entity, camera, camX, camY, camZ);
    }

    @Override
    public void setRenderOutlines(boolean renderOutlines) {
        super.setRenderOutlines(renderOutlines);
        vanilla.setRenderOutlines(renderOutlines);
        later.setRenderOutlines(renderOutlines);
    }

    /** The model another mod finds here: what the wrapped renderer draws now. */
    @Override
    public ModelBase getMainModel() {
        return this.vanilla instanceof RenderLivingBase ? ((RenderLivingBase<T>) this.vanilla).getMainModel() : this.mainModel;
    }

    @Override
    protected void preRenderCallback(T entity, float partialTicks) {
        Render<T> render = pick(entity);
        if (!(render instanceof RenderLivingBase)) {
            return;
        }
        try {
            if (preRenderCallback == null) {
                preRenderCallback = ReflectionHelper.findMethod(RenderLivingBase.class, "preRenderCallback", "func_77041_b",
                        EntityLivingBase.class, float.class);
            }
            preRenderCallback.invoke(render, entity, partialTicks);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The wrapped renderer's own list, so a layer another mod adds here is drawn. */
    private void shareLayers() {
        if (this.vanilla instanceof RenderLivingBase) {
            this.layerRenderers = ReflectionHelper.getPrivateValue(RenderLivingBase.class, (RenderLivingBase<T>) this.vanilla,
                    "layerRenderers", "field_177097_h");
        }
    }

    @Override
    public boolean isMultipass() {
        return vanilla.isMultipass();
    }

    @Override
    public void renderMultipass(T entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (!useLater(entity)) {
            vanilla.renderMultipass(entity, x, y, z, entityYaw, partialTicks);
        }
    }

    /** @return vanilla's texture for the mob: the later model draws the same location, which the view serves later */
    @Override
    @Nullable
    protected ResourceLocation getEntityTexture(T entity) {
        try {
            if (getEntityTexture == null) {
                getEntityTexture = ReflectionHelper.findMethod(Render.class, "getEntityTexture", "func_110775_a", Entity.class);
            }
            return (ResourceLocation) getEntityTexture.invoke(vanilla, entity);
        } catch (Exception e) {
            if (!textureFailed) {
                textureFailed = true;
                BackportCore.LOGGER.warn("Modern resource packs: could not ask {} for its texture; it keeps 1.12.2's model.",
                        vanilla.getClass().getName(), e);
            }
            return null;
        }
    }
}
