package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P273: a sound file that cannot be opened no longer freezes the game. Paulscode's {@code CodecJOrbis.readAll()}
 * reads until the end of the stream, which a file that was never opened does not reach: the sound thread loops for ever
 * holding the sound system's lock, and the client thread waits for that lock at its next sound. {@code readAll()} now
 * starts with {@code if (!initialized()) return null}, as {@code CodecWav} does. The library then calls
 * {@code cleanup()}, which threw on such a file and ended the sound thread, so every later sound was silent: it now
 * returns at once while there is nothing to clean up ({@code joggStreamState == null}). The library logs that the
 * source was not created and goes on.
 */
public final class UnopenedSoundTransformer implements IClassTransformer {

    static final String PATCH = "P273";
    private static final String WHAT = "sound files that cannot be opened (CodecJOrbis.readAll)";
    private static final String CODEC = "paulscode/sound/codecs/CodecJOrbis";
    private static final String STREAM = "Lcom/jcraft/jogg/StreamState;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!"paulscode.sound.codecs.CodecJOrbis".equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "readAll", "readAll", "()Lpaulscode/sound/SoundBuffer;");
        MethodNode end = Asm.method(node, "cleanup", "cleanup", "()V");
        boolean stream = false;
        for (FieldNode f : node.fields) {
            stream |= f.name.equals("joggStreamState") && f.desc.equals(STREAM);
        }
        if (m == null || end == null || !stream || Asm.method(node, "initialized", "initialized", "()Z") == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        InsnList l = new InsnList();
        l.add(new VarInsnNode(Opcodes.ALOAD, 0));
        l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CODEC, "initialized", "()Z", false));
        guard(node, m, l, Opcodes.IFNE, new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN));
        InsnList c = new InsnList();
        c.add(new VarInsnNode(Opcodes.ALOAD, 0));
        c.add(new FieldInsnNode(Opcodes.GETFIELD, CODEC, "joggStreamState", STREAM));
        guard(node, end, c, Opcodes.IFNONNULL, new InsnNode(Opcodes.RETURN));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** At the method's head: the test, a jump over the way out, the way out. */
    private static void guard(ClassNode node, MethodNode m, InsnList test, int goOn, InsnNode... out) {
        LabelNode on = new LabelNode();
        test.add(new JumpInsnNode(goOn, on));
        for (InsnNode n : out) {
            test.add(n);
        }
        test.add(on);
        if ((node.version & 0xFFFF) >= Opcodes.V1_7) {
            test.add(new FrameNode(Opcodes.F_NEW, 1, new Object[] {CODEC}, 0, new Object[0]));
        }
        m.instructions.insert(test);
    }
}
