package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import com.exiledradio.backportcore.mcfunction.Rot;
import net.minecraft.util.math.Vec3d;

import java.util.EnumSet;
import java.util.Locale;

/**
 * Today's positions and rotations: world coordinates ({@code 1 ~2 ~-3.5}), local ones ({@code ^ ^1 ^}), and the argument
 * types built on them ({@code block_pos}, {@code vec3}, {@code vec2}, {@code rotation}, {@code column_pos},
 * {@code swizzle}, {@code entity_anchor}, {@code angle}).
 *
 * @since 1.9.0
 */
public final class Coords {

    private Coords() {
    }

    /** One axis: a number, maybe relative ({@code ~}). */
    public static final class Part {
        final boolean relative;
        final double value;

        Part(boolean relative, double value) {
            this.relative = relative;
            this.value = value;
        }

        public double get(double base) {
            return relative ? value + base : value;
        }

        static Part read(StringReader r, boolean center) throws CommandSyntaxException {
            if (r.canRead() && r.peek() == '^') {
                throw Errors.POS_MIXED.createWithContext(r);
            }
            if (!r.canRead()) {
                throw Errors.simple("Expected a coordinate").createWithContext(r);
            }
            boolean rel = false;
            if (r.peek() == '~') {
                rel = true;
                r.skip();
            }
            int start = r.getCursor();
            double v = r.canRead() && r.peek() != ' ' ? r.readDouble() : 0;
            String text = r.getString().substring(start, r.getCursor());
            if (rel && text.isEmpty()) {
                return new Part(true, 0);
            }
            if (!text.contains(".") && center && !rel) {
                v += 0.5;
            }
            return new Part(rel, v);
        }

        static Part readInt(StringReader r) throws CommandSyntaxException {
            if (r.canRead() && r.peek() == '^') {
                throw Errors.POS_MIXED.createWithContext(r);
            }
            if (!r.canRead()) {
                throw Errors.simple("Expected a coordinate").createWithContext(r);
            }
            if (r.peek() == '~') {
                r.skip();
                return new Part(true, r.canRead() && r.peek() != ' ' ? r.readDouble() : 0);
            }
            return new Part(false, r.readInt());
        }
    }

    /** A position or rotation as written: world ({@code ~}) or local ({@code ^}). */
    public interface Pos {
        Vec3d position(Source s);

        Rot rotation(Source s);

        default BlockPos blockPos(Source s) {
            return new BlockPos(position(s));
        }

        boolean isLocal();
    }

    public static final class World implements Pos {
        final Part x;
        final Part y;
        final Part z;

        World(Part x, Part y, Part z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public Vec3d position(Source s) {
            return new Vec3d(x.get(s.pos.x), y.get(s.pos.y), z.get(s.pos.z));
        }

        /** As a rotation (y is yaw, x is pitch). */
        @Override
        public Rot rotation(Source s) {
            return new Rot((float) x.get(s.rot.x), (float) y.get(s.rot.y));
        }

        @Override
        public boolean isLocal() {
            return false;
        }

        public boolean xRelative() {
            return x.relative;
        }

        public boolean yRelative() {
            return y.relative;
        }

        public boolean zRelative() {
            return z.relative;
        }
    }

    public static final class Local implements Pos {
        final double left;
        final double up;
        final double forwards;

        Local(double left, double up, double forwards) {
            this.left = left;
            this.up = up;
            this.forwards = forwards;
        }

        @Override
        public Vec3d position(Source s) {
            Rot rot = s.rot;
            Vec3d anchor = s.anchor.apply(s);
            float f = MathHelper.cos((rot.y + 90) * 0.017453292F);
            float g = MathHelper.sin((rot.y + 90) * 0.017453292F);
            float h = MathHelper.cos(-rot.x * 0.017453292F);
            float i = MathHelper.sin(-rot.x * 0.017453292F);
            float j = MathHelper.cos((-rot.x + 90) * 0.017453292F);
            float k = MathHelper.sin((-rot.x + 90) * 0.017453292F);
            Vec3d fwd = new Vec3d(f * h, i, g * h);
            Vec3d up2 = new Vec3d(f * j, k, g * j);
            Vec3d left2 = fwd.crossProduct(up2).scale(-1);
            double dx = fwd.x * forwards + up2.x * up + left2.x * left;
            double dy = fwd.y * forwards + up2.y * up + left2.y * left;
            double dz = fwd.z * forwards + up2.z * up + left2.z * left;
            return new Vec3d(anchor.x + dx, anchor.y + dy, anchor.z + dz);
        }

        @Override
        public Rot rotation(Source s) {
            return Rot.ZERO;
        }

        @Override
        public boolean isLocal() {
            return true;
        }

        static Local read(StringReader r) throws CommandSyntaxException {
            int start = r.getCursor();
            double a = local(r, start);
            if (!r.canRead() || r.peek() != ' ') {
                r.setCursor(start);
                throw Errors.POS_INCOMPLETE.createWithContext(r);
            }
            r.skip();
            double b = local(r, start);
            if (!r.canRead() || r.peek() != ' ') {
                r.setCursor(start);
                throw Errors.POS_INCOMPLETE.createWithContext(r);
            }
            r.skip();
            double c = local(r, start);
            return new Local(a, b, c);
        }

        private static double local(StringReader r, int start) throws CommandSyntaxException {
            if (!r.canRead()) {
                throw Errors.simple("Expected a coordinate").createWithContext(r);
            }
            if (r.peek() != '^') {
                r.setCursor(start);
                throw Errors.POS_MIXED.createWithContext(r);
            }
            r.skip();
            return r.canRead() && r.peek() != ' ' ? r.readDouble() : 0;
        }
    }

    static Pos readVec3(StringReader r, boolean center) throws CommandSyntaxException {
        if (r.canRead() && r.peek() == '^') {
            return Local.read(r);
        }
        int start = r.getCursor();
        Part x = Part.read(r, center);
        if (!r.canRead() || r.peek() != ' ') {
            r.setCursor(start);
            throw Errors.POS_INCOMPLETE.createWithContext(r);
        }
        r.skip();
        Part y = Part.read(r, false);
        if (!r.canRead() || r.peek() != ' ') {
            r.setCursor(start);
            throw Errors.POS_INCOMPLETE.createWithContext(r);
        }
        r.skip();
        Part z = Part.read(r, center);
        return new World(x, y, z);
    }

    static Pos readBlock(StringReader r) throws CommandSyntaxException {
        if (r.canRead() && r.peek() == '^') {
            return Local.read(r);
        }
        int start = r.getCursor();
        Part x = Part.readInt(r);
        if (!r.canRead() || r.peek() != ' ') {
            r.setCursor(start);
            throw Errors.POS_INCOMPLETE.createWithContext(r);
        }
        r.skip();
        Part y = Part.readInt(r);
        if (!r.canRead() || r.peek() != ' ') {
            r.setCursor(start);
            throw Errors.POS_INCOMPLETE.createWithContext(r);
        }
        r.skip();
        Part z = Part.readInt(r);
        return new World(x, y, z);
    }

    // ---- argument types

    /** {@code block_pos}. */
    public static final class BlockPosArg implements ArgumentType<Pos> {
        @Override
        public Pos parse(StringReader r) throws CommandSyntaxException {
            return readBlock(r);
        }
    }

    public static BlockPosArg blockPos() {
        return new BlockPosArg();
    }

    /** A loaded block position in the world's height, as today's {@code getLoadedBlockPos}. */
    public static BlockPos loadedBlockPos(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        BlockPos p = blockPos(ctx, name);
        Source s = ctx.getSource();
        if (!s.world.isBlockLoaded(p)) {
            throw Errors.POS_UNLOADED.create();
        }
        if (p.getY() < com.exiledradio.backportcore.terrain.WorldHeights.minY(s.world)
                || p.getY() >= com.exiledradio.backportcore.terrain.WorldHeights.maxYExclusive(s.world)) {
            throw Errors.POS_OUT_OF_WORLD.create();
        }
        return p;
    }

    public static BlockPos blockPos(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, Pos.class).blockPos(ctx.getSource());
    }

    /** {@code vec3}: whole numbers mean the block's center on x and z. */
    public static ArgumentType<Pos> vec3() {
        return r -> readVec3(r, true);
    }

    public static ArgumentType<Pos> vec3(boolean center) {
        return r -> readVec3(r, center);
    }

    public static Vec3d vec3(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, Pos.class).position(ctx.getSource());
    }

    /** {@code vec2}: x and z. */
    public static ArgumentType<Pos> vec2() {
        return r -> {
            int start = r.getCursor();
            if (r.canRead() && r.peek() == '^') {
                throw Errors.POS_MIXED.createWithContext(r);
            }
            Part x = Part.read(r, true);
            if (!r.canRead() || r.peek() != ' ') {
                r.setCursor(start);
                throw Errors.POS_INCOMPLETE2.createWithContext(r);
            }
            r.skip();
            Part z = Part.read(r, true);
            return new World(x, new Part(true, 0), z);
        };
    }

    /** {@code column_pos}: whole x and z. */
    public static ArgumentType<Pos> columnPos() {
        return r -> {
            int start = r.getCursor();
            Part x = Part.readInt(r);
            if (!r.canRead() || r.peek() != ' ') {
                r.setCursor(start);
                throw Errors.POS_INCOMPLETE2.createWithContext(r);
            }
            r.skip();
            Part z = Part.readInt(r);
            return new World(x, new Part(true, 0), z);
        };
    }

    /** {@code rotation}: yaw then pitch, each maybe {@code ~}. Stored as a World pos of (pitch, yaw). */
    public static ArgumentType<Pos> rotation() {
        return r -> {
            int start = r.getCursor();
            if (r.canRead() && r.peek() == '^') {
                throw Errors.simple("Local coordinates are not allowed for a rotation").createWithContext(r);
            }
            Part yaw = Part.read(r, false);
            if (!r.canRead() || r.peek() != ' ') {
                r.setCursor(start);
                throw Errors.simple("Incomplete (expected 2 coordinates)").createWithContext(r);
            }
            r.skip();
            Part pitch = Part.read(r, false);
            return new World(pitch, yaw, new Part(true, 0));
        };
    }

    public static Rot rotation(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, Pos.class).rotation(ctx.getSource());
    }

    /** {@code angle}: one yaw, maybe {@code ~}. */
    public static ArgumentType<Part> angle() {
        return r -> {
            if (!r.canRead()) {
                throw Errors.simple("Incomplete (expected 1 angle)").createWithContext(r);
            }
            Part p = Part.read(r, false);
            if (Double.isNaN(p.value) || Double.isInfinite(p.value)) {
                throw Errors.simple("Invalid angle").createWithContext(r);
            }
            return p;
        };
    }

    public static float angle(CommandContext<Source> ctx, String name) {
        return MathHelper.wrapDegrees((float) ctx.getArgument(name, Part.class).get(ctx.getSource().rot.y));
    }

    /** {@code swizzle}: some of x, y and z, each once. */
    public static ArgumentType<EnumSet<EnumFacing.Axis>> swizzle() {
        return r -> {
            EnumSet<EnumFacing.Axis> set = EnumSet.noneOf(EnumFacing.Axis.class);
            int start = r.getCursor();
            while (r.canRead() && r.peek() != ' ') {
                char c = r.read();
                EnumFacing.Axis a;
                switch (c) {
                    case 'x': a = EnumFacing.Axis.X; break;
                    case 'y': a = EnumFacing.Axis.Y; break;
                    case 'z': a = EnumFacing.Axis.Z; break;
                    default:
                        r.setCursor(start);
                        throw Errors.simple("Invalid swizzle, expected combination of 'x', 'y' and 'z'").createWithContext(r);
                }
                if (!set.add(a)) {
                    r.setCursor(start);
                    throw Errors.simple("Invalid swizzle, expected combination of 'x', 'y' and 'z'").createWithContext(r);
                }
            }
            return set;
        };
    }

    /** {@code entity_anchor}: {@code feet} or {@code eyes}. */
    public static ArgumentType<Source.Anchor> anchor() {
        return r -> {
            int start = r.getCursor();
            String s = r.readUnquotedString();
            try {
                return Source.Anchor.valueOf(s.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                r.setCursor(start);
                throw Errors.dynamic("Invalid entity anchor position %s").createWithContext(r, s);
            }
        };
    }
}
