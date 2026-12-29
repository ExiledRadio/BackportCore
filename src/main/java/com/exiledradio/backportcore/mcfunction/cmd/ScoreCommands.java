package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.BoolArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.ModernStats;
import com.exiledradio.backportcore.mcfunction.ScoreSync;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.mcfunction.arg.Objectives;
import com.exiledradio.backportcore.mcfunction.arg.Selector;
import com.exiledradio.backportcore.mcfunction.arg.Teams;
import com.exiledradio.backportcore.mcfunction.arg.Things;
import com.exiledradio.backportcore.mcfunction.text.Texts;

import com.google.gson.JsonElement;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * Today's {@code /scoreboard} (today's criteria names, number formats, display names and auto-update kept for packs
 * that read them back), {@code /trigger}, and {@code /team join|leave} with today's selectors over Core's {@code /team}.
 *
 * <p>1.12.2's client draws neither number formats nor score display names: they are kept (in the world's
 * {@code backportcore_scoreboard} data) and accepted, so packs that set them run, but the sidebar shows plain numbers.
 *
 * @since 1.9.0
 */
public final class ScoreCommands {

    static final SimpleCommandExceptionType EXISTS = Errors.simple("An objective already exists by that name");
    static final DynamicCommandExceptionType BAD_CRITERION = Errors.dynamic("Unknown criterion '%s'");
    static final SimpleCommandExceptionType NOT_TRIGGER = Errors.simple("That objective is not a 'trigger' objective");
    static final SimpleCommandExceptionType ONLY_TRIGGER = Errors.simple("You can only trigger objectives that are 'trigger' type");
    static final SimpleCommandExceptionType LOCKED = Errors.simple("You cannot trigger this objective yet");
    static final SimpleCommandExceptionType DISPLAY_UNCHANGED = Errors.simple("Nothing changed. That display slot is already showing that objective");
    static final SimpleCommandExceptionType DISPLAY_EMPTY = Errors.simple("Nothing changed. That display slot is already empty");
    static final SimpleCommandExceptionType SWAP_SAME = Errors.simple("Can't swap a score with itself");
    static final SimpleCommandExceptionType DIVIDE_ZERO = Errors.simple("Can't divide by zero");
    static final DynamicCommandExceptionType UNKNOWN_TEAM = Errors.dynamic("Unknown team '%s'");

    private ScoreCommands() {
    }

    // ---- criteria

    private static final Map<String, String> CUSTOM = new HashMap<String, String>();

    static {
        CUSTOM.put("play_time", "playOneMinute");
        CUSTOM.put("play_one_minute", "playOneMinute");
        CUSTOM.put("walk_under_water_one_cm", "diveOneCm");
        CUSTOM.put("walk_on_water_one_cm", "swimOneCm");
        CUSTOM.put("open_chest", "chestOpened");
        CUSTOM.put("open_enderchest", "enderchestOpened");
        CUSTOM.put("open_shulker_box", "shulkerBoxOpened");
        CUSTOM.put("play_noteblock", "noteblockPlayed");
        CUSTOM.put("tune_noteblock", "noteblockTuned");
        CUSTOM.put("pot_flower", "flowerPotted");
        CUSTOM.put("trigger_trapped_chest", "trappedChestTriggered");
        CUSTOM.put("clean_armor", "armorCleaned");
        CUSTOM.put("clean_banner", "bannerCleaned");
        CUSTOM.put("clean_shulker_box", "shulkerBoxCleaned");
        CUSTOM.put("interact_with_brewingstand", "brewingstandInteraction");
        CUSTOM.put("interact_with_beacon", "beaconInteraction");
        CUSTOM.put("interact_with_crafting_table", "craftingTableInteraction");
        CUSTOM.put("interact_with_furnace", "furnaceInteraction");
        CUSTOM.put("inspect_dispenser", "dispenserInspected");
        CUSTOM.put("inspect_dropper", "dropperInspected");
        CUSTOM.put("inspect_hopper", "hopperInspected");
        CUSTOM.put("fill_cauldron", "cauldronFilled");
        CUSTOM.put("use_cauldron", "cauldronUsed");
        CUSTOM.put("eat_cake_slice", "cakeSlicesEaten");
        CUSTOM.put("sleep_in_bed", "sleepInBed");
        CUSTOM.put("enchant_item", "itemEnchanted");
        CUSTOM.put("play_record", "recordPlayed");
        CUSTOM.put("talked_to_villager", "talkedToVillager");
        CUSTOM.put("traded_with_villager", "tradedWithVillager");
    }

    /** 1.12.2's criterion for one written today's way, or null when 1.12.2 has none like it. */
    @Nullable
    public static IScoreCriteria criterion(String name) {
        IScoreCriteria same = IScoreCriteria.INSTANCES.get(name);
        if (same != null) {
            return same;
        }
        String legacy = legacyCriterion(name);
        IScoreCriteria c = legacy == null ? null : IScoreCriteria.INSTANCES.get(legacy);
        if (c == null && itemOrEntityStatistic(name)) {
            // Today's id with no 1.12.2 statistic (a crafted item with no recipe, an item no mod adds): an objective
            // that never counts, kept as dummy so it outlives a restart. A function using it still loads.
            return IScoreCriteria.DUMMY;
        }
        return c;
    }

    /** {@code minecraft.used:minecraft.trident}: a statistic about an item, block or entity type, by a well-formed id. */
    private static boolean itemOrEntityStatistic(String name) {
        int colon = name.indexOf(':');
        if (colon < 0) {
            return false;
        }
        switch (strip(name.substring(0, colon).replace('.', ':'))) {
            case "mined":
            case "crafted":
            case "used":
            case "broken":
            case "picked_up":
            case "dropped":
            case "killed":
            case "killed_by":
                return name.substring(colon + 1).replace('.', ':').matches("([a-z0-9_.\\-]+:)?[a-z0-9_.\\-/]+");
            default:
                return false;
        }
    }

    @Nullable
    static String legacyCriterion(String name) {
        int colon = name.indexOf(':');
        if (colon < 0) {
            return null;
        }
        String type = strip(name.substring(0, colon).replace('.', ':'));
        String value = name.substring(colon + 1).replace('.', ':');
        switch (type) {
            case "custom": {
                String id = strip(value);
                // today's statistics 1.12.2 never kept: Core keeps them (ModernStats)
                String added = ModernStats.legacyId(id);
                if (added != null) {
                    return added;
                }
                String mapped = CUSTOM.get(id);
                return "stat." + (mapped != null ? mapped : camel(id));
            }
            case "mined": {
                Block b = block(value);
                if (b == null) {
                    return null;
                }
                // a block 1.12.2 keeps no statistic for (it has no item: wheat, carrots): Core's (ModernStats)
                String own = ModernStats.minedId(b);
                return own != null ? own : "stat.mineBlock." + b.getRegistryName().toString().replace(':', '.');
            }
            case "crafted":
            case "used":
            case "broken":
            case "picked_up":
            case "dropped": {
                Item item = item(value);
                if (item == null) {
                    return null;
                }
                String kind = type.equals("crafted") ? "craftItem" : type.equals("used") ? "useItem" : type.equals("broken") ? "breakItem"
                        : type.equals("picked_up") ? "pickup" : "drop";
                return "stat." + kind + "." + item.getRegistryName().toString().replace(':', '.');
            }
            case "killed":
            case "killed_by": {
                ResourceLocation id = value.indexOf(':') < 0 ? new ResourceLocation("minecraft", value) : new ResourceLocation(value);
                String n = EntityList.getTranslationName(id);
                if (n == null) {
                    return null;
                }
                return (type.equals("killed") ? "stat.killEntity." : "stat.entityKilledBy.") + n;
            }
            default:
                return null;
        }
    }

    private static String strip(String s) {
        return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
    }

    private static String camel(String snake) {
        StringBuilder sb = new StringBuilder();
        boolean up = false;
        for (char c : snake.toCharArray()) {
            if (c == '_') {
                up = true;
            } else {
                sb.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        return sb.toString();
    }

    @Nullable
    private static Block block(String id) {
        try {
            Things.BlockInput in = (Things.BlockInput) Things.block().parse(new StringReader(id));
            return in.resolve().state.getBlock();
        } catch (CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static Item item(String id) {
        try {
            ItemStack s = ((Things.ItemInput) Things.item().parse(new StringReader(id))).create(1);
            return s.isEmpty() ? null : s.getItem();
        } catch (CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    static ArgumentType<String> criterionArg() {
        return r -> {
            int start = r.getCursor();
            while (r.canRead() && r.peek() != ' ') {
                r.skip();
            }
            String s = r.getString().substring(start, r.getCursor());
            if (criterion(s) == null) {
                r.setCursor(start);
                throw BAD_CRITERION.createWithContext(r, s);
            }
            return s;
        };
    }

    // ---- what 1.12.2's scoreboard does not keep

    /** Number formats, score display names and auto-update, per world. */
    public static final class Extras extends WorldSavedData {
        static final String NAME = "backportcore_scoreboard";
        NBTTagCompound data = new NBTTagCompound();

        public Extras(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            data = nbt.getCompoundTag("data");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            nbt.setTag("data", data);
            return nbt;
        }

        static Extras get(MinecraftServer server) {
            WorldServer w = server.getWorld(0);
            Extras e = (Extras) w.getMapStorage().getOrLoadData(Extras.class, NAME);
            if (e == null) {
                e = new Extras(NAME);
                w.getMapStorage().setData(NAME, e);
            }
            return e;
        }

        NBTTagCompound objective(String name) {
            NBTTagCompound o = data.getCompoundTag("objectives").getCompoundTag(name);
            NBTTagCompound all = data.getCompoundTag("objectives");
            all.setTag(name, o);
            data.setTag("objectives", all);
            markDirty();
            return o;
        }

        @Override
        public void markDirty() {
            super.markDirty();
            ScoreSync.changed();
        }

        /** Every objective's extras, as clients draw them. */
        public static NBTTagCompound snapshot(MinecraftServer server) {
            return get(server).data.getCompoundTag("objectives").copy();
        }

        void removeObjective(String name) {
            data.getCompoundTag("objectives").removeTag(name);
            markDirty();
        }
    }

    // ---- registration

    public static void register(CommandDispatcher<Source> d) {
        LiteralArgumentBuilder<Source> sb = literal("scoreboard").requires(level(2));
        sb.then(objectives());

        sb.then(players());
        d.register(sb);

        d.register(literal("trigger").then(argument("objective", Objectives.objective())
                .executes(ctx -> trigger(ctx, null, 1))
                .then(literal("add").then(argument("value", IntegerArgumentType.integer())
                        .executes(ctx -> trigger(ctx, "add", IntegerArgumentType.getInteger(ctx, "value")))))
                .then(literal("set").then(argument("value", IntegerArgumentType.integer())
                        .executes(ctx -> trigger(ctx, "set", IntegerArgumentType.getInteger(ctx, "value")))))));
    }

    /** {@code scoreboard objectives}: list, add, remove, setdisplay and modify. */
    private static LiteralArgumentBuilder<Source> objectives() {
        return literal("objectives")
                .then(literal("list").executes(ScoreCommands::listObjectives))
                .then(literal("add").then(argument("objective", Ids.name()).then(argument("criteria", criterionArg())
                        .executes(ctx -> add(ctx, null))
                        .then(argument("displayName", Texts.component()).executes(ctx -> add(ctx, Texts.component(ctx, "displayName")))))))
                .then(literal("remove").then(argument("objective", Objectives.objective()).executes(ctx -> {
                    ScoreObjective o = Objectives.get(ctx, "objective");
                    Objectives.board(ctx.getSource()).removeObjective(o);
                    Objectives.forget(ctx.getSource().server, o);
                    Extras.get(ctx.getSource().server).removeObjective(o.getName());
                    ctx.getSource().success(msg("Removed objective %s", shown(o)), true);
                    return Objectives.board(ctx.getSource()).getScoreObjectives().size();
                })))
                .then(literal("setdisplay").then(argument("slot", Ids.name())
                        .executes(ctx -> setDisplay(ctx, null))
                        .then(argument("objective", Objectives.objective()).executes(ctx -> setDisplay(ctx, Objectives.get(ctx, "objective"))))))
                .then(literal("modify").then(argument("objective", Objectives.objective())
                        .then(literal("displayname").then(argument("displayName", Texts.component()).executes(ctx -> {
                            ScoreObjective o = Objectives.get(ctx, "objective");
                            o.setDisplayName(legacy(Texts.resolve(Texts.component(ctx, "displayName"), ctx.getSource(), null)));
                            ctx.getSource().success(msg("Changed the display name of %s to %s", Objectives.name(o), shown(o)), true);
                            return 0;
                        })))
                        .then(literal("rendertype").then(argument("type", Misc.word("render type", "integer", "hearts")).executes(ctx -> {
                            ScoreObjective o = Objectives.get(ctx, "objective");
                            String t = ctx.getArgument("type", String.class);
                            o.setRenderType(t.equals("hearts") ? IScoreCriteria.EnumRenderType.HEARTS : IScoreCriteria.EnumRenderType.INTEGER);
                            ctx.getSource().success(msg("Changed the render type of objective %s", shown(o)), true);
                            return 0;
                        })))
                        .then(literal("displayautoupdate").then(argument("value", BoolArgumentType.bool()).executes(ctx -> {
                            ScoreObjective o = Objectives.get(ctx, "objective");
                            boolean on = BoolArgumentType.getBool(ctx, "value");
                            Extras.get(ctx.getSource().server).objective(o.getName()).setBoolean("display_auto_update", on);
                            ctx.getSource().success(msg(on ? "Enabled display auto-update for objective %s"
                                    : "Disabled display auto-update for objective %s", Objectives.name(o)), true);
                            return 0;
                        })))
                        .then(numberFormat(literal("numberformat"), (ctx, f) -> {
                            ScoreObjective o = Objectives.get(ctx, "objective");
                            NBTTagCompound e = Extras.get(ctx.getSource().server).objective(o.getName());
                            if (f == null) {
                                e.removeTag("number_format");
                                ctx.getSource().success(msg("Cleared default number format of objective %s", Objectives.name(o)), true);
                            } else {
                                e.setString("number_format", f);
                                ctx.getSource().success(msg("Changed default number format of objective %s", Objectives.name(o)), true);
                            }
                            return 0;
                        }))));
    }

    /** {@code scoreboard players}: the scores of holders. */
    private static LiteralArgumentBuilder<Source> players() {
        LiteralArgumentBuilder<Source> players = literal("players");
        players.then(literal("list").executes(ScoreCommands::listHolders)
                .then(argument("target", EntityArg.holder(false)).executes(ScoreCommands::listScores)));
        players.then(literal("get").then(argument("target", EntityArg.holder(false)).then(argument("objective", Objectives.objective()).executes(ctx -> {
            String name = EntityArg.holder(ctx, "target");
            ScoreObjective o = Objectives.get(ctx, "objective");
            Integer v = Objectives.value(Objectives.board(ctx.getSource()), name, o);
            if (v == null) {
                throw Errors.simple("Can't get value of " + Objectives.name(o) + " for " + name + "; none is set").create();
            }
            ctx.getSource().success(msg("%s has %s %s", name, v, shown(o)), false);
            return v;
        }))));
        players.then(change("set", (now, v) -> v));
        players.then(change("add", (now, v) -> now + v));
        players.then(change("remove", (now, v) -> now - v));
        players.then(literal("reset").then(argument("targets", EntityArg.holder(true))
                .executes(ctx -> reset(ctx, null))
                .then(argument("objective", Objectives.objective()).executes(ctx -> reset(ctx, Objectives.get(ctx, "objective"))))));
        players.then(literal("enable").then(argument("targets", EntityArg.holder(true)).then(argument("objective", Objectives.objective()).executes(ctx -> {
            ScoreObjective o = Objectives.get(ctx, "objective");
            if (o.getCriteria() != IScoreCriteria.TRIGGER) {
                throw NOT_TRIGGER.create();
            }
            Scoreboard b = Objectives.board(ctx.getSource());
            Collection<String> names = holders(ctx, "targets", o);
            int n = 0;
            for (String name : names) {
                Score s = b.getOrCreateScore(name, o);
                if (s.isLocked()) {
                    s.setLocked(false);
                    n++;
                }
            }
            if (n == 0) {
                throw Errors.simple("Nothing changed. That trigger is already enabled").create();
            }
            ctx.getSource().success(msg("Enabled trigger %s for %s", shown(o), describe(names)), true);
            return n;
        }))));
        players.then(literal("operation").then(argument("targets", EntityArg.holder(true)).then(argument("targetObjective", Objectives.objective())
                .then(argument("operation", Misc.operation())
                        .then(argument("source", EntityArg.holder(true)).then(argument("sourceObjective", Objectives.objective())
                        .executes(ScoreCommands::operation)))))));
        LiteralArgumentBuilder<Source> display = literal("display");
        display.then(literal("name").then(argument("targets", EntityArg.holder(true)).then(argument("objective", Objectives.objective())
                .executes(ctx -> holderExtra(ctx, "name", null))
                .then(argument("name", Texts.component()).executes(ctx -> holderExtra(ctx, "name", Texts.component(ctx, "name").toString()))))));
        display.then(literal("numberformat").then(argument("targets", EntityArg.holder(true)).then(numberFormat(argument("objective", Objectives.objective()),
                (ctx, f) -> holderExtra(ctx, "number_format", f)))));
        players.then(display);
        return players;
    }

    /** The extras of {@code /team} over Core's {@code /team}: {@code join} and {@code leave} with today's selectors. */
    public static void registerTeam(CommandDispatcher<Source> d, ArgumentBuilder<Source, ?> rest) {
        d.register(literal("team").requires(level(2))
                .then(literal("join").then(argument("team", Ids.name())
                        .executes(ctx -> {
                            Source s = ctx.getSource();
                            if (s.entity == null) {
                                throw Errors.NOT_ENTITY.create();
                            }
                            return join(ctx, Collections.singletonList(Selector.holderName(s.entity)));
                        })
                        .then(argument("members", EntityArg.holder(true)).executes(ctx -> join(ctx, EntityArg.holders(ctx, "members"))))))
                .then(literal("leave").then(argument("members", EntityArg.holder(true)).executes(ctx -> {
                    Scoreboard b = Objectives.board(ctx.getSource());
                    Collection<String> names = EntityArg.holders(ctx, "members");
                    int n = 0;
                    for (String name : names) {
                        if (b.removePlayerFromTeams(name)) {
                            n++;
                        }
                    }
                    if (n == 0) {
                        throw Errors.simple("None of these members were on a team").create();
                    }
                    ctx.getSource().success(msg("Removed %s from any team", describe(names)), true);
                    return n;
                })))
                .then(rest));
    }

    private static int join(CommandContext<Source> ctx, Collection<String> names) throws CommandSyntaxException {
        String team = ctx.getArgument("team", String.class);
        Scoreboard b = Objectives.board(ctx.getSource());
        ScorePlayerTeam t = Teams.find(b, ctx.getSource().server, team);
        if (t == null) {
            throw UNKNOWN_TEAM.create(team);
        }
        for (String name : names) {
            b.addPlayerToTeam(name, t.getName());
        }
        ctx.getSource().success(msg("Added %s to team %s", describe(names), t.getDisplayName()), true);
        return names.size();
    }

    // ---- objectives

    private static String legacy(ITextComponent c) {
        String s = c.getFormattedText();
        return s.endsWith(TextFormatting.RESET.toString()) ? s.substring(0, s.length() - 2) : s;
    }

    private static int add(CommandContext<Source> ctx, @Nullable JsonElement display) throws CommandSyntaxException {
        String name = ctx.getArgument("objective", String.class);
        Scoreboard b = Objectives.board(ctx.getSource());
        if (Objectives.find(b, ctx.getSource().server, name) != null) {
            throw EXISTS.create();
        }
        IScoreCriteria c = criterion(ctx.getArgument("criteria", String.class));
        ScoreObjective o = Objectives.create(b, ctx.getSource().server, name, c);
        if (display != null) {
            o.setDisplayName(legacy(Texts.resolve(display, ctx.getSource(), null)));
        }
        o.setRenderType(c.getRenderType());
        ctx.getSource().success(msg("Created new objective %s", shown(o)), true);
        return b.getScoreObjectives().size();
    }

    /** An objective as today's feedback names it: its display name in brackets, its own name on hovering. */
    private static ITextComponent shown(ScoreObjective o) {
        ITextComponent c = new TextComponentString(Commands.bracket(o.getDisplayName()));
        c.getStyle().setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new TextComponentString(Objectives.name(o))));
        return c;
    }

    private static int listObjectives(CommandContext<Source> ctx) {
        Collection<ScoreObjective> all = Objectives.board(ctx.getSource()).getScoreObjectives();
        if (all.isEmpty()) {
            ctx.getSource().success(new TextComponentString("There are no objectives"), false);
        } else {
            ITextComponent names = new TextComponentString("");
            for (ScoreObjective o : all) {
                if (!names.getSiblings().isEmpty()) {
                    names.appendText(", ");
                }
                names.appendSibling(shown(o));
            }
            ctx.getSource().success(msg("There are %s objective(s): %s", all.size(), names), false);
        }
        return all.size();
    }

    private static int setDisplay(CommandContext<Source> ctx, @Nullable ScoreObjective o) throws CommandSyntaxException {
        String slotName = ctx.getArgument("slot", String.class);
        String legacyName = slotName.equals("below_name") ? "belowName" : slotName;
        if (legacyName.startsWith("sidebar.team.")) {
            legacyName = "sidebar.team." + legacyName.substring("sidebar.team.".length());
        }
        int slot = Scoreboard.getObjectiveDisplaySlotNumber(legacyName);
        if (slot < 0) {
            throw Errors.simple("Unknown display slot '" + slotName + "'").create();
        }
        Scoreboard b = Objectives.board(ctx.getSource());
        ScoreObjective now = b.getObjectiveInDisplaySlot(slot);
        if (o == null) {
            if (now == null) {
                throw DISPLAY_EMPTY.create();
            }
            b.setObjectiveInDisplaySlot(slot, null);
            ctx.getSource().success(msg("Cleared any objectives in display slot %s", slotName), true);
        } else {
            if (now == o) {
                throw DISPLAY_UNCHANGED.create();
            }
            if (o.getDisplayName().length() > 32) {
                // 1.12.2's client reads at most 32 characters of a shown objective's display name and drops the connection otherwise
                o.setDisplayName(o.getDisplayName().substring(0, 32));
            }
            b.setObjectiveInDisplaySlot(slot, o);
            ctx.getSource().success(msg("Set display slot %s to show objective %s", slotName, shown(o)), true);
        }
        return 0;
    }

    interface FormatSink {
        int accept(CommandContext<Source> ctx, @Nullable String format) throws CommandSyntaxException;
    }

    /** {@code [blank | fixed <text> | styled <style>]}: kept as written. */
    private static ArgumentBuilder<Source, ?> numberFormat(ArgumentBuilder<Source, ?> node, FormatSink sink) {
        return node.executes(ctx -> sink.accept(ctx, null))
                .then(literal("blank").executes(ctx -> sink.accept(ctx, "blank")))
                .then(literal("fixed").then(argument("contents", Texts.component())
                        .executes(ctx -> sink.accept(ctx, "fixed " + Texts.component(ctx, "contents")))))
                .then(literal("styled").then(argument("style", Texts.component())
                        .executes(ctx -> sink.accept(ctx, "styled " + Texts.component(ctx, "style")))));
    }

    // ---- players

    /** Holders, {@code *} meaning every name with a score in the objective. */
    private static Collection<String> holders(CommandContext<Source> ctx, String name, ScoreObjective o) throws CommandSyntaxException {
        return ctx.getArgument(name, EntityArg.Holder.class).names(ctx.getSource(), () -> EntityArg.namesWithScore(ctx.getSource(), o));
    }

    static String describe(Collection<String> names) {
        return names.size() == 1 ? names.iterator().next() : names.size() + " entities";
    }

    interface Change {
        int apply(int now, int value);
    }

    private static ArgumentBuilder<Source, ?> change(String word, Change change) {
        return literal(word).then(argument("targets", EntityArg.holder(true)).then(argument("objective", Objectives.objective())
                .then(argument("score", word.equals("set") ? IntegerArgumentType.integer() : IntegerArgumentType.integer(0)).executes(ctx -> {
                    ScoreObjective o = Objectives.writable(ctx, "objective");
                    int v = IntegerArgumentType.getInteger(ctx, "score");
                    Scoreboard b = Objectives.board(ctx.getSource());
                    Collection<String> names = holders(ctx, "targets", o);
                    int sum = 0;
                    int last = 0;
                    for (String name : names) {
                        Score s = b.getOrCreateScore(name, o);
                        last = change.apply(s.getScorePoints(), v);
                        s.setScorePoints(last);
                        sum += last;
                    }
                    if (word.equals("set")) {
                        ctx.getSource().success(msg("Set %s for %s to %s", shown(o), describe(names), v), true);
                        return v * names.size();
                    }
                    ctx.getSource().success(names.size() == 1
                            ? msg(word.equals("add") ? "Added %s to %s for %s (now %s)" : "Removed %s from %s for %s (now %s)", v, shown(o), describe(names),
                                    last)
                            : msg(word.equals("add") ? "Added %s to %s for %s" : "Removed %s from %s for %s", v, shown(o), describe(names)), true);
                    return sum;
                }))));
    }

    private static int reset(CommandContext<Source> ctx, @Nullable ScoreObjective o) throws CommandSyntaxException {
        Scoreboard b = Objectives.board(ctx.getSource());
        Collection<String> names = o == null ? EntityArg.holders(ctx, "targets") : holders(ctx, "targets", o);
        for (String name : names) {
            b.removeObjectiveFromEntity(name, o);
        }
        ctx.getSource().success(o == null ? msg("Reset all scores for %s", describe(names)) : msg("Reset %s for %s", shown(o), describe(names)), true);
        return names.size();
    }

    private static int listHolders(CommandContext<Source> ctx) {
        Collection<String> names = Objectives.board(ctx.getSource()).getObjectiveNames();
        if (names.isEmpty()) {
            ctx.getSource().success(new TextComponentString("There are no tracked entities"), false);
        } else {
            ctx.getSource().success(msg("There are %s tracked entity/entities: %s", names.size(), String.join(", ", names)), false);
        }
        return names.size();
    }

    private static int listScores(CommandContext<Source> ctx) throws CommandSyntaxException {
        String name = EntityArg.holder(ctx, "target");
        Map<ScoreObjective, Score> scores = Objectives.board(ctx.getSource()).getObjectivesForEntity(name);
        if (scores.isEmpty()) {
            ctx.getSource().success(msg("%s has no scores to show", name), false);
        } else {
            ctx.getSource().success(msg("%s has %s score(s):", name, scores.size()), false);
            for (Map.Entry<ScoreObjective, Score> e : scores.entrySet()) {
                ctx.getSource().success(msg("%s: %s", shown(e.getKey()), e.getValue().getScorePoints()), false);
            }
        }
        return scores.size();
    }

    private static int operation(CommandContext<Source> ctx) throws CommandSyntaxException {
        ScoreObjective to = Objectives.writable(ctx, "targetObjective");
        ScoreObjective from = Objectives.get(ctx, "sourceObjective");
        String op = ctx.getArgument("operation", String.class);
        Scoreboard b = Objectives.board(ctx.getSource());
        Collection<String> targets = holders(ctx, "targets", to);
        Collection<String> sources = holders(ctx, "source", from);
        int sum = 0;
        for (String t : targets) {
            Score a = b.getOrCreateScore(t, to);
            for (String s : sources) {
                Score src = b.getOrCreateScore(s, from);
                apply(op, a, src);
            }
            sum += a.getScorePoints();
        }
        ctx.getSource().success(targets.size() == 1 ? msg("Set %s for %s to %s", shown(to), describe(targets), sum)
                : msg("Set %s for %s entities to %s", shown(to), targets.size(), sum), true);
        return sum;
    }

    static void apply(String op, Score a, Score b) throws CommandSyntaxException {
        int x = a.getScorePoints();
        int y = b.getScorePoints();
        switch (op) {
            case "=":
                a.setScorePoints(y);
                break;
            case "+=":
                a.setScorePoints(x + y);
                break;
            case "-=":
                a.setScorePoints(x - y);
                break;
            case "*=":
                a.setScorePoints(x * y);
                break;
            case "/=":
                if (y == 0) {
                    throw DIVIDE_ZERO.create();
                }
                a.setScorePoints(Math.floorDiv(x, y));
                break;
            case "%=":
                if (y == 0) {
                    throw DIVIDE_ZERO.create();
                }
                a.setScorePoints(Math.floorMod(x, y));
                break;
            case "<":
                a.setScorePoints(Math.min(x, y));
                break;
            case ">":
                a.setScorePoints(Math.max(x, y));
                break;
            default:
                if (a == b) {
                    throw SWAP_SAME.create();
                }
                a.setScorePoints(y);
                b.setScorePoints(x);
                break;
        }
    }

    private static int holderExtra(CommandContext<Source> ctx, String key, @Nullable String value) throws CommandSyntaxException {
        ScoreObjective o = Objectives.get(ctx, "objective");
        Collection<String> names = holders(ctx, "targets", o);
        NBTTagCompound e = Extras.get(ctx.getSource().server).objective(o.getName());
        NBTTagCompound per = e.getCompoundTag("scores");
        for (String name : names) {
            NBTTagCompound h = per.getCompoundTag(name);
            if (value == null) {
                h.removeTag(key);
            } else {
                h.setString(key, value);
            }
            per.setTag(name, h);
        }
        e.setTag("scores", per);
        Extras.get(ctx.getSource().server).markDirty();
        ctx.getSource().success(msg(key.equals("name") ? "Changed the display name of %s in %s" : "Changed the number format of %s in %s", describe(names),
                shown(o)), true);
        return names.size();
    }

    // ---- trigger

    private static int trigger(CommandContext<Source> ctx, @Nullable String how, int value) throws CommandSyntaxException {
        Source s = ctx.getSource();
        if (!(s.entity instanceof EntityPlayerMP)) {
            throw Errors.simple("A player is required to run this command here").create();
        }
        ScoreObjective o = Objectives.get(ctx, "objective");
        if (o.getCriteria() != IScoreCriteria.TRIGGER) {
            throw ONLY_TRIGGER.create();
        }
        Scoreboard b = Objectives.board(s);
        String name = s.entity.getName();
        if (!b.entityHasObjective(name, o)) {
            throw LOCKED.create();
        }
        Score score = b.getOrCreateScore(name, o);
        if (score.isLocked()) {
            throw LOCKED.create();
        }
        score.setLocked(true);
        if ("set".equals(how)) {
            score.setScorePoints(value);
            s.success(msg("Triggered %s (set value to %s)", shown(o), value), true);
        } else {
            score.setScorePoints(score.getScorePoints() + value);
            s.success(how == null ? msg("Triggered %s", shown(o)) : msg("Triggered %s (added %s to value)", shown(o), value), true);
        }
        return score.getScorePoints();
    }
}
