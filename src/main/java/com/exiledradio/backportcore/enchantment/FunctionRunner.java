package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.advancements.FunctionManager;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.FunctionObject;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs the function of a {@code run_function} effect. Until Core has today's command engine (Phase 7, which replaces
 * this with {@link #set}), a function runs through 1.12.2's own function engine: the pack's
 * {@code data/<ns>/function/<path>.mcfunction} (world packs, then global packs and mod jars), else 1.12.2's own
 * function of that id. Lines in 1.12.2's syntax work ({@code scoreboard players set @s ...}); today's syntax
 * ({@code execute ... run}) fails as 1.12.2 fails it. The sender is the entity, at function permission level 2, at the
 * effect's place.
 *
 * @since 1.9.0
 */
public abstract class FunctionRunner {

    private static volatile FunctionRunner current = new Legacy();

    /** @return the runner in force */
    public static FunctionRunner get() {
        return current;
    }

    /** Phase 7's command engine takes over here. */
    public static void set(FunctionRunner runner) {
        current = runner;
    }

    /** Runs a function as an entity at a place; nothing if the function is missing. */
    public abstract void run(String function, EffectContext ctx, @Nullable Entity as, @Nullable Vec3d at);

    /** Forget cached functions (a data reload). */
    public void reload() {
    }

    /** 1.12.2's function engine. */
    static final class Legacy extends FunctionRunner {

        private final Map<String, FunctionObject> cache = new ConcurrentHashMap<String, FunctionObject>();
        private static final FunctionObject MISSING = new FunctionObject(new FunctionObject.Entry[0]);

        @Override
        public void reload() {
            this.cache.clear();
        }

        @Override
        public void run(String function, EffectContext ctx, @Nullable Entity as, @Nullable Vec3d at) {
            if (function.isEmpty() || ctx.world == null || ctx.world.getMinecraftServer() == null) {
                return;
            }
            MinecraftServer server = ctx.world.getMinecraftServer();
            FunctionManager manager = server.getFunctionManager();
            String id = function.indexOf(':') < 0 ? "minecraft:" + function : function;
            FunctionObject fn = this.cache.get(id);
            if (fn == null) {
                fn = load(manager, ResourceIds.of(id));
                this.cache.put(id, fn);
            }
            if (fn == MISSING) {
                EnchantmentEffects.once("function " + id + " (missing)");
                return;
            }
            Vec3d pos = at != null ? at : as != null ? as.getPositionVector() : Vec3d.ZERO;
            manager.execute(fn, new Sender(server, ctx.world, as, pos));
        }

        private static FunctionObject load(FunctionManager manager, ResourceLocation id) {
            List<String> lines = null;
            for (String folder : new String[] {"function", "functions"}) {
                WorldFiles.Sourced w = WorldFiles.dataSourced(folder, id, ".mcfunction");
                if (w != null) {
                    lines = read(w.file);
                    break;
                }
            }
            if (lines == null) {
                for (String folder : new String[] {"function", "functions"}) {
                    InputStream in = DataPacks.open("data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ".mcfunction");
                    if (in != null) {
                        lines = read(in);
                        break;
                    }
                }
            }
            if (lines != null) {
                try {
                    return FunctionObject.create(manager, lines);
                } catch (RuntimeException e) {
                    BackportCore.LOGGER.warn("Function {} cannot run on 1.12.2: {}", id, e.getMessage());
                    return MISSING;
                }
            }
            FunctionObject own = manager.getFunction(id);
            return own != null ? own : MISSING;
        }

        @Nullable
        private static List<String> read(File f) {
            try {
                return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return null;
            }
        }

        @Nullable
        private static List<String> read(InputStream in) {
            List<String> out = new ArrayList<String>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    out.add(line);
                }
                return out;
            } catch (IOException e) {
                return null;
            }
        }
    }

    /** The entity at the effect's place, at permission level 2, as 1.12.2's advancement rewards run functions. */
    static final class Sender implements ICommandSender {
        private final MinecraftServer server;
        private final World world;
        @Nullable
        private final Entity entity;
        private final Vec3d pos;

        Sender(MinecraftServer server, World world, @Nullable Entity entity, Vec3d pos) {
            this.server = server;
            this.world = world;
            this.entity = entity;
            this.pos = pos;
        }

        @Override
        public String getName() {
            return this.entity != null ? this.entity.getName() : "@";
        }

        @Override
        public ITextComponent getDisplayName() {
            return this.entity != null ? this.entity.getDisplayName() : new TextComponentString(getName());
        }

        @Override
        public void sendMessage(ITextComponent component) {
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return permLevel <= 2;
        }

        @Override
        public BlockPos getPosition() {
            return new BlockPos(this.pos);
        }

        @Override
        public Vec3d getPositionVector() {
            return this.pos;
        }

        @Override
        public World getEntityWorld() {
            return this.world;
        }

        @Nullable
        @Override
        public Entity getCommandSenderEntity() {
            return this.entity;
        }

        @Override
        public boolean sendCommandFeedback() {
            return false;
        }

        @Override
        public void setCommandStat(CommandResultStats.Type type, int amount) {
            if (this.entity != null) {
                this.entity.setCommandStat(type, amount);
            }
        }

        @Nullable
        @Override
        public MinecraftServer getServer() {
            return this.server;
        }
    }
}
