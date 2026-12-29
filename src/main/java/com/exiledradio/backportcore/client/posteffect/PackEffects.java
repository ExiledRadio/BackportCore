package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.ModernPack;
import com.exiledradio.backportcore.client.modernpacks.ModernPacks;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

import org.apache.commons.io.IOUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Today's post effects ({@code assets/<ns>/post_effect/<path>.json} and the shaders they name) on 1.12.2's renderer:
 * {@code ShaderManager}'s chains, loaded when first asked for. The picked resource packs' files come first: a
 * {@code post_effect} file, or to 1.21.1 one in {@code shaders/post}, or only a shader of one of the game's five effects. Then
 * the five themselves, which Core brings for packs.
 *
 * @since 1.9.0
 */
public final class PackEffects {

    /** Id to its chain, or null when it has none that works. */
    private static final Map<String, Chain> CHAINS = new HashMap<String, Chain>();
    /** Id to a resource pack's file for it, or null. */
    private static final Map<String, Source> SOURCES = new HashMap<String, Source>();
    /** The game's own. */
    private static final Set<String> FIVE = Collections.unmodifiableSet(new TreeSet<String>(Arrays.asList("minecraft:blur", "minecraft:creeper",
            "minecraft:entity_outline", "minecraft:invert", "minecraft:spider")));
    private static final Frame FRAME = new Frame();

    private PackEffects() {
    }

    private static ResourceLocation file(String id) {
        ResourceLocation r = ResourceIds.of(id);
        return new ResourceLocation(r.getNamespace(), "post_effect/" + r.getPath() + ".json");
    }

    /** An effect's file and the resource format it is for, or -1. */
    private static final class Source {
        final String text;
        final int format;

        Source(String text, int format) {
            this.text = text;
            this.format = format;
        }
    }

    /**
     * @return the effect {@code id} of the pack's version as Core has it, for a pack since 1.21.2 that changes a shader
     * of such effects; else 1.12.2's own does
     */
    @Nullable
    private static Source own(String id) {
        if (!id.startsWith("minecraft:")) {
            return null;
        }
        for (String f : ModernPacks.files("shaders/post/", "")) {
            Source of = f.startsWith("minecraft:") ? read(new ResourceLocation("minecraft", "shaders/post/" + f.substring("minecraft:".length())), true) : null;
            if (of != null && of.format > 34) { // before, the effects' own files were there
                String s = OwnShaderFiles.text(ChainFile.Era.of(of.format), "post_effect/" + id.substring("minecraft:".length()) + ".json");
                return s == null ? null : new Source(s, of.format);
            }
        }
        return null;
    }

    /** @return a pack's file, or null; {@code modern}: only of a pack made for a later version than 1.12.2 */
    @Nullable
    private static Source read(ResourceLocation file, boolean modern) {
        try (IResource r = ModernPacks.shaderFile(Minecraft.getMinecraft().getResourceManager(), file)) {
            ModernPack view = ModernPacks.viewNamed(r.getResourcePackName());
            return view == null && modern ? null
                    : new Source(IOUtils.toString(r.getInputStream(), StandardCharsets.UTF_8), view == null ? -1 : view.newestFormat());
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** @return the chain of a pack for 1.13 to 1.21.1: its own, or that version's with a shader of the pack's in it */
    @Nullable
    private static Source old(String id) {
        ResourceLocation r = ResourceIds.of(id);
        Source s = read(new ResourceLocation(r.getNamespace(), "shaders/post/" + r.getPath() + ".json"), true);
        if (s != null) {
            try {
                return ChainFile.old(new JsonParser().parse(s.text).getAsJsonObject()) && menu(id, s.format) ? s : null;
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("A resource pack's shaders/post/{}.json does not read: {}", r.getPath(), e.toString());
                return null;
            }
        }
        if (!FIVE.contains(id)) {
            return null;
        }
        Set<String> changed = ModernPacks.files("shaders/program/", "");
        for (String f : changed) {
            Source of = f.startsWith("minecraft:")
                    ? read(new ResourceLocation("minecraft", "shaders/program/" + f.substring("minecraft:".length())), true) : null;
            if (of == null || of.format > 34 || !menu(id, of.format)) {
                continue;
            }
            String text = OwnShaderFiles.text(ChainFile.Era.of(of.format), "shaders/post/" + r.getPath() + ".json");
            if (text != null && uses(id, text, of.format, changed)) {
                return new Source(text, of.format);
            }
        }
        return null;
    }

    /** {@code blur} is behind menus since 1.20.5; before, nothing drew it. */
    private static boolean menu(String id, int format) {
        return !"minecraft:blur".equals(id) || ChainFile.Era.of(format).compareTo(ChainFile.Era.V1211) >= 0;
    }

    private static boolean uses(String id, String text, int format, Set<String> changed) {
        try {
            JsonObject root = new JsonParser().parse(text).getAsJsonObject();
            ChainFile c = ChainFile.read(id, root, format, new ShaderFiles(Minecraft.getMinecraft().getResourceManager()));
            for (JsonElement p : root.getAsJsonArray("passes")) {
                if (changed.contains("minecraft:" + p.getAsJsonObject().get("name").getAsString() + ".json")) {
                    return true;
                }
            }
            for (ChainFile.Pass p : c.passes) {
                if (changed.contains(p.vertex.toString().replace(":program/", ":") + ".vsh")
                        || changed.contains(p.fragment.toString().replace(":program/", ":") + ".fsh")) {
                    return true;
                }
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Post effect {}", id, e);
        }
        return false;
    }

    @Nullable
    private static Source source(String id) {
        if (!SOURCES.containsKey(id)) {
            Source s = read(file(id), false);
            SOURCES.put(id, s == null ? old(id) : s);
        }
        return SOURCES.get(id);
    }

    /** @return true when a resource pack (not Core) has this post effect, or a shader of it */
    public static boolean inPack(String id) {
        return source(id) != null;
    }

    public static boolean exists(String id) {
        return inPack(id) || CHAINS.containsKey(id) || own(id) != null;
    }

    /** @return the post effects of the picked packs, and vanilla's ({@code getAvailablePostEffects}) */
    public static Set<String> ids() {
        Set<String> out = new TreeSet<String>(ModernPacks.files("post_effect/", ".json"));
        out.addAll(FIVE);
        return out;
    }

    /** @return the effect's chain; null, with a warning the first time, when it does not work */
    @Nullable
    static Chain chain(String id, Set<String> targets) {
        if (CHAINS.containsKey(id)) {
            return CHAINS.get(id);
        }
        Chain chain = null;
        int program = ShaderProgram.current();
        try {
            ChainFile json;
            ShaderFiles files = new ShaderFiles(Minecraft.getMinecraft().getResourceManager());
            Source s = inPack(id) ? source(id) : own(id);
            if (s == null) {
                throw new IOException("no pack has it");
            }
            json = ChainFile.read(id, new JsonParser().parse(s.text).getAsJsonObject(), s.format, files);
            Set<String> outside = json.external();
            outside.removeAll(targets);
            if (!outside.isEmpty()) {
                BackportCore.LOGGER.warn("Requested post chain {} can not be used as a post effect because it uses targets inaccessible to post effects: {}",
                        id, outside);
            } else {
                chain = Chain.load(id, json, files);
                BackportCore.LOGGER.info("Post effect {}: {} passes{}", id, json.passes.size(), ShaderProgram.direct() ? "" : ", in GLSL 1.20");
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Failed to load post effect {}: {}", id, e.toString());
        }
        GL20.glUseProgram(program);
        CHAINS.put(id, chain);
        return chain;
    }

    public static boolean usesDepth(String id) {
        if (!CHAINS.containsKey(id) && !exists(id)) {
            return false;
        }
        Chain c = chain(id, Collections.singleton(ChainFile.MAIN));
        return c != null && c.usesDepth();
    }

    public static void captureDepth() {
        Minecraft mc = Minecraft.getMinecraft();
        FRAME.captureDepth(mc.getFramebuffer().framebufferTextureWidth, mc.getFramebuffer().framebufferTextureHeight);
    }

    /** Draws the effect over the game's framebuffer. @return false when it does not work (a warning says why, once) */
    public static boolean draw(String id) {
        Chain c = chain(id, Collections.singleton(ChainFile.MAIN));
        return c != null && run(c, Collections.singletonMap(ChainFile.MAIN, Target.of(Minecraft.getMinecraft().getFramebuffer())));
    }

    /** Runs a chain with 1.12.2's GL state kept as it is. */
    static boolean run(Chain c, Map<String, Target> external) {
        Minecraft mc = Minecraft.getMinecraft();
        Target main = external.get(ChainFile.MAIN);
        int program = ShaderProgram.current();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_VIEWPORT_BIT
                | GL11.GL_TEXTURE_BIT | GL11.GL_POLYGON_BIT | GL11.GL_SCISSOR_BIT);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_FILL);
            GL11.glColorMask(true, true, true, true);
            GL11.glDepthMask(false);
            FRAME.update(mc, main.width, main.height);
            c.render(external, FRAME);
            return true;
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Failed to apply post effect {}", c.id, e);
            CHAINS.put(c.id, null);
            c.delete();
            return false;
        } finally {
            GL20.glUseProgram(program);
            GL11.glPopAttrib();
            mc.getFramebuffer().bindFramebuffer(true);
            while (GL11.glGetError() != 0) {
                // reported by the driver's refusal above, or harmless: never left for 1.12.2 to log each frame
            }
        }
    }

    /** {@code closePersistentTargets}, for an effect no longer asked for. */
    public static void closeTargets(String id) {
        Chain c = CHAINS.get(id);
        if (c != null) {
            c.closeTargets();
        }
    }

    public static void endFrame() {
        FRAME.endFrame();
    }

    /** Resources are read again. */
    public static void clear() {
        for (Chain c : CHAINS.values()) {
            if (c != null) {
                c.delete();
            }
        }
        CHAINS.clear();
        SOURCES.clear();
    }
}
