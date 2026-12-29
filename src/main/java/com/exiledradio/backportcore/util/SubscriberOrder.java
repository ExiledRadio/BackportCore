package com.exiledradio.backportcore.util;

import net.minecraftforge.fml.common.discovery.ASMDataTable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Patch P121's hook: the {@code @Mod.EventBusSubscriber} classes FML registers for a mod, sorted by class name, so
 * their registry events (and so each new world's numeric block and item ids) come in the same order on every start.
 * Loaded while mods are constructed: no Minecraft classes here.
 */
public final class SubscriberOrder {

    private SubscriberOrder() {
    }

    public static Iterator<?> sorted(Set<?> subscribers) {
        try {
            List<Object> out = new ArrayList<Object>(subscribers);
            out.sort(Comparator.comparing(SubscriberOrder::key));
            return out.iterator();
        } catch (Throwable t) {
            // The order they came in, then.
            return subscribers.iterator();
        }
    }

    private static String key(Object data) {
        if (data instanceof ASMDataTable.ASMData) {
            ASMDataTable.ASMData asm = (ASMDataTable.ASMData) data;
            return asm.getClassName() + '#' + asm.getObjectName();
        }
        return String.valueOf(data);
    }
}
