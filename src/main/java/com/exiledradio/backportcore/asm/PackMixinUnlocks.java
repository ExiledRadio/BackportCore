package com.exiledradio.backportcore.asm;

import java.lang.reflect.Field;
import java.util.Collection;

/**
 * Pack mixins that lock away a choice the backports need, turned off before late mixins are queued (called from
 * {@link BackportCorePlugin#injectData}, after FermiumBooter's own plugin has read every mod's mixin toggles).
 *
 * <p>RLCraft Dregora: EagleMixins' "Create World Simplification (OTG)" ({@code mixins.eaglemixins.otg.createworldsimplify.json})
 * hides every world type but the DregoraRL preset, so a Caves &amp; Cliffs world (or any other type) can't be made.
 * With Backport Core installed that mixin config is dropped from FermiumBooter's late queue: OTG's world screens
 * show all presets and the vanilla Create World button again. Nothing changes without EagleMixins or FermiumBooter.
 */
final class PackMixinUnlocks {

    static final String[] LATE = {"mixins.eaglemixins.otg.createworldsimplify.json"};

    private PackMixinUnlocks() {
    }

    /**
     * From the coremod's constructor, before any mixin toggle is read: the mixin system drops the config itself
     * (MixinBooter's blacklist, or Cleanroom's config modifier). Later removal through FermiumBooter comes too late
     * where CleanMix has already added the config.
     */
    static void early() {
        for (String config : LATE) {
            try {
                if (LightTakeover.off(config)) {
                    Asm.LOG.info("Pack unlocks: {} switched off early.", config);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Asm.LOG.debug("Pack unlocks: could not switch off {} early ({})", config, e.toString());
            }
        }
    }

    static void apply() {
        Class<?> api;
        try {
            api = Class.forName("fermiumbooter.FermiumRegistryAPI", false, PackMixinUnlocks.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return;
        }
        for (String config : LATE) {
            boolean removed = false;
            // FermiumBooter's own jar (Cleanroom 0.5, Forge): its late queue, read when late mixins are queued.
            try {
                Field f = api.getDeclaredField("lateMixins");
                f.setAccessible(true);
                Object late = f.get(null);
                // A Guava Multimap: removeAll(key) by name, so no Guava type is linked here.
                if (late != null) {
                    Object gone = late.getClass().getMethod("removeAll", Object.class).invoke(late, config);
                    removed = gone instanceof Collection && !((Collection<?>) gone).isEmpty();
                }
            } catch (NoSuchFieldException e) {
                // Cleanroom 0.7's built-in FermiumBooter: no queue field; its removeMixin blacklists the config.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Asm.LOG.warn("Pack unlocks: could not reach FermiumBooter's late mixins ({})", e.toString());
            }
            // Its public API as well: Cleanroom blacklists the config for good, whoever queues it and whenever.
            try {
                api.getMethod("removeMixin", String.class).invoke(null, config);
                removed = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Asm.LOG.debug("Pack unlocks: FermiumBooter's removeMixin unavailable ({})", e.toString());
            }
            if (removed) {
                Asm.LOG.info("Pack unlocks: {} turned off, every world type can be picked.", config);
            }
        }
    }
}
