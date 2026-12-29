package com.exiledradio.backportcore.light;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.Arrays;

import com.exiledradio.backportcore.BackportCore;

/** For tests: logs the light checks and writes of the blocks named in {@code -Dbackportcore.lightTrace=x,y,z;x,y,z}. */
final class LightTrace {

    private static final LongOpenHashSet TRACED = parse(System.getProperty("backportcore.lightTrace"));
    /** Whether any block is traced: call sites build their message only then. */
    static final boolean ON = !TRACED.isEmpty();

    private LightTrace() {
    }

    static void log(String what, long p, Object... more) {
        if (TRACED.contains(p)) {
            BackportCore.LOGGER.info("Light trace {},{},{} {} {}", LightPos.x(p), LightPos.y(p), LightPos.z(p), what,
                    Arrays.toString(more));
        }
    }

    private static LongOpenHashSet parse(String s) {
        LongOpenHashSet set = new LongOpenHashSet();
        if (s != null) {
            for (String one : s.split(";")) {
                String[] a = one.split(",");
                set.add(LightPos.pack(Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim())));
            }
        }
        return set;
    }
}
