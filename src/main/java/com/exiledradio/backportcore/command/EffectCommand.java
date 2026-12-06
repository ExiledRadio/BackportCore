package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.command.CommandEffect;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * 1.13's {@code /effect} as 26.3 has it, beside 1.12.2's (setting {@code commands.modernSyntax}):
 * <ul>
 * <li>{@code /effect give <targets> <effect> [<seconds>|infinite] [<amplifier>] [<hideParticles>]}: seconds 1 to
 * 1000000 (30 by default; an instant effect takes them as ticks, 1 by default), amplifier 0 to 255.</li>
 * <li>{@code /effect clear [<targets>] [<effect>]}: no targets is the command's own entity.</li>
 * </ul>
 * 26.3's messages, errors and result (the number of entities changed). Any other first word, or a line that only the
 * old form reads (a player named {@code give} or {@code clear}), runs 1.12.2's command unchanged.
 *
 * <p>{@code infinite} stores {@link InfiniteEffects#INFINITE}, which never counts down (patch P134).
 */
public final class EffectCommand extends CommandEffect {

    static final int MAX_SECONDS = 1000000;
    private static final String USAGE = "commands.backportcore.effect.usage";

    @Override
    public String getUsage(ICommandSender sender) {
        return USAGE;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0 || !"give".equals(args[0]) && !"clear".equals(args[0])) {
            super.execute(server, sender, args);
            return;
        }
        try {
            modern(server, sender, args);
        } catch (CommandException modernError) {
            if (oldFormReads(server, sender, args)) {
                super.execute(server, sender, args);
                return;
            }
            throw modernError;
        }
    }

    /** A player named {@code give} or {@code clear}, and an effect (or {@code clear}) after it. */
    private static boolean oldFormReads(MinecraftServer server, ICommandSender sender, String[] args) {
        if (args.length < 2) {
            return false;
        }
        try {
            getEntity(server, sender, args[0], EntityLivingBase.class);
        } catch (CommandException e) {
            return false;
        }
        return "clear".equals(args[1]) || effect(args[1]) != null;
    }

    private void modern(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        int count;
        if ("give".equals(args[0])) {
            if (args.length < 3 || args.length > 6) {
                throw new WrongUsageException(USAGE);
            }
            List<Entity> targets = Args.entities(server, sender, args[1]);
            Potion potion = effectArg(args[2]);
            int duration;
            if (args.length > 3) {
                if ("infinite".equals(args[3])) {
                    duration = InfiniteEffects.INFINITE;
                } else {
                    int seconds = Args.intArg(args[3], 1, MAX_SECONDS);
                    duration = potion.isInstant() ? seconds : seconds * 20;
                }
            } else {
                duration = potion.isInstant() ? 1 : 600;
            }
            int amplifier = args.length > 4 ? Args.intArg(args[4], 0, 255) : 0;
            boolean hideParticles = args.length > 5 && Args.boolArg(args[5]);
            count = give(targets, potion, duration, amplifier, !hideParticles);
            if (count == 0) {
                throw new CommandException("commands.effect.give.failed");
            }
            TextComponentTranslation name = new TextComponentTranslation(potion.getName());
            if (targets.size() == 1) {
                notifyCommandListener(sender, this, "commands.effect.give.success.single", name, targets.get(0).getDisplayName());
            } else {
                notifyCommandListener(sender, this, "commands.effect.give.success.multiple", name, targets.size());
            }
        } else {
            if (args.length > 3) {
                throw new WrongUsageException(USAGE);
            }
            List<Entity> targets;
            if (args.length == 1) {
                Entity self = sender.getCommandSenderEntity();
                if (self == null) {
                    throw new CommandException("permissions.requires.entity");
                }
                targets = Collections.singletonList(self);
            } else {
                targets = Args.entities(server, sender, args[1]);
            }
            if (args.length == 3) {
                Potion potion = effectArg(args[2]);
                count = clear(targets, potion);
                if (count == 0) {
                    throw new CommandException("commands.effect.clear.specific.failed");
                }
                TextComponentTranslation name = new TextComponentTranslation(potion.getName());
                if (targets.size() == 1) {
                    notifyCommandListener(sender, this, "commands.effect.clear.specific.success.single", name, targets.get(0).getDisplayName());
                } else {
                    notifyCommandListener(sender, this, "commands.effect.clear.specific.success.multiple", name, targets.size());
                }
            } else {
                count = clear(targets, null);
                if (count == 0) {
                    throw new CommandException("commands.effect.clear.everything.failed");
                }
                if (targets.size() == 1) {
                    notifyCommandListener(sender, this, "commands.effect.clear.everything.success.single", targets.get(0).getDisplayName());
                } else {
                    notifyCommandListener(sender, this, "commands.effect.clear.everything.success.multiple", targets.size());
                }
            }
        }
        // 26.3's result: the number of entities changed.
        sender.setCommandStat(CommandResultStats.Type.AFFECTED_ENTITIES, count);
        sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, count);
    }

    /** 26.3's {@code addEffect}: counts a target only when the effect is new to it or changes what it has. */
    private static int give(List<Entity> targets, Potion potion, int duration, int amplifier, boolean particles) {
        int count = 0;
        for (Entity entity : targets) {
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) entity;
            PotionEffect effect = new PotionEffect(potion, duration, amplifier, false, particles);
            if (!living.isPotionApplicable(effect)) {
                continue;
            }
            PotionEffect old = living.getActivePotionEffect(potion);
            // What PotionEffect.combine would change (1.12.2's returns nothing; 26.3's update says whether it did).
            boolean changes = old == null || amplifier > old.getAmplifier()
                    || amplifier == old.getAmplifier() && duration > old.getDuration()
                    || old.getIsAmbient() || particles != old.doesShowParticles();
            if (changes) {
                living.addPotionEffect(effect);
                count++;
            }
        }
        return count;
    }

    /** 26.3's {@code removeAllEffects} / {@code removeEffect}: counts the targets that lost something. */
    private static int clear(List<Entity> targets, @Nullable Potion potion) {
        int count = 0;
        for (Entity entity : targets) {
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) entity;
            if (potion == null) {
                int before = living.getActivePotionEffects().size();
                if (before > 0) {
                    living.clearActivePotions();
                    if (living.getActivePotionEffects().size() < before) {
                        count++;
                    }
                }
            } else if (living.isPotionActive(potion)) {
                living.removePotionEffect(potion);
                if (!living.isPotionActive(potion)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** 26.3's {@code ResourceArgument} for a mob effect: "Can't find element '%s' of type 'minecraft:mob_effect'". */
    private static Potion effectArg(String word) throws CommandException {
        Potion potion = effect(word);
        if (potion == null) {
            throw new CommandException("argument.resource.not_found", id(word), "minecraft:mob_effect");
        }
        return potion;
    }

    /**
     * An effect by registry name ({@code speed}, {@code minecraft:speed}, a mod's {@code modid:name}) or by 1.12.2's
     * number.
     */
    // TODO: one line: return com.exiledradio.backportcore.ownership.EffectIds.resolve(word); once EffectIds is merged.
    @Nullable
    private static Potion effect(String word) {
        try {
            Potion byNumber = Potion.getPotionById(Integer.parseInt(word));
            if (byNumber != null) {
                return byNumber;
            }
        } catch (NumberFormatException ignored) {
            // a name
        }
        return ForgeRegistries.POTIONS.getValue(id(word));
    }

    /** By namespace and path: 1.12.2's one-string constructor drops a one-letter namespace. */
    private static ResourceLocation id(String word) {
        int colon = word.indexOf(':');
        return colon < 0 ? new ResourceLocation("minecraft", word) : new ResourceLocation(word.substring(0, colon), word.substring(colon + 1));
    }

    /** The effect names Tab offers: today's ids. */
    // TODO: one line: return com.exiledradio.backportcore.ownership.EffectIds.names(); once EffectIds is merged
    // (backports' effects such as wildupdatebackport:darkness then show as minecraft:darkness).
    private static java.util.Collection<?> effectNames() {
        return ForgeRegistries.POTIONS.getKeys();
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (!Presentation.isAtLeast("1.13")) {
            return super.getTabCompletions(server, sender, args, targetPos);
        }
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "give", "clear");
        }
        boolean give = "give".equals(args[0]);
        if (!give && !"clear".equals(args[0])) {
            return super.getTabCompletions(server, sender, args, targetPos);
        }
        switch (args.length) {
            case 2:
                return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
            case 3:
                return getListOfStringsMatchingLastWord(args, effectNames());
            case 4:
                return give ? getListOfStringsMatchingLastWord(args, "infinite") : Collections.<String>emptyList();
            case 6:
                return give ? getListOfStringsMatchingLastWord(args, "true", "false") : Collections.<String>emptyList();
            default:
                return Collections.emptyList();
        }
    }
}
