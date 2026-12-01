package com.exiledradio.backportcore.asm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * The helpers the family's coremod transformers share (Core's own and every backport's), since Core 1.6.0.
 *
 * <p>Members are matched by their development (MCP) or production (SRG) name plus descriptor, never by position. In
 * production FML has already renamed every Minecraft member to its SRG name when a transformer sorted after its
 * deobfuscation transformer runs, and class names are the readable ones in both.
 *
 * <p>A backport's transformer can call this while it runs: FML puts every coremod jar on the launch class path while
 * it discovers coremods, before any coremod's transformer is registered, so the order the jars sort in does not
 * matter. This package is one of Core's transformer exclusions, so loading it never runs a transformer, and nothing
 * here loads a class. A backport's loading plugin checks for {@link #RESOURCE} first and registers no transformer when
 * an older Core is installed, so FML can show its missing-dependency screen instead of failing on the first patched
 * class.
 */
public final class AsmUtil {

    /** This class as a class-path resource: a loading plugin asks for it without loading it. */
    public static final String RESOURCE = "com/exiledradio/backportcore/asm/AsmUtil.class";

    private AsmUtil() {
    }

    /** @return true when this name is the MCP or the SRG name */
    public static boolean named(String actual, String mcp, String srg) {
        return mcp.equals(actual) || srg.equals(actual);
    }

    public static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    /**
     * Writes a class back computing the maximum stack and locals but not the frames: computing frames would load
     * classes from inside a transformer. A patch that adds a jump adds the frame its target needs
     * ({@link #ifAtHead}, {@link #headReturnIf}); any other patch must leave the existing frames valid.
     */
    public static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** @return the first method with this name and descriptor, or null */
    public static MethodNode method(ClassNode node, String mcp, String srg, String desc) {
        for (MethodNode m : node.methods) {
            if (named(m.name, mcp, srg) && desc.equals(m.desc)) {
                return m;
            }
        }
        return null;
    }

    /** @return the one non-bridge method with this name and descriptor, or null when there is none or more than one */
    public static MethodNode uniqueMethod(ClassNode node, String mcp, String srg, String desc) {
        MethodNode found = null;
        for (MethodNode m : node.methods) {
            if (named(m.name, mcp, srg) && desc.equals(m.desc) && (m.access & Opcodes.ACC_BRIDGE) == 0) {
                if (found != null) {
                    return null;
                }
                found = m;
            }
        }
        return found;
    }

    /** @return true for a call of this name and descriptor, through any owner */
    public static boolean isCall(AbstractInsnNode insn, String mcp, String srg, String desc) {
        if (!(insn instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        return named(call.name, mcp, srg) && desc.equals(call.desc);
    }

    /** @return true for a call to {@code owner.(mcp|srg)desc} */
    public static boolean isCall(AbstractInsnNode insn, String owner, String mcp, String srg, String desc) {
        return isCall(insn, mcp, srg, desc) && owner.equals(((MethodInsnNode) insn).owner);
    }

    /** @return true for a field instruction with this opcode, name and descriptor */
    public static boolean isField(AbstractInsnNode insn, int opcode, String mcp, String srg, String desc) {
        if (!(insn instanceof FieldInsnNode) || insn.getOpcode() != opcode) {
            return false;
        }
        FieldInsnNode field = (FieldInsnNode) insn;
        return named(field.name, mcp, srg) && desc.equals(field.desc);
    }

    /** @return every call in the method with this name and descriptor, with any opcode and owner */
    public static List<MethodInsnNode> calls(MethodNode method, String mcp, String srg, String desc) {
        List<MethodInsnNode> out = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (isCall(insn, mcp, srg, desc)) {
                out.add((MethodInsnNode) insn);
            }
        }
        return out;
    }

    /** @return every call in the method with this opcode, name and descriptor (any owner when owner is null) */
    public static List<MethodInsnNode> calls(MethodNode method, int opcode, String owner, String mcp, String srg, String desc) {
        List<MethodInsnNode> out = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && insn.getOpcode() == opcode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if ((owner == null || owner.equals(call.owner)) && named(call.name, mcp, srg) && desc.equals(call.desc)) {
                    out.add(call);
                }
            }
        }
        return out;
    }

    /**
     * Calls to a private method of the class itself. Java 8's javac calls one with {@code INVOKESPECIAL}, Java 11's
     * and later with {@code INVOKEVIRTUAL} (nestmates, JEP 181), and Cleanroom's patched classes are compiled by a
     * modern javac, so both count.
     */
    public static List<MethodInsnNode> privateCalls(MethodNode method, String owner, String mcp, String srg, String desc) {
        List<MethodInsnNode> out = calls(method, Opcodes.INVOKESPECIAL, owner, mcp, srg, desc);
        out.addAll(calls(method, Opcodes.INVOKEVIRTUAL, owner, mcp, srg, desc));
        return out;
    }

    /** @return every {@code LDC} of exactly this constant in the method */
    public static List<LdcInsnNode> constants(MethodNode method, Object constant) {
        List<LdcInsnNode> out = new ArrayList<LdcInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof LdcInsnNode && constant.equals(((LdcInsnNode) insn).cst)) {
                out.add((LdcInsnNode) insn);
            }
        }
        return out;
    }

    /** @return the previous real instruction (skipping labels, line numbers and frames), or null */
    public static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode p = insn.getPrevious();
        while (p != null && p.getOpcode() < 0) {
            p = p.getPrevious();
        }
        return p;
    }

    /** @return the next real instruction (skipping labels, line numbers and frames), or null */
    public static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode n = insn.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    /** @return the int an {@code ICONST}, {@code BIPUSH} or {@code SIPUSH} pushes, or null for anything else (or null) */
    public static Integer intConstant(AbstractInsnNode insn) {
        if (insn == null) {
            return null;
        }
        int op = insn.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) {
            return op - Opcodes.ICONST_0;
        }
        if (insn instanceof IntInsnNode && (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH)) {
            return ((IntInsnNode) insn).operand;
        }
        return null;
    }

    /**
     * Puts {@code if (hook(args...)) return [value];} at the head of a method: the loads, the static call, a jump over
     * the return to a new label carrying an {@code F_SAME} frame (the method's first frame, nothing changed yet).
     *
     * @param loads the ALOAD/ILOAD instructions for the hook's arguments
     * @param ret   the return to take when the hook says true (RETURN, or ICONST_1 + IRETURN)
     */
    public static void headReturnIf(MethodNode m, InsnList loads, String owner, String name, String desc, InsnList ret) {
        InsnList head = new InsnList();
        head.add(loads);
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, desc, false));
        LabelNode go = new LabelNode();
        head.add(new JumpInsnNode(Opcodes.IFEQ, go));
        head.add(ret);
        head.add(go);
        head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(head);
    }

    /**
     * Puts {@code if (<test>) { <body> }} at the very start of a method: {@code test} leaves one int on the stack,
     * {@code body} must end in a return. The rest of the method is untouched.
     *
     * <p>The jump lands on the method's first original instruction with the method's entry frame, which an
     * {@code F_SAME} frame describes exactly (no locals but the arguments, an empty stack). Frames already in the
     * method are relative to the one before them, and this one equals the implicit entry frame, so they stay right.
     * Classes older than Java 6 carry no frames, so none is added to them.
     *
     * @return false, changing nothing, when the method already starts on a frame (two frames at one offset)
     */
    public static boolean ifAtHead(ClassNode owner, MethodNode m, InsnList test, InsnList body) {
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null && i.getOpcode() < 0; i = i.getNext()) {
            if (i instanceof FrameNode) {
                return false;
            }
        }
        LabelNode vanilla = new LabelNode();
        InsnList head = new InsnList();
        head.add(test);
        head.add(new JumpInsnNode(Opcodes.IFEQ, vanilla));
        head.add(body);
        head.add(vanilla);
        if ((owner.version & 0xFFFF) >= Opcodes.V1_6) {
            head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        }
        m.instructions.insert(head);
        return true;
    }

    /**
     * {@code if (hooks.active()) { <body> }} at the very start of a method ({@link #ifAtHead}): with the switch off the
     * method runs as before.
     */
    public static boolean guardAtHead(ClassNode owner, MethodNode m, String hooks, InsnList body) {
        return guardAtHead(owner, m, hooks, "active", body);
    }

    /** {@link #guardAtHead(ClassNode, MethodNode, String, InsnList)} with a switch method of another name. */
    public static boolean guardAtHead(ClassNode owner, MethodNode m, String hooks, String active, InsnList body) {
        InsnList test = new InsnList();
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, hooks, active, "()Z", false));
        return ifAtHead(owner, m, test, body);
    }
}
