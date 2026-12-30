package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/**
 * Today's {@code CommandSourceStack}: who runs a command, where, facing which way, at what permission level, and where
 * its output and result go. Immutable; every {@code with} returns a copy.
 *
 * @since 1.9.0
 */
public final class Source {

    /** Where {@code ^ ^ ^} and {@code facing} measure from: the feet or the eyes. */
    public enum Anchor {
        FEET, EYES;

        public Vec3d apply(Entity e) {
            return this == FEET ? e.getPositionVector() : new Vec3d(e.posX, e.posY + e.getEyeHeight(), e.posZ);
        }

        /** Today's: the source's position, raised by its entity's eye height for {@code eyes}. */
        public Vec3d apply(Source s) {
            return s.entity == null || this == FEET ? s.pos : new Vec3d(s.pos.x, s.pos.y + s.entity.getEyeHeight(), s.pos.z);
        }
    }

    /** Gets a command's success and result (for {@code /execute store} and {@code /function}'s value). */
    public interface ResultSink {
        void onResult(boolean success, int result);

        ResultSink NONE = (s, r) -> {
        };
    }

    public final MinecraftServer server;
    public final WorldServer world;
    public final Vec3d pos;
    /** x is pitch, y is yaw, as today's {@code Vec2}. */
    public final Rot rot;
    @Nullable
    public final Entity entity;
    public final int level;
    public final String name;
    public final ITextComponent display;
    public final Anchor anchor;
    /** Where messages for the runner go; null for none. */
    @Nullable
    public final ICommandSender output;
    public final boolean silent;
    public final ResultSink sink;
    /** The function call this runs in, or null at the top. */
    @Nullable
    public final Exec.Frame frame;

    public Source(MinecraftServer server, WorldServer world, Vec3d pos, Rot rot, @Nullable Entity entity, int level, String name,
                  ITextComponent display, Anchor anchor, @Nullable ICommandSender output, boolean silent, ResultSink sink,
                  @Nullable Exec.Frame frame) {
        this.server = server;
        this.world = world;
        this.pos = pos;
        this.rot = rot;
        this.entity = entity;
        this.level = level;
        this.name = name;
        this.display = display;
        this.anchor = anchor;
        this.output = output;
        this.silent = silent;
        this.sink = sink;
        this.frame = frame;
    }

    /** The server itself at the overworld's spawn, level 4: what the console and today's {@code createCommandSourceStack} give. */
    public static Source server(MinecraftServer server) {
        WorldServer w = server.getWorld(0);
        BlockPos spawn = w.getSpawnPoint();
        return new Source(server, w, new Vec3d(spawn.getX(), spawn.getY(), spawn.getZ()), new Rot(0, 0), null, 4, "Server",
                new TextComponentString("Server"), Anchor.FEET, server, false, ResultSink.NONE, null);
    }

    /** Functions run by {@code #minecraft:tick}, {@code #minecraft:load} and {@code /schedule}: the server, level 2, silent. */
    public static Source gameLoop(MinecraftServer server) {
        return server(server).withLevel(Functions.LEVEL).withSilent();
    }

    /** A 1.12.2 command sender (a player typing, a command block, the console) as a source. */
    public static Source of(ICommandSender sender) {
        MinecraftServer server = sender.getServer();
        Entity e = sender.getCommandSenderEntity();
        WorldServer w = sender.getEntityWorld() instanceof WorldServer ? (WorldServer) sender.getEntityWorld() : server.getWorld(0);
        int level = 0;
        for (int l = 4; l > 0; l--) {
            if (sender.canUseCommand(l, "")) {
                level = l;
                break;
            }
        }
        Rot rot = e == null ? new Rot(0, 0) : new Rot(e.rotationPitch, e.rotationYaw);
        return new Source(server, w, sender.getPositionVector(), rot, e, level, sender.getName(), sender.getDisplayName(),
                Anchor.FEET, sender, false, ResultSink.NONE, null);
    }

    /** An entity as a source, as {@code execute as} or a function tag's entity gives: its own name, position and facing. */
    public static Source entity(Entity e, int level) {
        return new Source(e.getServer(), (WorldServer) e.world, e.getPositionVector(), new Rot(e.rotationPitch, e.rotationYaw), e, level,
                e.getName(), e.getDisplayName(), Anchor.FEET, e, false, ResultSink.NONE, null);
    }

    /**
     * {@code execute as}: another executor. What is told still goes to whoever ran the command, as today's
     * {@code withEntity} keeps its {@code CommandSource}: a player hears "Displaying particle", not the cow.
     */
    public Source withEntity(@Nullable Entity e) {
        if (e == entity) {
            return this;
        }
        return new Source(server, world, pos, rot, e, level, e == null ? "Server" : e.getName(),
                e == null ? new TextComponentString("Server") : e.getDisplayName(), anchor, output, silent, sink, frame);
    }

    public Source withPos(Vec3d p) {
        return new Source(server, world, p, rot, entity, level, name, display, anchor, output, silent, sink, frame);
    }

    public Source withRot(Rot r) {
        return new Source(server, world, pos, r, entity, level, name, display, anchor, output, silent, sink, frame);
    }

    public Source withWorld(WorldServer w) {
        if (w == world) {
            return this;
        }
        // Today's game scales the position by the dimensions' coordinate scale (the nether is 1/8).
        double scale = scale(world) / scale(w);
        Vec3d p = scale == 1 ? pos : new Vec3d(pos.x * scale, pos.y, pos.z * scale);
        return new Source(server, w, p, rot, entity, level, name, display, anchor, output, silent, sink, frame);
    }

    private static double scale(WorldServer w) {
        return w.provider.getMovementFactor();
    }

    public Source withAnchor(Anchor a) {
        return new Source(server, world, pos, rot, entity, level, name, display, a, output, silent, sink, frame);
    }

    public Source withLevel(int l) {
        return new Source(server, world, pos, rot, entity, l, name, display, anchor, output, silent, sink, frame);
    }

    public Source withMaxLevel(int l) {
        return l >= level ? this : withLevel(l);
    }

    public Source withSilent() {
        return silent ? this : new Source(server, world, pos, rot, entity, level, name, display, anchor, output, true, sink, frame);
    }

    public Source withSink(ResultSink s) {
        return new Source(server, world, pos, rot, entity, level, name, display, anchor, output, silent, s, frame);
    }

    /** Adds a sink that runs after the current one. */
    public Source withAlsoSink(ResultSink s) {
        ResultSink first = sink;
        return withSink(first == ResultSink.NONE ? s : (ok, r) -> {
            first.onResult(ok, r);
            s.onResult(ok, r);
        });
    }

    public Source withFrame(@Nullable Exec.Frame f) {
        return new Source(server, world, pos, rot, entity, level, name, display, anchor, output, silent, sink, f);
    }

    /** Facing a point: today's {@code facing(Vec3)}, from the anchor. */
    public Source facing(Vec3d target) {
        Vec3d from = anchor.apply(this);
        double dx = target.x - from.x;
        double dy = target.y - from.y;
        double dz = target.z - from.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        float pitch = wrap((float) -(Math.atan2(dy, h) * 180 / Math.PI));
        float yaw = wrap((float) (Math.atan2(dz, dx) * 180 / Math.PI) - 90);
        return withRot(new Rot(pitch, yaw));
    }

    static float wrap(float deg) {
        float f = deg % 360;
        if (f >= 180) {
            f -= 360;
        }
        if (f < -180) {
            f += 360;
        }
        return f;
    }

    public boolean hasLevel(int l) {
        return level >= l;
    }

    /** @return the entity, or fails as today's game does when there is none */
    public Entity entityOrFail() throws CommandSyntaxException {
        if (entity == null) {
            throw Errors.NOT_ENTITY.create();
        }
        return entity;
    }

    public EntityPlayerMP playerOrFail() throws CommandSyntaxException {
        if (!(entity instanceof EntityPlayerMP)) {
            throw Errors.NOT_PLAYER.create();
        }
        return (EntityPlayerMP) entity;
    }

    public BlockPos blockPos() {
        return new BlockPos(pos);
    }

    /** Today's {@code sendSuccess}: tells the runner (unless silent) and, if {@code admins}, the operators. */
    public void success(ITextComponent message, boolean admins) {
        if (!silent && output != null && output.sendCommandFeedback()) {
            output.sendMessage(message);
        }
        if (admins && !silent) {
            broadcastToAdmins(message);
        }
    }

    private void broadcastToAdmins(ITextComponent message) {
        GameRules rules = server.getWorld(0).getGameRules();
        if (!rules.getBoolean("sendCommandFeedback")) {
            return;
        }
        ITextComponent wrapped = new TextComponentTranslation("chat.type.admin", display, message);
        wrapped.getStyle().setColor(TextFormatting.GRAY).setItalic(true);
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
            if (p != output && server.getPlayerList().canSendCommands(p.getGameProfile())) {
                p.sendMessage(wrapped);
            }
        }
        if (output != server && rules.getBoolean("logAdminCommands")) {
            server.sendMessage(wrapped);
        }
    }

    /** Today's {@code sendFailure}: red, to the runner, unless silent. */
    public void failure(ITextComponent message) {
        if (!silent && output != null) {
            ITextComponent red = message.createCopy();
            red.getStyle().setColor(TextFormatting.RED);
            output.sendMessage(red);
        }
    }

    /** Plain text to the runner regardless of feedback rules (what {@code tellraw @s} does to a player is separate). */
    public void tell(ITextComponent message) {
        if (output != null) {
            output.sendMessage(message);
        }
    }
}
