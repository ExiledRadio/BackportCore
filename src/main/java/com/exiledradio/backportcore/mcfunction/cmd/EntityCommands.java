package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.BoolArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.FloatArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.command.InfiniteEffects;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.entity.HangingRules;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Coords;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.mcfunction.arg.Things;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.nbt.NbtArgs;
import com.exiledradio.backportcore.tag.EntityTypeTag;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.network.play.server.SPacketSetExperience;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import com.exiledradio.backportcore.mcfunction.Rot;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.targets;

/**
 * Commands on entities: {@code summon}, {@code kill}, {@code tp}/{@code teleport}, {@code effect}, {@code tag},
 * {@code give}, {@code clear}, {@code enchant}, {@code experience}/{@code xp}, {@code gamemode}, {@code spawnpoint},
 * {@code damage}, {@code ride}.
 *
 * @since 1.9.0
 */
public final class EntityCommands {

    private EntityCommands() {
    }

    static void register(CommandDispatcher<Source> d) {
        // ---- summon
        d.register(literal("summon").requires(level(2)).then(argument("entity", Ids.id())
                .executes(ctx -> summon(ctx.getSource(), Ids.id(ctx, "entity"), ctx.getSource().pos, null))
                .then(argument("pos", Coords.vec3())
                        .executes(ctx -> summon(ctx.getSource(), Ids.id(ctx, "entity"), Coords.vec3(ctx, "pos"), null))
                        .then(argument("nbt", NbtArgs.compound())
                                .executes(ctx -> summon(ctx.getSource(), Ids.id(ctx, "entity"), Coords.vec3(ctx, "pos"),
                                        ctx.getArgument("nbt", NBTTagCompound.class)))))));

        // ---- kill
        d.register(literal("kill").requires(level(2))
                .executes(ctx -> kill(ctx.getSource(), Collections.singletonList(ctx.getSource().entityOrFail())))
                .then(argument("targets", EntityArg.entities()).executes(ctx -> kill(ctx.getSource(), EntityArg.getEntities(ctx, "targets")))));

        registerTeleport(d);
        registerEffect(d);
        registerTag(d);
        // ---- give
        d.register(literal("give").requires(level(2)).then(argument("targets", EntityArg.players()).then(argument("item", Things.item())
                .executes(ctx -> give(ctx, 1))
                .then(argument("count", IntegerArgumentType.integer(1)).executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "count")))))));

        registerClear(d);
        // ---- enchant
        d.register(literal("enchant").requires(level(2)).then(argument("targets", EntityArg.entities()).then(argument("enchantment", Ids.id())
                .executes(ctx -> enchant(ctx, 1))
                .then(argument("level", IntegerArgumentType.integer(0)).executes(ctx -> enchant(ctx, IntegerArgumentType.getInteger(ctx, "level")))))));

        registerExperience(d);
        // ---- gamemode
        d.register(literal("gamemode").requires(level(2)).then(argument("gamemode", Misc.gameMode())
                .executes(ctx -> gamemode(ctx, Collections.singletonList(ctx.getSource().playerOrFail())))
                .then(argument("target", EntityArg.players()).executes(ctx -> gamemode(ctx, EntityArg.getPlayers(ctx, "target"))))));

        registerSpawnpoint(d);
        registerDamage(d);
        registerRide(d);
    }

    /** {@code /tp} and {@code /teleport}. */
    private static void registerTeleport(CommandDispatcher<Source> d) {
        for (String name : new String[] {"teleport", "tp"}) {
            d.register(literal(name).requires(level(2))
                    .then(argument("location", Coords.vec3()).executes(ctx -> tpTo(ctx, Collections.singletonList(ctx.getSource().entityOrFail()))))
                    .then(argument("destination", EntityArg.entity()).executes(ctx -> tpToEntity(ctx,
                            Collections.singletonList(ctx.getSource().entityOrFail()), EntityArg.getEntity(ctx, "destination"))))
                    .then(argument("targets", EntityArg.entities())
                            .then(argument("location", Coords.vec3())
                                    .executes(ctx -> tpTo(ctx, EntityArg.getEntities(ctx, "targets")))
                                    .then(argument("rotation", Coords.rotation()).executes(ctx -> tpTo(ctx, EntityArg.getEntities(ctx, "targets"))))
                                    .then(literal("facing")
                                            .then(literal("entity").then(argument("facingEntity", EntityArg.entity())
                                                    .executes(ctx -> tpTo(ctx, EntityArg.getEntities(ctx, "targets")))
                                                    .then(argument("facingAnchor", Coords.anchor())
                                                            .executes(ctx -> tpTo(ctx, EntityArg.getEntities(ctx, "targets"))))))
                                            .then(argument("facingLocation", Coords.vec3()).executes(ctx -> tpTo(ctx, EntityArg.getEntities(ctx, "targets"))))))
                            .then(argument("destination", EntityArg.entity()).executes(ctx -> tpToEntity(ctx,
                                    EntityArg.getEntities(ctx, "targets"), EntityArg.getEntity(ctx, "destination"))))));
        }
    }

    /** {@code /effect}. */
    private static void registerEffect(CommandDispatcher<Source> d) {
        d.register(literal("effect").requires(level(2))
                .then(literal("clear")
                        .executes(ctx -> clearEffects(ctx.getSource(), Collections.singletonList(ctx.getSource().entityOrFail()), null))
                        .then(argument("targets", EntityArg.entities())
                                .executes(ctx -> clearEffects(ctx.getSource(), EntityArg.getEntities(ctx, "targets"), null))
                                .then(argument("effect", Ids.id()).executes(ctx -> clearEffects(ctx.getSource(), EntityArg.getEntities(ctx, "targets"),
                                        potion(Ids.id(ctx, "effect")))))))
                .then(literal("give").then(argument("targets", EntityArg.entities()).then(argument("effect", Ids.id())
                        .executes(ctx -> giveEffect(ctx, null, 0, false))
                        .then(argument("seconds", IntegerArgumentType.integer(1, 1000000))
                                .executes(ctx -> giveEffect(ctx, IntegerArgumentType.getInteger(ctx, "seconds"), 0, false))
                                .then(argument("amplifier", IntegerArgumentType.integer(0, 255))
                                        .executes(ctx -> giveEffect(ctx, IntegerArgumentType.getInteger(ctx, "seconds"),
                                                IntegerArgumentType.getInteger(ctx, "amplifier"), false))
                                        .then(argument("hideParticles", BoolArgumentType.bool())
                                                .executes(ctx -> giveEffect(ctx, IntegerArgumentType.getInteger(ctx, "seconds"),
                                                        IntegerArgumentType.getInteger(ctx, "amplifier"), BoolArgumentType.getBool(ctx, "hideParticles"))))))
                        .then(literal("infinite")
                                .executes(ctx -> giveEffect(ctx, -1, 0, false))
                                .then(argument("amplifier", IntegerArgumentType.integer(0, 255))
                                        .executes(ctx -> giveEffect(ctx, -1, IntegerArgumentType.getInteger(ctx, "amplifier"), false))
                                        .then(argument("hideParticles", BoolArgumentType.bool())
                                                .executes(ctx -> giveEffect(ctx, -1, IntegerArgumentType.getInteger(ctx, "amplifier"),
                                                        BoolArgumentType.getBool(ctx, "hideParticles"))))))))));
    }

    /** {@code /tag}. */
    private static void registerTag(CommandDispatcher<Source> d) {
        d.register(literal("tag").requires(level(2)).then(argument("targets", EntityArg.entities())
                .then(literal("add").then(argument("name", Ids.name()).executes(ctx -> {
                    String tag = ctx.getArgument("name", String.class);
                    Collection<Entity> list = EntityArg.getEntities(ctx, "targets");
                    int n = 0;
                    for (Entity e : list) {
                        if (e.addTag(tag)) {
                            n++;
                        }
                    }
                    if (n == 0) {
                        throw Errors.simple("Nothing changed. The players already have that tag or have too many tags").create();
                    }
                    ctx.getSource().success(msg("Added tag '%s' to %s", tag, targets(list, "entities")), true);
                    return n;
                })))
                .then(literal("remove").then(argument("name", Ids.name()).executes(ctx -> {
                    String tag = ctx.getArgument("name", String.class);
                    Collection<Entity> list = EntityArg.getEntities(ctx, "targets");
                    int n = 0;
                    for (Entity e : list) {
                        if (e.removeTag(tag)) {
                            n++;
                        }
                    }
                    if (n == 0) {
                        throw Errors.simple("Nothing changed. The players don't have that tag").create();
                    }
                    ctx.getSource().success(msg("Removed tag '%s' from %s", tag, targets(list, "entities")), true);
                    return n;
                })))
                .then(literal("list").executes(ctx -> {
                    Collection<Entity> list = EntityArg.getEntities(ctx, "targets");
                    Set<String> all = new TreeSet<String>();
                    for (Entity e : list) {
                        all.addAll(e.getTags());
                    }
                    ctx.getSource().success(msg("%s have %s tags: %s", targets(list, "entities"), all.size(), String.join(", ", all)), false);
                    return all.size();
                }))));
    }

    /** {@code /clear}. */
    private static void registerClear(CommandDispatcher<Source> d) {
        d.register(literal("clear").requires(level(2))
                .executes(ctx -> clear(ctx.getSource(), Collections.singletonList(ctx.getSource().playerOrFail()), s -> true, -1))
                .then(argument("targets", EntityArg.players())
                        .executes(ctx -> clear(ctx.getSource(), EntityArg.getPlayers(ctx, "targets"), s -> true, -1))
                        .then(argument("item", Things.itemPredicate())
                                .executes(ctx -> clear(ctx.getSource(), EntityArg.getPlayers(ctx, "targets"), Things.itemPredicate(ctx, "item"), -1))
                                .then(argument("maxCount", IntegerArgumentType.integer(0))
                                        .executes(ctx -> clear(ctx.getSource(), EntityArg.getPlayers(ctx, "targets"), Things.itemPredicate(ctx, "item"),
                                                IntegerArgumentType.getInteger(ctx, "maxCount")))))));
    }

    /** {@code /experience} and {@code /xp}. */
    private static void registerExperience(CommandDispatcher<Source> d) {
        for (String name : new String[] {"experience", "xp"}) {
            d.register(literal(name).requires(level(2))
                    .then(literal("add").then(argument("targets", EntityArg.players()).then(xpAmount(true))))
                    .then(literal("set").then(argument("targets", EntityArg.players()).then(xpAmount(false))))
                    .then(literal("query").then(argument("target", EntityArg.player())
                            .then(literal("points").executes(ctx -> {
                                EntityPlayerMP p = EntityArg.getPlayer(ctx, "target");
                                int pts = MathHelper.floor(p.experience * p.xpBarCap());
                                ctx.getSource().success(msg("%s has %s experience points", p.getName(), pts), false);
                                return pts;
                            }))
                            .then(literal("levels").executes(ctx -> {
                                EntityPlayerMP p = EntityArg.getPlayer(ctx, "target");
                                ctx.getSource().success(msg("%s has %s experience levels", p.getName(), p.experienceLevel), false);
                                return p.experienceLevel;
                            })))));
        }
    }

    /** {@code /spawnpoint}. */
    private static void registerSpawnpoint(CommandDispatcher<Source> d) {
        d.register(literal("spawnpoint").requires(level(2))
                .executes(ctx -> spawnpoint(ctx.getSource(), Collections.singletonList(ctx.getSource().playerOrFail()), ctx.getSource().blockPos()))
                .then(argument("targets", EntityArg.players())
                        .executes(ctx -> spawnpoint(ctx.getSource(), EntityArg.getPlayers(ctx, "targets"), ctx.getSource().blockPos()))
                        .then(argument("pos", Coords.blockPos())
                                .executes(ctx -> spawnpoint(ctx.getSource(), EntityArg.getPlayers(ctx, "targets"), Coords.blockPos(ctx, "pos")))
                                .then(argument("angle", Coords.angle())
                                        .executes(ctx -> spawnpoint(ctx.getSource(), EntityArg.getPlayers(ctx, "targets"), Coords.blockPos(ctx, "pos")))))));
    }

    /** {@code /damage}. */
    private static void registerDamage(CommandDispatcher<Source> d) {
        d.register(literal("damage").requires(level(2)).then(argument("target", EntityArg.entity()).then(argument("amount", FloatArgumentType.floatArg(0))
                .executes(ctx -> damage(ctx, "minecraft:generic", null))
                .then(argument("damageType", Ids.id())
                        .executes(ctx -> damage(ctx, Ids.id(ctx, "damageType").toString(), null))
                        .then(literal("at").then(argument("location", Coords.vec3())
                                .executes(ctx -> damage(ctx, Ids.id(ctx, "damageType").toString(), null))))
                        .then(literal("by").then(argument("entity", EntityArg.entity())
                                .executes(ctx -> damage(ctx, Ids.id(ctx, "damageType").toString(), EntityArg.getEntity(ctx, "entity")))
                                .then(literal("from").then(argument("cause", EntityArg.entity())
                                        .executes(ctx -> damage(ctx, Ids.id(ctx, "damageType").toString(), EntityArg.getEntity(ctx, "entity")))))))))));
    }

    /** {@code /ride}. */
    private static void registerRide(CommandDispatcher<Source> d) {
        d.register(literal("ride").requires(level(2)).then(argument("target", EntityArg.entity())
                .then(literal("mount").then(argument("vehicle", EntityArg.entity()).executes(ctx -> {
                    Entity t = EntityArg.getEntity(ctx, "target");
                    Entity v = EntityArg.getEntity(ctx, "vehicle");
                    if (t.getRidingEntity() != null) {
                        throw Errors.simple("That entity is already riding").create();
                    }
                    if (v instanceof EntityPlayer) {
                        throw Errors.simple("Can't mount entity on a player").create();
                    }
                    if (t == v || t.isPassenger(v) || v.isRidingOrBeingRiddenBy(t) && v.getLowestRidingEntity() == t) {
                        throw Errors.simple("Can't mount entity on itself or any of its passengers").create();
                    }
                    if (t.world != v.world) {
                        throw Errors.simple("Can't mount entity in different dimension").create();
                    }
                    if (!t.startRiding(v, true)) {
                        throw Errors.simple("Couldn't start riding").create();
                    }
                    ctx.getSource().success(msg("%s started riding %s", t.getName(), v.getName()), true);
                    return 1;
                })))
                .then(literal("dismount").executes(ctx -> {
                    Entity t = EntityArg.getEntity(ctx, "target");
                    Entity v = t.getRidingEntity();
                    if (v == null) {
                        throw Errors.simple("Entity isn't riding any vehicle").create();
                    }
                    t.dismountRidingEntity();
                    ctx.getSource().success(msg("%s stopped riding %s", t.getName(), v.getName()), true);
                    return 1;
                }))));
    }

    // ---- summon

    @Nullable
    public static ResourceLocation legacyEntity(ResourceLocation modern) {
        EntityEntry e = EntityTypeTag.legacy(modern.toString());
        return e == null ? null : e.getRegistryName();
    }

    public static int summon(Source s, ResourceLocation id, Vec3d pos, @Nullable NBTTagCompound nbt) throws CommandSyntaxException {
        Entity e = spawn(s, id, pos, nbt);
        s.success(msg("Summoned new %s", e.getName()), true);
        return 1;
    }

    /** Spawns an entity as {@code /summon} does; also {@code execute summon}. */
    public static Entity spawn(Source s, ResourceLocation id, Vec3d pos, @Nullable NBTTagCompound nbt) throws CommandSyntaxException {
        WorldServer w = s.world;
        BlockPos bp = new BlockPos(pos);
        if (!w.isValid(bp) || bp.getY() < -64 || bp.getY() > 320) {
            throw Errors.simple("Invalid position for summon").create();
        }
        if ("minecraft:lightning_bolt".equals(id.toString())) {
            EntityLightningBolt bolt = new EntityLightningBolt(w, pos.x, pos.y, pos.z, false);
            w.addWeatherEffect(bolt);
            return bolt;
        }
        ResourceLocation legacy = legacyEntity(id);
        if (legacy == null) {
            throw Errors.UNKNOWN_ENTITY.create(id);
        }
        NBTTagCompound named = nbt == null ? new NBTTagCompound() : nbt.copy();
        named.setString("id", id.toString());
        NBTTagCompound tag = EntityNbt.toLegacy(named);
        tag.setString("id", legacy.toString());
        EntityNbt.fitAttributes(tag);
        if (nbt != null && HangingRules.handles(id.toString()) && !HangingRules.toLegacy(id.toString(), nbt, tag)) {
            throw Errors.simple("Unable to summon entity").create();
        }
        Entity e = AnvilChunkLoader.readWorldEntityPos(tag, w, pos.x, pos.y, pos.z, true);
        if (e == null) {
            throw Errors.simple("Unable to summon entity").create();
        }
        e.setLocationAndAngles(pos.x, pos.y, pos.z, e.rotationYaw, e.rotationPitch);
        if ((nbt == null || nbt.isEmpty()) && e instanceof EntityLiving) {
            ((EntityLiving) e).onInitialSpawn(w.getDifficultyForLocation(new BlockPos(e)), null);
        }
        return e;
    }

    private static int kill(Source s, Collection<Entity> list) {
        for (Entity e : list) {
            e.onKillCommand();
        }
        s.success(msg("Killed %s", targets(list, "entities")), true);
        return list.size();
    }

    // ---- teleport

    private static int tpToEntity(CommandContext<Source> ctx, Collection<Entity> list, Entity dest) throws CommandSyntaxException {
        for (Entity e : list) {
            teleport(e, (WorldServer) dest.world, dest.posX, dest.posY, dest.posZ, dest.rotationYaw, dest.rotationPitch,
                    EnumSet.noneOf(SPacketPlayerPosLook.EnumFlags.class));
        }
        ctx.getSource().success(msg("Teleported %s to %s", targets(list, "entities"), dest.getName()), true);
        return list.size();
    }

    private static boolean has(CommandContext<Source> ctx, String name) {
        try {
            ctx.getArgument(name, Object.class);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static int tpTo(CommandContext<Source> ctx, Collection<Entity> list) throws CommandSyntaxException {
        Source s = ctx.getSource();
        Coords.Pos loc = ctx.getArgument("location", Coords.Pos.class);
        Vec3d to = loc.position(s);
        Coords.Pos rot = has(ctx, "rotation") ? ctx.getArgument("rotation", Coords.Pos.class) : null;
        for (Entity e : list) {
            float yaw = e.rotationYaw;
            float pitch = e.rotationPitch;
            if (rot != null) {
                Rot off = rot.rotation(s.withRot(Rot.ZERO));
                Coords.World w = (Coords.World) rot;
                yaw = w.yRelative() ? e.rotationYaw + off.y : off.y;
                pitch = w.xRelative() ? e.rotationPitch + off.x : off.x;
            }
            if (has(ctx, "facingLocation") || has(ctx, "facingEntity")) {
                Vec3d target;
                if (has(ctx, "facingEntity")) {
                    Entity fe = EntityArg.getEntity(ctx, "facingEntity");
                    Source.Anchor a = has(ctx, "facingAnchor") ? ctx.getArgument("facingAnchor", Source.Anchor.class) : Source.Anchor.FEET;
                    target = a.apply(fe);
                } else {
                    target = Coords.vec3(ctx, "facingLocation");
                }
                Source at = Source.entity(e, s.level).withPos(to);
                Source faced = at.facing(target);
                yaw = faced.rot.y;
                pitch = faced.rot.x;
            }
            EnumSet<SPacketPlayerPosLook.EnumFlags> by = EnumSet.noneOf(SPacketPlayerPosLook.EnumFlags.class);
            Coords.World at = loc instanceof Coords.World ? (Coords.World) loc : null;
            if (at == null || at.xRelative()) {
                by.add(SPacketPlayerPosLook.EnumFlags.X);
            }
            if (at == null || at.yRelative()) {
                by.add(SPacketPlayerPosLook.EnumFlags.Y);
            }
            if (at == null || at.zRelative()) {
                by.add(SPacketPlayerPosLook.EnumFlags.Z);
            }
            if (!has(ctx, "facingLocation") && !has(ctx, "facingEntity")) {
                if (rot == null || ((Coords.World) rot).yRelative()) {
                    by.add(SPacketPlayerPosLook.EnumFlags.Y_ROT);
                }
                if (rot == null || ((Coords.World) rot).xRelative()) {
                    by.add(SPacketPlayerPosLook.EnumFlags.X_ROT);
                }
            }
            teleport(e, s.world, to.x, to.y, to.z, yaw, pitch, by);
        }
        if (list.size() == 1) {
            s.success(msg("Teleported %s to %s, %s, %s", list.iterator().next().getName(), fmt(to.x), fmt(to.y), fmt(to.z)), true);
        } else {
            s.success(msg("Teleported %s entities to %s, %s, %s", list.size(), fmt(to.x), fmt(to.y), fmt(to.z)), true);
        }
        return list.size();
    }

    static String fmt(double d) {
        return String.format(Locale.ROOT, "%f", d).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /**
     * Moves an entity, across dimensions if needed, as today's {@code /tp}. {@code rel}: what the command gave as an
     * offset ({@code ~}, {@code ^}); a player in the same world is sent that as one, and keeps walking through it.
     */
    public static void teleport(Entity e, WorldServer to, double x, double y, double z, float yaw, float pitch, EnumSet<SPacketPlayerPosLook.EnumFlags> rel) {
        float wrappedYaw = MathHelper.wrapDegrees(yaw);
        float clampedPitch = MathHelper.clamp(MathHelper.wrapDegrees(pitch), -90, 90);
        if (e.world != to) {
            int dim = to.provider.getDimension();
            ITeleporter place = (world, entity, entityYaw) -> entity.setLocationAndAngles(x, y, z, wrappedYaw, clampedPitch);
            if (e instanceof EntityPlayerMP) {
                ((EntityPlayerMP) e).changeDimension(dim, place);
                ((EntityPlayerMP) e).connection.setPlayerLocation(x, y, z, wrappedYaw, clampedPitch);
            } else {
                e.changeDimension(dim, place);
            }
            return;
        }
        if (e instanceof EntityPlayerMP) {
            EntityPlayerMP p = (EntityPlayerMP) e;
            p.dismountRidingEntity();
            if (p.isPlayerSleeping()) {
                p.wakeUpPlayer(true, true, false);
            }
            p.connection.setPlayerLocation(
                    rel.contains(SPacketPlayerPosLook.EnumFlags.X) ? x - p.posX : x,
                    rel.contains(SPacketPlayerPosLook.EnumFlags.Y) ? y - p.posY : y,
                    rel.contains(SPacketPlayerPosLook.EnumFlags.Z) ? z - p.posZ : z,
                    rel.contains(SPacketPlayerPosLook.EnumFlags.Y_ROT) ? MathHelper.wrapDegrees(yaw - p.rotationYaw) : wrappedYaw,
                    rel.contains(SPacketPlayerPosLook.EnumFlags.X_ROT) ? clampedPitch - p.rotationPitch : clampedPitch, rel);
        } else {
            e.dismountRidingEntity();
            e.setLocationAndAngles(x, y, z, wrappedYaw, clampedPitch);
            e.setRotationYawHead(wrappedYaw);
        }
        if (!(e instanceof EntityLivingBase) || !((EntityLivingBase) e).isElytraFlying()) {
            e.motionY = 0;
            e.onGround = true;
        }
    }

    // ---- effects

    static Potion potion(ResourceLocation id) throws CommandSyntaxException {
        Potion p = Potion.REGISTRY.getObject(id);
        if (p == null) {
            throw Errors.UNKNOWN_EFFECT.create(id);
        }
        return p;
    }

    private static int clearEffects(Source s, Collection<Entity> list, @Nullable Potion p) throws CommandSyntaxException {
        int n = 0;
        for (Entity e : list) {
            if (!(e instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase l = (EntityLivingBase) e;
            if (p == null) {
                if (!l.getActivePotionEffects().isEmpty()) {
                    l.clearActivePotions();
                    n++;
                }
            } else if (l.isPotionActive(p)) {
                l.removePotionEffect(p);
                n++;
            }
        }
        if (n == 0) {
            throw Errors.simple(p == null ? "Failed to remove effects: target has no effects"
                    : "Failed to remove effect: target doesn't have the requested effect").create();
        }
        s.success(msg(p == null ? "Removed every effect from %s" : "Removed effect from %s", targets(list, "targets")), true);
        return n;
    }

    private static int giveEffect(CommandContext<Source> ctx, @Nullable Integer seconds, int amp, boolean hide) throws CommandSyntaxException {
        Potion p = potion(Ids.id(ctx, "effect"));
        Collection<Entity> list = EntityArg.getEntities(ctx, "targets");
        int ticks;
        if (seconds == null) {
            ticks = p.isInstant() ? 1 : 600;
        } else if (seconds < 0) {
            ticks = InfiniteEffects.INFINITE;
        } else {
            ticks = p.isInstant() ? seconds : seconds * 20;
        }
        int n = 0;
        for (Entity e : list) {
            if (e instanceof EntityLivingBase) {
                EntityLivingBase l = (EntityLivingBase) e;
                PotionEffect fx = new PotionEffect(p, ticks, amp, false, !hide);
                if (l.isPotionApplicable(fx)) {
                    if (p.isInstant()) {
                        p.affectEntity(null, null, l, amp, 1.0);
                    } else {
                        l.addPotionEffect(fx);
                    }
                    n++;
                }
            }
        }
        if (n == 0) {
            throw Errors.simple("Unable to apply this effect (target is either immune to effects, or has something stronger)").create();
        }
        ctx.getSource().success(msg("Applied effect %s to %s", p.getRegistryName(), targets(list, "targets")), true);
        return n;
    }

    // ---- items

    private static int give(CommandContext<Source> ctx, int count) throws CommandSyntaxException {
        Things.ItemInput item = Things.item(ctx, "item");
        ItemStack proto = item.create(1);
        int max = proto.getMaxStackSize();
        if (count > max * 100) {
            throw Errors.dynamic("Can't give more than %s").create(max * 100);
        }
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        for (EntityPlayerMP p : players) {
            int left = count;
            while (left > 0) {
                int n = Math.min(max, left);
                left -= n;
                ItemStack stack = item.create(n);
                boolean added = p.inventory.addItemStackToInventory(stack);
                if (added && stack.isEmpty()) {
                    stack.setCount(1);
                    EntityItem fake = p.dropItem(stack, false);
                    if (fake != null) {
                        fake.makeFakeItem();
                    }
                    p.world.playSound(null, p.posX, p.posY, p.posZ, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.2F,
                            ((p.getRNG().nextFloat() - p.getRNG().nextFloat()) * 0.7F + 1.0F) * 2.0F);
                    p.inventoryContainer.detectAndSendChanges();
                } else {
                    EntityItem drop = p.dropItem(stack, false);
                    if (drop != null) {
                        drop.setNoPickupDelay();
                        drop.setOwner(p.getName());
                    }
                }
            }
        }
        ctx.getSource().success(msg("Gave %s [%s] to %s", count, proto.getDisplayName(), targets(players, "players")), true);
        return players.size();
    }

    private static int clear(Source s, Collection<EntityPlayerMP> players, Predicate<ItemStack> test, int max) throws CommandSyntaxException {
        int total = 0;
        for (EntityPlayerMP p : players) {
            total += clearInventory(p, test, max);
            p.inventoryContainer.detectAndSendChanges();
        }
        if (total == 0) {
            throw Errors.simple("No items were found on "
                    + (players.size() == 1 ? "player " + players.iterator().next().getName() : players.size() + " players")).create();
        }
        if (max == 0) {
            s.success(msg("Found %s matching item(s) on %s", total, targets(players, "players")), true);
        } else {
            s.success(msg("Removed %s item(s) from %s", total, targets(players, "players")), true);
        }
        return total;
    }

    /** Removes up to {@code max} matching items (-1 all, 0 only counts). @return how many matched */
    public static int clearInventory(EntityPlayerMP p, Predicate<ItemStack> test, int max) {
        int found = 0;
        IInventory inv = p.inventory;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack st = inv.getStackInSlot(i);
            if (st.isEmpty() || !test.test(st)) {
                continue;
            }
            if (max == 0) {
                found += st.getCount();
                continue;
            }
            int take = max < 0 ? st.getCount() : Math.min(st.getCount(), max - found);
            if (take <= 0) {
                break;
            }
            found += take;
            st.shrink(take);
            if (st.isEmpty()) {
                inv.setInventorySlotContents(i, ItemStack.EMPTY);
            }
        }
        ItemStack held = p.inventory.getItemStack();
        if (!held.isEmpty() && test.test(held) && max != 0) {
            int take = max < 0 ? held.getCount() : Math.min(held.getCount(), max - found);
            if (take > 0) {
                found += take;
                held.shrink(take);
                p.updateHeldItem();
            }
        }
        return found;
    }

    private static int enchant(CommandContext<Source> ctx, int levelWanted) throws CommandSyntaxException {
        ResourceLocation id = Ids.id(ctx, "enchantment");
        Enchantment en = Enchantment.REGISTRY.getObject("minecraft:sweeping_edge".equals(id.toString()) ? new ResourceLocation("minecraft", "sweeping") : id);
        if (en == null) {
            throw Errors.UNKNOWN_ENCHANTMENT.create(id);
        }
        if (levelWanted > en.getMaxLevel()) {
            throw Errors.dynamic2("%s is higher than the maximum level of %s supported by that enchantment").create(levelWanted, en.getMaxLevel());
        }
        Collection<Entity> list = EntityArg.getEntities(ctx, "targets");
        int n = 0;
        for (Entity e : list) {
            if (!(e instanceof EntityLivingBase)) {
                continue;
            }
            ItemStack held = ((EntityLivingBase) e).getHeldItemMainhand();
            if (held.isEmpty() || !en.canApply(held)
                    || !EnchantmentHelper.getEnchantments(held).keySet().stream().allMatch(o -> o == en || o.isCompatibleWith(en))) {
                continue;
            }
            held.addEnchantment(en, levelWanted);
            n++;
        }
        if (n == 0) {
            throw Errors.simple("Nothing changed. Targets either have no item in their hands or the enchantment could not be applied").create();
        }
        ctx.getSource().success(msg("Applied enchantment %s to %s", en.getTranslatedName(levelWanted), targets(list, "entities")), true);
        return n;
    }

    private static ArgumentBuilder<Source, ?> xpAmount(boolean add) {
        return argument("amount", IntegerArgumentType.integer(add ? Integer.MIN_VALUE : 0))
                .executes(ctx -> xp(ctx, add, false))
                .then(literal("points").executes(ctx -> xp(ctx, add, false)))
                .then(literal("levels").executes(ctx -> xp(ctx, add, true)));
    }

    private static int xp(CommandContext<Source> ctx, boolean add, boolean levels) throws CommandSyntaxException {
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        for (EntityPlayerMP p : players) {
            if (levels) {
                p.addExperienceLevel(add ? amount : amount - p.experienceLevel);
            } else if (add) {
                if (amount >= 0) {
                    p.addExperience(amount);
                } else {
                    p.addExperience(amount);
                    if (p.experience < 0) {
                        p.experience = 0;
                    }
                }
            } else {
                if (amount > p.xpBarCap()) {
                    throw Errors.simple("Can't set experience points above the maximum points for the player's current level").create();
                }
                p.experience = amount / (float) p.xpBarCap();
                p.addExperience(0);
            }
            p.connection.sendPacket(new SPacketSetExperience(p.experience, p.experienceTotal, p.experienceLevel));
        }
        ctx.getSource().success(msg("%s %s experience %s %s", add ? "Gave" : "Set", amount, levels ? "levels" : "points", targets(players, "players")), true);
        return players.size();
    }

    private static int gamemode(CommandContext<Source> ctx, Collection<EntityPlayerMP> players) {
        GameType g = ctx.getArgument("gamemode", GameType.class);
        int n = 0;
        for (EntityPlayerMP p : players) {
            if (p.interactionManager.getGameType() != g) {
                p.setGameType(g);
                n++;
            }
        }
        ctx.getSource().success(msg("Set %s game mode to %s", targets(players, "players"), g.getName()), true);
        return n;
    }

    private static int spawnpoint(Source s, Collection<EntityPlayerMP> players, BlockPos pos) {
        for (EntityPlayerMP p : players) {
            p.setSpawnPoint(pos, true);
            p.setSpawnChunk(pos, true, s.world.provider.getDimension());
        }
        s.success(msg("Set spawn point to %s, %s, %s for %s", pos.getX(), pos.getY(), pos.getZ(), targets(players, "players")), true);
        return players.size();
    }

    private static int damage(CommandContext<Source> ctx, String type, @Nullable Entity by) throws CommandSyntaxException {
        Entity t = EntityArg.getEntity(ctx, "target");
        float amount = FloatArgumentType.getFloat(ctx, "amount");
        DamageSource src = damageSource(type, by);
        if (!t.attackEntityFrom(src, amount)) {
            throw Errors.simple("Target either is invulnerable to that type of damage or the damage was not applied").create();
        }
        ctx.getSource().success(msg("Applied %s damage to %s", amount, t.getName()), true);
        return 1;
    }

    /** Today's damage type ids onto 1.12.2's sources (Phase 6a's registry takes over when it lands). */
    public static DamageSource damageSource(String type, @Nullable Entity by) {
        String t = type.startsWith("minecraft:") ? type.substring(10) : type;
        switch (t) {
            case "in_fire": return DamageSource.IN_FIRE;
            case "on_fire": return DamageSource.ON_FIRE;
            case "lightning_bolt": return DamageSource.LIGHTNING_BOLT;
            case "lava": return DamageSource.LAVA;
            case "hot_floor": return DamageSource.HOT_FLOOR;
            case "in_wall": return DamageSource.IN_WALL;
            case "cramming": return DamageSource.CRAMMING;
            case "drown": return DamageSource.DROWN;
            case "starve": return DamageSource.STARVE;
            case "cactus": return DamageSource.CACTUS;
            case "fall": return DamageSource.FALL;
            case "fly_into_wall": return DamageSource.FLY_INTO_WALL;
            case "out_of_world": return DamageSource.OUT_OF_WORLD;
            case "magic": return by != null ? new EntityDamageSource("indirectMagic", by).setDamageBypassesArmor().setMagicDamage() : DamageSource.MAGIC;
            case "wither": return DamageSource.WITHER;
            case "dragon_breath": return DamageSource.DRAGON_BREATH;
            case "falling_anvil": return DamageSource.ANVIL;
            case "falling_block": return DamageSource.FALLING_BLOCK;
            case "player_attack":
                return by instanceof EntityPlayer ? DamageSource.causePlayerDamage((EntityPlayer) by) : DamageSource.GENERIC;
            case "mob_attack":
            case "mob_attack_no_aggro":
                return by instanceof EntityLivingBase ? DamageSource.causeMobDamage((EntityLivingBase) by) : DamageSource.GENERIC;
            case "explosion":
            case "player_explosion":
                return by instanceof EntityLivingBase ? new EntityDamageSource("explosion.player", by).setDifficultyScaled().setExplosion()
                        : new DamageSource("explosion").setDifficultyScaled().setExplosion();
            case "thorns":
                return by != null ? DamageSource.causeThornsDamage(by) : DamageSource.GENERIC;
            default:
                return by != null ? new EntityDamageSource("generic", by) : DamageSource.GENERIC;
        }
    }
}
