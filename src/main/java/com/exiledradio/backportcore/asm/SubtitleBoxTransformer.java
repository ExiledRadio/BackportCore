package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P59 (docs/PATCHES.md): the box behind subtitles. {@code GuiSubtitleOverlay.renderSubtitles}'s one box color
 * ({@code -872415232}) passes through {@code PresentationHooks.subtitleBoxColor}.
 * A class whose shape is not the expected one is left unchanged (logged), never half-patched.
 */
public final class SubtitleBoxTransformer implements IClassTransformer {

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.gui.GuiSubtitleOverlay":
                return subtitles(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] subtitles(byte[] bytes) {
        String what = "subtitle background (GuiSubtitleOverlay.renderSubtitles)";
        ClassNode node = Asm.read(bytes);
        MethodNode render = Asm.method(node, "renderSubtitles", "func_184068_a", "(Lnet/minecraft/client/gui/ScaledResolution;)V");
        if (render == null) {
            Asm.skipped("P59", what, "renderSubtitles not found");
            return bytes;
        }
        int box = Asm.constants(render, -872415232).size();
        if (box != 1) {
            Asm.skipped("P59", what, "unexpected shape (" + box + " box colors)");
            return bytes;
        }
        Asm.wrapConstants(render, -872415232, "subtitleBoxColor", "(I)I");
        Asm.applied("P59", what);
        return Asm.write(node);
    }
}
