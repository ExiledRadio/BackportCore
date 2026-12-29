package com.exiledradio.backportcore.datapack;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.HoverEvent;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Today's {@code /datapack list [available|enabled]}, {@code enable <pack>} and {@code disable <pack>} over
 * {@link PackRepository}, plus {@code /datapack report [pack]} ({@link PackReport}). Pack names are today's
 * ({@code file/<name>} for a world's), with {@code global/}, {@code structures/} and {@code mod/} for Core's other
 * sources. Permission level 2, as today's.
 *
 * @since 1.8.0
 */
public final class DatapackCommand extends CommandBase {

    @Override
    public String getName() {
        return "datapack";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.datapack.usage";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 1) {
            throw new WrongUsageException(getUsage(sender));
        }
        switch (args[0]) {
            case "list":
                list(sender, args.length > 1 ? args[1] : "");
                return;
            case "enable":
            case "disable":
                if (args.length < 2) {
                    throw new WrongUsageException(getUsage(sender));
                }
                toggle(sender, name(args), args[0].equals("enable"));
                return;
            case "report":
                report(sender, args.length > 1 ? name(args) : null);
                return;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    private static void list(ICommandSender sender, String which) throws CommandException {
        List<PackRepository.Pack> on = new ArrayList<PackRepository.Pack>();
        List<PackRepository.Pack> off = new ArrayList<PackRepository.Pack>();
        for (PackRepository.Pack p : PackRepository.all()) {
            (p.enabled() ? on : off).add(p);
        }
        if (!which.isEmpty() && !which.equals("available") && !which.equals("enabled")) {
            throw new WrongUsageException("commands.backportcore.datapack.usage");
        }
        if (!which.equals("enabled")) {
            sender.sendMessage(off.isEmpty() ? new TextComponentTranslation("commands.datapack.list.available.none")
                    : new TextComponentTranslation("commands.datapack.list.available.success", off.size(), names(off)));
        }
        if (!which.equals("available")) {
            sender.sendMessage(on.isEmpty() ? new TextComponentTranslation("commands.datapack.list.enabled.none")
                    : new TextComponentTranslation("commands.datapack.list.enabled.success", on.size(), names(on)));
        }
    }

    /** The packs as today's game lists them: {@code [a], [b]}, each with its file and format on hover. */
    private static ITextComponent names(List<PackRepository.Pack> packs) {
        TextComponentString out = new TextComponentString("");
        for (int i = 0; i < packs.size(); i++) {
            PackRepository.Pack p = packs.get(i);
            if (i > 0) {
                out.appendText(", ");
            }
            TextComponentString name = new TextComponentString("[" + p.id + "]");
            name.getStyle().setColor(TextFormatting.GREEN);
            TextComponentString hover = new TextComponentString(p.file.getName() + "\nformat " + p.baseFormat());
            if (p.meta.description != null) {
                hover.appendText("\n").appendSibling(p.meta.descriptionComponent());
            }
            name.getStyle().setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover));
            out.appendSibling(name);
        }
        return out;
    }

    /**
     * The pack name from the second word on, as today's string argument reads it: {@code "file/Some Pack.zip"} quoted
     * (with {@code \"} and {@code \\} escapes, or in single quotes), or bare. Since 1.9.0.
     */
    static String name(String[] args) {
        String s = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        if (s.length() >= 2 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.charAt(s.length() - 1) == s.charAt(0)) {
            StringBuilder out = new StringBuilder();
            for (int i = 1; i < s.length() - 1; i++) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < s.length() - 1) {
                    c = s.charAt(++i);
                }
                out.append(c);
            }
            return out.toString();
        }
        return s;
    }

    /** A name as today's suggestions write it: quoted unless every character may stand bare. */
    static String quoted(String id) {
        for (char c : id.toCharArray()) {
            if (!(c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '_' || c == '-' || c == '.' || c == '+')) {
                return "\"" + id.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
            }
        }
        return id;
    }

    private static PackRepository.Pack pack(String id) throws CommandException {
        PackRepository.Pack p = PackRepository.find(id);
        if (p == null) {
            throw new CommandException("commands.datapack.unknown", id);
        }
        return p;
    }

    private static void toggle(ICommandSender sender, String id, boolean on) throws CommandException {
        PackRepository.Pack p = pack(id);
        if (p.required()) {
            throw new CommandException("commands.backportcore.datapack.required", p.id);
        }
        if (p.enabled() == on) {
            throw new CommandException(on ? "commands.datapack.enable.failed" : "commands.datapack.disable.failed", p.id);
        }
        PackRepository.setEnabled(p, on);
        sender.sendMessage(new TextComponentTranslation(on ? "commands.datapack.modify.enable" : "commands.datapack.modify.disable", "[" + p.id + "]"));
        if (p.source != PackRepository.Source.WORLD) {
            sender.sendMessage(new TextComponentTranslation("commands.backportcore.datapack.global"));
        } else {
            // Today's game reloads after a switch: a world pack's recipes and tags come or go now (since 1.9.0).
            WorldPacks.reload(sender.getServer());
        }
    }

    private static void report(ICommandSender sender, @Nullable String id) throws CommandException {
        PackRepository.Pack only = id == null ? null : pack(id);
        PackReport report = PackReport.of(PackRepository.all());
        File file = report.write();
        sender.sendMessage(new TextComponentTranslation("commands.backportcore.datapack.report.claimed",
                report.claimed.toString(), PackFormats.claimedVersion()));
        for (PackReport.Entry e : report.entries()) {
            if (only != null ? e.pack != only : e.pack.source == PackRepository.Source.MOD) {
                continue;
            }
            TextComponentString line = new TextComponentString("[" + e.pack.id + "] ");
            line.getStyle().setColor(e.pack.enabled() ? TextFormatting.GREEN : TextFormatting.GRAY);
            line.appendSibling(new TextComponentString(e.countText()).setStyle(new Style().setColor(TextFormatting.WHITE)));
            sender.sendMessage(line);
            if (only != null) {
                for (String n : e.notes) {
                    sender.sendMessage(new TextComponentString("  " + n));
                }
                for (String r : e.notYetReasons()) {
                    sender.sendMessage(new TextComponentString("  " + r));
                }
            }
        }
        if (only == null) {
            int mods = 0;
            for (PackReport.Entry e : report.entries()) {
                if (e.pack.source == PackRepository.Source.MOD) {
                    mods++;
                }
            }
            sender.sendMessage(new TextComponentTranslation("commands.backportcore.datapack.report.mods", mods));
        }
        if (file != null) {
            sender.sendMessage(new TextComponentTranslation("commands.backportcore.datapack.report.written", file.getPath()));
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "list", "enable", "disable", "report");
        }
        if (args.length == 2 && args[0].equals("list")) {
            return getListOfStringsMatchingLastWord(args, "available", "enabled");
        }
        if (args.length >= 2 && (args[0].equals("enable") || args[0].equals("disable") || args[0].equals("report"))) {
            // Names are quoted as today's (a name with a space spans words: the client replaces only the last one).
            String typed = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            String last = args[args.length - 1];
            List<String> out = new ArrayList<String>();
            for (PackRepository.Pack p : PackRepository.all()) {
                if (args[0].equals("report") || !p.required() && p.enabled() == args[0].equals("disable")) {
                    String q = quoted(p.id);
                    if (q.regionMatches(true, 0, typed, 0, typed.length())) {
                        out.add(q.substring(typed.length() - last.length()));
                    }
                }
            }
            return out;
        }
        return Collections.emptyList();
    }
}
