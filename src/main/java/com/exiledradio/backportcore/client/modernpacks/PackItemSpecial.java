package com.exiledradio.backportcore.client.modernpacks;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernItems;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBook;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.model.ModelHumanoidHead;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelShulker;
import net.minecraft.client.model.ModelSign;
import net.minecraft.client.model.ModelSkeletonHead;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.tileentity.TileEntityEndPortalRenderer;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityEndPortal;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A {@code minecraft:special} model of an item definition: what 1.12.2 draws with its block entity renderers. Every one
 * is drawn in the block's space, as 1.12.2's (and today's up to 1.21.11) item renderers do it. 26.1 took each one's
 * turn and scale out of the code and into the definition: {@link #inBlock} takes them off again for such a pack.
 */
@SideOnly(Side.CLIENT)
abstract class PackItemSpecial {

    /** The first pack format whose definitions carry the special models' own transformations (26.1). */
    private static final int TRANSFORMED = 84;

    private final String type;
    private final int format;

    PackItemSpecial(String type, int format) {
        this.type = type;
        this.format = format;
    }

    /** Draws it, the block's corner at the origin. */
    abstract void draw(ItemStack stack);

    /** @return the definition's placing, in the block space this draws in */
    @Nullable
    Matrix4f inBlock(@Nullable Matrix4f local) {
        Matrix4f usual = format < TRANSFORMED ? null : usual(type);
        if (usual == null) {
            return local;
        }
        Matrix4f m = new Matrix4f(usual);
        m.invert();
        if (local != null) {
            m.mul(local, m);
        }
        return m;
    }

    /** @return the transformation vanilla's definitions give this kind since 26.1, or null when they give none */
    @Nullable
    private static Matrix4f usual(String type) {
        switch (type) {
            case "shield":
            case "trident":
                return PackGeometry.scale(1, -1, -1);
            case "banner": {
                Matrix4f m = PackGeometry.move(0.5F, 0, 0.5F);
                m.mul(PackGeometry.scale(0.6666667F, -0.6666667F, -0.6666667F));
                return m;
            }
            case "head":
            case "player_head": {
                Matrix4f m = PackGeometry.move(0.5F, 0, 0.5F);
                m.mul(PackGeometry.turn(0, 180));
                return m;
            }
            case "conduit":
                return PackGeometry.move(0.5F, 0.5F, 0.5F);
            default:
                return null;
        }
    }

    static PackItemSpecial read(JsonObject o, int format) {
        String type = PackItemNode.strip(o.get("type").getAsString());
        switch (type) {
            case "shield":
                return new Item(type, format, "minecraft:shield");
            case "trident":
                return new Item(type, format, "minecraft:trident");
            case "conduit":
                return new Item(type, format, "minecraft:conduit");
            case "decorated_pot":
                return new Item(type, format, "minecraft:decorated_pot");
            case "player_head":
                return new Item(type, format, "minecraft:player_head");
            case "banner":
                return new Item(type, format, "minecraft:" + o.get("color").getAsString() + "_banner");
            case "copper_golem_statue": {
                String t = o.get("texture").getAsString();
                String age = t.contains("exposed") ? "exposed_" : t.contains("weathered") ? "weathered_" : t.contains("oxidized") ? "oxidized_" : "";
                return new Item(type, format, "minecraft:" + age + "copper_golem_statue");
            }
            case "bed":
                return new Item(type, format, "minecraft:" + PackItemNode.strip(o.get("texture").getAsString()) + "_bed");
            case "head":
                return new Head(format, o.get("kind").getAsString(), o.has("texture") ? o.get("texture").getAsString() : null,
                        o.has("animation") ? o.get("animation").getAsFloat() : 0);
            case "chest":
                return new Chest(format, o.get("texture").getAsString(), o.has("openness") ? o.get("openness").getAsFloat() : 0,
                        o.has("chest_type") ? o.get("chest_type").getAsString() : "single");
            case "shulker_box":
                return new Shulker(format, o.get("texture").getAsString(), o.has("openness") ? o.get("openness").getAsFloat() : 0);
            case "bell":
                return new Bell(format);
            case "book":
                return new Book(format, number(o, "open_angle"), number(o, "page1"), number(o, "page2"));
            case "end_cube":
                return new EndCube(format);
            case "standing_sign":
            case "hanging_sign":
                return new Sign(type, format, o.has("texture") ? o.get("texture").getAsString() : "minecraft:" + o.get("wood_type").getAsString());
            default:
                throw new JsonParseException("unknown special model " + type);
        }
    }

    private static float number(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsFloat() : 0;
    }

    // ---- textures

    private static final Map<String, ResourceLocation> RAW = new HashMap<>();

    /** Forgets the packs' pictures: they are read again after a reload. */
    static void clear() {
        for (ResourceLocation l : RAW.values()) {
            if (l != null) {
                Minecraft.getMinecraft().getTextureManager().deleteTexture(l);
            }
        }
        RAW.clear();
    }

    /** @return the top pack's own picture {@code textures/<path>.png} as it is (a view would lay it out as 1.12.2's), or null */
    @Nullable
    static ResourceLocation raw(String ns, String path) {
        String key = ns + ":" + path;
        if (!RAW.containsKey(key)) {
            ResourceLocation found = null;
            for (ModernPack p : ModernPacks.topDown()) {
                String f = p.find(ns, "textures/" + path + ".png");
                if (f != null) {
                    try {
                        found = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("packitem", new DynamicTexture(p.image(f)));
                    } catch (IOException | RuntimeException e) {
                        BackportCore.LOGGER.warn("Modern item models: {} does not read ({})", f, e.toString());
                    }
                    break;
                }
            }
            RAW.put(key, found);
        }
        return RAW.get(key);
    }

    private static void bind(@Nullable ResourceLocation raw, String game) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(raw != null ? raw : new ResourceLocation(game));
    }

    private static String[] split(String id, String folder) {
        int c = id.indexOf(':');
        return new String[] {c < 0 ? "minecraft" : id.substring(0, c), folder + id.substring(c + 1)};
    }

    // ---- the kinds

    /** One that a 1.12.2 or backport item draws of itself. */
    private static final class Item extends PackItemSpecial {
        private final String id;
        @Nullable
        private ItemStack item;

        Item(String type, int format, String id) {
            super(type, format);
            this.id = id;
        }

        @Override
        void draw(ItemStack stack) {
            if (item == null) {
                item = ModernItems.stack(id);
            }
            if (!item.isEmpty()) {
                drawItem(item, stack);
            }
        }
    }

    /** The special drawing of item {@code of}, with what {@code stack} carries (patterns, a profile, sherds). */
    static void drawItem(ItemStack of, ItemStack stack) {
        ItemStack s = of;
        if (stack.getItem() == of.getItem() && stack.getMetadata() == of.getMetadata()) {
            s = stack;
        } else if (stack.hasTagCompound()) {
            s = of.copy();
            NBTTagCompound tag = stack.getTagCompound().copy();
            tag.removeTag("BCComponents");
            s.setTagCompound(tag);
        }
        s.getItem().getTileEntityItemStackRenderer().renderByItem(s);
    }

    private static final class Head extends PackItemSpecial {
        private final String kind;
        @Nullable
        private final String texture;
        private final float animation;
        @Nullable
        private ItemStack item;

        Head(int format, String kind, @Nullable String texture, float animation) {
            super("head", format);
            this.kind = kind;
            this.texture = texture;
            this.animation = animation;
        }

        @Override
        void draw(ItemStack stack) {
            String[] t = texture == null ? null : split(texture, "entity/");
            if (t == null || kind.equals("dragon") || kind.equals("piglin")) {
                if (item == null) {
                    item = ModernItems.stack("minecraft:" + kind + (kind.contains("skeleton") ? "_skull" : "_head"));
                }
                if (!item.isEmpty()) {
                    GlStateManager.disableCull();
                    if (item.getItem() == Items.SKULL && animation != 0
                            && TileEntitySkullRenderer.instance != null) {
                        TileEntitySkullRenderer.instance.renderSkull(0, 0, 0, EnumFacing.UP, 180,
                                item.getMetadata(), null, -1, animation);
                    } else {
                        drawItem(item, stack);
                    }
                    GlStateManager.enableCull();
                }
                return;
            }
            bind(raw(t[0], t[1]), t[0] + ":textures/" + t[1] + ".png");
            ModelSkeletonHead m = kind.equals("zombie") || kind.equals("player") ? new ModelHumanoidHead() : new ModelSkeletonHead(0, 0, 64, 32);
            GlStateManager.pushMatrix();
            GlStateManager.disableCull();
            GlStateManager.translate(0.5F, 0, 0.5F);
            GlStateManager.enableRescaleNormal();
            GlStateManager.scale(-1, -1, 1);
            GlStateManager.enableAlpha();
            m.render(null, animation, 0, 0, 180, 0, 0.0625F);
            GlStateManager.enableCull();
            GlStateManager.popMatrix();
        }
    }

    /**
     * A chest, with any pack's texture: 1.15's layout on 1.15's model. Vanilla's own names with no pack's picture are
     * 1.12.2's model and file.
     */
    private static final class Chest extends PackItemSpecial {
        private final String[] texture;
        private final float openness;
        private final String half;
        private final ModelBase base = new ModelBase() {
        };
        private final ModelRenderer bottom;
        private final ModelRenderer lid;
        private final ModelRenderer lock;

        Chest(int format, String texture, float openness, String half) {
            super("chest", format);
            this.texture = split(texture, "entity/chest/");
            this.openness = openness;
            this.half = half;
            int w = half.equals("single") ? 14 : 15;
            int x = half.equals("right") ? 1 : half.equals("left") ? 0 : 1;
            bottom = part(0, 19);
            bottom.addBox(x, 0, 1, w, 10, 14);
            lid = part(0, 0);
            lid.addBox(x, 0, 0, w, 5, 14);
            lid.setRotationPoint(0, 9, 1);
            lock = part(0, 0);
            if (half.equals("single")) {
                lock.addBox(7, -2, 14, 2, 4, 1);
            } else {
                lock.addBox(half.equals("right") ? 15 : 0, -2, 14, 1, 4, 1);
            }
            lock.setRotationPoint(0, 9, 1);
        }

        private ModelRenderer part(int u, int v) {
            ModelRenderer r = new ModelRenderer(base, u, v);
            r.setTextureSize(64, 64);
            return r;
        }

        @Override
        void draw(ItemStack stack) {
            ResourceLocation raw = raw(texture[0], texture[1]);
            if (raw == null && texture[0].equals("minecraft") && half.equals("single")) {
                bind(null, "minecraft:textures/" + texture[1] + ".png");
                ModelChest m = new ModelChest();
                GlStateManager.pushMatrix();
                GlStateManager.enableRescaleNormal();
                GlStateManager.translate(0, 1, 1);
                GlStateManager.scale(1, -1, -1);
                m.chestLid.rotateAngleX = -(openness * ((float) Math.PI / 2F));
                m.renderAll();
                GlStateManager.popMatrix();
                return;
            }
            bind(raw, texture[0] + ":textures/" + texture[1] + ".png");
            // 1.15's item shows its front to the south, as 1.12.2's does after its renderer's turn.
            lid.rotateAngleX = -(openness * ((float) Math.PI / 2F));
            lock.rotateAngleX = lid.rotateAngleX;
            bottom.render(0.0625F);
            lid.render(0.0625F);
            lock.render(0.0625F);
        }
    }

    private static final class Shulker extends PackItemSpecial {
        private final String[] texture;
        private final float openness;
        private final ModelShulker model = new ModelShulker();

        Shulker(int format, String texture, float openness) {
            super("shulker_box", format);
            this.texture = split(texture, "entity/shulker/");
            this.openness = openness;
        }

        @Override
        void draw(ItemStack stack) {
            ResourceLocation raw = raw(texture[0], texture[1]);
            String name = texture[1];
            if (raw == null && texture[0].equals("minecraft")) {
                // 1.12.2's: shulker_<color>, silver for light gray, purple for the plain one.
                name = name.endsWith("/shulker") ? "entity/shulker/shulker_purple" : name.replace("light_gray", "silver");
            }
            bind(raw, texture[0] + ":textures/" + name + ".png");
            GlStateManager.pushMatrix();
            GlStateManager.enableRescaleNormal();
            GlStateManager.disableCull();
            GlStateManager.translate(0.5F, 1.5F, 0.5F);
            GlStateManager.scale(1, -1, -1);
            GlStateManager.translate(0, 1, 0);
            GlStateManager.scale(0.9995F, 0.9995F, 0.9995F);
            GlStateManager.translate(0, -1, 0);
            model.base.render(0.0625F);
            GlStateManager.translate(0, -openness * 0.5F, 0);
            GlStateManager.rotate(270 * openness, 0, 1, 0);
            model.lid.render(0.0625F);
            GlStateManager.enableCull();
            GlStateManager.popMatrix();
        }
    }

    private static final class Bell extends PackItemSpecial {
        private final ModelRenderer body;
        private final ModelRenderer rim;

        Bell(int format) {
            super("bell", format);
            ModelBase base = new ModelBase() {
            };
            body = new ModelRenderer(base, 0, 0);
            body.setTextureSize(32, 32);
            body.addBox(-3, -6, -3, 6, 7, 6);
            body.setRotationPoint(8, 12, 8);
            rim = new ModelRenderer(base, 0, 13);
            rim.setTextureSize(32, 32);
            rim.addBox(4, 4, 4, 8, 2, 8);
            rim.setRotationPoint(-8, -12, -8);
            body.addChild(rim);
        }

        @Override
        void draw(ItemStack stack) {
            ResourceLocation raw = raw("minecraft", "entity/bell/bell_body");
            if (raw == null) {
                for (ResourceLocation l : BackportTextures.backportNames("entity/bell/bell_body")) {
                    if (ModernPacks.exists(l)) {
                        raw = l;
                        break;
                    }
                }
            }
            bind(raw, "minecraft:textures/entity/bell/bell_body.png");
            body.render(0.0625F);
        }
    }

    private static final class Book extends PackItemSpecial {
        private final ModelBook model = new ModelBook();
        private final float open;
        private final float page1;
        private final float page2;

        Book(int format, float open, float page1, float page2) {
            super("book", format);
            this.open = (float) Math.toRadians(open);
            this.page1 = page1;
            this.page2 = page2;
        }

        @Override
        void draw(ItemStack stack) {
            bind(null, "minecraft:textures/entity/enchanting_table_book.png");
            // ModelBook's own pose turns by the given angles; set the parts as today's state does.
            model.coverRight.rotateAngleY = (float) Math.PI + open;
            model.coverLeft.rotateAngleY = -open;
            model.pagesRight.rotateAngleY = open;
            model.pagesLeft.rotateAngleY = -open;
            model.flippingPageRight.rotateAngleY = open - open * 2 * page1;
            model.flippingPageLeft.rotateAngleY = open - open * 2 * page2;
            float x = MathHelper.sin(open);
            model.pagesRight.rotationPointX = x;
            model.pagesLeft.rotationPointX = x;
            model.flippingPageRight.rotationPointX = x;
            model.flippingPageLeft.rotationPointX = x;
            GlStateManager.disableCull();
            for (ModelRenderer r : new ModelRenderer[] {model.coverRight, model.coverLeft, model.bookSpine, model.pagesRight, model.pagesLeft,
                    model.flippingPageRight, model.flippingPageLeft}) {
                r.render(0.0625F);
            }
            GlStateManager.enableCull();
        }
    }

    private static final class EndCube extends PackItemSpecial {
        private static final class Faces extends TileEntityEndPortal {
            @Override
            public boolean shouldRenderFace(EnumFacing side) {
                return true;
            }
        }

        private final TileEntityEndPortal tile = new Faces();
        private final TileEntityEndPortalRenderer renderer = new TileEntityEndPortalRenderer() {
            @Override
            protected float getOffset() {
                return 1;
            }
        };

        EndCube(int format) {
            super("end_cube", format);
        }

        @Override
        void draw(ItemStack stack) {
            renderer.setRendererDispatcher(TileEntityRendererDispatcher.instance);
            renderer.render(tile, 0, 0, 0, 0, -1, 1);
        }
    }

    private static final class Sign extends PackItemSpecial {
        private final String[] texture;
        private final boolean hanging;
        private final ModelSign model = new ModelSign();

        Sign(String type, int format, String texture) {
            super(type, format);
            this.hanging = type.equals("hanging_sign");
            this.texture = split(texture, hanging ? "entity/signs/hanging/" : "entity/signs/");
        }

        @Override
        void draw(ItemStack stack) {
            ResourceLocation raw = raw(texture[0], texture[1]);
            if (raw == null && !hanging && texture[1].endsWith("/oak") && texture[0].equals("minecraft")) {
                bind(null, "minecraft:textures/entity/sign.png");
            } else {
                bind(raw, texture[0] + ":textures/" + texture[1] + ".png");
            }
            GlStateManager.pushMatrix();
            GlStateManager.enableRescaleNormal();
            GlStateManager.translate(0.5F, 0.5F, 0.5F);
            GlStateManager.scale(0.6666667F, -0.6666667F, -0.6666667F);
            model.renderSign();
            GlStateManager.popMatrix();
        }
    }
}
