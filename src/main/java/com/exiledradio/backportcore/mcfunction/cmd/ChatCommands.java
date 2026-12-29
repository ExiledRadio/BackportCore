package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.mcfunction.arg.Selector;
import com.exiledradio.backportcore.mcfunction.text.Texts;

import com.google.gson.JsonElement;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketTitle;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * {@code /say}, {@code /tellraw}, {@code /title}, {@code /msg} ({@code tell}, {@code w}), {@code /me} and
 * {@code /teammsg} ({@code tm}).
 *
 * @since 1.9.0
 */
public final class ChatCommands {

    private ChatCommands() {
    }

    /** Today's {@code message}: the rest of the line; selectors in it become names when the source may use them. */
    public static ArgumentType<String> message() {
        return r -> {
            String s = r.getRemaining();
            r.setCursor(r.getTotalLength());
            return s;
        };
    }

    public static ITextComponent message(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        String text = ctx.getArgument(name, String.class);
        Source s = ctx.getSource();
        if (!s.hasLevel(2) || text.indexOf('@') < 0) {
            return new TextComponentString(text);
        }
        ITextComponent out = new TextComponentString("");
        StringBuilder plain = new StringBuilder();
        StringReader r = new StringReader(text);
        while (r.canRead()) {
            char c = r.peek();
            if (c == '@' && r.canRead(2) && "parsen".indexOf(r.peek(1)) >= 0) {
                int start = r.getCursor();
                try {
                    Selector sel = Selector.read(r);
                    out.appendText(plain.toString());
                    plain.setLength(0);
                    out.appendSibling(Texts.join(sel.find(s), null));
                    continue;
                } catch (CommandSyntaxException e) {
                    r.setCursor(start);
                }
            }
            plain.append(r.read());
        }
        out.appendText(plain.toString());
        return out;
    }

    static void register(CommandDispatcher<Source> d) {
        d.register(literal("say").requires(level(2)).then(argument("message", message()).executes(ctx -> {
            ITextComponent m = message(ctx, "message");
            ctx.getSource().server.getPlayerList().sendMessage(new TextComponentTranslation("chat.type.announcement", ctx.getSource().display, m));
            return 1;
        })));

        d.register(literal("tellraw").requires(level(2)).then(argument("targets", EntityArg.players())
                .then(argument("message", Texts.component()).executes(ctx -> {
                    Source s = ctx.getSource();
                    JsonElement json = Texts.component(ctx, "message");
                    int n = 0;
                    for (EntityPlayerMP p : EntityArg.getPlayers(ctx, "targets")) {
                        p.sendMessage(Texts.resolve(json, s, p));
                        n++;
                    }
                    return n;
                }))));

        d.register(literal("title").requires(level(2)).then(argument("targets", EntityArg.players())
                .then(literal("clear").executes(ctx -> title(ctx, SPacketTitle.Type.CLEAR, null)))
                .then(literal("reset").executes(ctx -> title(ctx, SPacketTitle.Type.RESET, null)))
                .then(literal("title").then(argument("title", Texts.component()).executes(ctx -> title(ctx, SPacketTitle.Type.TITLE, "title"))))
                .then(literal("subtitle").then(argument("title", Texts.component()).executes(ctx -> title(ctx, SPacketTitle.Type.SUBTITLE, "title"))))
                .then(literal("actionbar").then(argument("title", Texts.component()).executes(ctx -> title(ctx, SPacketTitle.Type.ACTIONBAR, "title"))))
                .then(literal("times").then(argument("fadeIn", Misc.time(0)).then(argument("stay", Misc.time(0)).then(argument("fadeOut", Misc.time(0))
                        .executes(ctx -> {
                            int in = ctx.getArgument("fadeIn", Integer.class);
                            int stay = ctx.getArgument("stay", Integer.class);
                            int out = ctx.getArgument("fadeOut", Integer.class);
                            Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
                            for (EntityPlayerMP p : players) {
                                p.connection.sendPacket(new SPacketTitle(in, stay, out));
                            }
                            ctx.getSource().success(msg("Changed title display times for %s", Commands.targets(players, "players")), true);
                            return players.size();
                        })))))));

        for (String name : new String[] {"msg", "tell", "w"}) {
            d.register(literal(name).then(argument("targets", EntityArg.players()).then(argument("message", message()).executes(ctx -> {
                ITextComponent m = message(ctx, "message");
                Source s = ctx.getSource();
                Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
                for (EntityPlayerMP p : players) {
                    ITextComponent in = new TextComponentTranslation("commands.message.display.incoming", s.display, m.createCopy());
                    in.getStyle().setColor(TextFormatting.GRAY).setItalic(true);
                    p.sendMessage(in);
                    ITextComponent out = new TextComponentTranslation("commands.message.display.outgoing", p.getDisplayName(), m.createCopy());
                    out.getStyle().setColor(TextFormatting.GRAY).setItalic(true);
                    s.tell(out);
                }
                return players.size();
            }))));
        }

        d.register(literal("me").then(argument("action", message()).executes(ctx -> {
            ctx.getSource().server.getPlayerList().sendMessage(new TextComponentTranslation("chat.type.emote", ctx.getSource().display,
                    message(ctx, "action")));
            return 1;
        })));

        for (String name : new String[] {"teammsg", "tm"}) {
            d.register(literal(name).then(argument("message", message()).executes(ctx -> {
                Source s = ctx.getSource();
                Entity e = s.entityOrFail();
                Team team = e.getTeam();
                if (team == null) {
                    throw Errors.simple("You are not in a team").create();
                }
                ITextComponent m = message(ctx, "message");
                ITextComponent line = new TextComponentString("-> ").appendSibling(new TextComponentString("[" + team.getName() + "] "))
                        .appendSibling(s.display.createCopy()).appendText(" ").appendSibling(m);
                List<EntityPlayerMP> all = s.server.getPlayerList().getPlayers();
                int n = 0;
                for (EntityPlayerMP p : all) {
                    if (p.isOnSameTeam(e) || p == e) {
                        p.sendMessage(line.createCopy());
                        n++;
                    }
                }
                return n;
            })));
        }
    }

    private static int title(CommandContext<Source> ctx, SPacketTitle.Type type, String arg) throws CommandSyntaxException {
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        JsonElement json = arg == null ? null : Texts.component(ctx, arg);
        for (EntityPlayerMP p : players) {
            ITextComponent c = json == null ? null : Texts.resolve(json, ctx.getSource(), p);
            p.connection.sendPacket(new SPacketTitle(type, c));
        }
        String what = type == SPacketTitle.Type.CLEAR ? "Cleared titles" : type == SPacketTitle.Type.RESET ? "Reset title options" : "Showing new "
                + type.name().toLowerCase(Locale.ROOT);
        ctx.getSource().success(msg("%s for %s", what, Commands.targets(players, "players")), true);
        return players.size();
    }
}
