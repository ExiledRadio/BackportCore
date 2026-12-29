package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P165 (docs/PATCHES.md): today's score number formats and score display names on clients with Core
 * ({@code mcfunction.client.ScoreDraw}).
 * <ul>
 *     <li>{@code GuiIngame.renderScoreboard}: {@code if (ScoreDraw.sidebar(this, objective, res)) return;} at the head;</li>
 *     <li>{@code GuiPlayerTabOverlay.drawScoreboardValues}: {@code if (ScoreDraw.tab(this, ...)) return;} at the head;</li>
 *     <li>{@code RenderPlayer.renderEntityName}: the below-name score's {@code renderLivingLabel} call becomes
 *     {@code ScoreDraw.belowName(this, ...)}, same arguments (the stack is unchanged).</li>
 * </ul>
 * Each hook leaves an objective without today's extras to 1.12.2.
 */
public final class ScoreDrawTransformer implements IClassTransformer {

    static final String PATCH = "P165";
    private static final String HOOK = "com/exiledradio/backportcore/mcfunction/client/ScoreDraw";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.gui.GuiIngame":
                return sidebar(basicClass);
            case "net.minecraft.client.gui.GuiPlayerTabOverlay":
                return tab(basicClass);
            case "net.minecraft.client.renderer.entity.RenderPlayer":
                return belowName(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] sidebar(byte[] bytes) {
        String what = "score formats in the sidebar (GuiIngame.renderScoreboard)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "renderScoreboard", "func_180475_a",
                "(Lnet/minecraft/scoreboard/ScoreObjective;Lnet/minecraft/client/gui/ScaledResolution;)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "renderScoreboard not found");
            return bytes;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new VarInsnNode(Opcodes.ALOAD, 2));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "sidebar",
                "(Lnet/minecraft/client/gui/GuiIngame;Lnet/minecraft/scoreboard/ScoreObjective;Lnet/minecraft/client/gui/ScaledResolution;)Z", false));
        InsnList body = new InsnList();
        body.add(new InsnNode(Opcodes.RETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped(PATCH, what, "renderScoreboard starts on a frame");
            return bytes;
        }
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static byte[] tab(byte[] bytes) {
        String what = "score formats in the tab list (GuiPlayerTabOverlay.drawScoreboardValues)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "drawScoreboardValues", "func_175247_a",
                "(Lnet/minecraft/scoreboard/ScoreObjective;ILjava/lang/String;IILnet/minecraft/client/network/NetworkPlayerInfo;)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "drawScoreboardValues not found");
            return bytes;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new VarInsnNode(Opcodes.ILOAD, 2));
        test.add(new VarInsnNode(Opcodes.ALOAD, 3));
        test.add(new VarInsnNode(Opcodes.ILOAD, 4));
        test.add(new VarInsnNode(Opcodes.ILOAD, 5));
        test.add(new VarInsnNode(Opcodes.ALOAD, 6));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "tab",
                "(Lnet/minecraft/client/gui/GuiPlayerTabOverlay;Lnet/minecraft/scoreboard/ScoreObjective;ILjava/lang/String;II"
                        + "Lnet/minecraft/client/network/NetworkPlayerInfo;)Z", false));
        InsnList body = new InsnList();
        body.add(new InsnNode(Opcodes.RETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped(PATCH, what, "drawScoreboardValues starts on a frame");
            return bytes;
        }
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static byte[] belowName(byte[] bytes) {
        String what = "score formats below names (RenderPlayer.renderEntityName)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "renderEntityName", "func_188296_a",
                "(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDLjava/lang/String;D)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "renderEntityName not found");
            return bytes;
        }
        String desc = "(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V";
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/client/renderer/entity/RenderPlayer",
                "renderLivingLabel", "func_147906_a", desc);
        if (calls.size() != 1) {
            Asm.skipped(PATCH, what, calls.size() + " calls of renderLivingLabel");
            return bytes;
        }
        m.instructions.set(calls.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "belowName",
                "(Lnet/minecraft/client/renderer/entity/Render;Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V", false));
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
