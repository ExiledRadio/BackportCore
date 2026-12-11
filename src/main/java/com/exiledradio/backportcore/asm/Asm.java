package com.exiledradio.backportcore.asm;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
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
 * Core's own patches' bookkeeping (each patch's state, which classes were patched, the hook classes) and their
 * call and constant rewrites. The plain helpers (reading and writing classes, matching members by MCP or SRG name)
 * are {@link AsmUtil}, which the backports' transformers use too.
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
        boolean first = !"applied".equals(STATE.put(patch, "applied"));
        String c = record(patch);
        // A patch that reaches many classes (every structure generator, every enchantment) logs once; the rest at debug.
        if (first) {
            LOG.info("{} {}: patched.", patch, what);
        } else {
            LOG.debug("{} {}: patched ({}).", patch, what, c);
        }
    }

    static void skipped(String patch, String what, String why) {
        STATE.put(patch, why);
        SKIPPED.put(patch, new String[]{record(patch), what, why});
        LOG.warn("{} {}: {}; patch skipped, vanilla behavior kept.", patch, what, why);
    }

    static boolean named(String actual, String mcp, String srg) {
        return AsmUtil.named(actual, mcp, srg);
    }

    static ClassNode read(byte[] bytes) {
        ClassNode node = AsmUtil.read(bytes);
        if (node.name != null) {
            READING.set(node.name.replace('/', '.'));
        }
        return node;
    }

    /** Writes a class whose patches only add straight-line code: the existing frames stay valid. */
    static byte[] write(ClassNode node) {
        return AsmUtil.write(node);
    }

    /** @return the one non-bridge method with this name and descriptor, or null */
    static MethodNode method(ClassNode node, String mcp, String srg, String desc) {
        return AsmUtil.uniqueMethod(node, mcp, srg, desc);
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
        return AsmUtil.constants(method, constant);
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

    /** Calls to a private method of the class itself, by {@code INVOKESPECIAL} or {@code INVOKEVIRTUAL} ({@link AsmUtil#privateCalls}). */
    static List<MethodInsnNode> privateCalls(MethodNode method, String owner, String mcp, String srg, String desc) {
        return AsmUtil.privateCalls(method, owner, mcp, srg, desc);
    }

    /** @return every call in the method with this opcode, name and descriptor (any owner when owner is null) */
    static List<MethodInsnNode> calls(MethodNode method, int opcode, String owner, String mcp, String srg, String desc) {
        return AsmUtil.calls(method, opcode, owner, mcp, srg, desc);
    }
}
