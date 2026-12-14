package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonObject;
import net.minecraft.world.DimensionType;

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

    /** The time of day it always is, or -1 where time passes. */
    public long fixedTime() {
        if (this.type.has("fixed_time") && this.type.get("fixed_time").isJsonPrimitive()) {
            return this.type.get("fixed_time").getAsLong();
        }
        if (this.looks.yes(null, "has_fixed_time", false)) {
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
