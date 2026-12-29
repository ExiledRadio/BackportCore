package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The sky's color and the clouds' height go through the fog pipeline's steps (docs/PATCHES.md), so that a version can
 * change them. The calls stay in place and their results pass through {@code PresentationHooks}, for other mods' mixins.
 * <ul>
 *   <li>P15 {@code RenderGlobal}: {@code renderSky}'s {@code world.getSkyColor(entity, partialTicks)} and the
 *       {@code provider.getCloudHeight()} call in each of {@code renderClouds} and {@code renderCloudsFancy}.</li>
 *   <li>P16 {@code EntityRenderer}: {@code updateFogColor}'s {@code getSkyColor} call and {@code renderWorldPass}'s two
 *       {@code 128.0D} cloud-layer comparisons (whether the camera is above the clouds).</li>
 * </ul>
 * A class whose shape is not the expected one is left unchanged (logged), never half-patched.
 */
public final class SkyColorTransformer implements IClassTransformer {

    private static final String SKY_DESC = "(Lnet/minecraft/entity/Entity;F)Lnet/minecraft/util/math/Vec3d;";
    private static final String SKY_HOOK = "(Lnet/minecraft/util/math/Vec3d;F)Lnet/minecraft/util/math/Vec3d;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.RenderGlobal":
                return renderGlobal(basicClass);
            case "net.minecraft.client.renderer.EntityRenderer":
                return entityRenderer(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] renderGlobal(byte[] bytes) {
        String what = "sky color and cloud height (RenderGlobal)";
        ClassNode node = Asm.read(bytes);
        MethodNode sky = Asm.method(node, "renderSky", "func_174976_a", "(FI)V");
        MethodNode clouds = Asm.method(node, "renderClouds", "func_180447_b", "(FIDDD)V");
        MethodNode fancy = Asm.method(node, "renderCloudsFancy", "func_180445_c", "(FIDDD)V");
        if (sky == null || clouds == null || fancy == null) {
            Asm.skipped("P15", what, "renderSky, renderClouds or renderCloudsFancy not found");
            return bytes;
        }
        String provider = "net/minecraft/world/WorldProvider";
        int s = skyCalls(sky);
        int c1 = Asm.calls(clouds, Opcodes.INVOKEVIRTUAL, provider, "getCloudHeight", "func_76571_f", "()F").size();
        int c2 = Asm.calls(fancy, Opcodes.INVOKEVIRTUAL, provider, "getCloudHeight", "func_76571_f", "()F").size();
        if (s != 1 || c1 != 1 || c2 != 1) {
            Asm.skipped("P15", what, "unexpected shape (" + s + " getSkyColor, " + c1 + "+" + c2 + " getCloudHeight calls)");
            return bytes;
        }
        swapSky(sky);
        for (MethodNode m : new MethodNode[] {clouds, fancy}) {
            Asm.wrapCalls(m, Opcodes.INVOKEVIRTUAL, provider, "getCloudHeight", "func_76571_f", "()F", "cloudHeight", "(F)F");
        }
        Asm.applied("P15", what);
        return Asm.write(node);
    }

    private static byte[] entityRenderer(byte[] bytes) {
        String what = "fog's sky color and the cloud layer (EntityRenderer)";
        ClassNode node = Asm.read(bytes);
        MethodNode fog = Asm.method(node, "updateFogColor", "func_78466_h", "(F)V");
        MethodNode pass = Asm.method(node, "renderWorldPass", "func_175068_a", "(IFJ)V");
        if (fog == null || pass == null) {
            Asm.skipped("P16", what, "updateFogColor or renderWorldPass not found");
            return bytes;
        }
        int s = skyCalls(fog);
        int layer = Asm.constants(pass, 128.0D).size();
        if (s != 1 || layer != 2) {
            Asm.skipped("P16", what, "unexpected shape (" + s + " getSkyColor calls, " + layer + " cloud-layer constants)");
            return bytes;
        }
        swapSky(fog);
        Asm.wrapConstants(pass, 128.0D, "cloudLayer", "(D)D");
        Asm.applied("P16", what);
        return Asm.write(node);
    }

    private static int skyCalls(MethodNode m) {
        return Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "getSkyColor", "func_72833_a", SKY_DESC).size();
    }

    private static int swapSky(MethodNode m) {
        // Wrapped after the call (renderSky's and updateFogColor's float partialTicks is local 1), so mixins keep it.
        return Asm.wrapCalls(m, Opcodes.INVOKEVIRTUAL, null, "getSkyColor", "func_72833_a", SKY_DESC, "skyColor", SKY_HOOK, 1);
    }
}
