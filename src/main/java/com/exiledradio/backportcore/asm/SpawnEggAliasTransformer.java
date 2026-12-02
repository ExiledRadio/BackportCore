package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P100 (docs/PATCHES.md): a spawn egg naming a renamed entity still works. {@code ItemMonsterPlacer.getNamedIdFrom}
 * passes the id it read through {@code EntityAliases.eggId} before each return, which turns a name Forge keeps as an
 * alias (an entity remapped by a missing-mapping handler, such as a goat saved before Core 1.6.0) into the entity's
 * current name. The egg's tag is not changed. Straight-line, so no frame.
 */
public final class SpawnEggAliasTransformer implements IClassTransformer {

    static final String PATCH = "P100";
    private static final String WHAT = "spawn eggs follow renamed entities (ItemMonsterPlacer.getNamedIdFrom)";
    private static final String TARGET = "net.minecraft.item.ItemMonsterPlacer";
    private static final String DESC = "(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/util/ResourceLocation;";
    private static final String HOOK = "com/exiledradio/backportcore/ownership/EntityAliases";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getNamedIdFrom", "func_190908_h", DESC);
        if (m == null || (m.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                returns.add(insn);
            }
        }
        for (AbstractInsnNode ret : returns) {
            m.instructions.insertBefore(ret, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "eggId",
                    "(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/util/ResourceLocation;", false));
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
