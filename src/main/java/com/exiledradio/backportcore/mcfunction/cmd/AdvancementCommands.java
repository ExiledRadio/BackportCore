package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.StringArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * {@code advancement grant|revoke <targets> everything | only <advancement> [<criterion>] | from|through|until <advancement>},
 * with today's selectors ({@code @a[scores={...},gamemode=!spectator]}) that 1.12.2's own command does not read.
 *
 * @since 1.9.0
 */
public final class AdvancementCommands {

    static final DynamicCommandExceptionType UNKNOWN = Errors.dynamic("Unknown advancement: %s");
    static final Dynamic2CommandExceptionType NO_CRITERION = Errors.dynamic2("The advancement %s does not contain the criterion '%s'");

    private AdvancementCommands() {
    }

    /** Which advancements a mode takes around the one named. */
    private enum Mode {
        ONLY(false, false), THROUGH(true, true), FROM(false, true), UNTIL(true, false), EVERYTHING(true, true);

        final boolean parents;
        final boolean children;

        Mode(boolean parents, boolean children) {
            this.parents = parents;
            this.children = children;
        }
    }

    public static void register(CommandDispatcher<Source> d) {
        LiteralArgumentBuilder<Source> root = literal("advancement");
        root.requires(level(2));
        for (String action : new String[] {"grant", "revoke"}) {
            boolean grant = action.equals("grant");
            ArgumentBuilder<Source, ?> targets = argument("targets", EntityArg.players());
            targets.then(literal("everything").executes(ctx -> perform(ctx, grant, all(ctx.getSource()))));
            targets.then(literal("only").then(argument("advancement", Ids.id())
                    .executes(ctx -> perform(ctx, grant, around(ctx, Mode.ONLY)))
                    .then(argument("criterion", StringArgumentType.greedyString())
                            .executes(ctx -> criterion(ctx, grant, StringArgumentType.getString(ctx, "criterion"))))));
            for (Mode m : new Mode[] {Mode.FROM, Mode.THROUGH, Mode.UNTIL}) {
                targets.then(literal(m.name().toLowerCase(Locale.ROOT)).then(argument("advancement", Ids.id())
                        .executes(ctx -> perform(ctx, grant, around(ctx, m)))));
            }
            root.then(literal(action).then(targets));
        }
        d.register(root);
    }

    private static Advancement advancement(CommandContext<Source> ctx) throws CommandSyntaxException {
        ResourceLocation id = Ids.id(ctx, "advancement");
        Advancement a = ctx.getSource().server.getAdvancementManager().getAdvancement(id);
        if (a == null) {
            throw UNKNOWN.create(id);
        }
        return a;
    }

    private static List<Advancement> all(Source s) {
        List<Advancement> out = new ArrayList<Advancement>();
        for (Advancement a : s.server.getAdvancementManager().getAdvancements()) {
            out.add(a);
        }
        return out;
    }

    private static List<Advancement> around(CommandContext<Source> ctx, Mode mode) throws CommandSyntaxException {
        Advancement a = advancement(ctx);
        List<Advancement> out = new ArrayList<Advancement>();
        if (mode.parents) {
            for (Advancement p = a.getParent(); p != null; p = p.getParent()) {
                out.add(p);
            }
        }
        out.add(a);
        if (mode.children) {
            children(a, out);
        }
        return out;
    }

    private static void children(Advancement a, List<Advancement> out) {
        for (Advancement c : a.getChildren()) {
            out.add(c);
            children(c, out);
        }
    }

    /** @return whether anything changed */
    private static boolean apply(EntityPlayerMP p, Advancement a, boolean grant) {
        PlayerAdvancements adv = p.getAdvancements();
        AdvancementProgress progress = adv.getProgress(a);
        List<String> criteria = new ArrayList<String>();
        if (grant) {
            if (progress.isDone()) {
                return false;
            }
            progress.getRemaningCriteria().forEach(criteria::add);
            for (String c : criteria) {
                adv.grantCriterion(a, c);
            }
        } else {
            if (!progress.hasProgress()) {
                return false;
            }
            progress.getCompletedCriteria().forEach(criteria::add);
            for (String c : criteria) {
                adv.revokeCriterion(a, c);
            }
        }
        return true;
    }

    private static String name(Advancement a) {
        return a.getDisplayText().getUnformattedText();
    }

    private static int perform(CommandContext<Source> ctx, boolean grant, List<Advancement> list) throws CommandSyntaxException {
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        int changed = 0;
        for (EntityPlayerMP p : players) {
            for (Advancement a : list) {
                if (apply(p, a, grant)) {
                    changed++;
                }
            }
        }
        boolean oneAdv = list.size() == 1;
        boolean onePlayer = players.size() == 1;
        String who = onePlayer ? players.iterator().next().getName() : players.size() + " players";
        if (changed == 0) {
            String what = oneAdv ? "advancement " + name(list.get(0)) : list.size() + " advancements";
            String them = oneAdv ? "it" : "them";
            throw Errors.simple(grant ? "Couldn't grant " + what + " to " + who + " as they already have " + them
                    : "Couldn't revoke " + what + " from " + who + " as they don't have " + them).create();
        }
        String what = oneAdv ? "the advancement " + name(list.get(0)) : list.size() + " advancements";
        ctx.getSource().success(msg(grant ? "Granted %s to %s" : "Revoked %s from %s", what, who), true);
        return changed;
    }

    private static int criterion(CommandContext<Source> ctx, boolean grant, String criterion) throws CommandSyntaxException {
        Advancement a = advancement(ctx);
        if (!a.getCriteria().containsKey(criterion)) {
            throw NO_CRITERION.create(name(a), criterion);
        }
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        int changed = 0;
        for (EntityPlayerMP p : players) {
            if (grant ? p.getAdvancements().grantCriterion(a, criterion) : p.getAdvancements().revokeCriterion(a, criterion)) {
                changed++;
            }
        }
        String who = players.size() == 1 ? players.iterator().next().getName() : players.size() + " players";
        if (changed == 0) {
            throw Errors.simple((grant ? "Couldn't grant criterion '" : "Couldn't revoke criterion '") + criterion + "' of advancement " + name(a)
                    + (grant ? " to " : " from ") + who + (grant ? " as they already have it" : " as they don't have it")).create();
        }
        ctx.getSource().success(msg(grant ? "Granted criterion '%s' of advancement %s to %s" : "Revoked criterion '%s' of advancement %s from %s",
                criterion, name(a), who), true);
        return changed;
    }
}
