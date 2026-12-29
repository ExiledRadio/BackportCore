package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.FloatArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.context.ParsedCommandNode;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.client.modernpacks.PackNames;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.ForcedChunks;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Coords;
import com.exiledradio.backportcore.mcfunction.arg.Dimensions;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.mcfunction.arg.Things;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.SPacketCustomSound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * Commands on the world: {@code setblock}, {@code fill}, {@code clone}, {@code time}, {@code weather},
 * {@code playsound}, {@code stopsound}, {@code particle}, {@code forceload}, {@code list}. {@code gamerule},
 * {@code difficulty}, {@code setworldspawn} and the rest go to Core's 1.12.2 commands, which take today's syntax.
 *
 * @since 1.9.0
 */
public final class WorldCommands {

    private WorldCommands() {
    }

    private static final Random RANDOM = new Random();

    static void register(CommandDispatcher<Source> d) {
        registerSetblock(d);
        registerFill(d);
        registerClone(d);
        // ---- time
        TimeCommands.register(d);

        // ---- weather
        d.register(literal("weather").requires(level(2))
                .then(weather("clear", 12000, 180000))
                .then(weather("rain", 12000, 24000))
                .then(weather("thunder", 3600, 15600)));

        registerPlaysound(d);
        registerStopsound(d);
        registerParticle(d);
        registerForceload(d);
        // ---- list
        d.register(literal("list")
                .executes(ctx -> list(ctx.getSource(), false))
                .then(literal("uuids").executes(ctx -> list(ctx.getSource(), true))));
    }

    /** {@code /setblock}. */
    private static void registerSetblock(CommandDispatcher<Source> d) {
        ArgumentBuilder<Source, ?> block = argument("block", Things.block())
                .executes(ctx -> setblock(ctx, "replace"));
        for (String mode : new String[] {"destroy", "keep", "replace", "strict"}) {
            block.then(literal(mode).executes(ctx -> setblock(ctx, mode)));
        }
        d.register(literal("setblock").requires(level(2)).then(argument("pos", Coords.blockPos()).then(block)));
    }

    /** {@code /fill}. */
    private static void registerFill(CommandDispatcher<Source> d) {
        ArgumentBuilder<Source, ?> fillBlock = argument("block", Things.block()).executes(ctx -> fill(ctx, "replace", null));
        for (String mode : new String[] {"destroy", "hollow", "keep", "outline", "strict"}) {
            fillBlock.then(literal(mode).executes(ctx -> fill(ctx, mode, null)));
        }
        ArgumentBuilder<Source, ?> filter = argument("filter", Things.blockPredicate())
                .executes(ctx -> fill(ctx, "replace", Things.blockPredicate(ctx, "filter")));
        // 26.x: a mode after the filter ("replace minecraft:wheat[age=7] destroy")
        for (String mode : new String[] {"destroy", "hollow", "keep", "outline", "strict"}) {
            filter.then(literal(mode).executes(ctx -> fill(ctx, mode, Things.blockPredicate(ctx, "filter"))));
        }
        fillBlock.then(literal("replace").executes(ctx -> fill(ctx, "replace", null)).then(filter));
        d.register(literal("fill").requires(level(2)).then(argument("from", Coords.blockPos()).then(argument("to", Coords.blockPos()).then(fillBlock))));
    }

    /** {@code /clone}. */
    private static void registerClone(CommandDispatcher<Source> d) {
        ArgumentBuilder<Source, ?> dest = argument("destination", Coords.blockPos()).executes(ctx -> clone(ctx, "replace", "normal", null));
        for (String mask : new String[] {"replace", "masked"}) {
            ArgumentBuilder<Source, ?> m = literal(mask).executes(ctx -> clone(ctx, mask, "normal", null));
            for (String mode : new String[] {"force", "move", "normal"}) {
                m.then(literal(mode).executes(ctx -> clone(ctx, mask, mode, null)));
            }
            dest.then(m);
        }
        ArgumentBuilder<Source, ?> filtered = literal("filtered").then(argument("filter", Things.blockPredicate())
                .executes(ctx -> clone(ctx, "filtered", "normal", Things.blockPredicate(ctx, "filter"))));
        for (String mode : new String[] {"force", "move", "normal"}) {
            filtered.then(argument("filter", Things.blockPredicate())
                    .then(literal(mode).executes(ctx -> clone(ctx, "filtered", mode, Things.blockPredicate(ctx, "filter")))));
        }
        dest.then(filtered);
        d.register(literal("clone").requires(level(2)).then(argument("begin", Coords.blockPos()).then(argument("end", Coords.blockPos()).then(dest))));
    }

    /** {@code /playsound}. */
    private static void registerPlaysound(CommandDispatcher<Source> d) {
        // Since 1.20.2 the source and whom it is for may be left out: the one who runs it hears it.
        ArgumentBuilder<Source, ?> sound = argument("sound", Ids.id())
                .executes(ctx -> playsound(ctx, SoundCategory.MASTER, ctx.getSource().pos, 1, 1, 0));
        for (Map.Entry<String, SoundCategory> e : soundSources().entrySet()) {
            SoundCategory cat = e.getValue();
            sound.then(literal(e.getKey()).executes(ctx -> playsound(ctx, cat, ctx.getSource().pos, 1, 1, 0)).then(argument("targets", EntityArg.players())
                    .executes(ctx -> playsound(ctx, cat, ctx.getSource().pos, 1, 1, 0))
                    .then(argument("pos", Coords.vec3())
                            .executes(ctx -> playsound(ctx, cat, Coords.vec3(ctx, "pos"), 1, 1, 0))
                            .then(argument("volume", FloatArgumentType.floatArg(0))
                                    .executes(ctx -> playsound(ctx, cat, Coords.vec3(ctx, "pos"), FloatArgumentType.getFloat(ctx, "volume"), 1, 0))
                                    .then(argument("pitch", FloatArgumentType.floatArg(0, 2))
                                            .executes(ctx -> playsound(ctx, cat, Coords.vec3(ctx, "pos"), FloatArgumentType.getFloat(ctx, "volume"),
                                                    FloatArgumentType.getFloat(ctx, "pitch"), 0))
                                            .then(argument("minVolume", FloatArgumentType.floatArg(0, 1))
                                                    .executes(ctx -> playsound(ctx, cat, Coords.vec3(ctx, "pos"), FloatArgumentType.getFloat(ctx, "volume"),
                                                            FloatArgumentType.getFloat(ctx, "pitch"), FloatArgumentType.getFloat(ctx, "minVolume")))))))));
        }
        d.register(literal("playsound").requires(level(2)).then(sound));
    }

    /** {@code /stopsound}. */
    private static void registerStopsound(CommandDispatcher<Source> d) {
        ArgumentBuilder<Source, ?> stopTargets = argument("targets", EntityArg.players()).executes(ctx -> stopsound(ctx, null, null));
        stopTargets.then(literal("*").then(argument("sound", Ids.id()).executes(ctx -> stopsound(ctx, null, Ids.id(ctx, "sound")))));
        for (Map.Entry<String, SoundCategory> e : soundSources().entrySet()) {
            SoundCategory cat = e.getValue();
            stopTargets.then(literal(e.getKey()).executes(ctx -> stopsound(ctx, cat, null))
                    .then(argument("sound", Ids.id()).executes(ctx -> stopsound(ctx, cat, Ids.id(ctx, "sound")))));
        }
        d.register(literal("stopsound").requires(level(2)).then(stopTargets));
    }

    /** {@code /particle}. */
    private static void registerParticle(CommandDispatcher<Source> d) {
        d.register(literal("particle").requires(level(2)).then(argument("name", particle())
                .executes(ctx -> particle(ctx, ctx.getSource().pos, Vec3d.ZERO, 0, 0, false, null))
                .then(argument("pos", Coords.vec3())
                        .executes(ctx -> particle(ctx, Coords.vec3(ctx, "pos"), Vec3d.ZERO, 0, 0, false, null))
                        .then(argument("delta", Coords.vec3(false))
                                .then(argument("speed", FloatArgumentType.floatArg(0)).then(argument("count", IntegerArgumentType.integer(0))
                                .executes(ctx -> particle(ctx, Coords.vec3(ctx, "pos"), delta(ctx), FloatArgumentType.getFloat(ctx, "speed"),
                                        IntegerArgumentType.getInteger(ctx, "count"), false, null))
                                .then(literal("force")
                                        .executes(ctx -> particle(ctx, Coords.vec3(ctx, "pos"), delta(ctx), FloatArgumentType.getFloat(ctx, "speed"),
                                                IntegerArgumentType.getInteger(ctx, "count"), true, null))
                                        .then(argument("viewers", EntityArg.players()).executes(ctx -> particle(ctx, Coords.vec3(ctx, "pos"), delta(ctx),
                                                FloatArgumentType.getFloat(ctx, "speed"), IntegerArgumentType.getInteger(ctx, "count"), true,
                                                        EntityArg.getPlayers(ctx, "viewers")))))
                                .then(literal("normal")
                                        .executes(ctx -> particle(ctx, Coords.vec3(ctx, "pos"), delta(ctx), FloatArgumentType.getFloat(ctx, "speed"),
                                                IntegerArgumentType.getInteger(ctx, "count"), false, null))
                                        .then(argument("viewers", EntityArg.players()).executes(ctx -> particle(ctx, Coords.vec3(ctx, "pos"), delta(ctx),
                                                FloatArgumentType.getFloat(ctx, "speed"), IntegerArgumentType.getInteger(ctx, "count"), false,
                                                        EntityArg.getPlayers(ctx, "viewers")))))))))));
    }

    /** {@code /forceload}. */
    private static void registerForceload(CommandDispatcher<Source> d) {
        d.register(literal("forceload").requires(level(2))
                .then(literal("add").then(argument("from", Coords.columnPos())
                        .executes(ctx -> forceload(ctx, true, "from", "from"))
                        .then(argument("to", Coords.columnPos()).executes(ctx -> forceload(ctx, true, "from", "to")))))
                .then(literal("remove")
                        .then(literal("all").executes(ctx -> {
                            int n = ForcedChunks.removeAll(ctx.getSource().world);
                            ctx.getSource().success(msg("Unmarked all force loaded chunks in %s", dimName(ctx.getSource().world)), true);
                            return n;
                        }))
                        .then(argument("from", Coords.columnPos())
                                .executes(ctx -> forceload(ctx, false, "from", "from"))
                                .then(argument("to", Coords.columnPos()).executes(ctx -> forceload(ctx, false, "from", "to")))))
                .then(literal("query")
                        .executes(ctx -> {
                            List<ChunkPos> all = ForcedChunks.list(ctx.getSource().world);
                            ctx.getSource().success(msg("%s force loaded chunks were found in %s", all.size(), dimName(ctx.getSource().world)), false);
                            return all.size();
                        })
                        .then(argument("pos", Coords.columnPos()).executes(ctx -> {
                            BlockPos p = Coords.blockPos(ctx, "pos");
                            ChunkPos c = new ChunkPos(p);
                            if (!ForcedChunks.isForced(ctx.getSource().world, c)) {
                                throw Errors.simple("Chunk at " + c.x + ", " + c.z + " is not marked for force loading").create();
                            }
                            ctx.getSource().success(msg("Chunk at %s, %s in %s is marked for force loading", c.x, c.z, dimName(ctx.getSource().world)), false);
                            return 1;
                        }))));
    }

    static String dimName(WorldServer w) {
        return Dimensions.name(w);
    }

    // ---- blocks

    private static void clearContainer(WorldServer w, BlockPos pos) {
        TileEntity te = w.getTileEntity(pos);
        if (te instanceof IInventory) {
            ((IInventory) te).clear();
        }
    }

    private static int setblock(CommandContext<Source> ctx, String mode) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos pos = Coords.loadedBlockPos(ctx, "pos");
        Things.BlockInput in = Things.block(ctx, "block");
        WorldServer w = s.world;
        if (mode.equals("keep") && !w.isAirBlock(pos)) {
            throw Errors.simple("Could not set the block").create();
        }
        if (mode.equals("destroy")) {
            w.destroyBlock(pos, true);
        } else {
            clearContainer(w, pos);
        }
        int flags = mode.equals("strict") ? 2 | 16 : 2;
        if (in.isThere(w, pos) && in.nbt == null) {
            throw Errors.simple("Could not set the block").create();
        }
        if (!in.place(w, pos, flags)) {
            throw Errors.simple("Could not set the block").create();
        }
        if (!mode.equals("strict")) {
            w.notifyNeighborsRespectDebug(pos, w.getBlockState(pos).getBlock(), false);
        }
        s.success(msg("Changed the block at %s, %s, %s", pos.getX(), pos.getY(), pos.getZ()), true);
        return 1;
    }

    static int limit(Source s) {
        String v = s.world.getGameRules().getString("commandModificationBlockLimit");
        try {
            return v.isEmpty() ? 32768 : Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return 32768;
        }
    }

    private static int fill(CommandContext<Source> ctx, String mode, @Nullable Things.BlockTest filter) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos a = Coords.loadedBlockPos(ctx, "from");
        BlockPos b = Coords.loadedBlockPos(ctx, "to");
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (volume > limit(s)) {
            throw Errors.dynamic2("Too many blocks in the specified area (maximum %s, specified %s)").create(limit(s), volume);
        }
        WorldServer w = s.world;
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                if (!w.isBlockLoaded(new BlockPos(cx << 4, 64, cz << 4))) {
                    throw Errors.POS_UNLOADED.create();
                }
            }
        }
        Things.BlockInput in = Things.block(ctx, "block");
        IBlockState want = in.resolve().state;
        List<BlockPos> changed = new ArrayList<BlockPos>();
        for (BlockPos p : BlockPos.getAllInBoxMutable(min, max)) {
            BlockPos pos = p.toImmutable();
            boolean edge = pos.getX() == min.getX() || pos.getX() == max.getX() || pos.getY() == min.getY() || pos.getY() == max.getY()
                    || pos.getZ() == min.getZ() || pos.getZ() == max.getZ();
            if (filter != null && !filter.test(w, pos)) {
                continue;
            }
            boolean placeAir = false;
            switch (mode) {
                case "keep":
                    if (!w.isAirBlock(pos)) {
                        continue;
                    }
                    break;
                case "outline":
                    if (!edge) {
                        continue;
                    }
                    break;
                case "hollow":
                    placeAir = !edge;
                    break;
                case "destroy":
                    // destroyed to air by "fill ... air destroy": filled, though the air placed after changes nothing
                    if (w.destroyBlock(pos, true) && want == Blocks.AIR.getDefaultState() && in.nbt == null) {
                        changed.add(pos);
                        continue;
                    }
                    break;
                default:
                    break;
            }
            clearContainer(w, pos);
            if (placeAir) {
                if (w.getBlockState(pos) != Blocks.AIR.getDefaultState() && w.setBlockState(pos, Blocks.AIR.getDefaultState(), 2)) {
                    changed.add(pos);
                }
                continue;
            }
            if (in.nbt == null && in.isThere(w, pos)) {
                continue;
            }
            if (in.place(w, pos, mode.equals("strict") ? 2 | 16 : 2)) {
                changed.add(pos);
            }
        }
        if (!mode.equals("strict")) {
            for (BlockPos pos : changed) {
                w.notifyNeighborsRespectDebug(pos, w.getBlockState(pos).getBlock(), false);
            }
        }
        if (changed.isEmpty()) {
            throw Errors.simple("No blocks were filled").create();
        }
        s.success(msg("Successfully filled %s block(s)", changed.size()), true);
        return changed.size();
    }

    private static int clone(CommandContext<Source> ctx, String mask, String mode, @Nullable Things.BlockTest filter) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos a = Coords.loadedBlockPos(ctx, "begin");
        BlockPos b = Coords.loadedBlockPos(ctx, "end");
        BlockPos dest = Coords.loadedBlockPos(ctx, "destination");
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        BlockPos size = max.subtract(min);
        BlockPos destMax = dest.add(size);
        long volume = (long) (size.getX() + 1) * (size.getY() + 1) * (size.getZ() + 1);
        if (volume > limit(s)) {
            throw Errors.dynamic2("Too many blocks in the specified area (maximum %s, specified %s)").create(limit(s), volume);
        }
        boolean overlap = !(destMax.getX() < min.getX() || dest.getX() > max.getX() || destMax.getY() < min.getY() || dest.getY() > max.getY()
                || destMax.getZ() < min.getZ() || dest.getZ() > max.getZ());
        if (!mode.equals("force") && overlap) {
            throw Errors.simple("The source and destination can not overlap").create();
        }
        WorldServer w = s.world;
        List<Object[]> copies = new ArrayList<Object[]>();
        for (BlockPos p : BlockPos.getAllInBoxMutable(min, max)) {
            BlockPos src = p.toImmutable();
            IBlockState state = w.getBlockState(src);
            if (mask.equals("masked") && state.getBlock() == Blocks.AIR) {
                continue;
            }
            if (filter != null && !filter.test(w, src)) {
                continue;
            }
            TileEntity te = w.getTileEntity(src);
            NBTTagCompound tag = te == null ? null : te.writeToNBT(new NBTTagCompound());
            copies.add(new Object[] {src, src.subtract(min).add(dest), state, tag});
        }
        if (mode.equals("move")) {
            for (Object[] c : copies) {
                clearContainer(w, (BlockPos) c[0]);
                w.setBlockState((BlockPos) c[0], Blocks.BARRIER.getDefaultState(), 2);
            }
            for (Object[] c : copies) {
                w.setBlockState((BlockPos) c[0], Blocks.AIR.getDefaultState(), 3);
            }
        }
        int n = 0;
        for (Object[] c : copies) {
            BlockPos to = (BlockPos) c[1];
            clearContainer(w, to);
            if (w.setBlockState(to, (IBlockState) c[2], 2) || c[3] != null) {
                n++;
            }
            if (c[3] != null) {
                TileEntity te = w.getTileEntity(to);
                if (te != null) {
                    NBTTagCompound tag = ((NBTTagCompound) c[3]).copy();
                    tag.setInteger("x", to.getX());
                    tag.setInteger("y", to.getY());
                    tag.setInteger("z", to.getZ());
                    te.readFromNBT(tag);
                    te.markDirty();
                }
            }
        }
        for (Object[] c : copies) {
            w.notifyNeighborsRespectDebug((BlockPos) c[1], ((IBlockState) c[2]).getBlock(), false);
        }
        if (n == 0) {
            throw Errors.simple("No blocks were cloned").create();
        }
        s.success(msg("Successfully cloned %s block(s)", n), true);
        return n;
    }

    // ---- time and weather

    private static int setTime(Source s, int time) {
        for (WorldServer w : s.server.worlds) {
            // Today's /time set keeps the day count.
            long day = w.getWorldTime() / 24000L;
            w.setWorldTime(day * 24000L + time);
        }
        s.success(msg("Set the time to %s", time), true);
        return time % 24000;
    }

    private static int queryTime(Source s, int value) {
        s.success(msg("The time is %s", value), false);
        return value;
    }

    private static ArgumentBuilder<Source, ?> weather(String kind, int min, int max) {
        return literal(kind)
                .executes(ctx -> weather(ctx.getSource(), kind, min + RANDOM.nextInt(max - min + 1)))
                .then(argument("duration", Misc.time(1)).executes(ctx -> weather(ctx.getSource(), kind, ctx.getArgument("duration", Integer.class))));
    }

    private static int weather(Source s, String kind, int ticks) {
        WorldInfo info = s.server.getWorld(0).getWorldInfo();
        switch (kind) {
            case "clear":
                info.setCleanWeatherTime(ticks);
                info.setRainTime(0);
                info.setThunderTime(0);
                info.setRaining(false);
                info.setThundering(false);
                s.success(msg("Set the weather to clear"), true);
                break;
            case "rain":
                info.setCleanWeatherTime(0);
                info.setRainTime(ticks);
                info.setThunderTime(ticks);
                info.setRaining(true);
                info.setThundering(false);
                s.success(msg("Set the weather to rain"), true);
                break;
            default:
                info.setCleanWeatherTime(0);
                info.setRainTime(ticks);
                info.setThunderTime(ticks);
                info.setRaining(true);
                info.setThundering(true);
                s.success(msg("Set the weather to rain & thunder"), true);
                break;
        }
        return ticks;
    }

    // ---- sound

    /** Today's sound sources: 1.12.2's, and {@code ui} (1.21.6), which is heard at the main volume here. */
    private static Map<String, SoundCategory> soundSources() {
        Map<String, SoundCategory> out = new LinkedHashMap<String, SoundCategory>();
        for (SoundCategory cat : SoundCategory.values()) {
            out.put(cat.getName(), cat);
        }
        out.put("ui", SoundCategory.MASTER);
        return out;
    }

    /** The players a sound command names, or the one who runs it where it names none. */
    private static Collection<EntityPlayerMP> listeners(CommandContext<Source> ctx) throws CommandSyntaxException {
        for (ParsedCommandNode<Source> n : ctx.getNodes()) {
            if (n.getNode().getName().equals("targets")) {
                return EntityArg.getPlayers(ctx, "targets");
            }
        }
        Entity self = ctx.getSource().entity;
        return self instanceof EntityPlayerMP ? Collections.singletonList((EntityPlayerMP) self) : Collections.<EntityPlayerMP>emptyList();
    }

    private static int playsound(CommandContext<Source> ctx, SoundCategory cat, Vec3d pos, float volume, float pitch,
            float minVolume) throws CommandSyntaxException {
        ResourceLocation sound = Ids.id(ctx, "sound");
        double range = Math.pow(volume > 1 ? volume * 16 : 16, 2);
        int n = 0;
        for (EntityPlayerMP p : listeners(ctx)) {
            double dx = pos.x - p.posX;
            double dy = pos.y - p.posY;
            double dz = pos.z - p.posZ;
            double dist = dx * dx + dy * dy + dz * dz;
            Vec3d at = pos;
            float vol = volume;
            if (dist > range) {
                if (minVolume <= 0) {
                    continue;
                }
                double len = Math.sqrt(dist);
                at = new Vec3d(p.posX + dx / len * 2, p.posY + dy / len * 2, p.posZ + dz / len * 2);
                vol = minVolume;
            }
            p.connection.sendPacket(new SPacketCustomSound(sound.toString(), cat, at.x, at.y, at.z, vol, pitch));
            n++;
        }
        if (n == 0) {
            throw Errors.simple("The sound is too far away to be heard").create();
        }
        ctx.getSource().success(msg("Played sound %s to %s players", sound, n), true);
        return n;
    }

    private static int stopsound(CommandContext<Source> ctx, @Nullable SoundCategory cat, @Nullable ResourceLocation sound) throws CommandSyntaxException {
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        // A sound of a later name plays under 1.12.2's or a backport's (PackSounds), so that one stops too.
        Set<String> names = new LinkedHashSet<String>();
        names.add(sound == null ? "" : sound.toString());
        if (sound != null && "minecraft".equals(sound.getNamespace()) && !ForgeRegistries.SOUND_EVENTS.containsKey(sound)) {
            names.add(PackNames.oldSound(sound, ForgeRegistries.SOUND_EVENTS::containsKey).toString());
            for (ResourceLocation id : ForgeRegistries.SOUND_EVENTS.getKeys()) {
                if (id.getPath().equals(sound.getPath())) {
                    names.add(id.toString());
                }
            }
        }
        for (EntityPlayerMP p : players) {
            for (String name : names) {
                PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
                buf.writeString(cat == null ? "" : cat.getName());
                buf.writeString(name);
                p.connection.sendPacket(new SPacketCustomPayload("MC|StopSound", buf));
            }
        }
        ctx.getSource().success(msg("Stopped sounds for %s", Commands.targets(players, "players")), true);
        return players.size();
    }

    // ---- particles

    /** A particle as written: its 1.12.2 type and arguments. Unknown names still parse and fail when run. */
    public static final class Particle {
        @Nullable
        public final EnumParticleTypes type;
        public final int[] args;
        public final String name;
        /** Dust's color: 1.12.2 draws redstone dust with the speed as color when count is 0. */
        @Nullable
        public final float[] color;

        Particle(String name, @Nullable EnumParticleTypes type, int[] args, @Nullable float[] color) {
            this.name = name;
            this.type = type;
            this.args = args;
            this.color = color;
        }
    }

    /** A particle as a data pack's file has it ({@code {"type": ...}}), or null where it does not read. Since 1.9.0. */
    @Nullable
    public static Particle particle(JsonObject json) {
        JsonObject options = new JsonObject();
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            if (!e.getKey().equals("type")) {
                options.add(e.getKey(), e.getValue());
            }
        }
        try {
            return particle().parse(new StringReader(json.get("type").getAsString() + (options.entrySet().isEmpty() ? "" : options.toString())));
        } catch (CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    static ArgumentType<Particle> particle() {
        return r -> {
            ResourceLocation id = Ids.read(r);
            String name = id.getPath();
            NBTTagCompound options = null;
            if (r.canRead() && r.peek() == '{') {
                options = Snbt.readCompound(r);
            }
            int[] args = new int[0];
            float[] color = null;
            EnumParticleTypes type = particleType(name);
            switch (name) {
                case "dust":
                    color = new float[] {1, 0, 0};
                    if (options != null) {
                        color = rgb(options, "color", color);
                    } else if (r.canRead(2) && r.peek() == ' ' && digitAhead(r)) {
                        r.skip();
                        float red = r.readFloat();
                        r.expect(' ');
                        float green = r.readFloat();
                        r.expect(' ');
                        float blue = r.readFloat();
                        r.expect(' ');
                        r.readFloat();
                        color = new float[] {red, green, blue};
                    }
                    break;
                case "dust_color_transition":
                    color = new float[] {1, 0, 0};
                    if (options != null) {
                        color = rgb(options, "from_color", color);
                    } else if (r.canRead(2) && r.peek() == ' ' && digitAhead(r)) {
                        r.skip();
                        float red = r.readFloat();
                        r.expect(' ');
                        float green = r.readFloat();
                        r.expect(' ');
                        float blue = r.readFloat();
                        for (int i = 0; i < 4; i++) {
                            r.expect(' ');
                            r.readFloat();
                        }
                        color = new float[] {red, green, blue};
                    }
                    break;
                case "block":
                case "block_marker":
                case "falling_dust":
                case "dust_pillar":
                case "block_crumble": {
                    Things.BlockInput state = null;
                    if (options != null) {
                        try {
                            state = Things.block().parse(new StringReader(blockText(options)));
                        } catch (CommandSyntaxException ignored) {
                            // left as no state
                        }
                    } else if (r.canRead() && r.peek() == ' ') {
                        r.skip();
                        state = Things.block().parse(r);
                    }
                    args = blockArgs(state);
                    break;
                }
                case "item": {
                    Things.ItemInput item = null;
                    if (options != null) {
                        try {
                            String itemId = options.hasKey("item", 10) ? options.getCompoundTag("item").getString("id") : options.getString("item");
                            item = Things.item().parse(new StringReader(itemId));
                        } catch (CommandSyntaxException ignored) {
                            // left as no item
                        }
                    } else if (r.canRead() && r.peek() == ' ') {
                        r.skip();
                        item = Things.item().parse(r);
                    }
                    args = itemArgs(item);
                    break;
                }
                default:
                    break;
            }
            return new Particle(id.toString(), type, args, color);
        };
    }

    private static boolean digitAhead(StringReader r) {
        char c = r.peek(1);
        return Character.isDigit(c) || c == '.' || c == '-';
    }

    private static float[] rgb(NBTTagCompound o, String key, float[] fallback) {
        if (o.hasKey(key, 9)) {
            NBTTagList l = (NBTTagList) o.getTag(key);
            if (l.tagCount() >= 3) {
                return new float[] {l.getFloatAt(0), l.getFloatAt(1), l.getFloatAt(2)};
            }
        }
        if (o.hasKey(key, 99)) {
            int rgb = o.getInteger(key);
            return new float[] {(rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f};
        }
        return fallback;
    }

    private static String blockText(NBTTagCompound o) {
        if (o.hasKey("block_state", 8)) {
            return o.getString("block_state");
        }
        NBTTagCompound s = o.getCompoundTag("block_state");
        StringBuilder b = new StringBuilder(s.getString("Name"));
        NBTTagCompound props = s.getCompoundTag("Properties");
        if (!props.isEmpty()) {
            b.append('[');
            boolean first = true;
            for (String k : props.getKeySet()) {
                b.append(first ? "" : ",").append(k).append('=').append(props.getString(k));
                first = false;
            }
            b.append(']');
        }
        return b.toString();
    }

    private static int[] blockArgs(@Nullable Things.BlockInput in) {
        if (in == null) {
            return new int[] {0};
        }
        try {
            return new int[] {Block.getStateId(in.resolve().state)};
        } catch (CommandSyntaxException e) {
            return new int[] {0};
        }
    }

    private static int[] itemArgs(@Nullable Things.ItemInput in) {
        if (in == null) {
            return new int[] {0, 0};
        }
        try {
            ItemStack s = in.create(1);
            return new int[] {Item.getIdFromItem(s.getItem()), s.getMetadata()};
        } catch (CommandSyntaxException e) {
            return new int[] {0, 0};
        }
    }

    private static final String[] PARTICLES = {"poof", "explosion", "explosion_emitter", "firework", "bubble", "splash", "fishing",
            "underwater", "crit", "enchanted_hit", "smoke", "large_smoke", "effect", "instant_effect", "entity_effect", "witch",
            "dripping_water", "dripping_lava", "angry_villager", "happy_villager", "mycelium", "note", "portal", "enchant", "flame",
            "lava", "cloud", "dust", "item_snowball", "snowflake", "item_slime", "heart", "barrier", "item", "block", "falling_dust",
            "totem_of_undying", "spit", "dragon_breath", "end_rod", "damage_indicator", "sweep_attack", "elder_guardian", "rain"};

    /** @return today's id of a particle 1.12.2 saves by name, or null */
    @Nullable
    public static String modernParticle(String legacy) {
        EnumParticleTypes type = EnumParticleTypes.getByName(legacy);
        for (String name : PARTICLES) {
            if (type != null && particleType(name) == type) {
                return "minecraft:" + name;
            }
        }
        return null;
    }

    /** Today's particle names onto 1.12.2's, and the nearest look for some 1.12.2 lacks. */
    @Nullable
    public static EnumParticleTypes particleType(String name) {
        String n;
        switch (name) {
            case "poof": n = "explode"; break;
            case "explosion": n = "largeexplode"; break;
            case "explosion_emitter": n = "hugeexplosion"; break;
            case "firework": n = "fireworksSpark"; break;
            case "bubble": case "bubble_pop": case "bubble_column_up": case "current_down": n = "bubble"; break;
            case "splash": n = "splash"; break;
            case "fishing": n = "wake"; break;
            case "underwater": n = "suspended"; break;
            case "crit": n = "crit"; break;
            case "enchanted_hit": n = "magicCrit"; break;
            case "smoke": case "white_smoke": n = "smoke"; break;
            case "large_smoke": case "campfire_cosy_smoke": case "campfire_signal_smoke": n = "largesmoke"; break;
            case "effect": n = "spell"; break;
            case "instant_effect": n = "instantSpell"; break;
            case "entity_effect": n = "mobSpell"; break;
            case "witch": n = "witchMagic"; break;
            case "dripping_water": case "falling_water": n = "dripWater"; break;
            case "dripping_lava": case "falling_lava": case "landing_lava": n = "dripLava"; break;
            case "angry_villager": n = "angryVillager"; break;
            case "happy_villager": case "composter": n = "happyVillager"; break;
            case "mycelium": n = "townaura"; break;
            case "note": n = "note"; break;
            case "portal": case "reverse_portal": n = "portal"; break;
            case "enchant": n = "enchantmenttable"; break;
            case "flame": case "soul_fire_flame": case "small_flame": case "copper_fire_flame": n = "flame"; break;
            case "lava": n = "lava"; break;
            case "cloud": n = "cloud"; break;
            case "dust": case "dust_color_transition": n = "reddust"; break;
            case "item_snowball": n = "snowballpoof"; break;
            case "snowflake": n = "snowshovel"; break;
            case "item_slime": n = "slime"; break;
            case "heart": n = "heart"; break;
            case "barrier": case "block_marker": n = "barrier"; break;
            case "item": n = "iconcrack"; break;
            case "block": case "block_crumble": case "dust_pillar": n = "blockcrack"; break;
            case "falling_dust": n = "fallingdust"; break;
            case "totem_of_undying": n = "totem"; break;
            case "spit": n = "spit"; break;
            case "dragon_breath": n = "dragonbreath"; break;
            case "end_rod": n = "endRod"; break;
            case "damage_indicator": n = "damageIndicator"; break;
            case "sweep_attack": n = "sweepAttack"; break;
            case "elder_guardian": n = "mobappearance"; break;
            case "rain": n = "droplet"; break;
            default: n = null; break;
        }
        return n == null ? null : EnumParticleTypes.getByName(n);
    }

    private static Vec3d delta(CommandContext<Source> ctx) {
        return ctx.getArgument("delta", Coords.Pos.class).position(ctx.getSource().withPos(Vec3d.ZERO));
    }

    private static int particle(CommandContext<Source> ctx, Vec3d pos, Vec3d delta, float speed, int count, boolean force,
                                @Nullable Collection<EntityPlayerMP> viewers) throws CommandSyntaxException {
        Particle p = ctx.getArgument("name", Particle.class);
        if (p.type == null) {
            throw Errors.UNKNOWN_PARTICLE.create(p.name);
        }
        Source s = ctx.getSource();
        List<EntityPlayerMP> players = viewers == null ? new ArrayList<EntityPlayerMP>(s.world.getMinecraftServer().getPlayerList().getPlayers())
                : new ArrayList<EntityPlayerMP>(viewers);
        int n = 0;
        for (EntityPlayerMP player : players) {
            if (player.world != s.world) {
                continue;
            }
            if (p.color != null && count == 0) {
                // 1.12.2 colors redstone dust from the offsets when the count is 0.
                s.world.spawnParticle(player, p.type, force, pos.x, pos.y, pos.z, 0, Math.max(p.color[0], 0.001), p.color[1], p.color[2], 1, p.args);
            } else if (p.color != null) {
                for (int i = 0; i < count; i++) {
                    double x = pos.x + RANDOM.nextGaussian() * delta.x;
                    double y = pos.y + RANDOM.nextGaussian() * delta.y;
                    double z = pos.z + RANDOM.nextGaussian() * delta.z;
                    s.world.spawnParticle(player, p.type, force, x, y, z, 0, Math.max(p.color[0], 0.001), p.color[1], p.color[2], 1, p.args);
                }
            } else {
                s.world.spawnParticle(player, p.type, force, pos.x, pos.y, pos.z, count, delta.x, delta.y, delta.z, speed, p.args);
            }
            n++;
        }
        if (n == 0) {
            throw Errors.simple("Nobody could see the particle").create();
        }
        s.success(msg("Displaying particle %s", p.name), true);
        return n;
    }

    // ---- forceload

    private static int forceload(CommandContext<Source> ctx, boolean add, String a, String b) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos from = Coords.blockPos(ctx, a);
        BlockPos to = Coords.blockPos(ctx, b);
        int x0 = Math.min(from.getX(), to.getX()) >> 4;
        int z0 = Math.min(from.getZ(), to.getZ()) >> 4;
        int x1 = Math.max(from.getX(), to.getX()) >> 4;
        int z1 = Math.max(from.getZ(), to.getZ()) >> 4;
        long count = (long) (x1 - x0 + 1) * (z1 - z0 + 1);
        if (count > 256) {
            throw Errors.dynamic2("Too many chunks in the specified area (maximum %s, specified %s)").create(256, count);
        }
        int changed = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (ForcedChunks.set(s.world, new ChunkPos(x, z), add)) {
                    changed++;
                }
            }
        }
        if (changed == 0) {
            throw Errors.simple(add ? "No chunks were marked for force loading" : "No chunks were removed from force loading").create();
        }
        s.success(msg(add ? "Marked %s chunk(s) in %s to be force loaded" : "Unmarked %s chunk(s) in %s for force loading", changed, dimName(s.world)), true);
        return changed;
    }

    private static int list(Source s, boolean uuids) {
        List<EntityPlayerMP> players = s.server.getPlayerList().getPlayers();
        StringBuilder b = new StringBuilder();
        for (EntityPlayerMP p : players) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(p.getName());
            if (uuids) {
                b.append(" (").append(p.getUniqueID()).append(')');
            }
        }
        s.success(msg("There are %s of a max of %s players online: %s", players.size(), s.server.getMaxPlayers(), b), false);
        return players.size();
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
