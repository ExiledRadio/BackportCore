package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.DoubleArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.brigadier.tree.CommandNode;
import com.exiledradio.backportcore.brigadier.tree.LiteralCommandNode;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Exec;
import com.exiledradio.backportcore.mcfunction.McFunction;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Coords;
import com.exiledradio.backportcore.mcfunction.arg.Dimensions;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Objectives;
import com.exiledradio.backportcore.mcfunction.arg.Range;
import com.exiledradio.backportcore.mcfunction.arg.Selector;
import com.exiledradio.backportcore.mcfunction.arg.Slots;
import com.exiledradio.backportcore.mcfunction.arg.Things;
import com.exiledradio.backportcore.mcfunction.nbt.DataTarget;
import com.exiledradio.backportcore.mcfunction.nbt.NbtArgs;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.entity.projectile.EntityLlamaSpit;
import net.minecraft.entity.projectile.EntityShulkerBullet;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import com.exiledradio.backportcore.mcfunction.Rot;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.predicate.ModernPredicates;
import com.google.gson.JsonElement;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;

/**
 * Today's {@code /execute}: every modifier ({@code as at positioned rotated facing align anchored in on summon}),
 * every condition ({@code if|unless block blocks entity score data predicate function items loaded dimension biome})
 * and {@code store result|success} into a block, an entity, storage, a score or a boss bar.
 *
 * @since 1.9.0
 */
public final class ExecuteCommands {

    static final SimpleCommandExceptionType FAILED = Errors.simple("Test failed");
    static final DynamicCommandExceptionType FAILED_COUNT = Errors.dynamic("Test failed, count: %s");
    static final SimpleCommandExceptionType TOO_LARGE = Errors.simple("Too many blocks in the specified area (maximum 32768)");

    /** Today's {@code execute store ... bossbar}: set by Phase 7d's {@code /bossbar}. */
    public interface BossbarStore {
        void store(Source s, ResourceLocation id, boolean max, int value) throws CommandSyntaxException;
    }

    private static BossbarStore bossbars;

    private ExecuteCommands() {
    }

    interface Test {
        boolean test(CommandContext<Source> ctx) throws CommandSyntaxException;
    }

    interface Count {
        int count(CommandContext<Source> ctx) throws CommandSyntaxException;
    }

    public static void register(CommandDispatcher<Source> d) {
        LiteralCommandNode<Source> root = d.register(literal("execute").requires(level(2)));
        LiteralArgumentBuilder<Source> ex = literal("execute").requires(level(2));
        ex.then(literal("run").redirect(d.getRoot()));
        ex.then(literal("as").then(argument("targets", EntityArg.entities()).fork(root, ctx -> {
            List<Source> out = new ArrayList<Source>();
            for (Entity e : EntityArg.getOptionalEntities(ctx, "targets")) {
                out.add(ctx.getSource().withEntity(e));
            }
            return out;
        })));
        ex.then(literal("at").then(argument("targets", EntityArg.entities()).fork(root, ctx -> {
            List<Source> out = new ArrayList<Source>();
            for (Entity e : EntityArg.getOptionalEntities(ctx, "targets")) {
                out.add(ctx.getSource().withWorld((WorldServer) e.world).withPos(e.getPositionVector()).withRot(new Rot(e.rotationPitch, e.rotationYaw)));
            }
            return out;
        })));
        ex.then(literal("positioned")
                .then(argument("pos", Coords.vec3()).redirect(root, ctx -> ctx.getSource().withPos(Coords.vec3(ctx, "pos")).withAnchor(Source.Anchor.FEET)))
                .then(literal("as").then(argument("targets", EntityArg.entities()).fork(root, ctx -> {
                    List<Source> out = new ArrayList<Source>();
                    for (Entity e : EntityArg.getOptionalEntities(ctx, "targets")) {
                        out.add(ctx.getSource().withPos(e.getPositionVector()));
                    }
                    return out;
                })))
                .then(literal("over").then(argument("heightmap",
                        Ids.oneOf("heightmap", "world_surface", "motion_blocking", "motion_blocking_no_leaves", "ocean_floor"))
                        .redirect(root, ctx -> {
                            Source s = ctx.getSource();
                            BlockPos p = new BlockPos(s.pos);
                            int y = height(s.world, p, ctx.getArgument("heightmap", String.class));
                            return s.withPos(new Vec3d(s.pos.x, y, s.pos.z));
                        }))));
        ex.then(literal("rotated")
                .then(argument("rot", Coords.rotation()).redirect(root, ctx -> ctx.getSource().withRot(Coords.rotation(ctx, "rot"))))
                .then(literal("as").then(argument("targets", EntityArg.entities()).fork(root, ctx -> {
                    List<Source> out = new ArrayList<Source>();
                    for (Entity e : EntityArg.getOptionalEntities(ctx, "targets")) {
                        out.add(ctx.getSource().withRot(new Rot(e.rotationPitch, e.rotationYaw)));
                    }
                    return out;
                }))));
        ex.then(literal("facing")
                .then(literal("entity").then(argument("targets", EntityArg.entities()).then(argument("anchor", Coords.anchor()).fork(root, ctx -> {
                    List<Source> out = new ArrayList<Source>();
                    Source.Anchor a = ctx.getArgument("anchor", Source.Anchor.class);
                    for (Entity e : EntityArg.getOptionalEntities(ctx, "targets")) {
                        out.add(ctx.getSource().facing(a.apply(e)));
                    }
                    return out;
                }))))
                .then(argument("pos", Coords.vec3()).redirect(root, ctx -> ctx.getSource().facing(Coords.vec3(ctx, "pos")))));
        ex.then(literal("align").then(argument("axes", Coords.swizzle()).redirect(root, ctx -> {
            @SuppressWarnings("unchecked")
            EnumSet<EnumFacing.Axis> axes = ctx.getArgument("axes", EnumSet.class);
            Vec3d p = ctx.getSource().pos;
            return ctx.getSource().withPos(new Vec3d(axes.contains(EnumFacing.Axis.X) ? Math.floor(p.x) : p.x,
                    axes.contains(EnumFacing.Axis.Y) ? Math.floor(p.y) : p.y, axes.contains(EnumFacing.Axis.Z) ? Math.floor(p.z) : p.z));
        })));
        ex.then(literal("anchored").then(argument("anchor", Coords.anchor())
                .redirect(root, ctx -> ctx.getSource().withAnchor(ctx.getArgument("anchor", Source.Anchor.class)))));
        ex.then(literal("in").then(argument("dimension", Dimensions.dimension()).redirect(root, ctx -> {
            Source s = ctx.getSource();
            WorldServer to = Dimensions.world(ctx, "dimension");
            double scale = s.world.provider.getMovementFactor() / to.provider.getMovementFactor();
            return s.withWorld(to).withPos(new Vec3d(s.pos.x * scale, s.pos.y, s.pos.z * scale));
        })));
        ex.then(literal("on").then(argument("relation",
                Ids.oneOf("relation", "attacker", "controller", "leasher", "origin", "owner", "passengers", "target", "vehicle"))
                .fork(root, ctx -> {
                    Source s = ctx.getSource();
                    if (s.entity == null) {
                        return Collections.emptyList();
                    }
                    List<Source> out = new ArrayList<Source>();
                    for (Entity e : related(s.entity, ctx.getArgument("relation", String.class))) {
                        out.add(s.withEntity(e));
                    }
                    return out;
                })));
        ex.then(literal("summon").then(argument("entity", Ids.id()).redirect(root, ctx -> {
            Source s = ctx.getSource();
            Entity e = EntityCommands.spawn(s, Ids.id(ctx, "entity"), s.pos, null);
            return s.withEntity(e);
        })));

        ex.then(conditions(literal("if"), root, true));
        ex.then(conditions(literal("unless"), root, false));
        ex.then(store(root));

        // the real node: its children, so the redirects above point at it
        for (CommandNode<Source> child : ex.build().getChildren()) {
            root.addChild(child);
        }
    }

    // ---- on

    static List<Entity> related(Entity e, String relation) {
        List<Entity> out = new ArrayList<Entity>();
        Entity one = null;
        switch (relation) {
            case "attacker":
                if (e instanceof EntityLivingBase) {
                    EntityLivingBase l = (EntityLivingBase) e;
                    one = l.getRevengeTarget() != null ? l.getRevengeTarget() : l.getAttackingEntity();
                }
                break;
            case "controller":
                one = e.getControllingPassenger();
                break;
            case "leasher":
                one = e instanceof EntityLiving ? ((EntityLiving) e).getLeashHolder() : null;
                break;
            case "origin":
                one = origin(e);
                break;
            case "owner":
                one = e instanceof IEntityOwnable ? ((IEntityOwnable) e).getOwner() : null;
                break;
            case "passengers":
                out.addAll(e.getPassengers());
                break;
            case "target":
                one = e instanceof EntityLiving ? ((EntityLiving) e).getAttackTarget() : null;
                break;
            case "vehicle":
                one = e.getRidingEntity();
                break;
            default:
                break;
        }
        if (one != null && !one.isDead) {
            out.add(one);
        }
        return out;
    }

    private static Entity origin(Entity e) {
        if (e instanceof EntityArrow) {
            return ((EntityArrow) e).shootingEntity;
        }
        if (e instanceof EntityThrowable) {
            return ((EntityThrowable) e).getThrower();
        }
        if (e instanceof EntityFireball) {
            return ((EntityFireball) e).shootingEntity;
        }
        if (e instanceof EntityTNTPrimed) {
            return ((EntityTNTPrimed) e).getTntPlacedBy();
        }
        if (e instanceof EntityFishHook) {
            return ((EntityFishHook) e).getAngler();
        }
        if (e instanceof EntityLlamaSpit) {
            return ((EntityLlamaSpit) e).owner;
        }
        if (e instanceof EntityShulkerBullet) {
            try {
                return ObfuscationReflectionHelper.getPrivateValue(EntityShulkerBullet.class, (EntityShulkerBullet) e, "field_184570_a");
            } catch (RuntimeException ex) {
                return null;
            }
        }
        return null;
    }

    // ---- positioned over

    static int height(WorldServer w, BlockPos p, String map) {
        int top = w.getHeight(p.getX(), p.getZ());
        if (map.equals("world_surface")) {
            return top;
        }
        for (BlockPos at = new BlockPos(p.getX(), top - 1, p.getZ()); at.getY() >= 0; at = at.down()) {
            IBlockState s = w.getBlockState(at);
            Material m = s.getMaterial();
            boolean hit;
            switch (map) {
                case "ocean_floor":
                    hit = m.blocksMovement();
                    break;
                case "motion_blocking_no_leaves":
                    hit = (m.blocksMovement() || m.isLiquid()) && m != Material.LEAVES;
                    break;
                default:
                    hit = m.blocksMovement() || m.isLiquid();
                    break;
            }
            if (hit) {
                return at.getY() + 1;
            }
        }
        return 0;
    }

    // ---- conditions

    private static ArgumentBuilder<Source, ?> conditions(LiteralArgumentBuilder<Source> head, CommandNode<Source> root, boolean positive) {
        head.then(literal("block").then(argument("pos", Coords.blockPos()).then(test(argument("block", Things.blockPredicate()), root, positive,
                ctx -> Things.blockPredicate(ctx, "block").test(ctx.getSource().world, Coords.loadedBlockPos(ctx, "pos"))))));
        ArgumentBuilder<Source, ?> dest = argument("destination", Coords.blockPos());
        dest.then(count(literal("all"), root, positive, ctx -> blocks(ctx, false)));
        dest.then(count(literal("masked"), root, positive, ctx -> blocks(ctx, true)));
        head.then(literal("blocks").then(argument("start", Coords.blockPos()).then(argument("end", Coords.blockPos()).then(dest))));
        head.then(literal("entity").then(count(argument("entities", EntityArg.entities()), root, positive,
                ctx -> EntityArg.getOptionalEntities(ctx, "entities").size())));
        ArgumentBuilder<Source, ?> score = argument("target", EntityArg.holder(false)).then(argument("targetObjective", Objectives.objective())
                .then(compare("=", root, positive, (a, b) -> a == b))
                .then(compare("<", root, positive, (a, b) -> a < b))
                .then(compare("<=", root, positive, (a, b) -> a <= b))
                .then(compare(">", root, positive, (a, b) -> a > b))
                .then(compare(">=", root, positive, (a, b) -> a >= b))
                .then(literal("matches").then(test(argument("range", Range.ints()), root, positive, ctx -> {
                    Integer v = score(ctx, "target", "targetObjective");
                    return v != null && ctx.getArgument("range", Range.class).test(v);
                }))));
        head.then(literal("score").then(score));
        ArgumentBuilder<Source, ?> data = literal("data");
        DataCommands.each(data, "source", (k, n) -> argument(n, k.type()).then(count(argument("path", NbtArgs.path()), root, positive,
                ctx -> ctx.getArgument("path", NbtPath.class).count(k.resolve(ctx, n).get()))));
        head.then(data);
        // 1.20.5: an id, or the predicate written out as SNBT
        head.then(literal("predicate").then(test(argument("predicate", (ArgumentType<Object>) r ->
                        r.canRead() && (r.peek() == '{' || r.peek() == '[')
                                ? ItemCommands.json(Snbt.readValue(r)) : Ids.read(r)), root, positive,
                ctx -> {
                    Object p = ctx.getArgument("predicate", Object.class);
                    return p instanceof ResourceLocation ? Selector.predicate((ResourceLocation) p, ctx.getSource().entity, ctx.getSource())
                            : Selector.predicate((JsonElement) p, ctx.getSource().entity, ctx.getSource());
                })));
        head.then(literal("function").then(test(argument("name", Ids.tagged()), root, positive, ExecuteCommands::function)));
        ArgumentBuilder<Source, ?> items = literal("items");
        items.then(literal("entity").then(argument("entities", EntityArg.entities()).then(argument("slots", Slots.range(true))
                .then(count(argument("item_predicate", Things.itemPredicate()), root, positive, ctx -> {
                    int n = 0;
                    Things.ItemTest t = Things.itemPredicate(ctx, "item_predicate");
                    for (Entity e : EntityArg.getOptionalEntities(ctx, "entities")) {
                        n += countItems(Slots.of(e, Slots.range(ctx, "slots")), t);
                    }
                    return n;
                })))));
        items.then(literal("block").then(argument("pos", Coords.blockPos()).then(argument("slots", Slots.range(true))
                .then(count(argument("item_predicate", Things.itemPredicate()), root, positive, ctx -> {
                    TileEntity te = ctx.getSource().world.getTileEntity(Coords.loadedBlockPos(ctx, "pos"));
                    if (te == null) {
                        throw Errors.simple("Target position %s is not a container").create();
                    }
                    return countItems(Slots.of(te, Slots.range(ctx, "slots")), Things.itemPredicate(ctx, "item_predicate"));
                })))));
        head.then(items);
        head.then(literal("loaded").then(test(argument("pos", Coords.blockPos()), root, positive, ctx -> {
            BlockPos p = Coords.blockPos(ctx, "pos");
            return ctx.getSource().world.isBlockLoaded(p) && ctx.getSource().world.isValid(p);
        })));
        head.then(literal("dimension").then(test(argument("dimension", Dimensions.dimension()), root, positive,
                ctx -> Dimensions.world(ctx, "dimension") == ctx.getSource().world)));
        head.then(literal("biome").then(argument("pos", Coords.blockPos()).then(test(argument("biome", Ids.tagged()), root, positive, ctx -> {
            Ids.Tagged want = Ids.tagged(ctx, "biome");
            return ModernPredicates.biomeIs((want.tag ? "#" : "") + want.id,
                    ctx.getSource().world, Coords.loadedBlockPos(ctx, "pos"));
        }))));
        return head;
    }

    interface Compare {
        boolean test(int a, int b);
    }

    private static ArgumentBuilder<Source, ?> compare(String op, CommandNode<Source> root, boolean positive, Compare c) {
        return literal(op).then(argument("source", EntityArg.holder(false))
                .then(test(argument("sourceObjective", Objectives.objective()), root, positive, ctx -> {
            Integer a = score(ctx, "target", "targetObjective");
            Integer b = score(ctx, "source", "sourceObjective");
            return a != null && b != null && c.test(a, b);
        })));
    }

    static Integer score(CommandContext<Source> ctx, String holder, String objective) throws CommandSyntaxException {
        String name = EntityArg.holder(ctx, holder);
        ScoreObjective o = Objectives.get(ctx, objective);
        return Objectives.value(Objectives.board(ctx.getSource()), name, o);
    }

    private static boolean function(CommandContext<Source> ctx) throws CommandSyntaxException {
        Engine engine = Engine.get();
        List<McFunction> fs = FunctionCommands.resolve(Ids.tagged(ctx, "name"));
        boolean any = false;
        for (McFunction f : fs) {
            Exec.Result r = Exec.call(engine, f, ctx.getSource().withSink(Source.ResultSink.NONE), null);
            if (r.returned && !r.failed && r.value != 0) {
                any = true;
            }
        }
        return any;
    }

    private static int countItems(List<Slots.Slot> slots, Things.ItemTest t) {
        int n = 0;
        for (Slots.Slot s : slots) {
            ItemStack stack = s.get();
            if (!stack.isEmpty() && t.test(stack)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** @return the matching block count; 0 when any differs */
    private static int blocks(CommandContext<Source> ctx, boolean masked) throws CommandSyntaxException {
        WorldServer w = ctx.getSource().world;
        BlockPos a = Coords.loadedBlockPos(ctx, "start");
        BlockPos b = Coords.loadedBlockPos(ctx, "end");
        BlockPos dest = Coords.loadedBlockPos(ctx, "destination");
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (volume > 32768) {
            throw TOO_LARGE.create();
        }
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBox(min, max)) {
            BlockPos q = dest.add(p.getX() - min.getX(), p.getY() - min.getY(), p.getZ() - min.getZ());
            IBlockState s = w.getBlockState(p);
            if (masked && s.getBlock() == Blocks.AIR) {
                continue;
            }
            IBlockState t = w.getBlockState(q);
            if (s != t) {
                return 0;
            }
            TileEntity te1 = w.getTileEntity(p);
            TileEntity te2 = w.getTileEntity(q);
            if (te1 != null || te2 != null) {
                if (te1 == null || te2 == null || !strip(te1).equals(strip(te2))) {
                    return 0;
                }
            }
            n++;
        }
        return n;
    }

    private static NBTTagCompound strip(TileEntity te) {
        NBTTagCompound c = te.writeToNBT(new NBTTagCompound());
        c.removeTag("x");
        c.removeTag("y");
        c.removeTag("z");
        return c;
    }

    /** A condition: a fork when more follows, a result of 1 (or "Test failed") at the end. */
    private static ArgumentBuilder<Source, ?> test(ArgumentBuilder<Source, ?> node, CommandNode<Source> root, boolean positive, Test t) {
        return node.fork(root, ctx -> t.test(ctx) == positive ? Collections.singletonList(ctx.getSource()) : Collections.<Source>emptyList())
                .executes(ctx -> {
                    if (t.test(ctx) == positive) {
                        ctx.getSource().success(new TextComponentString("Test passed"), false);
                        return 1;
                    }
                    throw FAILED.create();
                });
    }

    /** A counting condition: the count when it ends the command ({@code unless} gives 1). */
    private static ArgumentBuilder<Source, ?> count(ArgumentBuilder<Source, ?> node, CommandNode<Source> root, boolean positive, Count c) {
        return node.fork(root, ctx -> (c.count(ctx) > 0) == positive ? Collections.singletonList(ctx.getSource()) : Collections.<Source>emptyList())
                .executes(ctx -> {
                    int n = c.count(ctx);
                    if (positive) {
                        if (n > 0) {
                            ctx.getSource().success(new TextComponentString("Test passed, count: " + n), false);
                            return n;
                        }
                        throw FAILED.create();
                    }
                    if (n == 0) {
                        ctx.getSource().success(new TextComponentString("Test passed"), false);
                        return 1;
                    }
                    throw FAILED_COUNT.create(n);
                });
    }

    // ---- store

    interface Store {
        void accept(int value) throws CommandSyntaxException;
    }

    private static ArgumentBuilder<Source, ?> store(CommandNode<Source> root) {
        LiteralArgumentBuilder<Source> store = literal("store");
        for (boolean success : new boolean[] {false, true}) {
            LiteralArgumentBuilder<Source> head = literal(success ? "success" : "result");
            DataCommands.each(head, "target", (k, n) -> {
                ArgumentBuilder<Source, ?> path = argument("path", NbtArgs.path());
                for (String type : new String[] {"byte", "short", "int", "long", "float", "double"}) {
                    path.then(literal(type).then(argument("scale", DoubleArgumentType.doubleArg()).redirect(root, ctx -> {
                        DataTarget t = k.resolve(ctx, n);
                        NbtPath p = ctx.getArgument("path", NbtPath.class);
                        double scale = DoubleArgumentType.getDouble(ctx, "scale");
                        return chain(ctx.getSource(), success, v -> {
                            NBTTagCompound c = t.get();
                            p.set(c, number(type, v * scale));
                            t.set(c);
                        });
                    })));
                }
                return argument(n, k.type()).then(path);
            });
            head.then(literal("score").then(argument("targets", EntityArg.holder(true)).then(argument("objective", Objectives.objective())
                    .redirect(root, ctx -> {
                        Collection<String> names = EntityArg.holders(ctx, "targets");
                        ScoreObjective o = Objectives.get(ctx, "objective");
                        Scoreboard b = Objectives.board(ctx.getSource());
                        return chain(ctx.getSource(), success, v -> {
                            for (String name : names) {
                                Objectives.set(b, name, o, v);
                            }
                        });
                    }))));
            head.then(literal("bossbar").then(argument("id", Ids.id())
                    .then(literal("value").redirect(root, ctx -> bossbar(ctx, success, false)))
                    .then(literal("max").redirect(root, ctx -> bossbar(ctx, success, true)))));
            store.then(head);
        }
        return store;
    }

    private static Source bossbar(CommandContext<Source> ctx, boolean success, boolean max) throws CommandSyntaxException {
        ResourceLocation id = Ids.id(ctx, "id");
        Source s = ctx.getSource();
        if (bossbars == null) {
            throw Errors.dynamic("No bossbar exists with the ID '%s'").create(id);
        }
        return chain(s, success, v -> bossbars.store(s, id, max, v));
    }

    private static Source chain(Source s, boolean success, Store store) {
        Source.ResultSink before = s.sink;
        return s.withSink((ok, r) -> {
            before.onResult(ok, r);
            try {
                store.accept(success ? (ok ? 1 : 0) : (ok ? r : 0));
            } catch (CommandSyntaxException ignored) {
                // today's store ignores a target that went away
            }
        });
    }

    static NBTBase number(String type, double v) {
        switch (type) {
            case "byte":
                return new NBTTagByte((byte) (long) v);
            case "short":
                return new NBTTagShort((short) (long) v);
            case "long":
                return new NBTTagLong((long) v);
            case "float":
                return new NBTTagFloat((float) v);
            case "double":
                return new NBTTagDouble(v);
            default:
                return new NBTTagInt((int) (long) v);
        }
    }

    public static void setBossbars(BossbarStore value) {
        bossbars = value;
    }
}
