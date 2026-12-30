package com.exiledradio.backportcore.horse.client;

import com.exiledradio.backportcore.util.BackportCheck;
import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderVillager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.annotation.Nullable;

/** P275: the renderers JourneyMap 6 cuts its mob faces out of. Public for the patch only. */
@SideOnly(Side.CLIENT)
public final class MapFaces {

    /** Village &amp; Pillage's villager without clothes, which its layer draws over a blanked vanilla skin. */
    private static final ResourceLocation VILLAGER = new ResourceLocation(ModIds.VILLAGE_AND_PILLAGE, "textures/entity/villager/villager.png");
    /** Tricky Trials' mooshroom, whose model binds its own texture when drawn. */
    private static final ResourceLocation MOOSHROOM = new ResourceLocation(ModIds.TRICKY_TRIALS, "textures/entity/cow/red_mooshroom.png");
    private static Method texture;

    private MapFaces() {
    }

    /** @return the mob's renderer, vanilla's where a family stand-in is around it */
    public static Render<?> renderer(RenderManager manager, Entity entity) {
        return HorseLook.unwrap(manager.getEntityRenderObject(entity));
    }

    /** @return the renderer whose model and texture have the mob's face; its own when that has it */
    public static Render<?> face(RenderManager manager, Entity entity) {
        Render<?> own = renderer(manager, entity);
        if (!(own instanceof RenderLivingBase)) {
            return own;
        }
        try {
            Render<?> horse = HorseLook.face(entity, own);
            if (horse != null) {
                return horse;
            }
            if (own instanceof RenderVillager) {
                ResourceLocation skin = texture(own, entity);
                if (skin != null && skin.getNamespace().equals(VILLAGER.getNamespace()) && !skin.equals(VILLAGER)) {
                    return new Face(manager, ((RenderLivingBase<?>) own).getMainModel(), VILLAGER);
                }
            }
            ModelBase drawn = ((RenderLivingBase<?>) own).getMainModel();
            if (drawn != null && drawn.getClass().getSimpleName().equals("MooshroomLook")) {
                return new Face(manager, drawn, MOOSHROOM);
            }
            if (entity instanceof EntityWolf && own.getClass().getSimpleName().equals("RenderWolfVariant")) {
                // Its model is the one of the wolf drawn last, a pup's or a grown one's.
                ModelBase model = (ModelBase) own.getClass().getMethod("modelFor", EntityWolf.class).invoke(own, entity);
                return new Face(manager, model.getClass().getSimpleName().equals("ModelBabyWolf") ? head(model) : model, texture(own, entity));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCheck.failedOnce("map-faces", "map mods: no face for " + entity.getClass().getName(), e);
        }
        return own;
    }

    /** Trails &amp; Tales' pup: its head alone, looking ahead. */
    private static ModelBase head(ModelBase model) throws ReflectiveOperationException {
        Field field = model.getClass().getDeclaredField("head");
        field.setAccessible(true);
        ModelRenderer head = (ModelRenderer) field.get(model);
        ModelBase only = new ModelBase() {
        };
        only.textureWidth = model.textureWidth;
        only.textureHeight = model.textureHeight;
        ModelRenderer part = new ModelRenderer(only);
        part.cubeList = head.cubeList;
        part.childModels = head.childModels;
        return only;
    }

    @Nullable
    private static ResourceLocation texture(Render<?> render, Entity entity) throws ReflectiveOperationException {
        if (texture == null) {
            texture = ReflectionHelper.findMethod(Render.class, "getEntityTexture", "func_110775_a", Entity.class);
        }
        return (ResourceLocation) texture.invoke(render, entity);
    }

    /** A model and a texture for JourneyMap to cut; never draws. */
    private static final class Face extends RenderLivingBase<EntityLivingBase> {
        private final ResourceLocation skin;

        Face(RenderManager manager, ModelBase model, @Nullable ResourceLocation skin) {
            super(manager, model, 0.0F);
            this.skin = skin;
        }

        @Override
        protected ResourceLocation getEntityTexture(EntityLivingBase entity) {
            return this.skin;
        }
    }
}
