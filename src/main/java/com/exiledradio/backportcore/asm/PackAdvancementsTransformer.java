package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P143 (docs/PATCHES.md): data packs' advancements load with 1.12.2's. In {@code AdvancementManager.reload()},
 * the map of every advancement passes through {@code PackAdvancements.apply(map)} on its way into
 * {@code AdvancementList.loadAdvancements(map)}: the map is on the stack, the hook takes it and gives it back, so the
 * stack and the frames stay as they were.
 */
public final class PackAdvancementsTransformer implements IClassTransformer {

    static final String PATCH = "P143";
    private static final String WHAT = "data pack advancements (AdvancementManager.reload)";
    private static final String TARGET = "net.minecraft.advancements.AdvancementManager";
    private static final String LIST = "net/minecraft/advancements/AdvancementList";
    private static final String HOOK = "com/exiledradio/backportcore/advancement/PackAdvancements";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "reload", "func_192779_a", "()V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "reload() not found");
            return basicClass;
        }
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKEVIRTUAL, LIST, "loadAdvancements", "func_192083_a", "(Ljava/util/Map;)V");
        if (calls.size() != 1) {
            Asm.skipped(PATCH, WHAT, calls.size() + " calls of AdvancementList.loadAdvancements");
            return basicClass;
        }
        m.instructions.insertBefore(calls.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "apply", "(Ljava/util/Map;)Ljava/util/Map;", false));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
