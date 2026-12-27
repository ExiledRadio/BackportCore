package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P470 (docs/PATCHES.md), on Android launchers only: the start's window drawn by the game's own thread between two
 * pieces of its work ({@code MainThreadStart}). Forge's steps are too far apart for a picture that moves, so every class
 * the game loads or Forge looks through and every ResourceLocation and ItemStack made asks too ({@link StartTick#poll}). Only calls are added.
 */
public final class StartTickTransformer implements IClassTransformer {

    static final String PATCH = "P470";
    private static final String START = "com/exiledradio/backportcore/presentation/client/start/MainThreadStart";
    private static final String TICK = "com/exiledradio/backportcore/asm/StartTick";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!StartTick.ANDROID || basicClass == null) {
            return basicClass;
        }
        StartTick.poll();
        if ("net.minecraftforge.fml.client.FMLClientHandler".equals(transformedName)) {
            return first(basicClass, "Forge's steps", new String[][] {{"processWindowMessages", "step"}});
        }
        if ("net.minecraftforge.fml.client.SplashProgress".equals(transformedName)) {
            return splash(basicClass);
        }
        if ("net.minecraftforge.fml.common.discovery.ASMDataTable$ModContainerPredicate".equals(transformedName)) {
            return annotations(basicClass);
        }
        if ("net.minecraft.util.ResourceLocation".equals(transformedName) || "net.minecraft.item.ItemStack".equals(transformedName)
                || "net.minecraftforge.fml.common.discovery.asm.ASMModParser".equals(transformedName)) {
            ClassNode node = Asm.read(basicClass);
            for (MethodNode m : node.methods) {
                if ("<init>".equals(m.name)) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == Opcodes.RETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, TICK, "poll", "()V", false));
                        }
                    }
                }
            }
            Asm.applied(PATCH, transformedName);
            return Asm.write(node);
        }
        return basicClass;
    }

    /** Forge asks this of every annotation of every mod, for each mod: seconds without a class loaded, in a large pack. */
    private static byte[] annotations(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        for (MethodNode m : node.methods) {
            if ("apply".equals(m.name) && m.desc.contains("ASMData;")) {
                m.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, TICK, "poll", "()V", false));
            }
        }
        return Asm.write(node);
    }

    /** Calls the window's method (second) at the start of Forge's (first). */
    private static byte[] first(byte[] bytes, String what, String[][] methods) {
        ClassNode node = Asm.read(bytes);
        call(node, what, methods);
        return Asm.write(node);
    }

    private static void call(ClassNode node, String what, String[][] methods) {
        for (String[] pair : methods) {
            boolean found = false;
            for (MethodNode m : node.methods) {
                if (m.name.equals(pair[0])) {
                    m.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, START, pair[1], "()V", false));
                    found = true;
                }
            }
            if (found) {
                Asm.applied(PATCH, what);
            } else {
                Asm.skipped(PATCH, what, pair[0] + " was not found");
            }
        }
    }

    private static byte[] splash(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        call(node, "SplashProgress", new String[][] {{"pause", "pause"}, {"resume", "resume"}, {"clearVanillaResources", "stop"}});
        // The game's own Mojang picture would show between two of the window's.
        for (MethodNode m : node.methods) {
            if ("drawVanillaScreen".equals(m.name)) {
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals("net/minecraft/client/Minecraft")
                            && Asm.named(((MethodInsnNode) insn).name, "drawSplashScreen", "func_180510_a")) {
                        m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, START, "vanillaScreen",
                                "(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/renderer/texture/TextureManager;)V", false));
                    }
                }
            }
        }
        return Asm.write(node);
    }
}
