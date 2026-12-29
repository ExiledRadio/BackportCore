package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P73 (docs/PATCHES.md): 1.19.4's Damage Tilt option. {@code EntityRenderer.hurtCameraEffect}'s one {@code 14.0F}
 * (the tilt in degrees) becomes {@code damageTilt(14.0F)} of {@code presentation.versions.LookHooks}: a value in and a value
 * out, so the frames stay valid.
 *
 * <p>Until Core 1.4.7 this was Wild Update Backport's own patch. While an older jar of it, which still patches the
 * method itself, is on the class path, the patch is left to that jar ({@link OlderBackports}).
 */
public final class DamageTiltTransformer implements IClassTransformer {

    private static final String HOOKS = "com/exiledradio/backportcore/presentation/versions/LookHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.EntityRenderer":
                return OlderBackports.has(OlderBackports.WILD_UPDATE, "P73") ? basicClass : damageTilt(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] damageTilt(byte[] bytes) {
        String what = "damage tilt (EntityRenderer.hurtCameraEffect)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "hurtCameraEffect", "func_78482_e", "(F)V");
        List<LdcInsnNode> tilt = m == null ? null : Asm.constants(m, 14.0F);
        if (tilt == null || tilt.size() != 1) {
            Asm.skipped("P73", what, m == null ? "method not found" : tilt.size() + " constants 14.0");
            return bytes;
        }
        m.instructions.insert(tilt.get(0), hook("damageTilt", "(F)F"));
        Asm.applied("P73", what);
        return Asm.write(node);
    }

    private static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }
}
