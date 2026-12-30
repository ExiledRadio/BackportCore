package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * {@code /backportcore water ...}, for checking waterlogging in a pack (permission level 2):
 * <ul>
 *   <li>{@code water [get] [<x> <y> <z>]}: which system runs, and the block and water at the position (default:
 *   where the sender stands).</li>
 *   <li>{@code water set <x> <y> <z> true|false|<fluid> [<level>]}: gives the block water or another liquid ({@code
 *   Waterlogging.setLiquid}), or takes out what it holds.</li>
 *   <li>{@code water rules [<x> <y> <z>]}: how many liquid rules are loaded, and which liquids the block there can hold
 *   and through which sides they run. Core's own system only.</li>
 *   <li>{@code water count [<radius>]}: water kept in loaded chunks within the radius (chunks, default 4, at most 16),
 *   and entries kept for Fluidlogged API (another fluid, flowing water). Core's own system only.</li>
 *   <li>{@code water dump [<x> <y> <z>]}: every position keeping water in that chunk, and its kept entries.</li>
 *   <li>{@code water import [<file under config/>]}: moves a Fluidlogged API whitelist (default
 *   {@code config/fluidlogged_api/whitelist.jsonc}) to Core's tag rules ({@link FluidloggedImport}).</li>
 * </ul>
 */
public final class WaterCommand {

    private static final int SHOWN = 20;
    static final List<String> SUBS = Arrays.asList("get", "set", "rules", "count", "dump", "import");

    private WaterCommand() {
    }

    private static void say(ICommandSender sender, String text) {
        sender.sendMessage(new TextComponentString(text));
    }

    private static String system() {
        return Waterlogging.isFluidloggedApi() ? "Fluidlogged API" : Waterlogging.isBuiltIn() ? "Backport Core (built in)"
                : "off (no Fluidlogged API, setting waterlogging.builtIn off)";
    }

    /** @param args the arguments after "water" */
    public static void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        World world = sender.getEntityWorld();
        String sub = args.length == 0 ? "get" : args[0];
        if (!SUBS.contains(sub)) {
            // "water <x> <y> <z>"
            sub = "get";
            String[] shifted = new String[args.length + 1];
            shifted[0] = "get";
            System.arraycopy(args, 0, shifted, 1, args.length);
            args = shifted;
        }
        switch (sub) {
            case "get":
                get(sender, world, args);
                return;
            case "set":
                set(sender, world, args);
                return;
            case "rules":
                rules(sender, world, args);
                return;
            case "count":
                count(sender, world, args);
                return;
            case "dump":
                dump(sender, world, args);
                return;
            case "import":
                importConfig(server, sender, args);
                return;
            default:
                throw new WrongUsageException("/backportcore water [get|set|rules|count|dump|import]");
        }
    }

    /** What a block is and the water it holds. */
    private static void get(ICommandSender sender, World world, String[] args) throws CommandException {
        BlockPos pos = args.length >= 4 ? CommandBase.parseBlockPos(sender, args, 1, false) : sender.getPosition();
        IBlockState state = world.getBlockState(pos);
        say(sender, "Waterlogging: " + system());
        say(sender, pos.getX() + " " + pos.getY() + " " + pos.getZ() + ": " + state);
        say(sender, "  water: " + Waterlogging.hasWater(world, pos) + ", source: " + Waterlogging.hasWaterSource(world, pos)
                + ", can hold water: " + Waterlogging.canHoldWater(state, world, pos));
        IBlockState liquid = Waterlogging.getLiquid(world, pos);
        if (liquid != null && liquid != LiquidStates.WATER) {
            say(sender, "  liquid: " + liquid);
        }
    }

    /** Which liquids a block can hold, by the rules in use. */
    private static void rules(ICommandSender sender, World world, String[] args) throws CommandException {
        requireBuiltIn();
        BlockPos pos = args.length >= 4 ? CommandBase.parseBlockPos(sender, args, 1, false) : sender.getPosition();
        IBlockState state = world.getBlockState(pos);
        say(sender, LiquidRules.count() + " liquid rules loaded. " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ": " + state);
        List<String> held = new ArrayList<String>();
        for (Map.Entry<String, Fluid> e : FluidRegistry.getRegisteredFluids().entrySet()) {
            IBlockState liquid = LiquidStates.source(e.getValue());
            if (liquid != null && Waterlogging.canHoldLiquid(state, liquid, world, pos)) {
                held.add(e.getKey());
            }
        }
        List<String> open = new ArrayList<String>();
        for (EnumFacing side : EnumFacing.VALUES) {
            if (WaterTicks.passes(world, pos, state, side)) {
                open.add(side.getName());
            }
        }
        say(sender, "  can hold: " + (held.isEmpty() ? "nothing" : String.join(", ", held)));
        say(sender, "  open sides: " + (open.isEmpty() ? "none" : String.join(", ", open)));
    }

    /** Puts water or another liquid in a block, or takes it out. */
    private static void set(ICommandSender sender, World world, String[] args) throws CommandException {
        if (args.length != 5 && args.length != 6) {
            throw new WrongUsageException("/backportcore water set <x> <y> <z> true|false|<fluid> [<level>]");
        }
        BlockPos pos = CommandBase.parseBlockPos(sender, args, 1, false);
        Fluid fluid = LiquidRules.byId(args[4]);
        if (fluid != null || "false".equals(args[4])) {
            IBlockState liquid = LiquidStates.source(fluid);
            if (fluid != null && liquid == null) {
                throw new CommandException(args[4] + " has no block that a block can hold.");
            }
            if (liquid != null && args.length == 6) {
                liquid = liquid.withProperty(BlockLiquid.LEVEL, CommandBase.parseInt(args[5], 0, 15));
            }
            say(sender, Waterlogging.setLiquid(world, pos, liquid, 3)
                    ? (liquid == null ? "Liquid removed at " : args[4] + " added at ") + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                    : "Nothing changed (the block cannot hold it, or the settings do not allow it).");
            return;
        }
        boolean water = CommandBase.parseBoolean(args[4]);
        boolean done = Waterlogging.setWater(world, pos, water, 3);
        say(sender, done ? "Water " + (water ? "added at " : "removed at ") + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                : "Nothing changed (the block cannot hold water, or already is as asked).");
    }

    /** How many blocks around hold water. */
    private static void count(ICommandSender sender, World world, String[] args) throws CommandException {
        requireBuiltIn();
        int radius = args.length >= 2 ? CommandBase.parseInt(args[1], 0, 16) : 4;
        ChunkPos center = new ChunkPos(sender.getPosition());
        int chunks = 0;
        int water = 0;
        int liquids = 0;
        int kept = 0;
        for (int x = center.x - radius; x <= center.x + radius; x++) {
            for (int z = center.z - radius; z <= center.z + radius; z++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(x, z);
                ChunkWater store = chunk == null ? null : WaterStore.of(chunk);
                if (store != null) {
                    chunks++;
                    water += store.size();
                    liquids += store.liquidCount();
                    kept += store.keptCount();
                }
            }
        }
        say(sender, "Waterlogging: " + system() + ". " + chunks + " loaded chunks within " + radius + ": " + water
                + " blocks keep water, " + liquids + " another liquid or flowing water, " + kept + " entries kept for Fluidlogged API (unused here).");
    }

    /** What one chunk's water store holds. */
    private static void dump(ICommandSender sender, World world, String[] args) throws CommandException {
        requireBuiltIn();
        BlockPos pos = args.length >= 4 ? CommandBase.parseBlockPos(sender, args, 1, false) : sender.getPosition();
        Chunk chunk = world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
        ChunkWater store = chunk == null ? null : WaterStore.of(chunk);
        if (store == null) {
            say(sender, "That chunk is not loaded.");
            return;
        }
        List<BlockPos> positions = store.positions();
        say(sender, "Chunk " + (pos.getX() >> 4) + ", " + (pos.getZ() >> 4) + ": " + positions.size() + " blocks keep water");
        for (int i = 0; i < positions.size() && i < SHOWN; i++) {
            BlockPos p = positions.get(i);
            say(sender, "  " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + world.getBlockState(p).getBlock().getRegistryName());
        }
        if (positions.size() > SHOWN) {
            say(sender, "  ... and " + (positions.size() - SHOWN) + " more");
        }
        int shown = 0;
        for (Map.Entry<BlockPos, IBlockState> e : store.liquids().entrySet()) {
            if (++shown > SHOWN) {
                say(sender, "  ... and " + (store.liquidCount() - SHOWN) + " more with other liquids");
                break;
            }
            BlockPos p = e.getKey();
            say(sender, "  " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + world.getBlockState(p).getBlock().getRegistryName()
                    + " keeps " + e.getValue());
        }
        for (NBTTagCompound tag : store.keptEntries()) {
            BlockPos p = BlockPos.fromLong(tag.getLong("pos"));
            say(sender, "  kept for Fluidlogged API: " + tag.getString("id") + " at " + p.getX() + " " + p.getY() + " " + p.getZ());
        }
    }

    /** Writes Fluidlogged API's block lists as tags. */
    private static void importConfig(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        try {
            File config = new File("config").getCanonicalFile();
            File source = (args.length >= 2 ? new File(config, args[1]) : FluidloggedImport.defaultSource())
                    .getCanonicalFile();
            if (!source.toPath().startsWith(config.toPath())) {
                throw new CommandException("Only files under config/.");
            }
            if (!source.isFile()) {
                throw new CommandException("No file " + source.getPath());
            }
            FluidloggedImport.Result result = FluidloggedImport.run(source);
            say(sender, "Read " + result.read + " entries from " + source.getName() + ": " + result.entries.size()
                    + " tag entries and " + result.rules.size() + " rules written to " + FluidloggedImport.target().getPath() + ", tags reloaded.");
            for (int i = 0; i < result.skipped.size() && i < SHOWN; i++) {
                say(sender, "  not moved: " + result.skipped.get(i));
            }
            if (result.skipped.size() > SHOWN) {
                say(sender, "  ... and " + (result.skipped.size() - SHOWN) + " more (all in the log)");
            }
            for (String line : result.skipped) {
                BackportCore.LOGGER.info("Fluidlogged API import, not moved: {}", line);
            }
            if (Waterlogging.isFluidloggedApi()) {
                say(sender, "Fluidlogged API is installed, so its own config still decides until it is removed.");
            } else if (server.isDedicatedServer()) {
                // Tags are not sent to clients: each draws water from its own copy of the rules.
                say(sender, "Players' clients need the same folder (" + new File(DataPacks.dropInFolder(), "fluidlogged_import").getPath()
                        + ") to see the water in these blocks; then rejoin.");
            } else {
                say(sender, "Rejoin, or press F3+A, to see the water in these blocks.");
            }
        } catch (IOException | RuntimeException ex) {
            throw new CommandException("Import failed: " + ex.getMessage());
        }
    }

    private static void requireBuiltIn() throws CommandException {
        if (!BuiltinWater.active()) {
            throw new CommandException("Only with Backport Core's own waterlogging (now: " + system() + ").");
        }
    }

    public static List<String> complete(String[] args) {
        if (args.length == 1) {
            return CommandBase.getListOfStringsMatchingLastWord(args, SUBS);
        }
        if (args.length == 5 && "set".equals(args[0])) {
            List<String> names = new ArrayList<String>(FluidRegistry.getRegisteredFluids().keySet());
            names.add("true");
            names.add("false");
            return CommandBase.getListOfStringsMatchingLastWord(args, names);
        }
        return Collections.emptyList();
    }
}
