package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.pose.Swimming;
import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.stats.IStatType;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatBasic;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Today's custom statistics that 1.12.2 never keeps, counted by Core as today's game counts them (26.1's own code,
 * read from its jar). Each is a 1.12.2 statistic of its own ({@code stat.damageAbsorbed}, ...), so scoreboard
 * objectives ({@code minecraft.custom:minecraft.damage_absorbed}), the statistics file, the statistics screen and
 * player predicates all see it.
 * <ul>
 *     <li>Damage, in tenths of a health point like {@code damage_taken}: {@code damage_absorbed} and
 *     {@code damage_dealt_absorbed} (absorption hearts, between the hurt and damage events),
 *     {@code damage_resisted} and {@code damage_dealt_resisted} (the Resistance effect) and
 *     {@code damage_blocked_by_shield} (patch P166).</li>
 *     <li>Time: {@code total_world_time} and {@code time_since_rest} (0 while asleep and after death).</li>
 *     <li>Distance: {@code swim_one_cm} (Core's swimming), {@code strider_one_cm}, {@code happy_ghast_one_cm} and
 *     {@code nautilus_one_cm} (riding a backport's strider, happy ghast or nautilus).</li>
 *     <li>Blocks that 1.12.2 lacks or never counted, by registry name (any mod's): opening an anvil, grindstone,
 *     smithing table, blast furnace, smoker, lectern, cartography table, loom, stonecutter or barrel; ringing a bell;
 *     putting food on a campfire; hitting a target block with a projectile.</li>
 *     <li>{@code raid_trigger} and {@code raid_win}: counted when a raid backport calls {@link #award}.</li>
 * </ul>
 *
 * @since 1.9.0
 */
public final class ModernStats {

    /** Today's custom statistic (path) to its 1.12.2 statistic, for the ones Core adds. */
    private static final Map<String, StatBase> STATS = new LinkedHashMap<String, StatBase>();
    /** Block registry path to the statistic opening its screen counts. */
    private static final Map<String, String> SCREENS = new LinkedHashMap<String, String>();

    static {
        SCREENS.put("anvil", "interact_with_anvil");
        SCREENS.put("chipped_anvil", "interact_with_anvil");
        SCREENS.put("damaged_anvil", "interact_with_anvil");
        SCREENS.put("grindstone", "interact_with_grindstone");
        SCREENS.put("smithing_table", "interact_with_smithing_table");
        SCREENS.put("blast_furnace", "interact_with_blast_furnace");
        SCREENS.put("lit_blast_furnace", "interact_with_blast_furnace");
        SCREENS.put("smoker", "interact_with_smoker");
        SCREENS.put("lit_smoker", "interact_with_smoker");
        SCREENS.put("lectern", "interact_with_lectern");
        SCREENS.put("cartography_table", "interact_with_cartography_table");
        SCREENS.put("loom", "interact_with_loom");
        SCREENS.put("stonecutter", "interact_with_stonecutter");
        SCREENS.put("barrel", "open_barrel");
    }

    private static final float CAP = 3.4028235E37F;

    private static final Map<EntityLivingBase, Float> ABSORPTION = Collections.synchronizedMap(new WeakHashMap<EntityLivingBase, Float>());
    private static final Map<EntityPlayerMP, double[]> LAST = new WeakHashMap<EntityPlayerMP, double[]>();
    private static final Map<EntityPlayerMP, Object[]> CLICKED = new WeakHashMap<EntityPlayerMP, Object[]>();

    private ModernStats() {
    }

    /** Registers the statistics (preInit, both sides: the statistics screen names them too). */
    public static void preInit() {
        dist("swim_one_cm", "stat.swimmingOneCm");
        dist("strider_one_cm", null);
        dist("happy_ghast_one_cm", null);
        dist("nautilus_one_cm", null);
        add("total_world_time", null, StatBase.timeStatType);
        add("time_since_rest", null, StatBase.timeStatType);
        for (String d : new String[] {"damage_absorbed", "damage_resisted", "damage_blocked_by_shield", "damage_dealt_absorbed",
                "damage_dealt_resisted"}) {
            add(d, null, StatBase.divideByTen);
        }
        for (String s : new String[] {"interact_with_anvil", "interact_with_grindstone", "interact_with_smithing_table",
                "interact_with_blast_furnace", "interact_with_smoker", "interact_with_lectern", "interact_with_campfire",
                "interact_with_cartography_table", "interact_with_loom", "interact_with_stonecutter", "open_barrel", "bell_ring",
                "target_hit", "raid_trigger", "raid_win"}) {
            add(s, null, StatBase.simpleStatType);
        }
        MinecraftForge.EVENT_BUS.register(new ModernStats.Events());
    }

    private static Field stackItem;

    /** Patch P183: the item of a stack, also when its last one was just used (where {@code getItem} says air). */
    public static Item used(ItemStack stack) {
        Item item = stack.getItem();
        if (item != Items.AIR) {
            return item;
        }
        try {
            if (stackItem == null) {
                stackItem = ReflectionHelper.findField(ItemStack.class, "item", "field_151002_e");
            }
            Item was = (Item) stackItem.get(stack);
            return was == null ? item : was;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return item;
        }
    }

    private static void dist(String path, @Nullable String id) {
        add(path, id, StatBase.distanceStatType);
    }

    private static void add(String path, @Nullable String id, IStatType type) {
        String statId = id != null ? id : "stat." + camel(path);
        StatBase existing = StatList.getOneShotStat(statId);
        STATS.put(path, existing != null ? existing : new StatBasic(statId, new TextComponentTranslation(statId), type).registerStat());
    }

    /** Blocks 1.12.2 keeps no mined statistic for (no item of their own: wheat, carrots, fire) to Core's. */
    private static final Map<Block, StatBase> MINED = new HashMap<Block, StatBase>();

    /**
     * Server about to start (before the scoreboard loads, so objectives on them are kept): a
     * {@code stat.mineBlock.<block>} statistic for each block 1.12.2 keeps none for, as today's {@code minecraft.mined}
     * has for every block. Counted on breaking ({@link Events#broken}).
     */
    public static synchronized void serverAboutToStart() {
        for (Block b : Block.REGISTRY) {
            if (MINED.containsKey(b) || b.getRegistryName() == null) {
                continue;
            }
            StatBase own;
            try {
                own = StatList.getBlockStats(b);
            } catch (RuntimeException e) {
                // a block id past 1.12.2's table (JEID/REID)
                own = null;
            }
            if (own != null) {
                continue;
            }
            String id = "stat.mineBlock." + b.getRegistryName().toString().replace(':', '.');
            StatBase s = StatList.getOneShotStat(id);
            if (s == null) {
                // a plain StatBase, not StatBasic: kept out of the statistics screen's general list
                s = new StatBase(id, new TextComponentTranslation("stat.mineBlock", b.getLocalizedName())).registerStat();
            }
            MINED.put(b, s);
        }
    }

    /** @return the statistic id Core keeps for mining a block 1.12.2 keeps none for, or null */
    @Nullable
    public static synchronized String minedId(Block b) {
        StatBase s = MINED.get(b);
        return s == null ? null : s.statId;
    }

    /**
     * @param path today's custom statistic, without its namespace
     * @return the 1.12.2 statistic id Core keeps it as, or null for one 1.12.2 keeps itself
     */
    @Nullable
    public static String legacyId(String path) {
        StatBase s = STATS.get(path);
        return s == null ? null : s.statId;
    }

    /** @return every custom statistic Core adds (today's path to 1.12.2's id) */
    public static Map<String, String> added() {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (Map.Entry<String, StatBase> e : STATS.entrySet()) {
            out.put(e.getKey(), e.getValue().statId);
        }
        return out;
    }

    /**
     * Counts one of today's custom statistics for a player: for other mods, such as a raid backport's
     * {@code raid_trigger} and {@code raid_win}. A statistic 1.12.2 keeps itself is counted too.
     *
     * @param id today's id, {@code minecraft:raid_win} or {@code raid_win}
     */
    public static void award(EntityPlayer player, String id, int amount) {
        if (!(player instanceof EntityPlayerMP) || amount == 0) {
            return;
        }
        String path = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        StatBase s = STATS.get(path);
        if (s == null) {
            s = StatList.getOneShotStat("stat." + camel(path));
        }
        if (s != null) {
            player.addStat(s, amount);
        }
    }

    private static void award(Entity e, String path, float damage) {
        if (e instanceof EntityPlayerMP && damage > 0F && damage < CAP) {
            ((EntityPlayerMP) e).addStat(STATS.get(path), Math.round(damage * 10F));
        }
    }

    static String camel(String snake) {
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

    // ---- patch P166's hooks

    /** P166: the head of {@code EntityPlayer.damageShield}, which 1.12.2 calls with all the damage a shield blocks. */
    public static void shieldBlocked(EntityPlayer player, float damage) {
        award(player, "damage_blocked_by_shield", damage);
    }

    /**
     * P166: the head of {@code EntityLivingBase.applyPotionDamageCalculations}: today's
     * {@code getDamageAfterMagicAbsorb} counts what Resistance takes away, by 1.12.2's own rule for when it applies.
     */
    public static void resisting(EntityLivingBase entity, DamageSource source, float damage) {
        if (entity.world.isRemote || source.isDamageAbsolute() || source == DamageSource.OUT_OF_WORLD || !entity.isPotionActive(MobEffects.RESISTANCE)) {
            return;
        }
        int i = (entity.getActivePotionEffect(MobEffects.RESISTANCE).getAmplifier() + 1) * 5;
        float after = Math.max(damage * (25 - i) / 25F, 0F);
        float resisted = damage - after;
        award(entity, "damage_resisted", resisted);
        award(source.getTrueSource(), "damage_dealt_resisted", resisted);
    }

    // ---- events

    /** @return true when Update Aquatic keeps {@code stat.timeSinceRest} (its phantoms' insomnia) */
    static boolean restCounted() {
        return Loader.isModLoaded(ModIds.UPDATE_AQUATIC);
    }

    public static final class Events {

        /** Today's {@code minecraft.mined} for a block 1.12.2 keeps no statistic for (its harvestBlock counts the rest). */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void broken(BlockEvent.BreakEvent event) {
            EntityPlayer p = event.getPlayer();
            if (!(p instanceof EntityPlayerMP) || p.isCreative() || event.getWorld().isRemote) {
                return;
            }
            StatBase s;
            synchronized (ModernStats.class) {
                s = MINED.get(event.getState().getBlock());
            }
            if (s != null) {
                p.addStat(s);
            }
        }

        /** Absorption before 1.12.2 takes the damage from it (armor never changes it). */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void hurt(LivingHurtEvent event) {
            EntityLivingBase e = event.getEntityLiving();
            if (!e.world.isRemote) {
                ABSORPTION.put(e, e.getAbsorptionAmount());
            }
        }

        /** After: today's actuallyHurt counts what absorption took, the victim's if a player, else the attacker's. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void damage(LivingDamageEvent event) {
            EntityLivingBase e = event.getEntityLiving();
            Float before = ABSORPTION.remove(e);
            if (before == null) {
                return;
            }
            float absorbed = before - e.getAbsorptionAmount();
            if (e instanceof EntityPlayer) {
                award(e, "damage_absorbed", absorbed);
            } else {
                award(event.getSource().getTrueSource(), "damage_dealt_absorbed", absorbed);
            }
        }

        @SubscribeEvent
        public void death(LivingDeathEvent event) {
            if (event.getEntityLiving() instanceof EntityPlayerMP && !restCounted()) {
                ((EntityPlayerMP) event.getEntityLiving()).takeStat(STATS.get("time_since_rest"));
            }
        }

        @SubscribeEvent
        public void tick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP p = (EntityPlayerMP) event.player;
            p.addStat(STATS.get("total_world_time"));
            StatBase rest = STATS.get("time_since_rest");
            if (restCounted()) {
                // Update Aquatic's insomnia counts the same statistic itself
            } else if (p.isPlayerSleeping()) {
                if (p.getStatFile().readStat(rest) != 0) {
                    p.takeStat(rest);
                }
            } else {
                p.addStat(rest);
            }
            moved(p);
        }

        /** Swimming and today's rides, from where the player was last tick (teleports are not movement). */
        private void moved(EntityPlayerMP p) {
            double[] last = LAST.get(p);
            double[] now = {p.posX, p.posY, p.posZ, p.dimension};
            LAST.put(p, now);
            if (last == null || last[3] != now[3]) {
                return;
            }
            double dx = now[0] - last[0];
            double dy = now[1] - last[1];
            double dz = now[2] - last[2];
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > 8) {
                return;
            }
            int cm = (int) Math.round(d * 100);
            if (cm <= 0) {
                return;
            }
            Entity vehicle = p.getRidingEntity();
            if (vehicle == null) {
                if (Swimming.isSwimming(p)) {
                    p.addStat(STATS.get("swim_one_cm"), cm);
                }
                return;
            }
            if (vehicle instanceof EntityMinecart || vehicle instanceof EntityBoat || vehicle instanceof EntityPig || vehicle instanceof AbstractHorse) {
                return; // 1.12.2 counts these
            }
            ResourceLocation key = EntityList.getKey(vehicle);
            if (key == null) {
                return;
            }
            switch (key.getPath()) {
                case "strider":
                    p.addStat(STATS.get("strider_one_cm"), cm);
                    break;
                case "happy_ghast":
                    p.addStat(STATS.get("happy_ghast_one_cm"), cm);
                    break;
                case "nautilus":
                case "zombie_nautilus":
                    p.addStat(STATS.get("nautilus_one_cm"), cm);
                    break;
                default:
                    break;
            }
        }

        /**
         * A block today's game counts: a screen counts once it opens (the next container this tick); a bell rings and a
         * campfire takes food on the click itself.
         */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void click(PlayerInteractEvent.RightClickBlock event) {
            if (event.isCanceled() || event.getWorld().isRemote || event.getHand() != EnumHand.MAIN_HAND
                    || !(event.getEntityPlayer() instanceof EntityPlayerMP) || event.getUseBlock() == Event.Result.DENY) {
                return;
            }
            EntityPlayerMP p = (EntityPlayerMP) event.getEntityPlayer();
            boolean held = !p.getHeldItemMainhand().isEmpty() || !p.getHeldItemOffhand().isEmpty();
            if (p.isSneaking() && held && event.getUseBlock() != Event.Result.ALLOW) {
                return;
            }
            Block block = event.getWorld().getBlockState(event.getPos()).getBlock();
            ResourceLocation id = block.getRegistryName();
            if (id == null) {
                return;
            }
            String path = id.getPath();
            String screen = SCREENS.get(path);
            if (screen != null) {
                CLICKED.put(p, new Object[] {screen, p.server.getTickCounter()});
            } else if (path.equals("bell")) {
                p.addStat(STATS.get("bell_ring"));
            } else if (path.equals("campfire") || path.equals("soul_campfire")) {
                ItemStack stack = event.getItemStack();
                if (!stack.isEmpty() && FurnaceRecipes.instance().getSmeltingResult(stack).getItem() instanceof ItemFood) {
                    p.addStat(STATS.get("interact_with_campfire"));
                }
            }
        }

        @SubscribeEvent
        public void open(PlayerContainerEvent.Open event) {
            if (!(event.getEntityPlayer() instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP p = (EntityPlayerMP) event.getEntityPlayer();
            Object[] c = CLICKED.remove(p);
            if (c != null && (Integer) c[1] == p.server.getTickCounter()) {
                p.addStat(STATS.get((String) c[0]));
            }
        }

        /** today's TargetBlock.onProjectileHit: the shooter, if a player */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void projectile(ProjectileImpactEvent event) {
            RayTraceResult hit = event.getRayTraceResult();
            Entity shot = event.getEntity();
            if (event.isCanceled() || shot.world.isRemote || hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
                return;
            }
            ResourceLocation id = shot.world.getBlockState(hit.getBlockPos()).getBlock().getRegistryName();
            if (id == null || !id.getPath().equals("target")) {
                return;
            }
            Entity owner = shot instanceof EntityArrow ? ((EntityArrow) shot).shootingEntity
                    : shot instanceof EntityThrowable ? ((EntityThrowable) shot).getThrower()
                    : shot instanceof EntityFireball ? ((EntityFireball) shot).shootingEntity : null;
            if (owner instanceof EntityPlayerMP) {
                ((EntityPlayerMP) owner).addStat(STATS.get("target_hit"));
            }
        }
    }
}
