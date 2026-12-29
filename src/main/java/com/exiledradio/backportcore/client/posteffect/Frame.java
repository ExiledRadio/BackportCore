package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.presentation.client.MenuBackground;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What every pass of a frame may read: 26.4's {@code Globals}, the world's depth, a copy of the target drawn on. */
final class Frame {

    private static final String BLIT = "#version 150\nin vec4 Position;\nout vec2 uv;\n"
            + "void main(){uv=Position.xy;gl_Position=vec4(Position.xy*2.0-1.0,0.0,1.0);}\n";
    private static final String DEPTH = "#version 150\nuniform sampler2D D;\nin vec2 uv;\nout vec4 c;\nvoid main(){c=vec4(1.0-texture(D,uv).r,0.0,0.0,1.0);}\n";

    private Map<String, double[]> values = Collections.emptyMap();
    /** 1.12.2's depth as it was before the hand, or 0. */
    private int depth;
    private int depthWidth;
    private int depthHeight;
    private boolean captured;
    private Target reversed;
    private boolean reversedNow;
    private ShaderProgram reverse;
    private boolean reverseFailed;
    private final int[] far = new int[2];
    private Target copy;

    void update(Minecraft mc, int width, int height) {
        float partial = mc.getRenderPartialTicks();
        Map<String, double[]> v = new HashMap<String, double[]>();
        Entity e = mc.getRenderViewEntity();
        if (e != null) {
            double x = e.prevPosX + (e.posX - e.prevPosX) * partial;
            double y = e.prevPosY + (e.posY - e.prevPosY) * partial + e.getEyeHeight();
            double z = e.prevPosZ + (e.posZ - e.prevPosZ) * partial;
            int bx = MathHelper.floor(x);
            int by = MathHelper.floor(y);
            int bz = MathHelper.floor(z);
            v.put("CameraBlockPos", new double[] {bx, by, bz});
            v.put("CameraOffset", new double[] {bx - x, by - y, bz - z});
        }
        double time = mc.world == null ? 0.0 : ((float) (mc.world.getTotalWorldTime() % 24000L) + partial) / 24000.0F;
        v.put("GlintAlpha", new double[] {0.75});
        v.put("GameTime", new double[] {time});
        v.put("ScreenSize", new double[] {width, height});
        v.put("MenuBlurRadius", new double[] {Math.round(MenuBackground.blurRadius())});
        v.put("UseRgss", new double[] {0});
        this.values = v;
        this.reversedNow = false;
    }

    Map<String, double[]> values() {
        return this.values;
    }

    /** Before the hand clears it: the bound framebuffer's depth (a shader pack's own while one runs). */
    void captureDepth(int width, int height) {
        int before = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (this.depth == 0 || this.depthWidth != width || this.depthHeight != height) {
            if (this.depth != 0) {
                GL11.glDeleteTextures(this.depth);
            }
            this.depth = GL11.glGenTextures();
            this.depthWidth = width;
            this.depthHeight = height;
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.depth);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, width, height, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            Target.filter(false);
        } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.depth);
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, before);
        this.captured = true;
        this.reversedNow = false;
    }

    /** @return the world's depth, 1 near to 0 far when {@code reversed} (26.2+), as a texture */
    int depth(boolean reversed) {
        if (!this.captured) {
            return farDepth(reversed);
        }
        if (!reversed) {
            return this.depth;
        }
        if (this.reversedNow) {
            return this.reversed.texture;
        }
        if (this.reverse == null && !this.reverseFailed) {
            List<String> errors = new ArrayList<String>();
            this.reverse = ShaderProgram.link(GlslSource.of(BLIT), GlslSource.of(DEPTH), Collections.<String, String>emptyMap(),
                    new String[] {"Position"}, errors);
            this.reverseFailed = this.reverse == null;
        }
        if (this.reverseFailed) {
            return farDepth(true);
        }
        if (this.reversed == null || this.reversed.width != this.depthWidth || this.reversed.height != this.depthHeight) {
            if (this.reversed != null) {
                this.reversed.delete();
            }
            this.reversed = Target.create(this.depthWidth, this.depthHeight, GLContext.getCapabilities().OpenGL30 ? GL30.GL_R32F : GL11.GL_RGBA16);
        }
        int program = ShaderProgram.current();
        this.reverse.use();
        this.reverse.sampler("D", GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.depth);
        this.reversed.bind();
        Chain.draw(1.0F, 1.0F);
        GL20.glUseProgram(program);
        this.reversedNow = true;
        return this.reversed.texture;
    }

    /** A target's depth no pass ever writes: all far. */
    int farDepth(boolean reversed) {
        int i = reversed ? 1 : 0;
        if (this.far[i] == 0) {
            int before = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            this.far[i] = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.far[i]);
            ByteBuffer b = BufferUtils.createByteBuffer(4);
            b.put(0, (byte) (reversed ? 0 : 255)).put(3, (byte) 255);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
            Target.filter(false);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, before);
        }
        return this.far[i];
    }

    /** @return the target as it is now */
    Target copy(Target t) {
        if (this.copy == null || this.copy.width != t.width || this.copy.height != t.height) {
            if (this.copy != null) {
                this.copy.delete();
            }
            this.copy = Target.create(t.width, t.height, GL11.GL_RGBA8);
        }
        int before = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, t.framebuffer());
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.copy.texture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, t.width, t.height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, before);
        return this.copy;
    }

    void endFrame() {
        this.captured = false;
    }
}
