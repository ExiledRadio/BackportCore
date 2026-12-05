package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P120 (docs/PATCHES.md): block atlas sprites padded for Anisotropic filtering ({@code render.client.AtlasPadding}).
 * Four parts, each logged on its own; the hooks pad nothing unless all four applied:
 * <ul>
 *   <li><b>P120</b>, {@code TextureMap}: {@code atlasBegin(this)} at the head of {@code loadTextureAtlas}; the class's
 *   one {@code TextureUtil.uploadTextureMipmap(sprite.getFrameTextureData(0), ...)} (vanilla's {@code loadTextureAtlas},
 *   Forge's {@code finishLoading}) becomes {@code atlasUpload(..., sprite)}.</li>
 *   <li><b>P120-holder</b>, {@code Stitcher.Holder(TextureAtlasSprite, int)}: its {@code getIconWidth()} and
 *   {@code getIconHeight()} calls become {@code paddedWidth(sprite)} and {@code paddedHeight(sprite)}.</li>
 *   <li><b>P120-slots</b>, {@code Stitcher.getStichSlots}: its one {@code sprite.initSprite(...)} becomes
 *   {@code slotSprite(sprite, ...)}.</li>
 *   <li><b>P120-anim</b>, {@code TextureAtlasSprite.updateAnimation} and {@code updateAnimationInterpolated}: their
 *   {@code uploadTextureMipmap} calls (one each) become {@code atlasUpload(..., this)}.</li>
 * </ul>
 * Each change swaps one call for a static one with the same stack (the receiver first), or adds an {@code aload} of
 * the sprite just before the call it feeds; no local is written, so the frames stay valid.
 */
public final class AtlasPaddingTransformer implements IClassTransformer {

    static final String PATCH = "P120";
    static final String P_HOLDER = "P120-holder";
    static final String P_SLOTS = "P120-slots";
    static final String P_ANIM = "P120-anim";

    private static final String HOOKS = "com/exiledradio/backportcore/render/client/AtlasPadding";
    private static final String SPRITE = "net/minecraft/client/renderer/texture/TextureAtlasSprite";
    private static final String SPRITE_D = "L" + SPRITE + ";";
    private static final String UTIL = "net/minecraft/client/renderer/texture/TextureUtil";
    private static final String UPLOAD_DESC = "([[IIIIIZZ)V";
    private static final String HOOK_UPLOAD_DESC = "([[IIIIIZZ" + SPRITE_D + ")V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.texture.TextureMap":
                return textureMap(basicClass);
            case "net.minecraft.client.renderer.texture.Stitcher$Holder":
                return holder(basicClass);
            case "net.minecraft.client.renderer.texture.Stitcher":
                return stitcher(basicClass);
            case "net.minecraft.client.renderer.texture.TextureAtlasSprite":
                return sprite(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] textureMap(byte[] basicClass) {
        String what = "atlas padding for anisotropic filtering (TextureMap.loadTextureAtlas)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "loadTextureAtlas", "func_110571_b", "(Lnet/minecraft/client/resources/IResourceManager;)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return basicClass;
        }
        // The sprite upload: in loadTextureAtlas (vanilla) or in a method it calls (Forge's finishLoading): one in the class.
        MethodNode at = null;
        MethodInsnNode upload = null;
        int count = 0;
        for (MethodNode c : node.methods) {
            for (MethodInsnNode call : Asm.calls(c, Opcodes.INVOKESTATIC, UTIL, "uploadTextureMipmap", "func_147955_a", UPLOAD_DESC)) {
                at = c;
                upload = call;
                count++;
            }
        }
        if (count != 1) {
            Asm.skipped(PATCH, what, count + " uploadTextureMipmap calls");
            return basicClass;
        }
        // The sprite: the aload before "iconst_0; invokevirtual getFrameTextureData(I)" that starts the upload's arguments.
        int spriteLocal = -1;
        int frames = 0;
        for (AbstractInsnNode i = at.instructions.getFirst(); i != null && i != upload; i = i.getNext()) {
            if (i instanceof MethodInsnNode && ((MethodInsnNode) i).owner.equals(SPRITE)
                    && Asm.named(((MethodInsnNode) i).name, "getFrameTextureData", "func_147965_a")
                    && "(I)[[I".equals(((MethodInsnNode) i).desc)) {
                AbstractInsnNode index = previous(i);
                AbstractInsnNode load = index == null ? null : previous(index);
                if (index != null && index.getOpcode() == Opcodes.ICONST_0 && load != null && load.getOpcode() == Opcodes.ALOAD) {
                    spriteLocal = ((VarInsnNode) load).var;
                    frames++;
                }
            }
        }
        if (frames != 1) {
            Asm.skipped(PATCH, what, frames + " getFrameTextureData(0) sprite loads before the upload");
            return basicClass;
        }
        hookUpload(at, upload, spriteLocal);
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "atlasBegin", "(Lnet/minecraft/client/renderer/texture/TextureMap;)V", false));
        m.instructions.insert(head);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static byte[] holder(byte[] basicClass) {
        String what = "padded sprite sizes (Stitcher.Holder)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = null;
        for (MethodNode c : node.methods) {
            if ("<init>".equals(c.name) && ("(" + SPRITE_D + "I)V").equals(c.desc)) {
                m = c;
            }
        }
        if (m == null) {
            Asm.skipped(P_HOLDER, what, "constructor not found");
            return basicClass;
        }
        List<MethodInsnNode> widths = Asm.calls(m, Opcodes.INVOKEVIRTUAL, SPRITE, "getIconWidth", "func_94211_a", "()I");
        List<MethodInsnNode> heights = Asm.calls(m, Opcodes.INVOKEVIRTUAL, SPRITE, "getIconHeight", "func_94216_b", "()I");
        if (widths.size() != 1 || heights.size() != 1) {
            Asm.skipped(P_HOLDER, what, widths.size() + " getIconWidth and " + heights.size() + " getIconHeight calls");
            return basicClass;
        }
        m.instructions.set(widths.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "paddedWidth", "(" + SPRITE_D + ")I", false));
        m.instructions.set(heights.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "paddedHeight", "(" + SPRITE_D + ")I", false));
        Asm.applied(P_HOLDER, what);
        return Asm.write(node);
    }

    private static byte[] stitcher(byte[] basicClass) {
        String what = "padded sprites placed in by their border (Stitcher.getStichSlots)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getStichSlots", "func_94309_g", "()Ljava/util/List;");
        if (m == null) {
            Asm.skipped(P_SLOTS, what, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> inits = Asm.calls(m, Opcodes.INVOKEVIRTUAL, SPRITE, "initSprite", "func_110971_a", "(IIIIZ)V");
        if (inits.size() != 1) {
            Asm.skipped(P_SLOTS, what, inits.size() + " initSprite calls");
            return basicClass;
        }
        m.instructions.set(inits.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "slotSprite", "(" + SPRITE_D + "IIIIZ)V", false));
        Asm.applied(P_SLOTS, what);
        return Asm.write(node);
    }

    private static byte[] sprite(byte[] basicClass) {
        String what = "animated sprites upload their border (TextureAtlasSprite.updateAnimation)";
        ClassNode node = Asm.read(basicClass);
        MethodNode a = Asm.method(node, "updateAnimation", "func_94219_l", "()V");
        MethodNode b = Asm.method(node, "updateAnimationInterpolated", "func_180599_n", "()V");
        if (a == null || b == null) {
            Asm.skipped(P_ANIM, what, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> inA = Asm.calls(a, Opcodes.INVOKESTATIC, UTIL, "uploadTextureMipmap", "func_147955_a", UPLOAD_DESC);
        List<MethodInsnNode> inB = Asm.calls(b, Opcodes.INVOKESTATIC, UTIL, "uploadTextureMipmap", "func_147955_a", UPLOAD_DESC);
        if (inA.size() != 1 || inB.size() != 1) {
            Asm.skipped(P_ANIM, what, inA.size() + " + " + inB.size() + " uploadTextureMipmap calls");
            return basicClass;
        }
        hookUpload(a, inA.get(0), 0);
        hookUpload(b, inB.get(0), 0);
        Asm.applied(P_ANIM, what);
        return Asm.write(node);
    }

    /** {@code uploadTextureMipmap(...)} becomes {@code aload sprite; AtlasPadding.atlasUpload(..., sprite)}. */
    private static void hookUpload(MethodNode m, MethodInsnNode call, int spriteLocal) {
        m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, spriteLocal));
        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "atlasUpload", HOOK_UPLOAD_DESC, false));
    }

    /** The previous real instruction (labels, line numbers and frames skipped). */
    private static AbstractInsnNode previous(AbstractInsnNode i) {
        AbstractInsnNode p = i.getPrevious();
        while (p != null && p.getOpcode() < 0) {
            p = p.getPrevious();
        }
        return p;
    }
}
