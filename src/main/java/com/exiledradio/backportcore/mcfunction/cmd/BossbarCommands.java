package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.BoolArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.mcfunction.text.Texts;

import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.BossInfo;
import net.minecraft.world.BossInfoServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * Today's {@code /bossbar} (1.12.2 has none): custom boss bars kept with the world, as today's {@code CustomBossEvents},
 * shown again to their players when they join.
 *
 * @since 1.9.0
 */
public final class BossbarCommands {

    static final DynamicCommandExceptionType EXISTS = Errors.dynamic("A bossbar already exists with the ID '%s'");
    static final DynamicCommandExceptionType UNKNOWN = Errors.dynamic("No bossbar exists with the ID '%s'");
    static final SimpleCommandExceptionType UNCHANGED = Errors.simple("Nothing changed. That's already the value of this bossbar");

    private BossbarCommands() {
    }

    /** One custom boss bar. */
    public static final class Bar {
        public final ResourceLocation id;
        public final BossInfoServer info;
        String nameJson;
        int value;
        int max = 100;
        /** 1.12.2's BossInfoServer keeps this but does not give it back. */
        boolean visible = true;
        final Set<UUID> players = new LinkedHashSet<UUID>();

        Bar(ResourceLocation id, String nameJson, ITextComponent name) {
            this.id = id;
            this.nameJson = nameJson;
            this.info = new BossInfoServer(name, BossInfo.Color.WHITE, BossInfo.Overlay.PROGRESS);
            this.info.setPercent(0);
        }

        void update() {
            info.setPercent(max <= 0 ? 0 : Math.min(1F, (float) value / max));
        }
    }

    /** The world's bars. */
    public static final class Data extends WorldSavedData {
        static final String NAME = "backportcore_bossbars";
        final Map<ResourceLocation, Bar> bars = new LinkedHashMap<ResourceLocation, Bar>();

        public Data(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            bars.clear();
            for (String key : nbt.getKeySet()) {
                NBTTagCompound c = nbt.getCompoundTag(key);
                ResourceLocation id = ResourceIds.of(key);
                String json = c.getString("Name");
                Bar b = new Bar(id, json, text(json));
                b.value = c.getInteger("Value");
                b.max = c.getInteger("Max");
                b.visible = c.getBoolean("Visible");
                b.info.setVisible(b.visible);
                b.info.setColor(color(c.getString("Color")));
                b.info.setOverlay(overlay(c.getString("Overlay")));
                b.info.setDarkenSky(c.getBoolean("DarkenScreen"));
                b.info.setPlayEndBossMusic(c.getBoolean("PlayBossMusic"));
                b.info.setCreateFog(c.getBoolean("CreateWorldFog"));
                NBTTagList players = c.getTagList("Players", 10);
                for (int i = 0; i < players.tagCount(); i++) {
                    b.players.add(NBTUtil.getUUIDFromTag(players.getCompoundTagAt(i)));
                }
                b.update();
                bars.put(id, b);
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            for (Bar b : bars.values()) {
                NBTTagCompound c = new NBTTagCompound();
                c.setString("Name", b.nameJson);
                c.setInteger("Value", b.value);
                c.setInteger("Max", b.max);
                c.setBoolean("Visible", b.visible);
                c.setString("Color", b.info.getColor().name().toLowerCase(Locale.ROOT));
                c.setString("Overlay", overlayName(b.info.getOverlay()));
                c.setBoolean("DarkenScreen", b.info.shouldDarkenSky());
                c.setBoolean("PlayBossMusic", b.info.shouldPlayEndBossMusic());
                c.setBoolean("CreateWorldFog", b.info.shouldCreateFog());
                NBTTagList players = new NBTTagList();
                for (UUID u : b.players) {
                    players.appendTag(NBTUtil.createUUIDTag(u));
                }
                c.setTag("Players", players);
                nbt.setTag(b.id.toString(), c);
            }
            return nbt;
        }
    }

    @Nullable
    private static Data loaded;

    public static Data data(MinecraftServer server) {
        WorldServer w = server.getWorld(0);
        Data d = (Data) w.getMapStorage().getOrLoadData(Data.class, Data.NAME);
        if (d == null) {
            d = new Data(Data.NAME);
            w.getMapStorage().setData(Data.NAME, d);
        }
        if (d != loaded) {
            loaded = d;
            for (Bar b : d.bars.values()) {
                for (UUID u : b.players) {
                    EntityPlayerMP p = server.getPlayerList().getPlayerByUUID(u);
                    if (p != null) {
                        b.info.addPlayer(p);
                    }
                }
            }
        }
        return d;
    }

    public static void serverStopped() {
        loaded = null;
    }

    /** Shows a joining player the bars that name them; forgets a leaving one's connection. */
    public static final class Events {
        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server == null || !(e.player instanceof EntityPlayerMP)) {
                return;
            }
            for (Bar b : data(server).bars.values()) {
                if (b.players.contains(e.player.getUniqueID())) {
                    b.info.addPlayer((EntityPlayerMP) e.player);
                }
            }
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server == null || loaded == null || !(e.player instanceof EntityPlayerMP)) {
                return;
            }
            for (Bar b : loaded.bars.values()) {
                b.info.removePlayer((EntityPlayerMP) e.player);
            }
        }
    }

    static ITextComponent text(String json) {
        try {
            return Texts.build(new JsonParser().parse(json));
        } catch (RuntimeException e) {
            return new TextComponentString(json);
        }
    }

    static BossInfo.Color color(String s) {
        for (BossInfo.Color c : BossInfo.Color.values()) {
            if (c.name().equalsIgnoreCase(s)) {
                return c;
            }
        }
        return BossInfo.Color.WHITE;
    }

    static BossInfo.Overlay overlay(String s) {
        switch (s) {
            case "notched_6":
                return BossInfo.Overlay.NOTCHED_6;
            case "notched_10":
                return BossInfo.Overlay.NOTCHED_10;
            case "notched_12":
                return BossInfo.Overlay.NOTCHED_12;
            case "notched_20":
                return BossInfo.Overlay.NOTCHED_20;
            default:
                return BossInfo.Overlay.PROGRESS;
        }
    }

    static String overlayName(BossInfo.Overlay o) {
        return o.name().toLowerCase(Locale.ROOT);
    }

    static Bar bar(CommandContext<Source> ctx) throws CommandSyntaxException {
        ResourceLocation id = Ids.id(ctx, "id");
        Bar b = data(ctx.getSource().server).bars.get(id);
        if (b == null) {
            throw UNKNOWN.create(id);
        }
        return b;
    }

    static String display(Bar b) {
        return Commands.bracket(b.info.getName().getFormattedText());
    }

    /** {@code execute store ... bossbar <id> value|max}. */
    static void store(Source s, ResourceLocation id, boolean max, int v) throws CommandSyntaxException {
        Data d = data(s.server);
        Bar b = d.bars.get(id);
        if (b == null) {
            throw UNKNOWN.create(id);
        }
        if (max) {
            b.max = Math.max(1, v);
        } else {
            b.value = Math.max(0, v);
        }
        b.update();
        d.markDirty();
    }

    interface Setter {
        int set(CommandContext<Source> ctx, Bar b) throws CommandSyntaxException;
    }

    private static int changed(CommandContext<Source> ctx, Setter s) throws CommandSyntaxException {
        Bar b = bar(ctx);
        int r = s.set(ctx, b);
        data(ctx.getSource().server).markDirty();
        return r;
    }

    public static void register(CommandDispatcher<Source> d) {
        ExecuteCommands.bossbars = BossbarCommands::store;
        d.register(literal("bossbar").requires(level(2))
                .then(literal("add").then(argument("id", Ids.id()).then(argument("name", Texts.component()).executes(ctx -> {
                    ResourceLocation id = Ids.id(ctx, "id");
                    Data data = data(ctx.getSource().server);
                    if (data.bars.containsKey(id)) {
                        throw EXISTS.create(id);
                    }
                    JsonElement json = Texts.component(ctx, "name");
                    Bar b = new Bar(id, json.toString(), Texts.resolve(json, ctx.getSource(), null));
                    data.bars.put(id, b);
                    data.markDirty();
                    ctx.getSource().success(msg("Created custom bossbar %s", display(b)), true);
                    return data.bars.size();
                }))))
                .then(literal("remove").then(argument("id", Ids.id()).executes(ctx -> {
                    Bar b = bar(ctx);
                    Data data = data(ctx.getSource().server);
                    for (EntityPlayerMP p : new ArrayList<EntityPlayerMP>(b.info.getPlayers())) {
                        b.info.removePlayer(p);
                    }
                    data.bars.remove(b.id);
                    data.markDirty();
                    ctx.getSource().success(msg("Removed custom bossbar %s", display(b)), true);
                    return data.bars.size();
                })))
                .then(literal("list").executes(ctx -> {
                    Collection<Bar> bars = data(ctx.getSource().server).bars.values();
                    if (bars.isEmpty()) {
                        ctx.getSource().success(new TextComponentString("There are no custom bossbars active"), false);
                    } else {
                        List<String> names = new ArrayList<String>();
                        for (Bar b : bars) {
                            names.add(display(b));
                        }
                        ctx.getSource().success(msg("There are %s custom bossbar(s) active: %s", bars.size(), String.join(", ", names)), false);
                    }
                    return bars.size();
                }))
                .then(literal("get").then(argument("id", Ids.id())
                        .then(literal("value").executes(ctx -> {
                            Bar b = bar(ctx);
                            ctx.getSource().success(msg("Custom bossbar %s has a value of %s", display(b), b.value), false);
                            return b.value;
                        }))
                        .then(literal("max").executes(ctx -> {
                            Bar b = bar(ctx);
                            ctx.getSource().success(msg("Custom bossbar %s has a maximum of %s", display(b), b.max), false);
                            return b.max;
                        }))
                        .then(literal("visible").executes(ctx -> {
                            Bar b = bar(ctx);
                            ctx.getSource().success(msg(b.visible ? "Custom bossbar %s is currently shown" : "Custom bossbar %s is currently hidden", display(b)), false);
                            return b.visible ? 1 : 0;
                        }))
                        .then(literal("players").executes(ctx -> {
                            Bar b = bar(ctx);
                            int n = b.info.getPlayers().size();
                            ctx.getSource().success(msg("Custom bossbar %s has %s player(s) currently online", display(b), n), false);
                            return n;
                        }))))
                .then(literal("set").then(argument("id", Ids.id())
                        .then(literal("name").then(argument("name", Texts.component()).executes(ctx -> changed(ctx, (c, b) -> {
                            JsonElement json = Texts.component(c, "name");
                            b.nameJson = json.toString();
                            b.info.setName(Texts.resolve(json, c.getSource(), null));
                            c.getSource().success(msg("Custom bossbar %s has been renamed", display(b)), true);
                            return 0;
                        }))))
                        .then(literal("color").then(argument("color", Misc.word("color", "blue", "green", "pink", "purple", "red", "white", "yellow"))
                                .executes(ctx -> changed(ctx, (c, b) -> {
                                    BossInfo.Color col = color(c.getArgument("color", String.class));
                                    if (b.info.getColor() == col) {
                                        throw Errors.simple("Nothing changed. That's already the color of this bossbar").create();
                                    }
                                    b.info.setColor(col);
                                    c.getSource().success(msg("Custom bossbar %s has changed color", display(b)), true);
                                    return 0;
                                }))))
                        .then(literal("style").then(argument("style", Misc.word("style", "notched_6", "notched_10", "notched_12", "notched_20", "progress"))
                                .executes(ctx -> changed(ctx, (c, b) -> {
                                    BossInfo.Overlay o = overlay(c.getArgument("style", String.class));
                                    if (b.info.getOverlay() == o) {
                                        throw Errors.simple("Nothing changed. That's already the style of this bossbar").create();
                                    }
                                    b.info.setOverlay(o);
                                    c.getSource().success(msg("Custom bossbar %s has changed style", display(b)), true);
                                    return 0;
                                }))))
                        .then(literal("value").then(argument("value", IntegerArgumentType.integer(0)).executes(ctx -> changed(ctx, (c, b) -> {
                            int v = IntegerArgumentType.getInteger(c, "value");
                            if (b.value == v) {
                                throw UNCHANGED.create();
                            }
                            b.value = v;
                            b.update();
                            c.getSource().success(msg("Custom bossbar %s has changed value to %s", display(b), v), true);
                            return v;
                        }))))
                        .then(literal("max").then(argument("max", IntegerArgumentType.integer(1)).executes(ctx -> changed(ctx, (c, b) -> {
                            int v = IntegerArgumentType.getInteger(c, "max");
                            if (b.max == v) {
                                throw Errors.simple("Nothing changed. That's already the max of this bossbar").create();
                            }
                            b.max = v;
                            b.update();
                            c.getSource().success(msg("Custom bossbar %s has changed maximum to %s", display(b), v), true);
                            return v;
                        }))))
                        .then(literal("visible").then(argument("visible", BoolArgumentType.bool()).executes(ctx -> changed(ctx, (c, b) -> {
                            boolean v = BoolArgumentType.getBool(c, "visible");
                            if (b.visible == v) {
                                throw Errors.simple(v ? "Nothing changed. The bossbar is already visible" : "Nothing changed. The bossbar is already hidden").create();
                            }
                            b.visible = v;
                            b.info.setVisible(v);
                            c.getSource().success(msg(v ? "Custom bossbar %s is now visible" : "Custom bossbar %s is now hidden", display(b)), true);
                            return 0;
                        }))))
                        .then(literal("players")
                                .executes(ctx -> changed(ctx, (c, b) -> players(c, b, new ArrayList<EntityPlayerMP>())))
                                .then(argument("targets", EntityArg.players()).executes(ctx -> changed(ctx, (c, b) ->
                                        players(c, b, new ArrayList<EntityPlayerMP>(EntityArg.players(c, "targets"))))))))));
    }

    private static int players(CommandContext<Source> c, Bar b, List<EntityPlayerMP> want) throws CommandSyntaxException {
        Set<UUID> ids = new LinkedHashSet<UUID>();
        for (EntityPlayerMP p : want) {
            ids.add(p.getUniqueID());
        }
        if (ids.equals(b.players)) {
            throw Errors.simple("Nothing changed. Those players are already on the bossbar with nobody to add or remove").create();
        }
        for (EntityPlayerMP p : new ArrayList<EntityPlayerMP>(b.info.getPlayers())) {
            if (!ids.contains(p.getUniqueID())) {
                b.info.removePlayer(p);
            }
        }
        for (EntityPlayerMP p : want) {
            b.info.addPlayer(p);
        }
        b.players.clear();
        b.players.addAll(ids);
        c.getSource().success(want.isEmpty() ? msg("Custom bossbar %s no longer has any players", display(b))
                : msg("Custom bossbar %s now has %s player(s)", display(b), want.size()), true);
        return want.size();
    }
}
