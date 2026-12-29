package com.exiledradio.backportcore.predicate;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.advancement.AdventuringTime;
import com.exiledradio.backportcore.boat.Boats;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.catalog.Entry;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.registry.DamageTypes;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.mcfunction.arg.Teams;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriterionProgress;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.material.Material;
import net.minecraft.command.CommandBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Today's entity and location predicates, tested on 1.12.2: one reading for loot ({@code entity_properties},
 * {@code location_check}) and advancements ({@code player}, {@code entity}, {@code location}). Every form from 1.13 to
 * 26.x: 1.20's lists of loot conditions in place of a predicate, 1.20.5's {@code biomes}/{@code structures} lists and
 * tags, 1.20.5's {@code type_specific}. Ids are read as the pack's release names them. A test this reading lacks
 * (or that 1.12.2 cannot make) is false, never true, and is logged once.
 *
 * @since 1.9.0
 */
public final class ModernPredicates {

    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());

    private ModernPredicates() {
    }

    // ---- entities

    /**
     * @param p      today's entity predicate (an object), or 1.20's list of loot conditions on {@code this}
     * @param entity the entity tested; null passes only an empty predicate
     * @param origin where distances are measured from (the player, the loot's origin), or null
     */
    public static boolean entity(@Nullable JsonElement p, @Nullable Entity entity, @Nullable Vec3d origin, @Nullable PackFormat format) {
        if (p == null || p.isJsonNull()) {
            return true;
        }
        if (p.isJsonArray()) {
            if (p.getAsJsonArray().size() == 0) {
                return true;
            }
            if (entity == null || !(entity.world instanceof WorldServer)) {
                return false;
            }
            ModernLoot.Context ctx = new ModernLoot.Context(entity.world.rand, null, format).about(entity, (WorldServer) entity.world, origin);
            return ModernLoot.test(p, ctx);
        }
        JsonObject o = p.getAsJsonObject();
        if (o.entrySet().isEmpty()) {
            return true;
        }
        if (entity == null) {
            return false;
        }
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            if (!entityTest(e.getKey(), e.getValue(), entity, origin, format)) {
                return false;
            }
        }
        return true;
    }

    private static boolean entityTest(String key, JsonElement v, Entity entity, @Nullable Vec3d origin, @Nullable PackFormat format) {
        // 26.x names each type-specific test by its own key, {"minecraft:type_specific/player":{...}} (VeinMiner's
        // sneaking predicate), for 1.20.5's {"type_specific":{"type":"player",...}}
        String bare = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
        if (bare.startsWith("type_specific/") && v.isJsonObject()) {
            JsonObject t = new JsonObject();
            for (Map.Entry<String, JsonElement> e : v.getAsJsonObject().entrySet()) {
                t.add(e.getKey(), e.getValue());
            }
            t.addProperty("type", bare.substring("type_specific/".length()));
            return entityTest("type_specific", t, entity, origin, format);
        }
        // 26.x also writes every other test's key with its namespace ({"minecraft:entity_type":...}, Mob Heads).
        switch (bare) {
            case "type":
            case "entity_type": // as Blaze and Cave's packs write it
                return type(v, entity);
            case "location":
                return location(v.getAsJsonObject(), entity.world, new BlockPos(entity), format);
            case "stepping_on":
                return location(v.getAsJsonObject(), entity.world, new BlockPos(entity.posX, entity.posY - 0.5E-5, entity.posZ).down(), format);
            case "movement_affected_by":
                return location(v.getAsJsonObject(), entity.world, new BlockPos(entity.posX, entity.posY - 0.500001, entity.posZ), format);
            case "movement":
                return EntityTests.movement(v.getAsJsonObject(), entity);
            case "periodic_tick":
                return v.getAsInt() > 0 && entity.ticksExisted % v.getAsInt() == 0;
            case "entity_tags":
                return EntityTests.tags(v.getAsJsonObject(), entity.getTags());
            case "slots":
                return EntityTests.slots(v.getAsJsonObject(), entity, format);
            case "components":
            case "predicates":
                return EntityTests.components(v.getAsJsonObject(), entity);
            case "distance":
                return origin != null && distance(v.getAsJsonObject(), origin, new Vec3d(entity.posX, entity.posY, entity.posZ));
            case "effects":
                return effects(v.getAsJsonObject(), entity);
            case "nbt":
                // 1.12.2's own NBT, else today's view of it (int-array UUIDs, components, any entity's "data")
                return nbt(v, CommandBase.entityToNBT(entity))
                        || nbt(v, EntityNbt.read(entity));
            case "flags":
                return flags(v.getAsJsonObject(), entity);
            case "equipment":
                return equipment(v.getAsJsonObject(), entity, format);
            case "vehicle":
                return entity(v, entity.getRidingEntity(), origin, format);
            case "passenger": {
                for (Entity passenger : entity.getPassengers()) {
                    if (entity(v, passenger, origin, format)) {
                        return true;
                    }
                }
                return false;
            }
            case "targeted_entity":
                return entity instanceof EntityLiving && entity(v, ((EntityLiving) entity).getAttackTarget(), origin, format);
            case "team": {
                Team team = entity.getTeam();
                // a long team name has a short stand-in in 1.12.2's scoreboard (mcfunction.arg.Teams)
                return Teams.is(team, v.getAsString());
            }
            case "player":
                return entity instanceof EntityPlayer && player(v.getAsJsonObject(), (EntityPlayer) entity, format);
            case "type_specific": {
                JsonObject t = v.getAsJsonObject();
                String type = ModernLoot.name(ModernLoot.string(t, "type", ""));
                if ("player".equals(type)) {
                    return entity instanceof EntityPlayer && player(t, (EntityPlayer) entity, format);
                }
                if ("lightning".equals(type) || "lightning_bolt".equals(type)) {
                    return lightning(t, entity, origin, format);
                }
                if ("slime".equals(type) || "cube_mob".equals(type)) {
                    return entity instanceof EntitySlime && (!t.has("size") || within(t.get("size"), ((EntitySlime) entity).getSlimeSize()));
                }
                if ("raider".equals(type)) {
                    return EntityTests.raider(t, entity);
                }
                if ("sheep".equals(type)) {
                    return entity instanceof EntitySheep && (!t.has("sheared")
                            || t.get("sheared").getAsBoolean() == ((EntitySheep) entity).getSheared());
                }
                return unread("entity type_specific " + type);
            }
            default:
                return unread("entity test " + key);
        }
    }

    private static boolean type(JsonElement v, Entity entity) {
        if (v.isJsonArray()) {
            for (JsonElement e : v.getAsJsonArray()) {
                if (type(e, entity)) {
                    return true;
                }
            }
            return false;
        }
        String id = v.getAsString();
        boolean not = id.startsWith("!");
        if (not) {
            id = id.substring(1);
        }
        boolean is;
        if (id.startsWith("#")) {
            is = Tags.entityType(id.substring(1)).contains(entity);
        } else if ("minecraft:player".equals(ResourceIds.full(id))) {
            is = entity instanceof EntityPlayer;
        } else {
            EntityEntry want = EntityTypeTag.legacy(id);
            is = want != null && want.getEntityClass() == entity.getClass()
                    && Boats.matches(ResourceIds.full(id), entity);
        }
        return is != not;
    }

    private static boolean flags(JsonObject flags, Entity entity) {
        for (Map.Entry<String, JsonElement> f : flags.entrySet()) {
            boolean want = f.getValue().getAsBoolean();
            boolean have;
            switch (f.getKey()) {
                case "is_on_fire": have = entity.isBurning(); break;
                case "is_sneaking": have = entity.isSneaking(); break;
                case "is_sprinting": have = entity.isSprinting(); break;
                case "is_swimming": have = entity.isInWater() && entity.isSprinting(); break;
                case "is_baby": have = entity instanceof EntityLivingBase && ((EntityLivingBase) entity).isChild(); break;
                case "is_in_water": have = entity.isInWater(); break;
                case "is_fall_flying": have = entity instanceof EntityLivingBase && ((EntityLivingBase) entity).isElytraFlying(); break;
                case "is_on_ground": have = entity.onGround; break;
                case "is_flying": have = entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isFlying
                        || entity instanceof EntityLivingBase && ((EntityLivingBase) entity).isElytraFlying(); break;
                default:
                    return unread("entity flag " + f.getKey());
            }
            if (have != want) {
                return false;
            }
        }
        return true;
    }

    private static boolean effects(JsonObject effects, Entity entity) {
        if (!(entity instanceof EntityLivingBase)) {
            return false;
        }
        for (Map.Entry<String, JsonElement> e : effects.entrySet()) {
            Potion potion = Potion.getPotionFromResourceLocation(ResourceIds.full(e.getKey()));
            PotionEffect have = potion == null ? null : ((EntityLivingBase) entity).getActivePotionEffect(potion);
            if (have == null) {
                return false;
            }
            JsonObject t = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject() : new JsonObject();
            if (t.has("amplifier") && !within(t.get("amplifier"), have.getAmplifier())
                    || t.has("duration") && !within(t.get("duration"), have.getDuration())
                    || t.has("ambient") && t.get("ambient").getAsBoolean() != have.getIsAmbient()
                    || t.has("visible") && t.get("visible").getAsBoolean() != have.doesShowParticles()) {
                return false;
            }
        }
        return true;
    }

    private static boolean equipment(JsonObject eq, Entity entity, @Nullable PackFormat format) {
        if (!(entity instanceof EntityLivingBase)) {
            return false;
        }
        for (Map.Entry<String, JsonElement> e : eq.entrySet()) {
            EntityEquipmentSlot slot;
            switch (e.getKey()) {
                case "mainhand": slot = EntityEquipmentSlot.MAINHAND; break;
                case "offhand": slot = EntityEquipmentSlot.OFFHAND; break;
                case "head": slot = EntityEquipmentSlot.HEAD; break;
                case "chest": slot = EntityEquipmentSlot.CHEST; break;
                case "legs": slot = EntityEquipmentSlot.LEGS; break;
                case "feet": slot = EntityEquipmentSlot.FEET; break;
                default:
                    return unread("equipment slot " + e.getKey());
            }
            if (!ModernLoot.itemMatches(e.getValue().getAsJsonObject(), ((EntityLivingBase) entity).getItemStackFromSlot(slot), format)) {
                return false;
            }
        }
        return true;
    }

    private static boolean player(JsonObject p, EntityPlayer player, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            switch (e.getKey()) {
                case "type":
                    break;
                case "gamemode": {
                    GameType mode = player instanceof EntityPlayerMP ? ((EntityPlayerMP) player).interactionManager.getGameType() : null;
                    String have = mode == null ? "" : mode.getName().toLowerCase(Locale.ROOT);
                    boolean any = false;
                    for (JsonElement g : e.getValue().isJsonArray() ? e.getValue().getAsJsonArray() : single(e.getValue())) {
                        any |= have.equals(g.getAsString().toLowerCase(Locale.ROOT));
                    }
                    if (!any) {
                        return false;
                    }
                    break;
                }
                case "level":
                    if (!within(e.getValue(), player.experienceLevel)) {
                        return false;
                    }
                    break;
                case "advancements": {
                    if (!(player instanceof EntityPlayerMP)) {
                        return false;
                    }
                    EntityPlayerMP mp = (EntityPlayerMP) player;
                    for (Map.Entry<String, JsonElement> a : e.getValue().getAsJsonObject().entrySet()) {
                        Advancement adv = mp.getServer().getAdvancementManager()
                                .getAdvancement(new ResourceLocation(ResourceIds.full(a.getKey())));
                        AdvancementProgress progress = adv == null ? null : mp.getAdvancements().getProgress(adv);
                        if (a.getValue().isJsonPrimitive()) {
                            // An advancement the game does not have is never done.
                            if ((progress != null && progress.isDone()) != a.getValue().getAsBoolean()) {
                                return false;
                            }
                        } else if (a.getValue().isJsonObject()) {
                            for (Map.Entry<String, JsonElement> c : a.getValue().getAsJsonObject().entrySet()) {
                                CriterionProgress cp = progress == null ? null : progress.getCriterionProgress(c.getKey());
                                if ((cp != null && cp.isObtained()) != c.getValue().getAsBoolean()) {
                                    return false;
                                }
                            }
                        } else {
                            return false;
                        }
                    }
                    break;
                }
                case "recipes": {
                    if (!(player instanceof EntityPlayerMP)) {
                        return false;
                    }
                    for (Map.Entry<String, JsonElement> r : e.getValue().getAsJsonObject().entrySet()) {
                        IRecipe recipe = CraftingManager.getRecipe(
                                new ResourceLocation(ResourceIds.full(r.getKey())));
                        boolean known = recipe != null && ((EntityPlayerMP) player).getRecipeBook().isUnlocked(recipe);
                        if (known != r.getValue().getAsBoolean()) {
                            return false;
                        }
                    }
                    break;
                }
                case "stats":
                    if (!(player instanceof EntityPlayerMP) || !Stats.test(e.getValue().getAsJsonArray(), (EntityPlayerMP) player, format)) {
                        return false;
                    }
                    break;
                case "looking_at":
                    if (!entity(e.getValue(), lookingAt(player), new Vec3d(player.posX, player.posY, player.posZ), format)) {
                        return false;
                    }
                    break;
                case "input":
                    for (Map.Entry<String, JsonElement> k : e.getValue().getAsJsonObject().entrySet()) {
                        boolean held;
                        if ("sneak".equals(k.getKey())) {
                            held = player.isSneaking();
                        } else if ("sprint".equals(k.getKey())) {
                            held = player.isSprinting();
                        } else {
                            // 1.12.2's server is not told the movement keys.
                            return unread("player input " + k.getKey());
                        }
                        if (held != k.getValue().getAsBoolean()) {
                            return false;
                        }
                    }
                    break;
                default:
                    return unread("player test " + e.getKey());
            }
        }
        return true;
    }

    // ---- damage sources

    /**
     * A damage source predicate: 1.13-1.19.3's flags ({@code is_projectile}, {@code bypasses_armor}, ...), 1.19.4's
     * {@code tags} of damage types, {@code is_direct}, and the direct and source entities. Since 1.9.0.
     */
    public static boolean damageSource(JsonObject p, @Nullable DamageSource source, @Nullable Vec3d origin,
            @Nullable PackFormat format) {
        if (source == null) {
            return false;
        }
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "direct_entity":
                    if (!entity(v, source.getImmediateSource(), origin, format)) {
                        return false;
                    }
                    break;
                case "source_entity":
                    if (!entity(v, source.getTrueSource(), origin, format)) {
                        return false;
                    }
                    break;
                case "is_direct":
                    if (v.getAsBoolean() != (source.getImmediateSource() != null && source.getImmediateSource() == source.getTrueSource())) {
                        return false;
                    }
                    break;
                case "tags":
                    for (JsonElement t : v.getAsJsonArray()) {
                        JsonObject to = t.getAsJsonObject();
                        boolean expected = !to.has("expected") || to.get("expected").getAsBoolean();
                        String tag = to.get("id").getAsString();
                        Boolean has = damageFlag(tag.indexOf(':') < 0 ? tag : tag.substring(tag.indexOf(':') + 1), source);
                        if (has == null) {
                            // Any other damage type tag, from Core's 26.3 files and the packs (1.9.0).
                            has = DamageTypes.is(source, tag);
                        }
                        if (has != expected) {
                            return false;
                        }
                    }
                    break;
                default: {
                    Boolean has = damageFlag(e.getKey(), source);
                    if (has == null) {
                        return unread("damage source test " + e.getKey());
                    }
                    if (has != v.getAsBoolean()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** @return whether a source has one of today's damage type tags or 1.13's flags, null for one 1.12.2 cannot tell */
    @Nullable
    private static Boolean damageFlag(String name, DamageSource s) {
        switch (name) {
            case "is_projectile":
                return s.isProjectile();
            case "is_explosion":
                return s.isExplosion();
            case "bypasses_armor":
                return s.isUnblockable();
            case "bypasses_invulnerability":
                return s.canHarmInCreative();
            case "bypasses_magic":
            case "bypasses_effects":
                return s.isDamageAbsolute();
            case "is_fire":
                return s.isFireDamage();
            case "is_magic":
            case "witch_resistant_to":
                return s.isMagicDamage();
            case "is_lightning":
                return "lightningBolt".equals(s.getDamageType());
            case "is_fall":
                return "fall".equals(s.getDamageType());
            case "is_drowning":
                return "drown".equals(s.getDamageType());
            default:
                return null;
        }
    }

    // ---- locations

    /** A location predicate at a position. */
    public static boolean location(JsonObject p, World world, BlockPos pos, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "position": {
                    JsonObject o = v.getAsJsonObject();
                    if (o.has("x") && !within(o.get("x"), pos.getX() + 0.5F) || o.has("y") && !within(o.get("y"), pos.getY())
                            || o.has("z") && !within(o.get("z"), pos.getZ() + 0.5F)) {
                        return false;
                    }
                    break;
                }
                case "biome":
                case "biomes":
                    if (!biome(v, world, pos)) {
                        return false;
                    }
                    break;
                case "feature":
                case "structure":
                case "structures":
                    if (!structure(v, world, pos)) {
                        return false;
                    }
                    break;
                case "dimension":
                    if (!dimension(v.getAsString()).equals(world.provider.getDimensionType().getName())) {
                        return false;
                    }
                    break;
                case "light":
                    if (!within(v.getAsJsonObject().get("light"), world.getLightFromNeighbors(pos))) {
                        return false;
                    }
                    break;
                case "can_see_sky":
                    if (world.canSeeSky(pos) != v.getAsBoolean()) {
                        return false;
                    }
                    break;
                case "block":
                    if (!block(v.getAsJsonObject(), world.getBlockState(pos), format)) {
                        return false;
                    }
                    break;
                case "fluid":
                    if (!fluid(v.getAsJsonObject(), world, pos)) {
                        return false;
                    }
                    break;
                case "smokey":
                    if (smokey(world, pos) != v.getAsBoolean()) {
                        return false;
                    }
                    break;
                default:
                    return unread("location test " + e.getKey());
            }
        }
        return true;
    }

    private static boolean biome(JsonElement v, World world, BlockPos pos) {
        if (v.isJsonArray()) {
            for (JsonElement e : v.getAsJsonArray()) {
                if (biome(e, world, pos)) {
                    return true;
                }
            }
            return false;
        }
        return biomeIs(v.getAsString(), world, pos);
    }

    /**
     * @param want a biome id, or a tag with '#'
     * @return true when the block is in it: an underground biome or a modern world's biome at that height, else the column's
     */
    public static boolean biomeIs(String want, World world, BlockPos pos) {
        String here = AdventuringTime.standingIn(world, pos);
        if (want.startsWith("#")) {
            return DataTags.members("worldgen/biome", ResourceIds.full(want.substring(1))).contains(here)
                    || Tags.biome(want.substring(1)).contains(world.getBiome(pos)) && columnOnly(world, pos, here);
        }
        ResourceLocation name = world.getBiome(pos).getRegistryName();
        return ResourceIds.full(want).equals(here) || name != null && ResourceIds.full(want).equals(name.toString()) && columnOnly(world, pos, here);
    }

    /** True when the column's own biome is what the block is in, not a cave biome below it. */
    private static boolean columnOnly(World world, BlockPos pos, String here) {
        return here == null || here.equals(BiomeLocate.id(world.getBiome(pos)));
    }

    private static boolean structure(JsonElement v, World world, BlockPos pos) {
        if (!(world instanceof WorldServer)) {
            return false;
        }
        if (v.isJsonArray()) {
            for (JsonElement e : v.getAsJsonArray()) {
                if (structure(e, world, pos)) {
                    return true;
                }
            }
            return false;
        }
        String id = v.getAsString();
        if (id.startsWith("#")) {
            Set<String> members = structureTag(id.substring(1), new HashSet<String>());
            if (members.isEmpty()) {
                return unread("structure tag " + id);
            }
            boolean testable = false;
            for (String m : members) {
                if (legacyStructure(m) != null || StructureLocate.isInside(world, m, pos) != null) {
                    testable = true;
                    if (structure(new JsonPrimitive(m), world, pos)) {
                        return true;
                    }
                }
            }
            return !testable && unread("structure tag " + id);
        }
        Boolean here = StructureLocate.isInside(world, id, pos);
        if (here != null) {
            return here;
        }
        String name = legacyStructure(id);
        if (name == null) {
            return unread("structure " + id);
        }
        return ((WorldServer) world).getChunkProvider().isInsideStructure(world, name, pos);
    }

    /** 26.1's structure tags, for a pack that names one without its own file. */
    private static final Map<String, String[]> STRUCTURE_TAGS = new HashMap<String, String[]>();

    static {
        STRUCTURE_TAGS.put("minecraft:village", new String[] {"minecraft:village_plains", "minecraft:village_desert", "minecraft:village_savanna",
                "minecraft:village_snowy", "minecraft:village_taiga"});
        STRUCTURE_TAGS.put("minecraft:mineshaft", new String[] {"minecraft:mineshaft", "minecraft:mineshaft_mesa"});
        STRUCTURE_TAGS.put("minecraft:ocean_ruin", new String[] {"minecraft:ocean_ruin_cold", "minecraft:ocean_ruin_warm"});
        STRUCTURE_TAGS.put("minecraft:shipwreck", new String[] {"minecraft:shipwreck", "minecraft:shipwreck_beached"});
        STRUCTURE_TAGS.put("minecraft:ruined_portal", new String[] {"minecraft:ruined_portal_desert", "minecraft:ruined_portal_jungle",
                "minecraft:ruined_portal_mountain", "minecraft:ruined_portal_nether", "minecraft:ruined_portal_ocean", "minecraft:ruined_portal",
                "minecraft:ruined_portal_swamp"});
        STRUCTURE_TAGS.put("minecraft:dolphin_located", new String[] {"#minecraft:ocean_ruin", "#minecraft:shipwreck"});
        STRUCTURE_TAGS.put("minecraft:eye_of_ender_located", new String[] {"minecraft:stronghold"});
        STRUCTURE_TAGS.put("minecraft:cats_spawn_in", new String[] {"minecraft:swamp_hut"});
        STRUCTURE_TAGS.put("minecraft:cats_spawn_as_black", new String[] {"minecraft:swamp_hut"});
        STRUCTURE_TAGS.put("minecraft:on_treasure_maps", new String[] {"minecraft:buried_treasure"});
        STRUCTURE_TAGS.put("minecraft:on_ocean_explorer_maps", new String[] {"minecraft:monument"});
        STRUCTURE_TAGS.put("minecraft:on_woodland_explorer_maps", new String[] {"minecraft:mansion"});
        STRUCTURE_TAGS.put("minecraft:on_jungle_explorer_maps", new String[] {"minecraft:jungle_pyramid"});
        STRUCTURE_TAGS.put("minecraft:on_swamp_explorer_maps", new String[] {"minecraft:swamp_hut"});
        STRUCTURE_TAGS.put("minecraft:on_trial_chambers_maps", new String[] {"minecraft:trial_chambers"});
        for (String v : new String[] {"desert", "plains", "savanna", "snowy", "taiga"}) {
            STRUCTURE_TAGS.put("minecraft:on_" + v + "_village_maps", new String[] {"minecraft:village_" + v});
        }
    }

    /** @return the structures a tag holds: a data pack's file, a backport's /locate tag, or 26.1's own */
    private static Set<String> structureTag(String tag, Set<String> seen) {
        String id = ResourceIds.full(tag);
        Set<String> out = new LinkedHashSet<String>();
        if (!seen.add(id)) {
            return out;
        }
        List<String> entries = new ArrayList<String>();
        PackFiles.Found file = PackFiles.find(
                new String[] {"tags/worldgen/structure", "tags/worldgen/structures", "tags/worldgen/configured_structure_feature"}, id);
        JsonObject json = file != null && file.json.isJsonObject() ? file.json.getAsJsonObject() : null;
        if (json != null && json.has("values") && json.get("values").isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray("values")) {
                entries.add(e.isJsonObject() ? ModernLoot.string(e.getAsJsonObject(), "id", "") : e.getAsString());
            }
            if (!json.has("replace") || !json.get("replace").getAsBoolean()) {
                addBuiltIn(id, entries);
            }
        } else {
            addBuiltIn(id, entries);
        }
        for (String e : entries) {
            if (e.startsWith("#")) {
                out.addAll(structureTag(e.substring(1), seen));
            } else if (!e.isEmpty()) {
                out.add(ResourceIds.full(e));
            }
        }
        return out;
    }

    private static void addBuiltIn(String id, List<String> entries) {
        String[] builtIn = STRUCTURE_TAGS.get(id);
        if (builtIn != null) {
            entries.addAll(Arrays.asList(builtIn));
        }
        entries.addAll(StructureLocate.members(id));
    }

    /** Today's {@code looking_at}: the entity the player's look meets first within 100 blocks, if the player can see it. */
    @Nullable
    private static Entity lookingAt(EntityPlayer player) {
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d end = eye.add(player.getLookVec().scale(100.0D));
        Entity best = null;
        double nearest = Double.MAX_VALUE;
        for (Entity e : player.world.getEntitiesWithinAABBExcludingEntity(player,
                player.getEntityBoundingBox().expand(player.getLookVec().x * 100.0D, player.getLookVec().y * 100.0D, player.getLookVec().z * 100.0D).grow(1.0D))) {
            if (!e.canBeCollidedWith() || e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) {
                continue;
            }
            AxisAlignedBB box = e.getEntityBoundingBox().grow(e.getCollisionBorderSize());
            RayTraceResult hit = box.calculateIntercept(eye, end);
            double d = box.contains(eye) ? 0.0D : hit == null ? -1.0D : eye.squareDistanceTo(hit.hitVec);
            if (d >= 0.0D && d < nearest) {
                nearest = d;
                best = e;
            }
        }
        return best != null && player.canEntityBeSeen(best) ? best : null;
    }

    /** @return 1.12.2's name of a today's structure id, or null for one 1.12.2 does not track */
    @Nullable
    public static String legacyStructure(String id) {
        String name = ModernLoot.name(id);
        if (name.startsWith("village")) {
            return "Village";
        }
        if (name.startsWith("mineshaft")) {
            return "Mineshaft";
        }
        switch (name) {
            case "fortress":
            case "nether_fortress":
                return "Fortress";
            case "stronghold":
                return "Stronghold";
            case "desert_pyramid":
            case "jungle_pyramid":
            case "jungle_temple":
            case "swamp_hut":
            case "igloo":
                return "Temple";
            case "monument":
            case "ocean_monument":
                return "Monument";
            case "mansion":
            case "woodland_mansion":
                return "Mansion";
            case "end_city":
            case "endcity":
                return "EndCity";
            default:
                return null;
        }
    }

    /** @return 1.12.2's dimension type name of a today's id ({@code minecraft:the_nether}), or the id */
    public static String dimension(String id) {
        switch (ResourceIds.full(id)) {
            case "minecraft:overworld":
                return "overworld";
            case "minecraft:the_nether":
                return "the_nether";
            case "minecraft:the_end":
                return "the_end";
            default:
                PackDimension pack = PackWorlds.dimension(ResourceIds.full(id));
                return pack == null ? id : pack.slot().getName();
        }
    }

    /** Today's block predicate on a block alone ({@code blocks}, {@code state}); {@code type} is the loot condition's own key. Since 1.9.0. */
    public static boolean matchBlock(JsonObject p, IBlockState state, @Nullable PackFormat format) {
        JsonObject only = new JsonObject();
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            if (!"type".equals(e.getKey()) && !"condition".equals(e.getKey())) {
                only.add(e.getKey(), e.getValue());
            }
        }
        return block(only, state, format);
    }

    private static boolean block(JsonObject p, IBlockState state, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "blocks":
                case "block": {
                    if (v.isJsonPrimitive() && v.getAsString().startsWith("#")) {
                        if (!Tags.block(v.getAsString().substring(1)).contains(state)) {
                            return false;
                        }
                        break;
                    }
                    boolean any = false;
                    for (JsonElement b : v.isJsonArray() ? v.getAsJsonArray() : single(v)) {
                        any |= sameBlock(b.getAsString(), state, format);
                    }
                    if (!any) {
                        return false;
                    }
                    break;
                }
                case "tag":
                    if (!Tags.block(v.getAsString()).contains(state)) {
                        return false;
                    }
                    break;
                case "state":
                    if (!state(v.getAsJsonObject(), state)) {
                        return false;
                    }
                    break;
                default:
                    return unread("block test " + e.getKey());
            }
        }
        return true;
    }

    /** Today's block predicate ({@code blocks}, {@code tag}, {@code state}) on a 1.12.2 block state. Since 1.9.0. */
    public static boolean blockMatches(JsonObject p, IBlockState state, @Nullable PackFormat format) {
        return block(p, state, format);
    }

    /** @return true when a block id (today's or the block's own) names this state's block. Since 1.9.0. */
    public static boolean isBlock(String id, IBlockState state, @Nullable PackFormat format) {
        ResourceLocation own = state.getBlock().getRegistryName();
        return own != null && own.toString().equals(ResourceIds.full(id)) || sameBlock(id, state, format);
    }

    /**
     * Today's state properties test: each property by name, a value or a {@code {min, max}} range. A property the
     * 1.12.2 state does not have makes it false. Since 1.9.0.
     */
    public static boolean state(JsonObject props, IBlockState state) {
        for (Map.Entry<String, JsonElement> e : props.entrySet()) {
            IProperty<?> prop = null;
            for (IProperty<?> p : state.getPropertyKeys()) {
                if (p.getName().equals(e.getKey())) {
                    prop = p;
                }
            }
            if (prop == null) {
                return false;
            }
            Comparable<?> have = state.getValue(prop);
            String name = valueName(prop, have);
            JsonElement want = e.getValue();
            if (want.isJsonPrimitive()) {
                if (!name.equals(want.getAsString())) {
                    return false;
                }
            } else if (want.isJsonObject() && have instanceof Integer) {
                if (!within(want, (Integer) have)) {
                    return false;
                }
            } else if (want.isJsonObject()) {
                JsonObject r = want.getAsJsonObject();
                if (r.has("min") && name.compareTo(r.get("min").getAsString()) < 0 || r.has("max") && name.compareTo(r.get("max").getAsString()) > 0) {
                    return false;
                }
            } else {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String valueName(IProperty prop, Comparable value) {
        return prop.getName(value);
    }

    /** The entities each lightning bolt struck, while it lives (kept by {@link com.exiledradio.backportcore.advancement.ModernTriggers}). */
    public static final Map<Entity, Set<Entity>> STRUCK = Collections.synchronizedMap(new WeakHashMap<Entity, Set<Entity>>());

    private static boolean lightning(JsonObject t, Entity entity, @Nullable Vec3d origin, @Nullable PackFormat format) {
        if (!(entity instanceof EntityLightningBolt)) {
            return false;
        }
        if (t.has("blocks_set_on_fire")) {
            return unread("lightning blocks_set_on_fire");
        }
        if (t.has("entity_struck")) {
            Set<Entity> struck = STRUCK.get(entity);
            boolean any = false;
            if (struck != null) {
                synchronized (STRUCK) {
                    for (Entity e : struck) {
                        any |= entity(t.get("entity_struck"), e, origin, format);
                    }
                }
            }
            return any;
        }
        return true;
    }

    private static boolean sameBlock(String id, IBlockState state, @Nullable PackFormat format) {
        String name = ResourceIds.full(id);
        Entry today = format == null ? Catalog.block(name) : Catalog.at(format).block(name);
        List<IBlockState> states = ModernPalette.legacyStates(today == null ? name : today.id);
        for (IBlockState s : states) {
            if (s.getBlock() == state.getBlock() && s.getBlock().damageDropped(s) == state.getBlock().damageDropped(state)) {
                return true;
            }
        }
        return false;
    }

    private static boolean fluid(JsonObject p, World world, BlockPos pos) {
        IBlockState state = Waterlogging.fluidOrReal(world, pos);
        Material m = state.getMaterial();
        String have = m == Material.WATER ? "water" : m == Material.LAVA ? "lava" : "";
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "fluids":
                case "fluid":
                case "tag": {
                    boolean any = false;
                    for (JsonElement f : v.isJsonArray() ? v.getAsJsonArray() : single(v)) {
                        String n = ModernLoot.name(f.getAsString().replace("#", ""));
                        any |= !have.isEmpty() && (n.equals(have) || n.equals("flowing_" + have) && level(state) > 0);
                    }
                    if (!any) {
                        return false;
                    }
                    break;
                }
                case "state":
                    if (have.isEmpty() || !fluidState(v.getAsJsonObject(), level(state))) {
                        return false;
                    }
                    break;
                default:
                    return unread("fluid test " + e.getKey());
            }
        }
        return true;
    }

    /** @return 1.12.2's level: 0 a source, 1 to 7 ever lower, 8 and up falling */
    private static int level(IBlockState state) {
        return state.getPropertyKeys().contains(BlockLiquid.LEVEL) ? state.getValue(BlockLiquid.LEVEL) : 0;
    }

    /** 26.4's {@code source} and {@code level} (8 a source or falling, 1 the lowest); {@code falling} is 26.3's and before. */
    private static boolean fluidState(JsonObject props, int level) {
        for (Map.Entry<String, JsonElement> e : props.entrySet()) {
            JsonElement want = e.getValue();
            if (e.getKey().equals("level")) {
                if (!within(want.isJsonPrimitive() ? new JsonPrimitive(want.getAsInt()) : want, level == 0 || level > 7 ? 8 : 8 - level)) {
                    return false;
                }
            } else if (!e.getKey().equals("source") && !e.getKey().equals("falling") || !want.isJsonPrimitive()
                    || want.getAsBoolean() != (e.getKey().equals("source") ? level == 0 : level > 7)) {
                return false;
            }
        }
        return true;
    }

    /** Today's rule: a lit campfire up to five blocks below, with nothing solid between. */
    private static boolean smokey(World world, BlockPos pos) {
        for (int i = 1; i <= 5; i++) {
            IBlockState s = world.getBlockState(pos.down(i));
            String name = String.valueOf(s.getBlock().getRegistryName());
            if (name.endsWith("campfire")) {
                return true;
            }
            if (s.getMaterial().blocksMovement()) {
                return false;
            }
        }
        return false;
    }

    // ---- numbers

    /** A distance predicate between two points ({@code x}, {@code y}, {@code z}, {@code horizontal}, {@code absolute}). Since 1.9.0. */
    public static boolean distance(JsonObject d, Vec3d from, Vec3d to) {
        double dx = from.x - to.x;
        double dy = from.y - to.y;
        double dz = from.z - to.z;
        return (!d.has("x") || within(d.get("x"), (float) Math.abs(dx)))
                && (!d.has("y") || within(d.get("y"), (float) Math.abs(dy)))
                && (!d.has("z") || within(d.get("z"), (float) Math.abs(dz)))
                && (!d.has("horizontal") || within(d.get("horizontal"), (float) Math.sqrt(dx * dx + dz * dz)))
                && (!d.has("absolute") || within(d.get("absolute"), (float) Math.sqrt(dx * dx + dy * dy + dz * dz)));
    }

    /** A number or a {@code {min, max}} range (an end left out is open). */
    public static boolean within(@Nullable JsonElement range, float value) {
        if (range == null || range.isJsonNull()) {
            return true;
        }
        if (range.isJsonPrimitive()) {
            return value == range.getAsFloat();
        }
        JsonObject o = range.getAsJsonObject();
        return (!o.has("min") || value >= o.get("min").getAsFloat()) && (!o.has("max") || value <= o.get("max").getAsFloat());
    }

    /** @param test today's text, or the same as JSON */
    private static boolean nbt(JsonElement test, NBTTagCompound have) {
        try {
            return NBTUtil.areNBTEquals(Snbt.ofPack(test.isJsonPrimitive() ? test.getAsString() : test.toString()), have, true);
        } catch (NBTException e) {
            return unread("nbt that does not read");
        }
    }

    private static JsonArray single(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    /** @return false, after logging the test once */
    static boolean unread(String what) {
        if (REPORTED.add(what)) {
            BackportCore.LOGGER.info("Data pack predicates: {} is not read on 1.12.2; it is false.", what);
        }
        return false;
    }
}
