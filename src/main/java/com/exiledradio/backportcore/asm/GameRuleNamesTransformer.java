package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P96 (docs/PATCHES.md): 1.21.11's game rule names, {@code gamerules/GameRuleNames}. Each of
 * {@code GameRules}' seven name methods starts with
 * {@code if (GameRuleNames.isAlias(name)) return GameRuleNames.<method>(this, name, ...);} (one branch, an
 * {@code F_SAME} frame at the head, where the only locals are {@code this} and the arguments).
 */
public final class GameRuleNamesTransformer implements IClassTransformer {

    private static final String TARGET = "net.minecraft.world.GameRules";
    private static final String HOOKS = "com/exiledradio/backportcore/gamerules/GameRuleNames";
    private static final String RULES = "Lnet/minecraft/world/GameRules;";
    private static final String TYPE = "Lnet/minecraft/world/GameRules$ValueType;";
    private static final String S = "Ljava/lang/String;";

    /** {mcp, srg, descriptor}. */
    private static final String[][] METHODS = {
            {"getString", "func_82767_a", "(" + S + ")" + S},
            {"getBoolean", "func_82766_b", "(" + S + ")Z"},
            {"getInt", "func_180263_c", "(" + S + ")I"},
            {"hasRule", "func_82765_e", "(" + S + ")Z"},
            {"areSameType", "func_180264_a", "(" + S + TYPE + ")Z"},
            {"setOrCreateGameRule", "func_82764_b", "(" + S + S + ")V"},
            {"addGameRule", "func_180262_a", "(" + S + S + TYPE + ")V"},
    };

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        int done = 0;
        StringBuilder missing = new StringBuilder();
        for (String[] m : METHODS) {
            MethodNode method = Asm.method(node, m[0], m[1], m[2]);
            if (method == null) {
                missing.append(missing.length() == 0 ? "" : ", ").append(m[0]);
                continue;
            }
            Type[] args = Type.getArgumentTypes(m[2]);
            Type ret = Type.getReturnType(m[2]);
            LabelNode vanilla = new LabelNode();
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "isAlias", "(" + S + ")Z", false));
            head.add(new JumpInsnNode(Opcodes.IFEQ, vanilla));
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            for (int i = 0; i < args.length; i++) {
                head.add(new VarInsnNode(Opcodes.ALOAD, i + 1));
            }
            String hookDesc = m[2].replace("(", "(" + RULES);
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, m[0], hookDesc, false));
            head.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
            head.add(vanilla);
            head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(head);
            done++;
        }
        if (done < METHODS.length) {
            // All or nothing: a rule that read through its current name but set only through its old one would split.
            Asm.skipped("P96", "game rule names (GameRules)", "method not found: " + missing);
            return basicClass;
        }
        Asm.applied("P96", "game rule names (GameRules)");
        return Asm.write(node);
    }
}
