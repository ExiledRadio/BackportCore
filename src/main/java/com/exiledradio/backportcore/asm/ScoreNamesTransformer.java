package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P182 (docs/PATCHES.md): score holder names of any length, as today's game allows (1.12.2 capped them at 40).
 * Data packs keep scores on fake players named after advancement ids ({@code blazeandcave:adventure/do_you_want_to_trade}).
 * <ul>
 * <li>{@code Scoreboard.getOrCreateScore}: its {@code 40} becomes {@code Integer.MAX_VALUE}.</li>
 * <li>{@code ScoreboardSaveData.readScores}: its {@code if (name.length() > 40) name = name.substring(0, 40)} compares
 * with {@code Integer.MAX_VALUE} (both constants change; the cut never runs), so scoreboard.dat keeps long names.</li>
 * <li>{@code SPacketUpdateScore.readPacketData}: the name's {@code readString(40)} becomes {@code readString(32767)}, so a
 * client with Core reads a long name instead of dropping the connection.</li>
 * </ul>
 * The stack and the frames stay as they were (one int constant for another).
 */
public final class ScoreNamesTransformer implements IClassTransformer {

    static final String PATCH = "P182";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if ("net.minecraft.scoreboard.Scoreboard".equals(transformedName)) {
            return patch(basicClass, "score holder names: Scoreboard.getOrCreateScore", "getOrCreateScore", "func_96529_a",
                    "(Ljava/lang/String;Lnet/minecraft/scoreboard/ScoreObjective;)Lnet/minecraft/scoreboard/Score;", "-scoreboard",
                    new LdcInsnNode(Integer.MAX_VALUE));
        }
        if ("net.minecraft.scoreboard.ScoreboardSaveData".equals(transformedName)) {
            return patch(basicClass, "score holder names: ScoreboardSaveData.readScores", "readScores", "func_96500_c",
                    "(Lnet/minecraft/nbt/NBTTagList;)V", "-save", null);
        }
        if ("net.minecraft.network.play.server.SPacketUpdateScore".equals(transformedName)) {
            return patch(basicClass, "score holder names: SPacketUpdateScore.readPacketData", "readPacketData", "func_148837_a",
                    "(Lnet/minecraft/network/PacketBuffer;)V", "-packet", new IntInsnNode(Opcodes.SIPUSH, 32767));
        }
        return basicClass;
    }

    private static byte[] patch(byte[] bytes, String what, String mcp, String srg, String desc, String part, AbstractInsnNode with) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(PATCH + part, what, "method not found");
            return bytes;
        }
        List<AbstractInsnNode> forty = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) n).operand == 40) {
                forty.add(n);
            }
        }
        if (with == null ? forty.size() != 2 : forty.size() != 1) {
            Asm.skipped(PATCH + part, what, forty.size() + " constants of 40");
            return bytes;
        }
        for (AbstractInsnNode n : forty) {
            m.instructions.set(n, with != null ? with : new LdcInsnNode(Integer.MAX_VALUE));
        }
        Asm.applied(PATCH + part, what);
        return Asm.write(node);
    }
}
