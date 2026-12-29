package com.exiledradio.backportcore.client.posteffect;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.util.Arrays;

/** A uniform's value from a post effect's file ({@code UniformValue}): its type and numbers. */
final class ShaderValue {

    final String type;
    final double[] v;

    ShaderValue(String type, double... v) {
        this.type = type;
        this.v = v;
    }

    /** 1.21.6+'s {@code {type, value}}. */
    static ShaderValue read(JsonObject o) {
        String type = o.get("type").getAsString();
        int count = count(type);
        double[] v = numbers(o.has("value") ? o.get("value") : o.get("values"));
        if (count == 0 || v.length != count) {
            throw new JsonParseException("uniform " + (o.has("name") ? o.get("name").getAsString() : "") + ": " + type + " takes " + count
                    + " numbers, not " + v.length);
        }
        return new ShaderValue("matrix4x4".equals(type) ? "mat4" : type, v);
    }

    static double[] numbers(JsonElement e) {
        if (!e.isJsonArray()) {
            return new double[] {e.getAsDouble()};
        }
        double[] out = new double[0];
        for (JsonElement x : (JsonArray) e) { // a matrix may be rows
            double[] part = numbers(x);
            int at = out.length;
            out = Arrays.copyOf(out, at + part.length);
            System.arraycopy(part, 0, out, at, part.length);
        }
        return out;
    }

    /** @return the numbers a type holds, 0 for one no file may use */
    static int count(String type) {
        switch (type) {
            case "int": case "float": case "uint": case "bool": return 1;
            case "vec2": case "ivec2": return 2;
            case "vec3": case "ivec3": return 3;
            case "vec4": case "ivec4": case "mat2": return 4;
            case "mat3": return 9;
            case "mat4": case "matrix4x4": return 16;
            default: return 0;
        }
    }

    static boolean integer(String type) {
        return type.startsWith("i") || "uint".equals(type) || "bool".equals(type);
    }
}
