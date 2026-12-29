package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P361 (docs/PATCHES.md): the start of the game as the Forge of the version it looks like shows it. In the loop of
 * Forge's splash thread ({@code SplashProgress$2.run}, the same in Cleanroom) {@code ForgeStartScreen.frame()} is called
 * after the last thing Forge draws, just before it takes its {@code mutex} to show the picture. Only a call is added, so
 * the frames stay valid; the class is Forge's, with the same names in every environment.
 */
public final class StartScreenTransformer implements IClassTransformer {

    static final String PATCH = "P361";
    private static final String WHAT = "start screen (SplashProgress$2.run)";
    private static final String SPLASH = "net/minecraftforge/fml/client/SplashProgress";
    private static final String HOOK = "com/exiledradio/backportcore/presentation/client/start/ForgeStartScreen";

    private static volatile String foreign;

    /** @return whose drawing another mod had put into Forge's screen before this patch, or null; its screen stays (PackScreen) */
    public static String foreignDrawing() {
        return foreign;
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraftforge.fml.client.SplashProgress$2".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode run = Asm.method(node, "run", "run", "()V");
        foreign = run == null ? null : foreignCall(run);
        if (foreign != null) {
            return basicClass; // meant so: PackScreen logs it
        }
        AbstractInsnNode last = run == null ? null : lastDrawing(run);
        if (last == null) {
            Asm.skipped(PATCH, WHAT, "the end of its drawing was not found");
            return basicClass;
        }
        run.instructions.insert(last, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "frame", "()V", false));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static String foreignCall(MethodNode run) {
        for (AbstractInsnNode insn : run.instructions.toArray()) {
            if (insn instanceof MethodInsnNode) {
                String owner = ((MethodInsnNode) insn).owner;
                if (!owner.startsWith("net/minecraft") && !owner.startsWith("org/lwjgl") && !owner.startsWith("java") && !owner.startsWith("com/cleanroommc/")
                        && !owner.startsWith("org/apache/")) {
                    return owner;
                }
            }
        }
        return null;
    }

    /** The last {@code glDisable} before the first use of {@code SplashProgress.mutex}: it follows the Forge logo. */
    private static AbstractInsnNode lastDrawing(MethodNode run) {
        AbstractInsnNode found = null;
        for (AbstractInsnNode insn : run.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.GETSTATIC && SPLASH.equals(((FieldInsnNode) insn).owner) && "mutex".equals(((FieldInsnNode) insn).name)) {
                return found;
            }
            if (insn.getOpcode() == Opcodes.INVOKESTATIC && "glDisable".equals(((MethodInsnNode) insn).name)) {
                found = insn;
            }
        }
        return null;
    }
}
