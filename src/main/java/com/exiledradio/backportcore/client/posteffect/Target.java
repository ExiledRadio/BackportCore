package com.exiledradio.backportcore.client.posteffect;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;

/** A target of a post effect: an RGBA8 texture and its framebuffer. A wrapped 1.12.2 framebuffer is not ours to delete. */
final class Target {

    final int width;
    final int height;
    /** The texture's own size (1.12.2's may be larger than what is drawn). */
    final int texture;
    private final int fbo;
    private final boolean own;
    private final int filter;

    private Target(int width, int height, int texture, int fbo, boolean own, int filter) {
        this.width = width;
        this.height = height;
        this.texture = texture;
        this.fbo = fbo;
        this.own = own;
        this.filter = filter;
    }

    static Target of(Framebuffer f) {
        return new Target(f.framebufferTextureWidth, f.framebufferTextureHeight, f.framebufferTexture, f.framebufferObject, false, f.framebufferFilter);
    }

    static Target create(int width, int height, int internalFormat) {
        int before = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        filter(false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, before);
        int f = OpenGlHelper.glGenFramebuffers();
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, f);
        OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, t, 0);
        int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
        Target out = new Target(width, height, t, f, true, GL11.GL_NEAREST);
        if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
            out.delete();
            throw new IllegalStateException("a " + width + "x" + height + " target does not work here (framebuffer status " + status + ")");
        }
        return out;
    }

    /** The bound texture's filter and clamp, as 26.4's samplers have it. */
    static void filter(boolean linear) {
        int f = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, f);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, f);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    /** 1.12.2's framebuffers keep the filter and wrapping they had; ours are set before each use. */
    void restoreFilter() {
        if (!this.own) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, this.filter == 0 ? GL11.GL_NEAREST : this.filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, this.filter == 0 ? GL11.GL_NEAREST : this.filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        }
    }

    void bind() {
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, this.fbo);
        GL11.glViewport(0, 0, this.width, this.height);
    }

    int framebuffer() {
        return this.fbo;
    }

    void clear(int argb) {
        bind();
        GL11.glClearColor((argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F, (argb >>> 24) / 255.0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
    }

    void delete() {
        if (this.own) {
            OpenGlHelper.glDeleteFramebuffers(this.fbo);
            GL11.glDeleteTextures(this.texture);
        }
    }
}
