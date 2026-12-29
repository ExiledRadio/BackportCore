package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.boat.Boats;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriterionProgress;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Today's entity selector: {@code @p @a @r @s @e @n} with every option ({@code type tag scores nbt predicate distance
 * x y z dx dy dz limit sort advancements gamemode level name team x_rotation y_rotation}), a player name, or a UUID.
 *
 * @since 1.9.0
 */
public final class Selector {

    public enum Sort {
        NEAREST, FURTHEST, RANDOM, ARBITRARY
    }

    private static final Random RANDOM = new Random();

    int limit = Integer.MAX_VALUE;
    boolean includesEntities;
    boolean worldLimited;
    boolean self;
    boolean playersOnly;
    Sort sort = Sort.ARBITRARY;
    @Nullable
    Range distance;
    @Nullable
    Double x;
    @Nullable
    Double y;
    @Nullable
    Double z;
    @Nullable
    Double dx;
    @Nullable
    Double dy;
    @Nullable
    Double dz;
    @Nullable
    String playerName;
    @Nullable
    UUID uuid;
    final List<Predicate<Entity>> tests = new ArrayList<Predicate<Entity>>();
    /** Tests that need the source (scores of the scoreboard, advancements, predicates use the world). */
    final List<SourceTest> sourceTests = new ArrayList<SourceTest>();
    boolean typeGiven;
    boolean limitGiven;
    boolean sortGiven;
    String text = "";

    interface SourceTest {
        boolean test(Entity e, Source s);
    }

    /** True when it can match more than one. */
    public boolean many() {
        return limit > 1;
    }

    public boolean onlyPlayers() {
        return !includesEntities;
    }

    @Override
    public String toString() {
        return text;
    }

    // ---- matching

    public List<Entity> find(Source s) throws CommandSyntaxException {
        List<Entity> found = findRaw(s);
        return found;
    }

    private List<Entity> findRaw(Source s) {
        if (playerName != null) {
            EntityPlayerMP p = s.server.getPlayerList().getPlayerByUsername(playerName);
            return p == null ? Collections.<Entity>emptyList() : Collections.<Entity>singletonList(p);
        }
        if (uuid != null) {
            for (WorldServer w : s.server.worlds) {
                Entity e = w.getEntityFromUuid(uuid);
                if (e != null) {
                    return Collections.singletonList(e);
                }
            }
            return Collections.emptyList();
        }
        Vec3d origin = new Vec3d(x != null ? x : s.pos.x, y != null ? y : s.pos.y, z != null ? z : s.pos.z);
        AxisAlignedBB box = box(origin);
        if (self) {
            Entity e = s.entity;
            return e != null && matches(e, s, origin, box) ? Collections.singletonList(e) : Collections.<Entity>emptyList();
        }
        List<Entity> out = new ArrayList<Entity>();
        if (!includesEntities) {
            for (EntityPlayerMP p : s.server.getPlayerList().getPlayers()) {
                if ((!worldLimited() || p.world == s.world) && matches(p, s, origin, box)) {
                    out.add(p);
                }
            }
        } else if (worldLimited()) {
            collect(s.world, s, origin, box, out);
        } else {
            for (WorldServer w : s.server.worlds) {
                collect(w, s, origin, box, out);
            }
        }
        return sortAndLimit(out, origin);
    }

    private boolean worldLimited() {
        return worldLimited || distance != null || dx != null || dy != null || dz != null;
    }

    private void collect(WorldServer w, Source s, Vec3d origin, @Nullable AxisAlignedBB box, List<Entity> out) {
        List<Entity> pool = box != null ? w.getEntitiesWithinAABB(Entity.class, box.grow(0.01)) : new ArrayList<Entity>(w.loadedEntityList);
        for (Entity e : pool) {
            if (matches(e, s, origin, box)) {
                out.add(e);
            }
        }
    }

    @Nullable
    private AxisAlignedBB box(Vec3d origin) {
        if (dx == null && dy == null && dz == null) {
            return null;
        }
        double ex = dx == null ? 0 : dx;
        double ey = dy == null ? 0 : dy;
        double ez = dz == null ? 0 : dz;
        return new AxisAlignedBB(origin.x + Math.min(0, ex), origin.y + Math.min(0, ey), origin.z + Math.min(0, ez),
                origin.x + Math.max(0, ex) + 1, origin.y + Math.max(0, ey) + 1, origin.z + Math.max(0, ez) + 1);
    }

    private boolean matches(Entity e, Source s, Vec3d origin, @Nullable AxisAlignedBB box) {
        if (box != null && !e.getEntityBoundingBox().intersects(box)) {
            return false;
        }
        if (distance != null) {
            double d = Math.sqrt(e.getDistanceSq(origin.x, origin.y, origin.z));
            if (!distance.test(d)) {
                return false;
            }
        }
        for (Predicate<Entity> t : tests) {
            if (!t.test(e)) {
                return false;
            }
        }
        for (SourceTest t : sourceTests) {
            if (!t.test(e, s)) {
                return false;
            }
        }
        return true;
    }

    private List<Entity> sortAndLimit(List<Entity> list, Vec3d origin) {
        switch (sort) {
            case NEAREST:
                list.sort(Comparator.comparingDouble(e -> e.getDistanceSq(origin.x, origin.y, origin.z)));
                break;
            case FURTHEST:
                list.sort(Comparator.comparingDouble((Entity e) -> e.getDistanceSq(origin.x, origin.y, origin.z)).reversed());
                break;
            case RANDOM:
                Collections.shuffle(list, RANDOM);
                break;
            default:
                break;
        }
        return list.size() > limit ? new ArrayList<Entity>(list.subList(0, limit)) : list;
    }

    // ---- parsing

    public static Selector read(StringReader r) throws CommandSyntaxException {
        Selector s = new Selector();
        int start = r.getCursor();
        if (r.canRead() && r.peek() == '@') {
            r.skip();
            s.readType(r);
            if (r.canRead() && r.peek() == '[') {
                r.skip();
                s.readOptions(r);
            }
        } else {
            s.readNameOrUuid(r);
        }
        s.finish();
        s.text = r.getString().substring(start, r.getCursor());
        return s;
    }

    private void readNameOrUuid(StringReader r) throws CommandSyntaxException {
        int start = r.getCursor();
        String word = r.readString();
        try {
            uuid = UUID.fromString(word);
            includesEntities = true;
        } catch (IllegalArgumentException e) {
            if (word.isEmpty() || word.length() > 16) {
                r.setCursor(start);
                throw Errors.simple("Invalid name or UUID").createWithContext(r);
            }
            playerName = word;
            includesEntities = false;
        }
        limit = 1;
    }

    private void readType(StringReader r) throws CommandSyntaxException {
        if (!r.canRead()) {
            throw Errors.simple("Missing selector type").createWithContext(r);
        }
        char c = r.read();
        switch (c) {
            case 'p':
                limit = 1;
                sort = Sort.NEAREST;
                playersOnly = true;
                tests.add(Entity::isEntityAlive);
                break;
            case 'a':
                playersOnly = true;
                break;
            case 'r':
                limit = 1;
                sort = Sort.RANDOM;
                playersOnly = true;
                tests.add(Entity::isEntityAlive);
                break;
            case 's':
                limit = 1;
                includesEntities = true;
                self = true;
                break;
            case 'e':
                includesEntities = true;
                tests.add(Entity::isEntityAlive);
                break;
            case 'n':
                limit = 1;
                sort = Sort.NEAREST;
                includesEntities = true;
                tests.add(Entity::isEntityAlive);
                break;
            default:
                r.setCursor(r.getCursor() - 1);
                throw Errors.dynamic("Unknown selector type '%s'").createWithContext(r, "@" + c);
        }
    }

    private void finish() {
        if (playersOnly && !typeGiven) {
            includesEntities = false;
            tests.add(e -> e instanceof EntityPlayer);
        }
    }

    private void readOptions(StringReader r) throws CommandSyntaxException {
        r.skipWhitespace();
        while (r.canRead() && r.peek() != ']') {
            r.skipWhitespace();
            int start = r.getCursor();
            String key = r.readString();
            r.skipWhitespace();
            if (!r.canRead() || r.peek() != '=') {
                r.setCursor(start);
                throw Errors.dynamic("Expected value for option '%s'").createWithContext(r, key);
            }
            r.skip();
            r.skipWhitespace();
            option(key, r, start);
            r.skipWhitespace();
            if (r.canRead() && r.peek() == ',') {
                r.skip();
                continue;
            }
            if (!r.canRead() || r.peek() != ']') {
                throw Errors.simple("Expected end of options").createWithContext(r);
            }
        }
        if (!r.canRead()) {
            throw Errors.simple("Expected end of options").createWithContext(r);
        }
        r.skip();
    }

    private boolean negated(StringReader r) {
        r.skipWhitespace();
        if (r.canRead() && r.peek() == '!') {
            r.skip();
            r.skipWhitespace();
            return true;
        }
        return false;
    }

    private void option(String key, StringReader r, int start) throws CommandSyntaxException {
        switch (key) {
            case "name": {
                boolean not = negated(r);
                String name = r.readString();
                tests.add(e -> (e.getName().equals(name)
                        || name.equals(TextFormatting.getTextWithoutFormattingCodes(e.getName()))) != not);
                break;
            }
            case "distance":
                distanceOption(r, start);
                break;
            case "level": {
                Range range = Range.read(r, true);
                includesEntities = false;
                tests.add(e -> e instanceof EntityPlayer && range.test(((EntityPlayer) e).experienceLevel));
                break;
            }
            case "x":
                x = r.readDouble();
                worldLimited = true;
                break;
            case "y":
                y = r.readDouble();
                worldLimited = true;
                break;
            case "z":
                z = r.readDouble();
                worldLimited = true;
                break;
            case "dx":
                dx = r.readDouble();
                break;
            case "dy":
                dy = r.readDouble();
                break;
            case "dz":
                dz = r.readDouble();
                break;
            case "x_rotation": {
                Range range = Range.read(r, false, true);
                tests.add(e -> rotationIn(range, e.rotationPitch));
                break;
            }
            case "y_rotation": {
                Range range = Range.read(r, false, true);
                tests.add(e -> rotationIn(range, e.rotationYaw));
                break;
            }
            case "limit":
                limitOption(r);
                break;
            case "sort":
                sortOption(r);
                break;
            case "gamemode":
                gamemodeOption(r);
                break;
            case "team":
                teamOption(r);
                break;
            case "type":
                typeOption(r);
                break;
            case "tag": {
                boolean not = negated(r);
                String tag = r.readUnquotedString();
                tests.add(e -> (tag.isEmpty() ? e.getTags().isEmpty() : e.getTags().contains(tag)) != not);
                break;
            }
            case "nbt": {
                boolean not = negated(r);
                NBTTagCompound pattern = Snbt.readCompound(r);
                tests.add(e -> NbtPath.matches(pattern, EntityNbt.read(e)) != not);
                break;
            }
            case "scores":
                scoresOption(r);
                break;
            case "advancements":
                advancementsOption(r);
                break;
            case "predicate": {
                boolean not = negated(r);
                ResourceLocation id = Ids.read(r);
                sourceTests.add((e, src) -> predicate(reference(id), e, (WorldServer) e.world, e.getPositionVector()) != not);
                break;
            }
            default:
                r.setCursor(start);
                throw Errors.dynamic("Unknown option '%s'").createWithContext(r, key);
        }
    }

    /** {@code type}: a type or a tag of types. */
    private void typeOption(StringReader r) throws CommandSyntaxException {
        boolean not = negated(r);
        int at = r.getCursor();
        Ids.Tagged type = Ids.readTagged(r);
        if (type.tag) {
            String tag = type.id.toString();
            tests.add(e -> Tags.entityType(tag).contains(e) != not);
        } else if ("minecraft:player".equals(type.id.toString())) {
            if (!not) {
                includesEntities = false;
                typeGiven = true;
            }
            tests.add(e -> e instanceof EntityPlayer != not);
        } else {
            EntityEntry entry = EntityTypeTag.legacy(type.id.toString());
            if (entry == null) {
                // Today's game fails on a type it does not know; 1.12.2 lacking it means nothing matches.
                if (!knownModern(type.id.toString())) {
                    r.setCursor(at);
                    throw Errors.dynamic("Unknown entity type '%s'").createWithContext(r, type.id);
                }
                tests.add(e -> not);
            } else {
                Class<? extends Entity> cls = entry.getEntityClass();
                String boat = type.id.toString();
                tests.add(e -> (e.getClass() == cls && Boats.matches(boat, e)) != not);
            }
            if (!not) {
                typeGiven = true;
                includesEntities = true;
            }
        }
        if (!not) {
            typeGiven = true;
        }
    }

    /** {@code scores}: a range for each objective. */
    private void scoresOption(StringReader r) throws CommandSyntaxException {
        Map<String, Range> scores = new LinkedHashMap<String, Range>();
        r.expect('{');
        r.skipWhitespace();
        while (r.canRead() && r.peek() != '}') {
            r.skipWhitespace();
            String obj = r.readUnquotedString();
            r.skipWhitespace();
            r.expect('=');
            r.skipWhitespace();
            scores.put(obj, Range.read(r, true));
            r.skipWhitespace();
            if (r.canRead() && r.peek() == ',') {
                r.skip();
            }
        }
        r.expect('}');
        sourceTests.add((e, src) -> {
            Scoreboard board = src.server.getWorld(0).getScoreboard();
            String holder = holderName(e);
            for (Map.Entry<String, Range> s : scores.entrySet()) {
                ScoreObjective o = Objectives.find(board, src.server, s.getKey());
                if (o == null || !board.entityHasObjective(holder, o)) {
                    return false;
                }
                Score score = board.getOrCreateScore(holder, o);
                if (!s.getValue().test(score.getScorePoints())) {
                    return false;
                }
            }
            return true;
        });
    }

    /** {@code advancements}: done or not, or a map of criteria. */
    private void advancementsOption(StringReader r) throws CommandSyntaxException {
        Map<ResourceLocation, Object> want = new LinkedHashMap<ResourceLocation, Object>();
        r.expect('{');
        r.skipWhitespace();
        while (r.canRead() && r.peek() != '}') {
            r.skipWhitespace();
            ResourceLocation id = Ids.read(r);
            r.skipWhitespace();
            r.expect('=');
            r.skipWhitespace();
            if (r.canRead() && r.peek() == '{') {
                Map<String, Boolean> criteria = new LinkedHashMap<String, Boolean>();
                r.skip();
                r.skipWhitespace();
                while (r.canRead() && r.peek() != '}') {
                    r.skipWhitespace();
                    String c = r.readUnquotedString();
                    r.skipWhitespace();
                    r.expect('=');
                    r.skipWhitespace();
                    criteria.put(c, r.readBoolean());
                    r.skipWhitespace();
                    if (r.canRead() && r.peek() == ',') {
                        r.skip();
                    }
                }
                r.expect('}');
                want.put(id, criteria);
            } else {
                want.put(id, r.readBoolean());
            }
            r.skipWhitespace();
            if (r.canRead() && r.peek() == ',') {
                r.skip();
            }
        }
        r.expect('}');
        includesEntities = false;
        sourceTests.add((e, src) -> advancements(e, src.server, want));
    }

    /** {@code gamemode}. */
    private void gamemodeOption(StringReader r) throws CommandSyntaxException {
        boolean not = negated(r);
        int at = r.getCursor();
        String s = r.readUnquotedString();
        GameType g = gameMode(s);
        if (g == null) {
            r.setCursor(at);
            throw Errors.dynamic("Invalid or unknown game mode '%s'").createWithContext(r, s);
        }
        includesEntities = false;
        tests.add(e -> e instanceof EntityPlayerMP && (((EntityPlayerMP) e).interactionManager.getGameType() == g) != not);
    }

    /** {@code sort}. */
    private void sortOption(StringReader r) throws CommandSyntaxException {
        int at = r.getCursor();
        String s = r.readUnquotedString();
        try {
            sort = Sort.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            r.setCursor(at);
            throw Errors.dynamic("Invalid or unknown sort type '%s'").createWithContext(r, s);
        }
        sortGiven = true;
    }

    /** {@code limit}. */
    private void limitOption(StringReader r) throws CommandSyntaxException {
        int at = r.getCursor();
        int n = r.readInt();
        if (n < 1) {
            r.setCursor(at);
            throw Errors.simple("Limit must be at least 1").createWithContext(r);
        }
        limit = n;
        limitGiven = true;
    }

    /** {@code team}: a name, or nothing for no team. */
    private void teamOption(StringReader r) throws CommandSyntaxException {
        boolean not = negated(r);
        String team = r.readUnquotedString();
        tests.add(e -> {
            Team t = e.getTeam();
            boolean in = team.isEmpty() ? t == null : Teams.is(t, team);
            return in != not;
        });
    }

    /** {@code distance}. */
    private void distanceOption(StringReader r, int start) throws CommandSyntaxException {
        Range range = Range.read(r, false);
        if (range.min != null && range.min < 0 || range.max != null && range.max < 0) {
            r.setCursor(start);
            throw Errors.simple("Distance cannot be negative").createWithContext(r);
        }
        distance = range;
    }

    private static boolean knownModern(String id) {
        return id.startsWith("minecraft:") || EntityTypeTag.legacy(id) != null;
    }

    private static boolean rotationIn(Range range, float deg) {
        float d = MathHelper.wrapDegrees(deg);
        double min = range.min == null ? Double.NEGATIVE_INFINITY : MathHelper.wrapDegrees(range.min.floatValue());
        double max = range.max == null ? Double.POSITIVE_INFINITY : MathHelper.wrapDegrees(range.max.floatValue());
        if (min > max) {
            return d >= min || d <= max;
        }
        return d >= min && d <= max;
    }

    @Nullable
    public static GameType gameMode(String s) {
        switch (s) {
            case "survival": return GameType.SURVIVAL;
            case "creative": return GameType.CREATIVE;
            case "adventure": return GameType.ADVENTURE;
            case "spectator": return GameType.SPECTATOR;
            default: return null;
        }
    }

    /** The scoreboard name of an entity: a player's name, else its UUID, as today's game and 1.12.2 both use. */
    public static String holderName(Entity e) {
        return e instanceof EntityPlayer ? e.getName() : e.getCachedUniqueIdString();
    }

    @SuppressWarnings("unchecked")
    private static boolean advancements(Entity e, MinecraftServer server, Map<ResourceLocation, Object> want) {
        if (!(e instanceof EntityPlayerMP)) {
            return false;
        }
        EntityPlayerMP p = (EntityPlayerMP) e;
        for (Map.Entry<ResourceLocation, Object> w : want.entrySet()) {
            Advancement a = server.getAdvancementManager().getAdvancement(w.getKey());
            if (a == null) {
                return false;
            }
            AdvancementProgress progress = p.getAdvancements().getProgress(a);
            if (w.getValue() instanceof Boolean) {
                if (progress.isDone() != (Boolean) w.getValue()) {
                    return false;
                }
            } else {
                for (Map.Entry<String, Boolean> c : ((Map<String, Boolean>) w.getValue()).entrySet()) {
                    CriterionProgress cp = progress.getCriterionProgress(c.getKey());
                    if (cp == null || cp.isObtained() != c.getValue()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static JsonObject reference(ResourceLocation id) {
        JsonObject ref = new JsonObject();
        ref.addProperty("condition", "minecraft:reference");
        ref.addProperty("name", id.toString());
        return ref;
    }

    /** Tests a data pack predicate file as {@code execute if predicate} does. */
    public static boolean predicate(ResourceLocation id, @Nullable Entity e, Source s) {
        return predicate(reference(id), e, s);
    }

    /** Tests a predicate written out (1.20.5's inline {@code execute if predicate {...}}): one condition or a list. */
    public static boolean predicate(JsonElement ref, @Nullable Entity e, Source s) {
        return predicate(ref, e, s.world, s.pos);
    }

    /**
     * {@code execute if predicate} asks in the source's world and place, with or without an entity (the console, a
     * command block, {@code positioned}, {@code in}); {@code predicate=} where each entity is.
     */
    private static boolean predicate(JsonElement ref, @Nullable Entity e, WorldServer world, Vec3d at) {
        return ModernLoot.test(ref,
                new ModernLoot.Context(new Random(), null, null).about(e, world, at));
    }

    /** @return a living entity's effective health, for checks */
    static float health(Entity e) {
        return e instanceof EntityLivingBase ? ((EntityLivingBase) e).getHealth() : 0;
    }
}
