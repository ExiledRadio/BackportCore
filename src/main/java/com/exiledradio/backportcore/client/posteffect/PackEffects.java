package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.ModernPack;
import com.exiledradio.backportcore.client.modernpacks.ModernPacks;
import com.exiledradio.backportcore.util.ResourceIds;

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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Today's post effects ({@code assets/<ns>/post_effect/<path>.json} and the shaders they name) on 1.12.2's renderer:
 * {@code ShaderManager}'s chains, loaded when first asked for. The picked resource packs' files come first, then
 * vanilla's five, which Core brings.
 *
 * @since 1.9.0
 */
public final class PackEffects {

    /** Id to its chain, or null when it has none that works. */
    private static final Map<String, Chain> CHAINS = new HashMap<String, Chain>();
    /** Id to whether a resource pack has it. */
    private static final Map<String, Boolean> IN_PACK = new HashMap<String, Boolean>();
    private static final Frame FRAME = new Frame();

    private PackEffects() {
    }

    private static ResourceLocation file(String id) {
        ResourceLocation r = ResourceIds.of(id);
        return new ResourceLocation(r.getNamespace(), "post_effect/" + r.getPath() + ".json");
    }

    /** @return 26.4's own effect {@code id}, if it is here; fetched only for a pack that changes such an effect */
    @Nullable
    private static String vanilla(String id) {
        return id.startsWith("minecraft:") ? VanillaShaders.text(ChainFile.Era.V264, "post_effect/" + id.substring("minecraft:".length()) + ".json",
                VanillaShaders.wanted()) : null;
    }

    private static boolean there(ResourceLocation file) {
        try (IResource ignored = ModernPacks.shaderFile(Minecraft.getMinecraft().getResourceManager(), file)) {
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** @return true when a resource pack (not Core) has this post effect */
    public static boolean inPack(String id) {
        Boolean in = IN_PACK.get(id);
        if (in == null) {
            in = there(file(id));
            IN_PACK.put(id, in);
        }
        return in;
    }

    public static boolean exists(String id) {
        return inPack(id) || CHAINS.containsKey(id) || vanilla(id) != null;
    }

    /** @return the post effects of the picked packs, and vanilla's ({@code getAvailablePostEffects}) */
    public static Set<String> ids() {
        Set<String> out = new TreeSet<String>(ModernPacks.files("post_effect/", ".json"));
        for (String v : new String[] {"blur", "creeper", "entity_outline", "invert", "spider"}) {
            out.add("minecraft:" + v);
        }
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
            if (!inPack(id)) {
                String s = vanilla(id);
                if (s == null) {
                    throw new IOException("no pack has it");
                }
                json = ChainFile.read(new JsonParser().parse(s).getAsJsonObject(), -1, files);
            } else try (IResource r = ModernPacks.shaderFile(Minecraft.getMinecraft().getResourceManager(), file(id))) {
                ModernPack view = ModernPacks.viewNamed(r.getResourcePackName());
                json = ChainFile.read(new JsonParser().parse(IOUtils.toString(r.getInputStream(), StandardCharsets.UTF_8)).getAsJsonObject(),
                        view == null ? -1 : view.newestFormat(), files);
            }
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
            if (!VanillaShaders.away()) { // else it is tried again when they are here
                BackportCore.LOGGER.warn("Failed to load post effect {}: {}", id, e.toString());
            }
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
        IN_PACK.clear();
    }
}
