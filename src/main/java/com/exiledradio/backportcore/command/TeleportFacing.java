package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandTP;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.command.server.CommandTeleport;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 1.13's {@code facing} on {@code /tp} and {@code /teleport} (setting {@code commands.modernSyntax}):
 * {@code <targets> <x> <y> <z> facing <x> <y> <z>} and {@code ... facing entity <entity> [eyes|feet]}. Coordinates are
 * relative to the command's own position, as 26.3's. 26.3's messages ("Teleported %s to %s, %s, %s"). Every line
 * 1.12.2 reads (none has {@code facing} as its fifth word) runs 1.12.2's command unchanged.
 */
public final class TeleportFacing {

    private TeleportFacing() {
    }

    /** {@code /tp}: 1.12.2's, plus {@code facing}. */
    public static final class Tp extends CommandTP {
        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            if (!run(this, server, sender, args)) {
                super.execute(server, sender, args);
            }
        }

        @Override
        public boolean isUsernameIndex(String[] args, int index) {
            return !isFacing(args) && super.isUsernameIndex(args, index);
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
            List<String> facing = complete(server, args);
            return facing != null ? facing : super.getTabCompletions(server, sender, args, targetPos);
        }
    }

    /** {@code /teleport}: 1.12.2's, plus {@code facing}. */
    public static final class Teleport extends CommandTeleport {
        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            if (!run(this, server, sender, args)) {
                super.execute(server, sender, args);
            }
        }

        @Override
        public boolean isUsernameIndex(String[] args, int index) {
            return !isFacing(args) && super.isUsernameIndex(args, index);
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
            List<String> facing = complete(server, args);
            return facing != null ? facing : super.getTabCompletions(server, sender, args, targetPos);
        }
    }

    static boolean isFacing(String[] args) {
        return args.length >= 6 && "facing".equals(args[4]);
    }

    /** @return false when the line is not the {@code facing} form (1.12.2's command runs) */
    static boolean run(ICommand command, MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!isFacing(args)) {
            return false;
        }
        List<Entity> targets = Args.entities(server, sender, args[0]);
        Vec3d origin = sender.getPositionVector();
        // 1.12.2's own bounds would say "too big"; 26.3 reads any number and says "Invalid position for teleport".
        double x = CommandBase.parseDouble(origin.x, args[1], Integer.MIN_VALUE, Integer.MAX_VALUE, true);
        double y = CommandBase.parseDouble(origin.y, args[2], Integer.MIN_VALUE, Integer.MAX_VALUE, false);
        double z = CommandBase.parseDouble(origin.z, args[3], Integer.MIN_VALUE, Integer.MAX_VALUE, true);
        if (Math.abs(x) > 3.0E7 || Math.abs(z) > 3.0E7 || Math.abs(y) > 2.0E7) {
            throw new CommandException("commands.teleport.invalidPosition");
        }
        Entity facingEntity = null;
        boolean eyes = false;
        Vec3d facingAt = null;
        if ("entity".equals(args[5])) {
            if (args.length != 7 && args.length != 8) {
                throw new WrongUsageException("commands.backportcore.teleport.usage");
            }
            facingEntity = Args.entity(server, sender, args[6]);
            String anchor = args.length == 8 ? args[7] : "feet";
            if (!"feet".equals(anchor) && !"eyes".equals(anchor)) {
                throw new CommandException("argument.anchor.invalid", anchor);
            }
            eyes = "eyes".equals(anchor);
        } else {
            if (args.length != 8) {
                throw new WrongUsageException("commands.backportcore.teleport.usage");
            }
            facingAt = new Vec3d(CommandBase.parseDouble(origin.x, args[5], true), CommandBase.parseDouble(origin.y, args[6], false),
                    CommandBase.parseDouble(origin.z, args[7], true));
        }
        Responses<Entity> tracker = new Responses<Entity>();
        for (Entity entity : targets) {
            teleport(entity, x, y, z);
            Vec3d at = facingAt != null ? facingAt
                    : new Vec3d(facingEntity.posX, facingEntity.posY + (eyes ? facingEntity.getEyeHeight() : 0.0), facingEntity.posZ);
            RotateCommand.lookAt(entity, at);
            tracker.track(entity);
        }
        String sx = format(x);
        String sy = format(y);
        String sz = format(z);
        tracker.send(sender, command, null, true, "commands.teleport.success.location.single", "commands.teleport.success.location.multiple",
                who -> new Object[] {who, sx, sy, sz});
        return true;
    }

    /** 1.12.2's {@code teleportEntityToCoordinates} with absolute coordinates, keeping the rotation; same world. */
    private static void teleport(Entity entity, double x, double y, double z) {
        entity.dismountRidingEntity();
        if (entity instanceof EntityPlayerMP) {
            ((EntityPlayerMP) entity).connection.setPlayerLocation(x, y, z, entity.rotationYaw, entity.rotationPitch);
        } else {
            entity.setLocationAndAngles(x, y, z, entity.rotationYaw, entity.rotationPitch);
        }
        if (!(entity instanceof EntityLivingBase) || !((EntityLivingBase) entity).isElytraFlying()) {
            entity.motionY = 0.0;
            entity.onGround = true;
        }
        if (entity instanceof EntityLiving) {
            ((EntityLiving) entity).getNavigator().clearPath();
        }
    }

    /** 26.3's {@code formatDouble}: {@code %f}. */
    private static String format(double value) {
        return String.format(Locale.ROOT, "%f", value);
    }

    /** Tab for the {@code facing} words from the 1.13 look on; null leaves it to 1.12.2's. */
    @Nullable
    static List<String> complete(MinecraftServer server, String[] args) {
        if (!Presentation.isAtLeast("1.13")) {
            return null;
        }
        if (args.length == 5) {
            List<String> out = CommandBase.getListOfStringsMatchingLastWord(args, "facing");
            return out.isEmpty() ? null : out;
        }
        if (args.length >= 6 && "facing".equals(args[4])) {
            if (args.length == 6) {
                return CommandBase.getListOfStringsMatchingLastWord(args, "entity");
            }
            if ("entity".equals(args[5])) {
                return args.length == 7 ? CommandBase.getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames())
                        : args.length == 8 ? CommandBase.getListOfStringsMatchingLastWord(args, "eyes", "feet") : Collections.<String>emptyList();
            }
            return Collections.emptyList();
        }
        return null;
    }
}
