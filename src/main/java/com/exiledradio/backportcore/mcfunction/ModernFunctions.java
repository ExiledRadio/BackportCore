package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.advancement.PackAdvancements;
import com.exiledradio.backportcore.brigadier.ParseResults;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.suggestion.Suggestion;
import com.exiledradio.backportcore.brigadier.suggestion.Suggestions;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.component.CommandComponents;
import com.exiledradio.backportcore.mcfunction.arg.Objectives;
import com.exiledradio.backportcore.mcfunction.cmd.BossbarCommands;
import com.exiledradio.backportcore.mcfunction.cmd.TimeCommands;
import com.exiledradio.backportcore.structure.DataPacks;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where pack functions meet the game: the engine starts once every mod's commands are registered, packs' functions
 * load, {@code #minecraft:load} and {@code #minecraft:tick} run from the server tick. Chat keeps 1.12.2's syntax first
 * (decision D1, option a): {@code /function} runs a pack function by its id (anything else is 1.12.2's own),
 * {@code /trigger}, {@code /reload} also reloads functions, {@code /modern <command>} runs one line of
 * today's syntax, and {@link TopLevelCommands} adds today's commands 1.12.2 lacks at top level and tries today's syntax
 * when 1.12.2's own command rejects a line.
 *
 * @since 1.9.0
 */
public final class ModernFunctions {

    private ModernFunctions() {
    }

    static boolean on() {
        return CoreConfig.dataPacks.enabled && CoreConfig.dataPacks.functions;
    }

    public static void preInit() {
        ForcedChunks.preInit();
        if (on()) {
            // An enchantment's run_function goes through this engine.
            EffectFunctions.install();
            // Item components in commands go through the full codec (datapack/component).
            CommandComponents.install();
        }
        ModernStats.preInit();
        MinecraftForge.EVENT_BUS.register(new ModernFunctions.Ticker());
        MinecraftForge.EVENT_BUS.register(new ModernFunctions.Rewards());
        ScoreSync.init();
        // 26.3's /posteffect: the player's list reaches the client (PostEffects, client.PostEffectsClient).
        PostEffects.init();
        FMLCommonHandler.instance().bus().register(new ScoreSync.Events());
        MinecraftForge.EVENT_BUS.register(new BossbarCommands.Events());
    }

    /** Registers the chat commands; the engine itself waits for {@link #serverStarted}, when other mods' commands exist. */
    public static void serverStarting(FMLServerStartingEvent event) {
        if (!on()) {
            return;
        }
        ICommand vanillaFunction = event.getServer().getCommandManager().getCommands().get("function");
        ICommand vanillaReload = event.getServer().getCommandManager().getCommands().get("reload");
        event.registerServerCommand(new FunctionChat(vanillaFunction));
        event.registerServerCommand(new ReloadChat(vanillaReload));
        event.registerServerCommand(new ModernChat());
        event.registerServerCommand(new TriggerChat());
        event.registerServerCommand(new PostEffectChat());
    }

    public static void serverStarted(MinecraftServer server) {
        if (!on()) {
            return;
        }
        Engine e = Engine.start(server);
        // Today's commands 1.12.2 lacks at top level, and today's syntax behind the shared ones (TopLevelCommands).
        TopLevelCommands.install(server, e);
        Functions.reload(e);
    }

    public static void serverStopped() {
        Functions.stop();
        Engine.stop();
        ForcedChunks.serverStopped();
        BossbarCommands.serverStopped();
        ScoreSync.serverStopped();
    }

    /**
     * Runs the functions once each server tick, after the tick's queued tasks and before the worlds tick, where today's
     * game runs them. A client's packets (digging, using, dropping) run in that queue in 1.12.2, after
     * {@code ServerTickEvent} START; today they run between ticks, before the functions. So the functions wait for the
     * first world's {@code WorldTickEvent} START: what a player did this tick is seen this tick, before any entity
     * ticks, as VeinMiner needs to find its drop by {@code nbt={Age:0s}}.
     */
    public static final class Ticker {
        /** The server and tick the functions last ran in. */
        private WeakReference<MinecraftServer> ranServer = new WeakReference<MinecraftServer>(null);
        private int ranTick;

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void worldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.START && event.side == Side.SERVER) {
                runOnce();
            }
        }

        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                // no world ticked this tick (never in practice): still run them once
                runOnce();
                if (Engine.get() != null) {
                    ScoreSync.flush(Engine.get().server());
                }
            }
        }

        private void runOnce() {
            Engine e = Engine.get();
            if (e == null || e.server() == ranServer.get() && e.server().getTickCounter() == ranTick) {
                return;
            }
            ranServer = new WeakReference<MinecraftServer>(e.server());
            ranTick = e.server().getTickCounter();
            run(e);
        }

        private static void run(Engine e) {
            Functions f = Functions.get();
            TimeCommands.tick(e.server());
            if (f != null) {
                try {
                    f.tick(e, e.server());
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Pack functions failed this tick.", ex);
                }
            }
        }
    }

    /** A pack advancement's reward function, run as and at the player at permission level 2, as today's game does. */
    public static final class Rewards {
        private static final Set<ResourceLocation> MISSING_REWARDS = ConcurrentHashMap.newKeySet();

        @SubscribeEvent
        public void done(AdvancementEvent event) {
            ResourceLocation fn = PackAdvancements.REWARD_FUNCTIONS.get(event.getAdvancement().getId());
            Engine e = Engine.get();
            Functions f = Functions.get();
            if (fn == null || e == null || f == null || event.getEntityPlayer().world.isRemote) {
                return;
            }
            McFunction mf = f.function(fn);
            if (mf == null) {
                // Today's game skips a missing reward function without a word; one line per advancement here.
                if (MISSING_REWARDS.add(event.getAdvancement().getId())) {
                    BackportCore.LOGGER.warn("Advancement {} names reward function {}, which is not loaded.", event.getAdvancement().getId(), fn);
                }
                return;
            }
            try {
                Exec.call(e, mf, Source.entity(event.getEntityPlayer(), Functions.LEVEL), null);
            } catch (CommandSyntaxException | RuntimeException ex) {
                BackportCore.LOGGER.error("Reward function {} of advancement {} failed: {}", fn, event.getAdvancement().getId(), ex.getMessage());
            }
        }
    }

    // ---- chat commands

    /** {@code /function}: a pack function or tag by today's engine, else 1.12.2's own. */
    static final class FunctionChat extends CommandBase {
        @Nullable
        private final ICommand vanilla;

        FunctionChat(@Nullable ICommand vanilla) {
            this.vanilla = vanilla;
        }

        @Override
        public String getName() {
            return "function";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 2;
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return vanilla != null ? vanilla.getUsage(sender) : "/function <name>";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            Engine e = Engine.get();
            Functions f = Functions.get();
            if (args.length >= 1 && e != null && f != null && isPackFunction(f, args[0])) {
                int r = e.run(Source.of(sender), "function " + String.join(" ", args));
                sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, r);
                return;
            }
            if (vanilla == null) {
                throw new CommandException("commands.function.unknown", args.length > 0 ? args[0] : "");
            }
            vanilla.execute(server, sender, args);
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            List<String> base = vanilla == null ? new ArrayList<String>() : new ArrayList<String>(vanilla.getTabCompletions(server, sender, args, pos));
            Functions f = Functions.get();
            if (args.length == 1 && f != null) {
                List<String> ids = new ArrayList<String>();
                for (ResourceLocation id : f.functionIds()) {
                    ids.add(id.toString());
                }
                for (ResourceLocation id : f.tagIds()) {
                    ids.add("#" + id);
                }
                base.addAll(getListOfStringsMatchingLastWord(args, ids));
            }
            return base;
        }

        private static boolean isPackFunction(Functions f, String name) {
            try {
                if (name.startsWith("#")) {
                    return f.hasTag(Functions.id(name.substring(1)));
                }
                return f.function(Functions.id(name)) != null || f.failed.containsKey(Functions.id(name));
            } catch (RuntimeException e) {
                return false;
            }
        }
    }

    /** {@code /reload}: 1.12.2's, then the data packs and their functions again. */
    static final class ReloadChat extends CommandBase {
        @Nullable
        private final ICommand vanilla;

        ReloadChat(@Nullable ICommand vanilla) {
            this.vanilla = vanilla;
        }

        @Override
        public String getName() {
            return "reload";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 2;
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "commands.reload.usage";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            PackFolders.once(() -> reload(server, sender, args));
        }

        private void reload(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            PackRepository.reload();
            DataPacks.scanDropIns();
            if (vanilla != null) {
                vanilla.execute(server, sender, args);
            } else {
                server.reload();
            }
            reloadFunctions();
        }
    }

    /** Reads the functions and function tags of the enabled packs again; nothing when the engine is not running. */
    public static void reloadFunctions() {
        Engine e = Engine.get();
        if (e != null) {
            Functions.reload(e);
        }
    }

    /** {@code /modern <command>}: one line in today's syntax, from chat or a command block. */
    static final class ModernChat extends CommandBase {
        @Override
        public String getName() {
            return "modern";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
            return true;
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "/modern <command in today's syntax>";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            Engine e = Engine.get();
            if (e == null) {
                throw new CommandException("Pack functions are off (dataPacks.functions).");
            }
            int r = e.run(Source.of(sender), String.join(" ", args));
            sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, r);
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            Engine e = Engine.get();
            if (e == null) {
                return Collections.emptyList();
            }
            String line = String.join(" ", args);
            try {
                ParseResults<Source> p = e.dispatcher().parse(line, Source.of(sender));
                Suggestions s = e.dispatcher().getCompletionSuggestions(p).get();
                List<String> out = new ArrayList<String>();
                for (Suggestion one : s.getList()) {
                    out.add(one.getText());
                }
                return out;
            } catch (Exception ex) {
                // Suggestions only: a line that cannot be read yet has none.
                return Collections.emptyList();
            }
        }
    }

    /** {@code /trigger}: today's syntax from chat (and a pack's click events), run by today's engine. */
    static final class TriggerChat extends CommandBase {
        @Override
        public String getName() {
            return "trigger";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
            return true;
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "/trigger <objective> [add|set <value>]";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            Engine e = Engine.get();
            if (e == null) {
                throw new CommandException("commands.trigger.usage");
            }
            int r = e.run(Source.of(sender), "trigger " + String.join(" ", args));
            sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, r);
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            if (args.length == 1) {
                List<String> names = new ArrayList<String>();
                for (ScoreObjective o : server.getWorld(0).getScoreboard().getScoreObjectives()) {
                    if (o.getCriteria() == IScoreCriteria.TRIGGER) {
                        names.add(Objectives.name(o));
                    }
                }
                return getListOfStringsMatchingLastWord(args, names);
            }
            if (args.length == 2) {
                return getListOfStringsMatchingLastWord(args, "add", "set");
            }
            return Collections.emptyList();
        }
    }

    /** 26.3's {@code /posteffect} from chat and command blocks, run by today's engine ({@code cmd.PostEffectCommands}). */
    static final class PostEffectChat extends CommandBase {
        @Override
        public String getName() {
            return "posteffect";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 2;
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "commands.backportcore.posteffect.usage";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            Engine e = Engine.get();
            if (e == null) {
                throw new CommandException(getUsage(sender));
            }
            int r = e.run(Source.of(sender), "posteffect " + String.join(" ", args));
            sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, r);
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            if (args.length == 1) {
                return getListOfStringsMatchingLastWord(args, "add", "clear", "list", "remove");
            }
            if (args.length == 2) {
                return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
            }
            if (args.length == 3 && ("add".equals(args[0]) || "remove".equals(args[0]))) {
                List<ResourceLocation> ids = new ArrayList<ResourceLocation>();
                for (String id : PostEffects.known(sender.getCommandSenderEntity())) {
                    ids.add(new ResourceLocation(id));
                }
                return getListOfStringsMatchingLastWord(args, ids);
            }
            return Collections.emptyList();
        }

        @Override
        public boolean isUsernameIndex(String[] args, int index) {
            return index == 1;
        }
    }
}
