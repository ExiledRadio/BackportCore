package com.exiledradio.backportcore.asm;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the transformers share: reading and writing classes, and matching a method by its development
 * (MCP) or production (SRG) name. In production FML has already renamed every Minecraft member to its SRG
 * name when these transformers run (they sort after its deobfuscation transformer), and class names are
 * the readable ones in both.
 */
public final class Asm {

    static final Logger LOG = LogManager.getLogger("Backport Core");

    static final String HOOKS = "com/exiledradio/backportcore/pose/MovementHooks";
    static final String CLIENT_HOOKS = "com/exiledradio/backportcore/pose/client/ClientHooks";
    static final String PRESENTATION_HOOKS = "com/exiledradio/backportcore/presentation/client/PresentationHooks";
    static final String WORLDGEN_HOOKS = "com/exiledradio/backportcore/worldgen/WorldgenHooks";

    /** Each patch's state by its id ("P1".."P20"): "applied", or why it was skipped. Read by the self-tests. */
    static final Map<String, String> STATE = new ConcurrentHashMap<String, String>();

    private Asm() {
    }

    /** @return "applied", the reason the patch was skipped, or null if its class has not loaded */
    public static String state(String patch) {
        return STATE.get(patch);
    }

    /** The class the current thread's transformer last read, dotted: set by {@link #read}. */
    private static final ThreadLocal<String> READING = new ThreadLocal<String>();

    /** The patches applied or skipped on each class, dotted name to patch ids (util/CrashCheck reads it). */
    private static final Map<String, java.util.Set<String>> BY_CLASS = new ConcurrentHashMap<String, java.util.Set<String>>();

    /** Each skipped patch's class and reason, by patch id (util/PatchCheck reports them). */
    private static final Map<String, String[]> SKIPPED = new ConcurrentHashMap<String, String[]>();

    /** @return the ids of Core's patches on this class (dotted name), applied or skipped; empty for none */
    public static java.util.Set<String> patchesOn(String className) {
        java.util.Set<String> ids = BY_CLASS.get(className);
        return ids == null ? java.util.Collections.<String>emptySet() : java.util.Collections.unmodifiableSet(ids);
    }

    /** @return every class Core patched (dotted names), applied or skipped */
    public static java.util.Set<String> patchedClasses() {
        return java.util.Collections.unmodifiableSet(BY_CLASS.keySet());
    }

    /** @return each skipped patch: id to {class (dotted, or "unknown"), what, why} */
    public static Map<String, String[]> skippedPatches() {
        return java.util.Collections.unmodifiableMap(SKIPPED);
    }

    private static String record(String patch) {
        String c = READING.get();
        if (c == null) {
            return "unknown";
        }
        java.util.Set<String> ids = BY_CLASS.get(c);
        if (ids == null) {
            ids = java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
            java.util.Set<String> was = BY_CLASS.putIfAbsent(c, ids);
            ids = was == null ? ids : was;
        }
        ids.add(patch);
        return c;
    }

    static void applied(String patch, String what) {
        STATE.put(patch, "applied");
        record(patch);
        LOG.info("{} {}: patched.", patch, what);
    }

    static void skipped(String patch, String what, String why) {
        STATE.put(patch, why);
        SKIPPED.put(patch, new String[]{record(patch), what, why});
        LOG.warn("{} {}: {}; patch skipped, vanilla behavior kept.", patch, what, why);
    }

    static boolean named(String actual, String mcp, String srg) {
        return mcp.equals(actual) || srg.equals(actual);
    }

    static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (node.name != null) {
            READING.set(node.name.replace('/', '.'));
        }
        return node;
    }

    /** Writes a class whose patches only add straight-line code: the existing frames stay valid. */
    static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** @return the one non-bridge method with this name and descriptor, or null */
    static MethodNode method(ClassNode node, String mcp, String srg, String desc) {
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

    /**
     * Changes the owner of every matching call: an instance call becomes a static call of the hook with the same
     * arguments, the receiver first. The stack is the same before and after, and no local is read, so the
     * method's stack map frames stay valid (production classes carry ProGuard's frames).
     *
     * @return how many calls changed
     */
    static int swapCalls(MethodNode method, int opcode, String owner, String mcp, String srg, String desc, String hookName, String hookDesc) {
        List<MethodInsnNode> found = calls(method, opcode, owner, mcp, srg, desc);
        for (MethodInsnNode call : found) {
            method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, PRESENTATION_HOOKS, hookName, hookDesc, false));
        }
        return found.size();
    }

    /**
     * Passes the result of every matching call through a static hook, after the call: the call itself stays in place,
     * so another mod's mixin {@code @Redirect} or {@code @ModifyVariable} on it still finds its target. The hook takes
     * the call's result, then the {@code float} locals listed (loaded with {@code FLOAD}), and returns the result's
     * type, so the stack is the same afterwards and the frames stay valid.
     *
     * @return how many calls were wrapped
     */
    static int wrapCalls(MethodNode method, int opcode, String owner, String mcp, String srg, String desc, String hookName, String hookDesc,
                         int... floatLocals) {
        List<MethodInsnNode> found = calls(method, opcode, owner, mcp, srg, desc);
        for (MethodInsnNode call : found) {
            org.objectweb.asm.tree.InsnList after = new org.objectweb.asm.tree.InsnList();
            for (int local : floatLocals) {
                after.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.FLOAD, local));
            }
            after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PRESENTATION_HOOKS, hookName, hookDesc, false));
            method.instructions.insert(call, after);
        }
        return found.size();
    }

    /** @return every {@code LDC} of exactly this constant in the method */
    static List<org.objectweb.asm.tree.LdcInsnNode> constants(MethodNode method, Object constant) {
        List<org.objectweb.asm.tree.LdcInsnNode> out = new ArrayList<org.objectweb.asm.tree.LdcInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof org.objectweb.asm.tree.LdcInsnNode && constant.equals(((org.objectweb.asm.tree.LdcInsnNode) insn).cst)) {
                out.add((org.objectweb.asm.tree.LdcInsnNode) insn);
            }
        }
        return out;
    }

    /**
     * Passes every {@code LDC} of this constant through a static hook that takes and returns its type (one value
     * in, one out): the stack is the same afterwards and no local is read, so the frames stay valid.
     *
     * @return how many constants were wrapped
     */
    static int wrapConstants(MethodNode method, Object constant, String hookName, String hookDesc) {
        List<org.objectweb.asm.tree.LdcInsnNode> found = constants(method, constant);
        for (org.objectweb.asm.tree.LdcInsnNode ldc : found) {
            method.instructions.insert(ldc, new MethodInsnNode(Opcodes.INVOKESTATIC, PRESENTATION_HOOKS, hookName, hookDesc, false));
        }
        return found.size();
    }

    /** @return every call in the method with this opcode, name and descriptor (any owner when owner is null) */
    /**
     * Calls to a private method of the class itself. Java 8's javac calls one with {@code INVOKESPECIAL}, Java 11's
     * and later with {@code INVOKEVIRTUAL} (nestmates, JEP 181), and Cleanroom's patched classes are compiled by a
     * modern javac, so both count.
     */
    static List<MethodInsnNode> privateCalls(MethodNode method, String owner, String mcp, String srg, String desc) {
        List<MethodInsnNode> out = calls(method, Opcodes.INVOKESPECIAL, owner, mcp, srg, desc);
        out.addAll(calls(method, Opcodes.INVOKEVIRTUAL, owner, mcp, srg, desc));
        return out;
    }

    static List<MethodInsnNode> calls(MethodNode method, int opcode, String owner, String mcp, String srg, String desc) {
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
}
