package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Until {@link MojangAssets} has fetched them, the backports' sound files that only Mojang's servers supply are
 * missing, and 1.12.2 warns once per file ("File ... does not exist, cannot add it to event ...") and per play of an
 * event left with no sound. Those lines are counted instead, and {@link #report} says it once.
 */
@SideOnly(Side.CLIENT)
final class MissingSoundLog extends AbstractFilter {

    private static final AtomicInteger FILES = new AtomicInteger();
    /** The last sound load skipped files Core fetches. */
    private static volatile boolean missing;

    private MissingSoundLog() {
        super(Result.NEUTRAL, Result.NEUTRAL);
    }

    static void install() {
        add("net.minecraft.client.audio.SoundHandler");
        add("net.minecraft.client.audio.SoundManager");
    }

    private static void add(String logger) {
        try {
            ((Logger) LogManager.getLogger(logger)).addFilter(new MissingSoundLog());
        } catch (RuntimeException | LinkageError e) {
            BackportCore.LOGGER.debug("Mojang sounds: no log filter on {} ({})", logger, e.toString());
        }
    }

    @Override
    public Result filter(LogEvent event) {
        if (event.getLevel() != Level.WARN) {
            return Result.NEUTRAL;
        }
        Message m = event.getMessage();
        Object[] p = m == null ? null : m.getParameters();
        if (p == null || p.length == 0 || !(p[0] instanceof ResourceLocation)) {
            return Result.NEUTRAL;
        }
        String format = m.getFormat();
        ResourceLocation rl = (ResourceLocation) p[0];
        if (format != null && format.startsWith("File ") && MojangSoundPack.lacks(rl)) {
            FILES.incrementAndGet();
            return Result.DENY;
        }
        if (format != null && format.startsWith("Unable to play empty soundEvent")) {
            Set<String> domains = MojangSoundPack.INSTANCE.getResourceDomains();
            if ((missing || FILES.get() > 0) && domains.contains(rl.getNamespace())) {
                return Result.DENY;
            }
        }
        return Result.NEUTRAL;
    }

    /** Before the sounds are read again with fetched files. */
    static void clear() {
        missing = false;
    }

    /** After a sound load: one line for the files it skipped. */
    static void report() {
        int n = FILES.getAndSet(0);
        if (n > 0) {
            missing = true;
            BackportCore.LOGGER.info("Mojang sounds: {} sound entries name files not on this PC yet; those sounds play as 1.12.2's "
                    + "(or not at all where 1.12.2 has none) until they are downloaded", n);
        }
    }
}
