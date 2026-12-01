package com.exiledradio.backportcore.compat;

import net.minecraft.item.Item;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * One backport's compostable items, handed to Village &amp; Pillage's composter when it is installed.
 *
 * <p>The composter is a 1.14 block. A backport whose update made items compostable (kelp, azaleas, cherry leaves, ...)
 * asks for each with {@link #add} while registering items; {@link #handOver}, from the backport's init (after every
 * registry event), passes them to V&amp;P's {@code Compostables.register} by reflection, so no backport links against
 * V&amp;P. Without V&amp;P the requests are dropped.
 *
 * <p>Caves &amp; Cliffs, Nether Update, Trails &amp; Tales, Update Aquatic and Wild Update each had this in a copied
 * {@code common/Compat} class until Core 1.6.0.
 *
 * <pre>{@code
 * public static final Composting COMPOST = new Composting(LOGGER);
 * COMPOST.add(0.3F, kelpItem);   // while registering items
 * COMPOST.handOver();            // in init
 * }</pre>
 */
public final class Composting {

    /** Village &amp; Pillage's mod id. */
    private static final String VILLAGE_AND_PILLAGE = "villagerbackport";

    private final Logger log;
    private final List<Object[]> entries = new ArrayList<Object[]>();

    /** @param log the owner's logger: the hand-over is logged as the owner's */
    public Composting(Logger log) {
        this.log = log;
    }

    /** Asks for an item to be compostable with this chance, if a composter exists in this game. Null is ignored. */
    public void add(float chance, Item item) {
        if (item != null) {
            this.entries.add(new Object[] {chance, item});
        }
    }

    /** Hands every request to V&amp;P's composter, if V&amp;P is installed. Call it from the owner's init. */
    public void handOver() {
        if (Loader.isModLoaded(VILLAGE_AND_PILLAGE) && !this.entries.isEmpty()) {
            try {
                Method register = Class.forName("com.exiledradio.villagerbackport.block.Compostables")
                        .getMethod("register", float.class, Item.class);
                for (Object[] entry : this.entries) {
                    register.invoke(null, entry[0], entry[1]);
                }
                this.log.info("Added {} items to the composter.", this.entries.size());
            } catch (ReflectiveOperationException | RuntimeException e) {
                this.log.warn("Could not add items to the composter; they stay uncompostable.", e);
            }
        }
    }
}
