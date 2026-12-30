package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P32 (docs/PATCHES.md): 1.20.2's Narrator Hotkey option. {@code Minecraft.dispatchKeypresses()V}'s one
 * {@code GuiScreen.isCtrlKeyDown()} (the narrator's Ctrl + B) becomes {@code PresentationHooks.narratorCtrl()}: a static
 * call for another, so the frames stay as they were.
 */
public final class NarratorHotkeyTransformer implements IClassTransformer {

    static final String NARRATOR = "P32";
    private static final String SCREEN = "net/minecraft/client/gui/GuiScreen";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.Minecraft":
                return minecraft(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] minecraft(byte[] bytes) {
        String what = "Narrator Hotkey (Minecraft.dispatchKeypresses)";
        ClassNode node = Asm.read(bytes);
        MethodNode keys = Asm.method(node, "dispatchKeypresses", "func_152348_aa", "()V");
        if (keys == null) {
            Asm.skipped(NARRATOR, what, "dispatchKeypresses()V not found");
            return bytes;
        }
        int ctrl = Asm.calls(keys, Opcodes.INVOKESTATIC, SCREEN, "isCtrlKeyDown", "func_146271_m", "()Z").size();
        if (ctrl != 1) {
            Asm.skipped(NARRATOR, what, "unexpected shape (" + ctrl + " isCtrlKeyDown calls)");
            return bytes;
        }
        Asm.swapCalls(keys, Opcodes.INVOKESTATIC, SCREEN, "isCtrlKeyDown", "func_146271_m", "()Z", "narratorCtrl", "()Z");
        Asm.applied(NARRATOR, what);
        return Asm.write(node);
    }
}
