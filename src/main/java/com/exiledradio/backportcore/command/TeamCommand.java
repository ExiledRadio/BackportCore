package com.exiledradio.backportcore.command;

import com.google.gson.JsonParseException;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.EntitySelector;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.HoverEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 1.13's {@code /team} as 26.3 has it (setting {@code commands.modernSyntax}; permission level 2), over 1.12.2's
 * scoreboard teams, which {@code /scoreboard teams} still changes: {@code list [<team>]}, {@code add <team>
 * [<displayName>]}, {@code remove}, {@code empty}, {@code join <team> [<members>]}, {@code leave <members>} and
 * {@code modify <team> <option> <value>} (collisionRule, color, deathMessageVisibility, displayName, friendlyFire,
 * nametagVisibility, prefix, seeFriendlyInvisibles, suffix). 26.3's messages and results.
 *
 * <p>Text (display names, prefixes, suffixes) is a JSON text component or plain words; 1.12.2 keeps it as a string,
 * formatting codes included, and limits it as {@code /scoreboard teams} does: team names 16 characters, display names
 * 32, prefixes and suffixes 16 (1.12.2's client reads no more).
 */
public final class TeamCommand extends CommandBase {

    private static final String[] OPTIONS = {"collisionRule", "color", "deathMessageVisibility", "displayName", "friendlyFire",
            "nametagVisibility", "prefix", "seeFriendlyInvisibles", "suffix"};

    @Override
    public String getName() {
        return "team";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.team.usage";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new WrongUsageException(getUsage(sender));
        }
        Scoreboard board = server.getWorld(0).getScoreboard();
        switch (args[0]) {
            case "list":
                if (args.length == 1) {
                    listTeams(sender, board);
                } else if (args.length == 2) {
                    listMembers(sender, team(board, args[1]));
                } else {
                    throw new WrongUsageException(getUsage(sender));
                }
                return;
            case "add":
                if (args.length < 2) {
                    throw new WrongUsageException(getUsage(sender));
                }
                add(sender, board, args[1], args.length > 2 ? text(args, 2, 32, "commands.scoreboard.teams.add.displayTooLong") : args[1]);
                return;
            case "remove":
                needs(args, 2, sender);
                ScorePlayerTeam gone = team(board, args[1]);
                ITextComponent goneName = formatted(gone);
                board.removeTeam(gone);
                Responses.say(sender, this, true, "commands.team.remove.success", goneName);
                Responses.result(sender, board.getTeams().size());
                return;
            case "empty":
                needs(args, 2, sender);
                empty(sender, board, team(board, args[1]));
                return;
            case "join":
                if (args.length < 2) {
                    throw new WrongUsageException(getUsage(sender));
                }
                ScorePlayerTeam team = team(board, args[1]);
                List<Object> joining = args.length == 2 ? Collections.<Object>singletonList(selfHolder(sender)) : members(server, sender, board, args, 2);
                Responses<Object> joined = new Responses<Object>();
                for (Object member : joining) {
                    joined.track(member, board.addPlayerToTeam(holderName(member), team.getName()));
                }
                ITextComponent teamName = formatted(team);
                joined.send(sender, this, null, true, "commands.team.join.success.single", "commands.team.join.success.multiple",
                        who -> new Object[] {who, teamName});
                return;
            case "leave":
                if (args.length < 2) {
                    throw new WrongUsageException(getUsage(sender));
                }
                Responses<Object> left = new Responses<Object>();
                for (Object member : members(server, sender, board, args, 1)) {
                    left.track(member, board.removePlayerFromTeams(holderName(member)));
                }
                left.send(sender, this, null, true, "commands.team.leave.success.single", "commands.team.leave.success.multiple",
                        who -> new Object[] {who});
                return;
            case "modify":
                if (args.length < 4) {
                    throw new WrongUsageException(getUsage(sender));
                }
                modify(sender, team(board, args[1]), args);
                return;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    private void needs(String[] args, int length, ICommandSender sender) throws CommandException {
        if (args.length != length) {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    private void listTeams(ICommandSender sender, Scoreboard board) {
        Collection<ScorePlayerTeam> teams = board.getTeams();
        if (teams.isEmpty()) {
            Responses.say(sender, this, false, "commands.team.list.teams.empty");
        } else {
            List<ITextComponent> names = new ArrayList<ITextComponent>();
            for (ScorePlayerTeam t : teams) {
                names.add(formatted(t));
            }
            Responses.say(sender, this, false, "commands.team.list.teams.success", teams.size(), Responses.list(names));
        }
        Responses.result(sender, teams.size());
    }

    private void listMembers(ICommandSender sender, ScorePlayerTeam team) {
        Collection<String> members = team.getMembershipCollection();
        if (members.isEmpty()) {
            Responses.say(sender, this, false, "commands.team.list.members.empty", formatted(team));
        } else {
            Responses.say(sender, this, false, "commands.team.list.members.success", formatted(team), members.size(), Responses.list(members));
        }
        Responses.result(sender, members.size());
    }

    private void add(ICommandSender sender, Scoreboard board, String name, String displayName) throws CommandException {
        if (board.getTeam(name) != null) {
            throw new CommandException("commands.team.add.duplicate");
        }
        if (name.length() > 16) {
            throw new CommandException("commands.scoreboard.teams.add.tooLong", name, 16);
        }
        ScorePlayerTeam team = board.createTeam(name);
        team.setDisplayName(displayName);
        Responses.say(sender, this, true, "commands.team.add.success", formatted(team));
        Responses.result(sender, board.getTeams().size());
    }

    private void empty(ICommandSender sender, Scoreboard board, ScorePlayerTeam team) throws CommandException {
        List<String> members = new ArrayList<String>(team.getMembershipCollection());
        if (members.isEmpty()) {
            throw new CommandException("commands.team.empty.unchanged");
        }
        for (String member : members) {
            board.removePlayerFromTeam(member, team);
        }
        Responses.say(sender, this, true, "commands.team.empty.success", members.size(), formatted(team));
        Responses.result(sender, members.size());
    }

    private void modify(ICommandSender sender, ScorePlayerTeam team, String[] args) throws CommandException {
        String option = args[2];
        String value = args[3];
        ITextComponent name = formatted(team);
        switch (option) {
            case "collisionRule":
                collisionRule(sender, team, args, value);
                return;
            case "nametagVisibility":
            case "deathMessageVisibility":
                visibility(sender, team, args, option, value);
                return;
            case "color":
                color(sender, team, args, value);
                return;
            case "friendlyFire":
            case "seeFriendlyInvisibles":
                friendly(sender, team, args, option, value);
                return;
            case "displayName": {
                String display = text(args, 3, 32, "commands.scoreboard.teams.add.displayTooLong");
                if (team.getDisplayName().equals(display)) {
                    throw new CommandException("commands.team.option.name.unchanged");
                }
                team.setDisplayName(display);
                done(sender, 0, "commands.team.option.name.success", formatted(team));
                return;
            }
            case "prefix":
            case "suffix": {
                String text = text(args, 3, 16, "commands.backportcore.team.tooLong");
                if ("prefix".equals(option)) {
                    team.setPrefix(text);
                } else {
                    team.setSuffix(text);
                }
                // Not to operators, as 26.3.
                Responses.say(sender, this, false, "commands.team.option." + option + ".success", new TextComponentString(text));
                Responses.result(sender, 1);
                return;
            }
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    /** Whom the members push. */
    private void collisionRule(ICommandSender sender, ScorePlayerTeam team, String[] args, String value) throws CommandException {
        one(args, sender);
        Team.CollisionRule rule = Team.CollisionRule.getByName(value);
        if (rule == null) {
            throw new WrongUsageException(getUsage(sender));
        }
        if (team.getCollisionRule() == rule) {
            throw new CommandException("commands.team.option.collisionRule.unchanged");
        }
        team.setCollisionRule(rule);
        done(sender, 0, "commands.team.option.collisionRule.success", formatted(team), new TextComponentTranslation("team.collision." + rule.name));
    }

    /** Who sees name tags or death messages. */
    private void visibility(ICommandSender sender, ScorePlayerTeam team, String[] args, String option, String value) throws CommandException {
        one(args, sender);
        Team.EnumVisible visible = Team.EnumVisible.getByName(value);
        if (visible == null) {
            throw new WrongUsageException(getUsage(sender));
        }
        boolean tags = "nametagVisibility".equals(option);
        if ((tags ? team.getNameTagVisibility() : team.getDeathMessageVisibility()) == visible) {
            throw new CommandException("commands.team.option." + option + ".unchanged");
        }
        if (tags) {
            team.setNameTagVisibility(visible);
        } else {
            team.setDeathMessageVisibility(visible);
        }
        done(sender, 0, "commands.team.option." + option + ".success", formatted(team),
                new TextComponentTranslation("team.visibility." + visible.internalName));
    }

    /** The color, or {@code reset} for none. */
    private void color(ICommandSender sender, ScorePlayerTeam team, String[] args, String value) throws CommandException {
        one(args, sender);
        if ("reset".equals(value)) {
            if (team.getColor() == TextFormatting.RESET) {
                throw new CommandException("commands.team.option.color.unchanged");
            }
            team.setColor(TextFormatting.RESET);
            done(sender, 0, "commands.team.option.color.clear.success", formatted(team));
            return;
        }
        TextFormatting color = TextFormatting.getValueByName(value);
        if (color == null || !color.isColor()) {
            throw new CommandException("argument.color.invalid", value);
        }
        if (team.getColor() == color) {
            throw new CommandException("commands.team.option.color.unchanged");
        }
        team.setColor(color);
        done(sender, 0, "commands.team.option.color.success", formatted(team), value);
    }

    /** Whether members hurt each other, or see each other invisible. */
    private void friendly(ICommandSender sender, ScorePlayerTeam team, String[] args, String option, String value) throws CommandException {
        one(args, sender);
        boolean allowed = Args.boolArg(value);
        boolean fire = "friendlyFire".equals(option);
        String base = fire ? "commands.team.option.friendlyfire." : "commands.team.option.seeFriendlyInvisibles.";
        if ((fire ? team.getAllowFriendlyFire() : team.getSeeFriendlyInvisiblesEnabled()) == allowed) {
            throw new CommandException(base + (allowed ? "alreadyEnabled" : "alreadyDisabled"));
        }
        if (fire) {
            team.setAllowFriendlyFire(allowed);
        } else {
            team.setSeeFriendlyInvisiblesEnabled(allowed);
        }
        done(sender, 0, base + (allowed ? "enabled" : "disabled"), formatted(team));
    }

    private void one(String[] args, ICommandSender sender) throws CommandException {
        needs(args, 4, sender);
    }

    private void done(ICommandSender sender, int result, String key, Object... args) {
        Responses.say(sender, this, true, key, args);
        Responses.result(sender, result);
    }

    /** 26.3's {@code TeamArgument}: "Unknown team '%s'". */
    private static ScorePlayerTeam team(Scoreboard board, String name) throws CommandException {
        ScorePlayerTeam team = board.getTeam(name);
        if (team == null) {
            throw new CommandException("team.notFound", name);
        }
        return team;
    }

    /**
     * A text argument from word {@code from} on: a JSON text component, or the words as they are. 1.12.2 stores the
     * text with its formatting codes.
     */
    static String text(String[] args, int from, int max, String tooLong) throws CommandException {
        String raw = buildString(args, from);
        String text;
        try {
            ITextComponent component = ITextComponent.Serializer.jsonToComponent(raw);
            text = component == null ? raw : component.getFormattedText();
            if (text.endsWith(TextFormatting.RESET.toString())) {
                text = text.substring(0, text.length() - 2);
            }
        } catch (JsonParseException | IllegalStateException e) {
            text = raw;
        }
        if (text.length() > max) {
            throw new CommandException(tooLong, text, max);
        }
        return text;
    }

    /** 26.3's {@code PlayerTeam.getFormattedDisplayName}: [name] in the team's color, its id on hover. */
    static ITextComponent formatted(ScorePlayerTeam team) {
        ITextComponent out = new TextComponentString("[" + team.getDisplayName() + "]");
        out.getStyle().setInsertion(team.getName())
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(team.getName())));
        if (team.getColor() != TextFormatting.RESET) {
            out.getStyle().setColor(team.getColor());
        }
        return out;
    }

    /** The command's own entity as a score holder ("No relevant score holders could be found" without one). */
    private static Object selfHolder(ICommandSender sender) throws CommandException {
        Entity self = sender.getCommandSenderEntity();
        if (self == null) {
            throw new CommandException("argument.scoreHolder.empty");
        }
        return self;
    }

    /**
     * 26.3's {@code ScoreHolderArgument.scoreHolders()}: each word a selector (its entities), {@code *} (every name on
     * the scoreboard) or a name.
     */
    private static List<Object> members(MinecraftServer server, ICommandSender sender, Scoreboard board, String[] args, int from) throws CommandException {
        List<Object> out = new ArrayList<Object>();
        for (int i = from; i < args.length; i++) {
            String word = args[i];
            if ("*".equals(word)) {
                out.addAll(board.getObjectiveNames());
            } else if (EntitySelector.isSelector(word)) {
                out.addAll(EntitySelector.matchEntities(sender, word, Entity.class));
            } else {
                out.add(word);
            }
        }
        if (out.isEmpty()) {
            throw new CommandException("argument.scoreHolder.empty");
        }
        return out;
    }

    /** 1.12.2's scoreboard name: a player's name, another entity's UUID. */
    private static String holderName(Object member) {
        if (member instanceof EntityPlayer) {
            return ((EntityPlayer) member).getName();
        }
        if (member instanceof Entity) {
            return ((Entity) member).getCachedUniqueIdString();
        }
        return (String) member;
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        Scoreboard board = server.getWorld(0).getScoreboard();
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "list", "add", "remove", "empty", "join", "leave", "modify");
        }
        String verb = args[0];
        if (args.length == 2 && ("list".equals(verb) || "remove".equals(verb) || "empty".equals(verb) || "join".equals(verb) || "modify".equals(verb))) {
            return getListOfStringsMatchingLastWord(args, board.getTeamNames());
        }
        if ("leave".equals(verb) || "join".equals(verb) && args.length >= 3) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if ("modify".equals(verb)) {
            if (args.length == 3) {
                return getListOfStringsMatchingLastWord(args, OPTIONS);
            }
            if (args.length == 4) {
                switch (args[2]) {
                    case "collisionRule":
                        return getListOfStringsMatchingLastWord(args, "always", "never", "pushOtherTeams", "pushOwnTeam");
                    case "nametagVisibility":
                    case "deathMessageVisibility":
                        return getListOfStringsMatchingLastWord(args, "always", "never", "hideForOtherTeams", "hideForOwnTeam");
                    case "color":
                        List<String> colors = new ArrayList<String>(TextFormatting.getValidValues(true, false));
                        colors.add("reset");
                        return getListOfStringsMatchingLastWord(args, colors);
                    case "friendlyFire":
                    case "seeFriendlyInvisibles":
                        return getListOfStringsMatchingLastWord(args, "true", "false");
                    default:
                        return Collections.emptyList();
                }
            }
        }
        return Collections.emptyList();
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }
}
