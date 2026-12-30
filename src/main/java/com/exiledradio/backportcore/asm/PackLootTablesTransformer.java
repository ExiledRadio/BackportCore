package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P142 (docs/PATCHES.md): a loot table id 1.12.2 has no file for ({@code minecraft:chests/trial_chambers/reward},
 * a pack's own {@code mypack:chests/tower}) loads from the data packs. Every return of
 * {@code LootTableManager$Loader.load(ResourceLocation)} passes through {@code PackLootTables.orPack(table, id)}, which
 * gives back the table it was handed unless that is the empty table and a pack has one. 1.12.2's warning that it has no
 * such table goes through {@code PackLootTables.warnMissing}, which leaves it out for those.
 */
public final class PackLootTablesTransformer implements IClassTransformer {

    static final String PATCH = "P142";
    private static final String WHAT = "data pack loot tables 1.12.2 has no file for (LootTableManager$Loader.load)";
    private static final String TARGET = "net.minecraft.world.storage.loot.LootTableManager$Loader";
    private static final String TABLE = "Lnet/minecraft/world/storage/loot/LootTable;";
    private static final String ID = "Lnet/minecraft/util/ResourceLocation;";
    private static final String LOGGER = "org/apache/logging/log4j/Logger";
    private static final String WARN = "(Ljava/lang/String;Ljava/lang/Object;)V";
    private static final String HOOK = "com/exiledradio/backportcore/loot/PackLootTables";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "load", "load", "(" + ID + ")" + TABLE);
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "load(ResourceLocation) not found");
            return basicClass;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                returns.add(insn);
            }
        }
        if (returns.isEmpty()) {
            Asm.skipped(PATCH, WHAT, "no return");
            return basicClass;
        }
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && LOGGER.equals(((MethodInsnNode) insn).owner) && "warn".equals(((MethodInsnNode) insn).name)
                    && WARN.equals(((MethodInsnNode) insn).desc)) {
                // "Couldn't find resource table": the logger, the text and the id are on the stack already.
                m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "warnMissing", "(L" + LOGGER + ";" + WARN.substring(1), false));
            }
        }
        for (AbstractInsnNode ret : returns) {
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "orPack", "(" + TABLE + ID + ")" + TABLE, false));
            m.instructions.insertBefore(ret, hook);
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
