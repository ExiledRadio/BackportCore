package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P57 (docs/PATCHES.md): the potion effects beside the inventory as each version lays them out.
 * {@code InventoryEffectRenderer.drawScreen}'s one call of its private {@code drawActivePotionEffects()} becomes
 * {@code PresentationHooks.inventoryEffects(screen)}.
 * A class whose shape is not the expected one is left unchanged (logged), never half-patched.
 */
public final class InventoryEffectsTransformer implements IClassTransformer {

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.InventoryEffectRenderer":
                return inventoryEffects(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] inventoryEffects(byte[] bytes) {
        String what = "inventory effects (InventoryEffectRenderer.drawScreen)";
        ClassNode node = Asm.read(bytes);
        MethodNode draw = Asm.method(node, "drawScreen", "func_73863_a", "(IIF)V");
        if (draw == null) {
            Asm.skipped("P57", what, "drawScreen not found");
            return bytes;
        }
        String owner = "net/minecraft/client/renderer/InventoryEffectRenderer";
        List<MethodInsnNode> calls = Asm.privateCalls(draw, owner, "drawActivePotionEffects", "func_147044_g", "()V");
        if (calls.size() != 1) {
            Asm.skipped("P57", what, "unexpected shape (" + calls.size() + " drawActivePotionEffects calls)");
            return bytes;
        }
        draw.instructions.set(calls.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.PRESENTATION_HOOKS,
                "inventoryEffects", "(L" + owner + ";)V", false));
        Asm.applied("P57", what);
        return Asm.write(node);
    }
}
