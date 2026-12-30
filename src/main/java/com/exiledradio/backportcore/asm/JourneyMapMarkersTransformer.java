package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P274: JourneyMap 6 cuts an icon out of {@code textures/map/map_icons.png} for every {@code MapDecoration.Type}.
 * That sheet has 16 places, and the types the backports add ({@code map.MapIcons}) have their own sprites, so with
 * enough of them it read past the sheet's end. The exception ended its start-up step before the minimap was built; the
 * minimap was then first built by the HUD, where building it asks for it, without end (StackOverflowError in every
 * world). It now goes through the types that are on the sheet: {@code TextureCache}'s {@code MapDecoration.Type.values()}
 * becomes {@code MapIcons.onSheet()}.
 */
public final class JourneyMapMarkersTransformer implements IClassTransformer {

    static final String PATCH = "P274";
    private static final String WHAT = "JourneyMap's marker icons (TextureCache)";
    private static final String TYPE = "net/minecraft/world/storage/MapDecoration$Type";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!"journeymap.client.texture.TextureCache".equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            changed |= sheet(m);
        }
        if (!changed) {
            return basicClass; // JourneyMap 5 has no such icons
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static boolean sheet(MethodNode m) {
        boolean reads = false;
        MethodInsnNode values = null;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof LdcInsnNode && "textures/map/map_icons.png".equals(((LdcInsnNode) n).cst)) {
                reads = true;
            } else if (n instanceof MethodInsnNode && ((MethodInsnNode) n).owner.equals(TYPE)
                    && ((MethodInsnNode) n).name.equals("values")) {
                values = (MethodInsnNode) n;
            }
        }
        if (!reads || values == null) {
            return false;
        }
        m.instructions.set(values, new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/map/MapIcons",
                "onSheet", "()[L" + TYPE + ";", false));
        return true;
    }
}
