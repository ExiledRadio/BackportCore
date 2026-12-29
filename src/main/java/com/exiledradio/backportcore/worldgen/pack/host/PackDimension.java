package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.DimensionType;

import java.util.Random;

import javax.annotation.Nullable;

/** A dimension the open world's packs describe: a new one, or one of the game's three made by a pack's files. */
public final class PackDimension {
    /** Today's id: {@code minecraft:overworld}, {@code aether:the_aether}. */
    public final String id;
    /** This game's number of it. */
    public final int number;
    /** Its dimension type, written out. */
    public final JsonObject type;
    /** The {@code generator} of its file; null on a client, which makes no chunks. */
    @Nullable
    public final JsonObject generator;
    /** What its type asks for. */
    public final int minY;
    public final int height;
    public final Looks looks;
    /** How its attributes change with the time. */
    public final Timeline timeline;
    /** Whether its type is of 1.21.11 or later, where nothing changes with the time but what its timelines change. */
    private final boolean timed;
    private final boolean moon;
    /** Which of {@link PackProvider#TYPES} it has; -1 for the game's own three. */
    int slot = -1;

    PackDimension(String id, int number, JsonObject type, @Nullable JsonObject generator) {
        this.id = id;
        this.number = number;
        this.type = type;
        this.generator = generator;
        // Before 1.17 every dimension ran from 0 to 255.
        this.minY = type.has("min_y") ? type.get("min_y").getAsInt() : 0;
        this.height = type.has("height") ? type.get("height").getAsInt() : 256;
        this.looks = new Looks(type);
        JsonElement lines = type.get("timelines");
        this.timeline = new Timeline(lines);
        this.timed = lines != null || type.has("attributes") || type.has("has_fixed_time") || type.has("default_clock");
        this.moon = !this.timed || String.valueOf(lines).contains("\"minecraft:moon\"");
    }

    /** Whether a pack gives one of the game's own three another type than 26.4 does. */
    boolean changed;

    /** @param plain 26.4's own type of it */
    void against(JsonObject plain) {
        PackDimension p = new PackDimension(this.id, this.number, plain, null);
        this.changed = this.fixedTime() != p.fixedTime() || this.scale() != p.scale() || this.ambientLight() != p.ambientLight()
                || this.skylight() != p.skylight() || this.ceiling() != p.ceiling() || this.hot() != p.hot() || !this.sky().equals(p.sky())
                || Math.min(256, this.minY + this.logicalHeight()) != Math.min(256, p.minY + p.logicalHeight())
                || this.looks.color("visual/fog_color", "fog_color") != p.looks.color("visual/fog_color", "fog_color")
                || this.looks.number("visual/cloud_height", 192.33F) != p.looks.number("visual/cloud_height", 192.33F)
                || this.looks.number("visual/sky_light_factor", 1.0F) != p.looks.number("visual/sky_light_factor", 1.0F)
                || !this.bed().equals(p.bed()) || !String.valueOf(this.type.get("timelines")).equals(String.valueOf(plain.get("timelines")));
    }

    private String bed() {
        JsonElement rule = this.looks.attribute("gameplay/bed_rule");
        if (rule == null || !rule.isJsonObject()) {
            return this.looks.yes(null, "bed_works", this.number == 0) ? "always always false" : "never never true";
        }
        JsonObject r = rule.getAsJsonObject();
        String sleep = r.has("can_sleep") ? r.get("can_sleep").getAsString() : "";
        return (r.has("can_set_spawn") ? r.get("can_set_spawn").getAsString() : "always") + (sleep.equals("never") ? " never " : " always ") + explodes(r);
    }

    static boolean explodes(JsonObject rule) {
        for (String key : new String[] {"destroy_on_use", "explodes"}) {
            if (rule.has(key) && rule.get(key).getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    /** The most light a monster may start in, sky light in it; -1 where the type doesn't say. */
    int monsterLight(Random random) {
        JsonElement e = this.type.get("monster_spawn_light_level");
        if (e == null) {
            return -1;
        }
        if (e.isJsonPrimitive()) {
            return e.getAsInt();
        }
        JsonObject o = e.getAsJsonObject();
        o = o.has("value") && o.get("value").isJsonObject() ? o.getAsJsonObject("value") : o;
        if (o.has("min_inclusive") && o.has("max_inclusive")) {
            int min = o.get("min_inclusive").getAsInt();
            return min + random.nextInt(Math.max(1, o.get("max_inclusive").getAsInt() - min + 1));
        }
        return o.has("value") ? o.get("value").getAsInt() : 7;
    }

    int monsterBlockLight() {
        return this.type.has("monster_spawn_block_light_limit") ? this.type.get("monster_spawn_block_light_limit").getAsInt() : 15;
    }

    /** The type this game makes its world's provider from. */
    DimensionType provider() {
        return this.changed ? PackProvider.CHANGED[this.number + 1] : this.slot();
    }

    /** 1.12.2's type of it, which its advancements and predicates tell dimensions apart by. */
    public DimensionType slot() {
        return this.slot < 0 ? DimensionType.getById(this.number) : PackProvider.TYPES[this.slot];
    }

    /** One of the game's own three. */
    public boolean vanilla() {
        return this.number >= -1 && this.number <= 1;
    }

    /** Whether its generator lays the same blocks in every column. */
    boolean flat() {
        return this.generator != null && this.generator.has("type") && !this.generator.get("type").getAsString().endsWith("noise");
    }

    public int logicalHeight() {
        return this.type.has("logical_height") ? this.type.get("logical_height").getAsInt() : this.height;
    }

    public double scale() {
        if (this.type.has("coordinate_scale")) {
            return this.type.get("coordinate_scale").getAsDouble();
        }
        return this.type.has("shrunk") && this.type.get("shrunk").getAsBoolean() ? 8.0D : 1.0D;
    }

    public float ambientLight() {
        return this.type.has("ambient_light") ? this.type.get("ambient_light").getAsFloat() : 0.0F;
    }

    public boolean skylight() {
        return this.looks.yes(null, "has_skylight", true);
    }

    public boolean ceiling() {
        return this.looks.yes(null, "has_ceiling", false);
    }

    /** Whether water boils away and lava runs fast. */
    public boolean hot() {
        return this.looks.yes("gameplay/water_evaporates", "ultrawarm", false);
    }

    /** The sky: {@code overworld}, {@code end} or {@code none}. */
    public String sky() {
        String s = this.type.has("skybox") ? this.type.get("skybox").getAsString()
                : this.type.has("effects") && this.type.get("effects").isJsonPrimitive() ? this.type.get("effects").getAsString() : "overworld";
        s = s.substring(s.indexOf(':') + 1);
        return s.equals("the_nether") ? "none" : s.equals("the_end") ? "end" : s;
    }

    /** Whether this game's day passes here. */
    public boolean day() {
        return this.timed ? this.timeline.day() : this.fixedTime() < 0L;
    }

    /** Whether this game's moon changes here. */
    public boolean moon() {
        return this.moon;
    }

    /** Whether its type says time stands still, so it is neither day nor night. */
    public boolean still() {
        return this.timed ? this.looks.yes(null, "has_fixed_time", false) : this.fixedTime() >= 0L;
    }

    /** Whether it has clouds: 26.x's have no color of their own. */
    public boolean clouds() {
        if (!this.timed) {
            return this.sky().equals("overworld") || this.looks.attribute("visual/cloud_height") != null;
        }
        JsonElement color = this.looks.attribute("visual/cloud_color");
        float[] c = color == null ? null : Attributes.argument(color, "override");
        return c != null && c.length == 4 && c[3] > 0.0F || this.timeline.has("visual/cloud_color");
    }

    /** The time of day it always is, or -1 where time passes. */
    public long fixedTime() {
        if (this.type.has("fixed_time") && this.type.get("fixed_time").isJsonPrimitive()) {
            return this.type.get("fixed_time").getAsLong();
        }
        if (this.timed && !this.timeline.day()) {
            float angle = this.looks.number("visual/sun_angle", Float.NaN);
            return Float.isNaN(angle) ? 6000L : Math.round(angle / 360.0F * 24000.0F + 30000.0F) % 24000L;
        }
        return -1L;
    }

    @Override
    public String toString() {
        return this.id + " (" + this.number + ")";
    }
}
