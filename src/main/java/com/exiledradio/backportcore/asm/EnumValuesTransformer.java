package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Patch P472 (docs/PATCHES.md): banner patterns and map markers added while the game runs are in {@code values()}.
 *
 * <p>Java keeps an enum's constants in a private field, {@code $VALUES}, and Forge's {@code EnumHelper.addEnum} puts a longer
 * array into it. The field is final, though, so once {@code values()} has run often enough to be compiled, the compiled code
 * holds the array of that moment and never looks at the field again: a data pack's banner pattern then exists, but no
 * code that asks for all patterns finds it. Without {@code final} the compiled code reads the field each time.
 *
 * <p>Only enums that Core adds to late are changed. Those it adds to before the game has started, such as the click actions of
 * chat, are not asked for their values often enough by then.
 */
public final class EnumValuesTransformer implements IClassTransformer {

    static final String PATCH = "P472";
    private static final String WHAT = "constants added late";
    private static final Set<String> TARGETS = new HashSet<String>(Arrays.asList(
            "net.minecraft.tileentity.BannerPattern",
            "net.minecraft.world.storage.MapDecoration$Type"));

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGETS.contains(transformedName)) {
            return basicClass;
        }
        String what = WHAT + " (" + transformedName.substring(transformedName.lastIndexOf('.') + 1) + ")";
        ClassNode node = Asm.read(basicClass);
        FieldNode values = values(node);
        if (values == null) {
            Asm.skipped(PATCH, what, "no field $VALUES");
            return basicClass;
        }
        // EnumHelper finds the field by its name first, so it does not mind that the field is no longer final.
        values.access &= ~Opcodes.ACC_FINAL;
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static FieldNode values(ClassNode node) {
        for (FieldNode field : node.fields) {
            if ("$VALUES".equals(field.name) && field.desc.equals("[L" + node.name + ";")) {
                return field;
            }
        }
        return null;
    }
}
