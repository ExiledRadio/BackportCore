package com.exiledradio.backportcore.datapack;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.HoverEvent;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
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
                toggle(sender, args[1], args[0].equals("enable"));
                return;
            case "report":
                report(sender, args.length > 1 ? args[1] : null);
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
            String desc = p.meta.descriptionText();
            String hover = p.file.getName() + "\nformat " + p.baseFormat() + (desc.isEmpty() ? "" : "\n" + desc);
            name.getStyle().setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(hover)));
            out.appendSibling(name);
        }
        return out;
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
            line.appendSibling(new TextComponentString(e.countText()).setStyle(new net.minecraft.util.text.Style().setColor(TextFormatting.WHITE)));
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
        if (args.length == 2) {
            if (args[0].equals("list")) {
                return getListOfStringsMatchingLastWord(args, "available", "enabled");
            }
            List<String> ids = new ArrayList<String>();
            for (PackRepository.Pack p : PackRepository.all()) {
                if (args[0].equals("report") || !p.required() && p.enabled() == args[0].equals("disable")) {
                    ids.add(p.id);
                }
            }
            return getListOfStringsMatchingLastWord(args, ids);
        }
        return Collections.emptyList();
    }
}
