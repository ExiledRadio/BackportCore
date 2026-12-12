package com.exiledradio.backportcore.mcfunction;

import net.minecraft.util.ResourceLocation;

import java.util.Arrays;

/** Self-test access: runs lines as a function (not loaded from a pack) from a source. */
public final class FunctionTestAccess {

    private FunctionTestAccess() {
    }

    public static boolean call(Source source, String... lines) throws Exception {
        Engine e = Engine.get();
        McFunction f = McFunction.parse(new ResourceLocation("bcst_chat", "lines"), Arrays.asList(lines), e);
        return !Exec.call(e, f, source, null).failed;
    }
}
