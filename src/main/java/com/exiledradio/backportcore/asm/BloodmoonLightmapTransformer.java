package com.exiledradio.backportcore.asm;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.Loader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P65B: Bloodmoon's lightmap tint on an {@code updateLightmap} whose locals are not where Bloodmoon expects them.
 *
 * <p>Bloodmoon (lumien) puts {@code r = ClientBloodmoonHandler.INSTANCE.manipulateRed(i, r)} (and green, blue) after the
 * method's first {@code istore 23}, with red, green and blue in slots 21, 22 and 23: Forge's compile. Cleanroom's
 * compile has them in 23, 24 and 25, so Bloodmoon reads a float as an int and the class fails to verify
 * ({@code VerifyError: Bad local variable type}, the game crashes at startup). Registered after every coremod's
 * transformer, this finds the three colors where the method packs them into {@code lightmapColors[i]}
 * ({@code 0xFF000000 | r << 16 | g << 8 | b}) and moves Bloodmoon's three calls after the last of their stores, on those
 * slots. Where Bloodmoon got them right it changes nothing.
 */
public final class BloodmoonLightmapTransformer implements IClassTransformer {

    static final String PATCH = "P65B";
    private static final String WHAT = "Bloodmoon's lightmap tint on Cleanroom's updateLightmap";
    private static final String TARGET = "net.minecraft.client.renderer.EntityRenderer";
    private static final String HANDLER = "lumien/bloodmoon/client/ClientBloodmoonHandler";
    private static final String[] CALLS = {"manipulateRed", "manipulateGreen", "manipulateBlue"};

    /** One of Bloodmoon's calls: getstatic INSTANCE, iload i, iload x, invokevirtual, istore x. */
    private static final class Call {
        final AbstractInsnNode[] insns;
        final int color;

        Call(AbstractInsnNode[] insns, int color) {
            this.insns = insns;
            this.color = color;
        }

        int slot() {
            return ((VarInsnNode) insns[2]).var;
        }
    }

    private static final String FOUNDATION = "top.outlands.foundation.TransformerDelegate";
    private static boolean explicit;

    /**
     * Cleanroom (Foundation): an explicit transformer of EntityRenderer, which Foundation runs after the whole chain
     * of transformers, Bloodmoon's included. Called from the coremod: on Cleanroom EntityRenderer loads before mods are
     * built.
     */
    public static void registerEarly() {
        try {
            Class<?> delegate = Class.forName(FOUNDATION, false, BloodmoonLightmapTransformer.class.getClassLoader());
            Class<?> type = Class.forName("top.outlands.foundation.IExplicitTransformer", false, delegate.getClassLoader());
            final BloodmoonLightmapTransformer self = new BloodmoonLightmapTransformer();
            Object proxy = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, args) -> {
                switch (m.getName()) {
                    case "transform":
                        return self.transform(TARGET, TARGET, (byte[]) args[0]);
                    case "getPriority":
                        return 0;
                    case "hashCode":
                        return System.identityHashCode(p);
                    case "equals":
                        return p == args[0];
                    case "toString":
                        return BloodmoonLightmapTransformer.class.getName();
                    default:
                        return null;
                }
            });
            delegate.getMethod("registerExplicitTransformer", type, String[].class).invoke(null, proxy, new String[] {TARGET});
            explicit = true;
        } catch (ClassNotFoundException e) {
            // Not Cleanroom: register() adds it while mods are built.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Asm.LOG.warn("{} {}: could not register with Foundation ({}); trying the plain transformer list later", PATCH, WHAT, e.toString());
        }
    }

    /**
     * Forge: adds this transformer behind every coremod's (Bloodmoon's among them), on the client with Bloodmoon.
     * Called while mods are built: Forge makes EntityRenderer later, in Minecraft.init.
     */
    public static void register() {
        if (explicit || !Loader.isModLoaded("bloodmoon")) {
            return;
        }
        try {
            Launch.classLoader.registerTransformer(BloodmoonLightmapTransformer.class.getName());
        } catch (RuntimeException | LinkageError e) {
            Asm.skipped(PATCH, WHAT, "could not register the transformer (" + e + ")");
        }
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode method = Asm.method(node, "updateLightmap", "func_78472_g", "(F)V");
        if (method == null) {
            return basicClass;
        }
        List<Call> calls = calls(method);
        if (calls.isEmpty()) {
            return basicClass; // Bloodmoon did not patch it
        }
        int[] rgb = new int[3];
        AbstractInsnNode pack = pack(method, rgb);
        if (pack == null || calls.size() != 3) {
            Asm.skipped(PATCH, WHAT, "unexpected shape (no lightmapColors[i] = 0xFF000000 | r << 16 | g << 8 | b, or not 3 calls)");
            return basicClass;
        }
        // The last store of red, green or blue before the packing: the colors are final there.
        AbstractInsnNode last = null;
        Set<Integer> seen = new HashSet<>();
        for (AbstractInsnNode insn = pack.getPrevious(); insn != null && seen.size() < 3; insn = insn.getPrevious()) {
            if (insn.getOpcode() == Opcodes.ISTORE && !isCall(insn, calls)) {
                int var = ((VarInsnNode) insn).var;
                if (var == rgb[0] || var == rgb[1] || var == rgb[2]) {
                    if (last == null) {
                        last = insn;
                    }
                    seen.add(var);
                }
            } else if (insn.getOpcode() < 0 && insn instanceof FrameNode && last == null) {
                break; // a branch target between the stores and the packing: not the straight line this expects
            }
        }
        if (last == null || seen.size() < 3) {
            Asm.skipped(PATCH, WHAT, "unexpected shape (the colors' stores were not found ahead of lightmapColors[i])");
            return basicClass;
        }
        boolean right = true;
        for (Call c : calls) {
            right &= c.slot() == rgb[c.color] && after(c.insns[0], last, pack);
        }
        if (right) {
            return basicClass; // Bloodmoon's own slots fit this compile
        }
        InsnList moved = new InsnList();
        for (int color = 0; color < 3; color++) {
            for (Call c : calls) {
                if (c.color != color) {
                    continue;
                }
                int i = ((VarInsnNode) c.insns[1]).var;
                MethodInsnNode call = (MethodInsnNode) c.insns[3];
                for (AbstractInsnNode insn : c.insns) {
                    method.instructions.remove(insn);
                }
                moved.add(new FieldInsnNode(Opcodes.GETSTATIC, HANDLER, "INSTANCE", "L" + HANDLER + ";"));
                moved.add(new VarInsnNode(Opcodes.ILOAD, i));
                moved.add(new VarInsnNode(Opcodes.ILOAD, rgb[color]));
                moved.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, HANDLER, call.name, call.desc, false));
                moved.add(new VarInsnNode(Opcodes.ISTORE, rgb[color]));
            }
        }
        method.instructions.insert(last, moved);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static List<Call> calls(MethodNode method) {
        List<Call> out = new ArrayList<>();
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.GETSTATIC || !HANDLER.equals(((FieldInsnNode) insn).owner)) {
                continue;
            }
            AbstractInsnNode a = AsmUtil.next(insn);
            AbstractInsnNode x = a == null ? null : AsmUtil.next(a);
            AbstractInsnNode call = x == null ? null : AsmUtil.next(x);
            AbstractInsnNode store = call == null ? null : AsmUtil.next(call);
            if (a == null || a.getOpcode() != Opcodes.ILOAD || x == null || x.getOpcode() != Opcodes.ILOAD
                    || call == null || call.getOpcode() != Opcodes.INVOKEVIRTUAL || !HANDLER.equals(((MethodInsnNode) call).owner)
                    || store == null || store.getOpcode() != Opcodes.ISTORE || ((VarInsnNode) store).var != ((VarInsnNode) x).var) {
                continue;
            }
            for (int color = 0; color < 3; color++) {
                if (CALLS[color].equals(((MethodInsnNode) call).name)) {
                    out.add(new Call(new AbstractInsnNode[] {insn, a, x, call, store}, color));
                }
            }
        }
        return out;
    }

    /**
     * @return the {@code iload r} that starts {@code r << 16 | g << 8 | b} ahead of an {@code iastore} (red, green and
     *         blue's slots into {@code rgb}), or null
     */
    private static AbstractInsnNode pack(MethodNode method, int[] rgb) {
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.IASTORE) {
                continue;
            }
            AbstractInsnNode[] p = new AbstractInsnNode[11];
            AbstractInsnNode at = insn;
            boolean ok = true;
            for (int k = 0; k < p.length && ok; k++) {
                at = AsmUtil.previous(at);
                p[k] = at;
                ok = at != null;
            }
            // Backwards: ior, iload b, ior, ishl, 8, iload g, ior, ishl, 16, iload r, (0xFF000000)
            if (!ok || p[0].getOpcode() != Opcodes.IOR || p[1].getOpcode() != Opcodes.ILOAD || p[2].getOpcode() != Opcodes.IOR
                    || p[3].getOpcode() != Opcodes.ISHL || !Integer.valueOf(8).equals(AsmUtil.intConstant(p[4]))
                    || p[5].getOpcode() != Opcodes.ILOAD || p[6].getOpcode() != Opcodes.IOR || p[7].getOpcode() != Opcodes.ISHL
                    || !Integer.valueOf(16).equals(AsmUtil.intConstant(p[8])) || p[9].getOpcode() != Opcodes.ILOAD) {
                continue;
            }
            rgb[0] = ((VarInsnNode) p[9]).var;
            rgb[1] = ((VarInsnNode) p[5]).var;
            rgb[2] = ((VarInsnNode) p[1]).var;
            // The packing starts with the constant and red's load; the stores come before it.
            AbstractInsnNode start = AsmUtil.previous(p[9]);
            return start != null && start.getOpcode() == Opcodes.LDC ? start : p[9];
        }
        return null;
    }

    private static boolean isCall(AbstractInsnNode insn, List<Call> calls) {
        for (Call c : calls) {
            if (c.insns[4] == insn) {
                return true;
            }
        }
        return false;
    }

    /** @return whether {@code insn} lies between {@code from} and {@code to} */
    private static boolean after(AbstractInsnNode insn, AbstractInsnNode from, AbstractInsnNode to) {
        for (AbstractInsnNode n = from.getNext(); n != null && n != to; n = n.getNext()) {
            if (n == insn) {
                return true;
            }
        }
        return false;
    }
}
