package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Glowing mobs' outline by a resource pack's {@code post_effect/entity_outline.json} (26.4's
 * {@code LevelRenderer.ENTITY_OUTLINE_POST_CHAIN_ID}): in place of 1.12.2's own shader group, whose "final" framebuffer
 * the mobs are drawn into, as {@code minecraft:entity_outline}. A chain that does not work leaves 1.12.2's outline.
 */
public final class OutlineChain extends ShaderGroup {

    private static final String ID = "minecraft:entity_outline";
    private static final Set<String> TARGETS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(ChainFile.MAIN, ID)));
    private static boolean failed;

    private final Framebuffer outline;

    private OutlineChain(Minecraft mc) throws IOException {
        super(mc.getTextureManager(), mc.getResourceManager(), mc.getFramebuffer(), new ResourceLocation("shaders/post/entity_outline.json"));
        this.createBindFramebuffers(mc.displayWidth, mc.displayHeight);
        this.outline = this.getFramebufferRaw("final");
    }

    /** Each tick: 1.12.2 makes its group anew with every resource reload. */
    public static void install(Minecraft mc) {
        if (failed || mc.renderGlobal == null || !PackEffects.inPack(ID)) {
            return;
        }
        try {
            ShaderGroup now = ObfuscationReflectionHelper.getPrivateValue(RenderGlobal.class, mc.renderGlobal, "field_174991_A");
            if (now == null || now instanceof OutlineChain || PackEffects.chain(ID, TARGETS) == null) {
                return;
            }
            OutlineChain ours = new OutlineChain(mc);
            ObfuscationReflectionHelper.setPrivateValue(RenderGlobal.class, mc.renderGlobal, ours, "field_174991_A");
            ObfuscationReflectionHelper.setPrivateValue(RenderGlobal.class, mc.renderGlobal, ours.outline, "field_175015_z");
            now.deleteShaderGroup();
            BackportCore.LOGGER.info("Glowing outlines by a resource pack's post_effect/entity_outline");
        } catch (IOException | RuntimeException e) {
            failed = true;
            BackportCore.LOGGER.warn("A resource pack's entity_outline can't be used; 1.12.2's outline stays", e);
        }
    }

    @Override
    public void render(float partialTicks) {
        Chain c = PackEffects.inPack(ID) ? PackEffects.chain(ID, TARGETS) : null;
        if (c != null) {
            Map<String, Target> external = new HashMap<String, Target>();
            external.put(ChainFile.MAIN, Target.of(Minecraft.getMinecraft().getFramebuffer()));
            external.put(ID, Target.of(this.outline));
            if (PackEffects.run(c, external)) {
                return;
            }
        }
        super.render(partialTicks);
    }
}
