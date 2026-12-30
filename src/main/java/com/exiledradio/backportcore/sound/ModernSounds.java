package com.exiledradio.backportcore.sound;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.GameVersion;

import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * How later versions changed the sounds 1.12.2 already has: each backport adds the changes of its own versions in
 * pre-init or init ({@code ModernSounds.version("1.21.5").file(0.2F, "dig/grass1")}), and Core applies them to the
 * client's sound list ({@code client.SoundLevels}). Where two installed versions change the same thing, the newer one
 * wins, whatever order the mods load in. With no backport installed nothing is registered and every sound is 1.12.2's.
 *
 * <p>Changes are numbers on the game's own files, as Mojang's are: a resource pack's sound file or {@code sounds.json}
 * entry plays as the pack made it, and other mods' sounds are never touched. {@code lookAndFeel.sounds} turns all of it
 * off; the backports ask {@link #on()} for the changes they make in code (pitches, thunder's reach). Since Core 1.9.0.
 */
public final class ModernSounds {

    /** Entities whose sounds moved to another slider. */
    private static final Map<Class<?>, SoundCategory> ENTITY_CATEGORIES = new LinkedHashMap<Class<?>, SoundCategory>();
    private static final List<Change> CHANGES = new ArrayList<Change>();
    private static final Set<Rule> RULES = new LinkedHashSet<Rule>();
    private static int order;

    private ModernSounds() {
    }

    /** Changes Core carries out itself, for the mod that owns the version to turn on ({@link #use}). */
    public enum Rule {
        /** 1.16: rain falls (and sounds) evenly over 21 by 21 blocks, lava and magma included, and is heard with Minimal particles. */
        EVEN_RAIN,
        /** 1.21.11: the Weather Effect Radius option moves the rain's drops and sounds closer. */
        RAIN_RADIUS,
        /** 1.17: thunder is heard as far as a lightning bolt is sent to players: the server's view distance, 256 blocks at most. */
        NEAR_THUNDER
    }

    /** @return true while vanilla's sounds follow the installed backports' versions (a server: its own setting) */
    public static boolean on() {
        return CoreConfig.lookAndFeel.newerLook && CoreConfig.lookAndFeel.sounds;
    }

    public static synchronized void use(Rule rule) {
        RULES.add(rule);
    }

    /** @return true while the rule's version is installed and the newer sounds are on */
    public static synchronized boolean uses(Rule rule) {
        return on() && RULES.contains(rule);
    }

    /** @return the changes of one release ("1.21.5"), to be filled in */
    public static Version version(String release) {
        return new Version(GameVersion.parse(release));
    }

    /** One line of a {@code sounds.json} entry. */
    public static final class Entry {
        /** The file without {@code sounds/} and {@code .ogg}. */
        public final ResourceLocation file;
        public final float volume;
        public final float pitch;
        public final int weight;
        /** {@code attenuation_distance}. */
        public final int distance;
        public final boolean stream;

        public Entry(ResourceLocation file, float volume, float pitch, int weight, int distance, boolean stream) {
            this.file = file;
            this.volume = volume;
            this.pitch = pitch;
            this.weight = weight;
            this.distance = distance;
            this.stream = stream;
        }

        Entry withVolume(float v) {
            return new Entry(this.file, v, this.pitch, this.weight, this.distance, this.stream);
        }

        Entry withDistance(int d) {
            return new Entry(this.file, this.volume, this.pitch, this.weight, d, this.stream);
        }

        @Override
        public String toString() {
            return this.file + " v" + this.volume + " p" + this.pitch + " w" + this.weight + " d" + this.distance;
        }
    }

    /** @return an entry with {@code sounds.json}'s defaults: volume and pitch 1, weight 1, heard 16 blocks away */
    public static Entry entry(String file) {
        return entry(file, 1.0F, 1.0F, 1);
    }

    public static Entry entry(String file, float volume, float pitch, int weight) {
        return new Entry(new ResourceLocation(file), volume, pitch, weight, 16, false);
    }

    /** One change: to an event's entries, or ({@code gain}) to a file. */
    private static final class Change {
        GameVersion version;
        int order;
        BooleanSupplier when;
        @Nullable
        String event;
        @Nullable
        String file;
        float gain = 1.0F;
        float volume = -1.0F;
        int distance = -1;
        @Nullable
        Entry[] replace;
        @Nullable
        Entry[] add;
        @Nullable
        SoundCategory from;
        @Nullable
        SoundCategory to;
    }

    /** The changes one release made. Event and file names are vanilla 1.12.2's, without {@code minecraft:}. */
    public static final class Version {
        private final GameVersion version;
        private BooleanSupplier when = () -> true;

        Version(GameVersion version) {
            this.version = version;
        }

        private Change change() {
            Change c = new Change();
            c.version = this.version;
            c.when = this.when;
            synchronized (ModernSounds.class) {
                c.order = order++;
                CHANGES.add(c);
                Collections.sort(CHANGES, (a, b) -> {
                    int v = a.version.compareTo(b.version);
                    return v != 0 ? v : Integer.compare(a.order, b.order);
                });
            }
            return c;
        }

        /** The changes after this one apply only while this is true (a setting of the backport's own). */
        public Version when(BooleanSupplier condition) {
            this.when = condition;
            return this;
        }

        /** {@code sounds.json} gives these events' sounds this volume. */
        public Version volume(float volume, String... events) {
            for (String e : events) {
                Change c = change();
                c.event = e;
                c.volume = volume;
            }
            return this;
        }

        /** {@code sounds.json} gives these events' sounds this {@code attenuation_distance} (16 without one). */
        public Version distance(int blocks, String... events) {
            for (String e : events) {
                Change c = change();
                c.event = e;
                c.distance = blocks;
            }
            return this;
        }

        /** The event's sounds are these, in place of 1.12.2's. */
        public Version entries(String event, Entry... entries) {
            Change c = change();
            c.event = event;
            c.replace = entries.clone();
            return this;
        }

        /** The event has these sounds too. */
        public Version add(String event, Entry... entries) {
            Change c = change();
            c.event = event;
            c.add = entries.clone();
            return this;
        }

        /**
         * The same recording in a quieter file: {@code gain} is the new file's strength against 1.12.2's own (0.5 is
         * -6 dB), wherever a vanilla sound plays the file. As in a quieter file, how far it is heard does not change.
         *
         * @param files 1.12.2's files, without {@code sounds/} and {@code .ogg}
         */
        public Version file(float gain, String... files) {
            for (String f : files) {
                Change c = change();
                c.file = f;
                c.gain = gain;
            }
            return this;
        }

        /** These events moved from one volume slider to another. Played on any other slider they stay there. */
        public Version category(SoundCategory from, SoundCategory to, String... events) {
            for (String e : events) {
                Change c = change();
                c.event = e;
                c.from = from;
                c.to = to;
            }
            return this;
        }

        /** The entity's own sounds ({@code Entity.getSoundCategory}) moved to this slider; its subclasses' too. */
        public Version entityCategory(Class<? extends Entity> entity, SoundCategory to) {
            synchronized (ModernSounds.class) {
                ENTITY_CATEGORIES.put(entity, to);
            }
            return this;
        }
    }

    private static boolean applies(Change c) {
        return c.when.getAsBoolean();
    }

    /** @return the vanilla events whose sounds the installed versions change, while the newer sounds are on */
    public static synchronized Set<String> changedEvents() {
        Set<String> out = new LinkedHashSet<String>();
        if (on()) {
            for (Change c : CHANGES) {
                if (c.event != null && c.to == null && applies(c)) {
                    out.add(c.event);
                }
            }
        }
        return out;
    }

    /**
     * @param event a vanilla event, without {@code minecraft:}
     * @param vanilla 1.12.2's own entries of it
     * @return the entries of the newest installed version that changes them
     */
    public static synchronized List<Entry> entries(String event, List<Entry> vanilla) {
        List<Entry> now = new ArrayList<Entry>(vanilla);
        if (!on()) {
            return now;
        }
        for (Change c : CHANGES) {
            if (!event.equals(c.event) || c.to != null || !applies(c)) {
                continue;
            }
            if (c.replace != null) {
                now = new ArrayList<Entry>(Arrays.asList(c.replace));
            }
            if (c.add != null) {
                now.addAll(Arrays.asList(c.add));
            }
            for (int i = 0; i < now.size(); i++) {
                if (c.volume >= 0.0F) {
                    now.set(i, now.get(i).withVolume(c.volume));
                }
                if (c.distance >= 0) {
                    now.set(i, now.get(i).withDistance(c.distance));
                }
            }
        }
        return now;
    }

    /** @return the strength of each of 1.12.2's files that a version made quieter, the newest version's; by its name */
    public static synchronized Map<String, Float> fileGains() {
        Map<String, Float> out = new HashMap<String, Float>();
        if (on()) {
            for (Change c : CHANGES) {
                if (c.file != null && applies(c)) {
                    out.put(c.file, c.gain);
                }
            }
        }
        return out;
    }

    /** @return each event's new slider, by the slider it was on: event to {from, to} */
    public static synchronized Map<String, SoundCategory[]> categories() {
        Map<String, SoundCategory[]> out = new HashMap<String, SoundCategory[]>();
        if (on()) {
            for (Change c : CHANGES) {
                if (c.event != null && c.to != null && applies(c)) {
                    out.put(c.event, new SoundCategory[] {c.from, c.to});
                }
            }
        }
        return out;
    }

    /** P231: {@code Entity.getSoundCategory}'s answer, for the entities whose sounds moved to another slider. */
    public static SoundCategory entityCategory(SoundCategory vanilla, Entity entity) {
        if (ENTITY_CATEGORIES.isEmpty() || !on()) {
            return vanilla;
        }
        for (Map.Entry<Class<?>, SoundCategory> e : ENTITY_CATEGORIES.entrySet()) {
            if (e.getKey().isInstance(entity)) {
                return e.getValue();
            }
        }
        return vanilla;
    }
}
