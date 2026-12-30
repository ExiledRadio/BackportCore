package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.command.InfiniteEffects;
import com.exiledradio.backportcore.entity.HangingRules;
import com.exiledradio.backportcore.mcfunction.arg.Dimensions;
import com.exiledradio.backportcore.mcfunction.cmd.EntityCommands;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.structure.ModernNbt;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worn.AnimalGear;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.monster.EntityZombieVillager;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.village.MerchantRecipeList;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.VillagerRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Entity and item NBT as today's commands see it, over 1.12.2's own: items carry today's id with both
 * {@code Count}/{@code tag} (1.13-1.20.4) and {@code count}/{@code components} (1.20.5+), names are text components,
 * {@code UUID} is an int array, effects are also {@code active_effects} and gear also {@code equipment}. Written back,
 * today's forms become 1.12.2's. Everything else is 1.12.2's own NBT, which mostly has today's keys.
 *
 * @since 1.9.0
 */
public final class EntityNbt {

    private EntityNbt() {
    }

    // ---- entities

    /** Where the Wild Update Backport keeps a player's warden warnings, under today's field names; absent before the first. */
    private static final String WARDEN = "wildupdatebackport:warden_spawn_tracker";

    /** Where an entity's {@code data} is kept in 1.12.2's Forge entity data. */
    static final String DATA = "backportcore:data";

    /** What {@code nbt=}, {@code /data get entity} and {@code execute if data entity} read. */
    public static NBTTagCompound read(Entity e) {
        NBTTagCompound raw = e.writeToNBT(new NBTTagCompound());
        if (e instanceof EntityPlayer) {
            ItemStack held = ((EntityPlayer) e).inventory.getCurrentItem();
            if (!held.isEmpty()) {
                raw.setTag("SelectedItem", held.writeToNBT(new NBTTagCompound()));
            }
            // Today's players always have it, so a pack can ask for "not warning level 0".
            NBTTagCompound kept = e.getEntityData().getCompoundTag(WARDEN);
            NBTTagCompound warden = new NBTTagCompound();
            for (String key : new String[] {"ticks_since_last_warning", "warning_level", "cooldown_ticks"}) {
                warden.setInteger(key, kept.getInteger(key));
            }
            raw.setTag("warden_spawn_tracker", warden);
            // Its name, not its number: packs ask for nbt={Dimension:"minecraft:overworld"}.
            if (e.world instanceof WorldServer) {
                raw.setString("Dimension", Dimensions.name((WorldServer) e.world));
            }
        }
        NBTTagCompound out = toModern(raw);
        out.setInteger("invulnerable_time", e.hurtResistantTime);
        String path = path(e);
        if ("tadpole".equals(path)) {
            out.setBoolean("FromBucket", raw.getBoolean("PersistenceRequired"));
        }
        if (e instanceof EntityLeashKnot || "cushion".equals(path)) {
            BlockPos at = new BlockPos(e);
            out.setIntArray("block_pos", new int[] {at.getX(), at.getY(), at.getZ()});
        }
        if (e instanceof EntityItemFrame && ((EntityHanging) e).facingDirection != null) {
            out.setByte("Facing", (byte) ((EntityHanging) e).facingDirection.getIndex());
        } else if (e instanceof EntityPainting) {
            out.setTag("facing", raw.getTag("Facing").copy());
            if (!raw.hasKey("variant", 8)) {
                out.setString("variant", HangingRules.variant(raw.getString("Motive")));
            }
        }
        return out;
    }

    private static String path(Entity e) {
        ResourceLocation id = EntityList.getKey(e);
        return id == null ? "" : id.getPath();
    }

    /** 1.12.2 entity NBT to today's view. */
    public static NBTTagCompound toModern(NBTTagCompound raw) {
        NBTTagCompound out = (NBTTagCompound) modernize(raw);
        if (raw.hasKey("Career", 99) && raw.hasKey("Profession", 99) && !out.hasKey("VillagerData")) {
            // a villager: today's VillagerData, for nbt tests
            out.setTag("VillagerData", ModernNbt.villagerData(raw));
        }
        // 1.12.2 writes these only when they are true; today's game always does
        if (raw.hasKey("ExplosionRadius", 99) && !out.hasKey("powered")) {
            out.setBoolean("powered", false);
        }
        if (raw.hasKey("ConversionTime", 99) || raw.hasKey("DrownedConversionTime", 99) || raw.hasKey("CanBreakDoors", 99)) {
            if (!out.hasKey("IsBaby")) {
                out.setBoolean("IsBaby", false);
            }
        }
        // today's custom "data" on any entity (a marker keeps its own), kept in Forge's entity data
        NBTTagCompound forge = raw.getCompoundTag("ForgeData");
        if (!out.hasKey("data") && forge.hasKey(DATA, 10)) {
            out.setTag("data", forge.getCompoundTag(DATA).copy());
        }
        if (raw.hasKey("UUIDMost")) {
            out.setTag("UUID", Snbt.uuidTag(new UUID(raw.getLong("UUIDMost"), raw.getLong("UUIDLeast"))));
        }
        if (raw.hasKey("CustomName", 8)) {
            String name = raw.getString("CustomName");
            if (name.isEmpty()) {
                out.removeTag("CustomName");
            } else {
                out.setString("CustomName", name.indexOf('\u00a7') < 0 ? Texts.toJson(new TextComponentString(name))
                        : Texts.toJson(Texts.ofNbt(Texts.ofLegacy(name))));
            }
        }
        if (raw.hasKey("ActiveEffects", 9)) {
            NBTTagList effects = raw.getTagList("ActiveEffects", 10);
            NBTTagList modern = new NBTTagList();
            for (int i = 0; i < effects.tagCount(); i++) {
                NBTTagCompound fx = effects.getCompoundTagAt(i);
                Potion p = Potion.getPotionById(fx.getByte("Id") & 255);
                if (p == null || p.getRegistryName() == null) {
                    continue;
                }
                NBTTagCompound m = new NBTTagCompound();
                m.setString("id", p.getRegistryName().toString());
                m.setByte("amplifier", fx.getByte("Amplifier"));
                m.setInteger("duration", fx.getInteger("Duration") >= InfiniteEffects.INFINITE ? -1 : fx.getInteger("Duration"));
                m.setBoolean("ambient", fx.getBoolean("Ambient"));
                m.setBoolean("show_particles", fx.getBoolean("ShowParticles"));
                modern.appendTag(m);
            }
            out.setTag("active_effects", modern);
        }
        if (raw.hasKey("ArmorItems", 9) || raw.hasKey("HandItems", 9)) {
            NBTTagCompound eq = new NBTTagCompound();
            NBTTagList armor = out.getTagList("ArmorItems", 10);
            NBTTagList hands = out.getTagList("HandItems", 10);
            String[] slots = {"feet", "legs", "chest", "head"};
            for (int i = 0; i < Math.min(4, armor.tagCount()); i++) {
                if (!armor.getCompoundTagAt(i).isEmpty()) {
                    eq.setTag(slots[i], armor.getCompoundTagAt(i).copy());
                }
            }
            if (hands.tagCount() > 0 && !hands.getCompoundTagAt(0).isEmpty()) {
                eq.setTag("mainhand", hands.getCompoundTagAt(0).copy());
            }
            if (hands.tagCount() > 1 && !hands.getCompoundTagAt(1).isEmpty()) {
                eq.setTag("offhand", hands.getCompoundTagAt(1).copy());
            }
            out.setTag("equipment", eq);
        }
        EntityFields.toModern(raw, out);
        return out;
    }

    /** Applies today's NBT to an entity, as {@code /data merge entity} does (the UUID never changes). */
    public static void write(Entity e, NBTTagCompound modern) {
        NBTTagCompound legacy = toLegacy(modern);
        NBTTagCompound now = e.writeToNBT(new NBTTagCompound());
        legacy.setLong("UUIDMost", now.getLong("UUIDMost"));
        legacy.setLong("UUIDLeast", now.getLong("UUIDLeast"));
        if (e instanceof EntityLivingBase) {
            MobAttributes.fit(legacy, MobAttributes.names((EntityLivingBase) e));
        }
        sameModifiers(now.getTagList("Attributes", 10), legacy.getTagList("Attributes", 10));
        if (e instanceof EntityHanging) {
            HangingRules.write(e, modern, now, legacy);
        }
        if (modern.getBoolean("FromBucket") && "tadpole".equals(path(e))) {
            legacy.setBoolean("PersistenceRequired", true);
        }
        AnimalGear.reread(e, () -> e.readFromNBT(legacy));
        EntityExtras.apply(e);
    }

    /** A modifier the entity has keeps its UUID: under another it would be added again, and stay when a sword is put away. */
    private static void sameModifiers(NBTTagList now, NBTTagList wanted) {
        for (int i = 0; i < wanted.tagCount(); i++) {
            NBTTagCompound w = wanted.getCompoundTagAt(i);
            for (int j = 0; j < now.tagCount(); j++) {
                NBTTagCompound n = now.getCompoundTagAt(j);
                if (!n.getString("Name").equals(w.getString("Name"))) {
                    continue;
                }
                NBTTagList ws = w.getTagList("Modifiers", 10);
                NBTTagList ns = n.getTagList("Modifiers", 10);
                for (int k = 0; k < ws.tagCount(); k++) {
                    for (int m = 0; m < ns.tagCount(); m++) {
                        if (EntityFields.modifierId(ns.getCompoundTagAt(m).getString("Name"))
                                .equals(EntityFields.modifierId(ws.getCompoundTagAt(k).getString("Name")))) {
                            ws.getCompoundTagAt(k).setUniqueId("UUID", ns.getCompoundTagAt(m).getUniqueId("UUID"));
                        }
                    }
                }
            }
        }
    }

    /**
     * {@link #toLegacy} with the entity's {@code id} as this game knows it: 1.12.2's ({@code villager_golem}), a
     * backport's mapped or own mob ({@code villagerbackport:pillager}). Structures' mobs and spawners' use it. Since 1.9.0.
     */
    public static NBTTagCompound toLegacyMob(NBTTagCompound modern) {
        NBTTagCompound out = toLegacy(modern);
        if (modern.hasKey("id", 8)) {
            String id = modern.getString("id");
            ResourceLocation known = EntityCommands
                    .legacyEntity(ResourceIds.of(id));
            out.setString("id", known == null ? ModernPalette.entity(id) : known.toString());
            String full = ResourceIds.of(id).toString();
            if (HangingRules.handles(full)
                    && !HangingRules.toLegacy(full, modern, out)) {
                out.removeTag("id"); // nothing here can hang there, so it is left out
            }
        }
        MobAttributes.fit(out);
        return out;
    }

    /** Gives a villager its career's trades up to this level; 1.12.2 would add a level, or roll another career at one. */
    private static void trades(EntityVillager villager, int level) {
        NBTTagCompound nbt = villager.writeToNBT(new NBTTagCompound());
        VillagerRegistry.VillagerCareer career =
                villager.getProfessionForge().getCareer(nbt.getInteger("Career") - 1);
        MerchantRecipeList list = new MerchantRecipeList();
        for (int i = 0; i < level; i++) {
            List<EntityVillager.ITradeList> tier = career.getTrades(i);
            if (tier != null) {
                for (EntityVillager.ITradeList trade : tier) {
                    trade.addMerchantRecipe(villager, list, villager.getRNG());
                }
            }
        }
        if (!list.isEmpty()) {
            nbt.setTag("Offers", list.getRecipiesAsTags());
            nbt.setInteger("CareerLevel", level);
            villager.readFromNBT(nbt);
        }
    }

    /**
     * 1.12.2's {@code onInitialSpawn} for a mob of a structure file, as today's finalizeSpawn treats one: it keeps the
     * profession the file gives. 1.12.2 would roll a villager (and zombie villager) a random one over it. A villager
     * the file gives none stays unemployed with Village &amp; Pillage, which has no one else born with a job; without
     * it 1.12.2's roll is all there is. Since 1.9.0.
     */
    public static void initialSpawn(EntityLiving mob, NBTTagCompound modern) {
        DifficultyInstance difficulty = mob.world.getDifficultyForLocation(new BlockPos(mob));
        String profession = modern.getCompoundTag("VillagerData").getString("profession");
        boolean job = !profession.isEmpty() && !"none".equals(ResourceIds.of(profession).getPath());
        boolean workstations = Loader.isModLoaded(ModIds.VILLAGE_AND_PILLAGE);
        if (mob instanceof EntityVillager && (job || !profession.isEmpty() && workstations)) {
            // Without trades Village & Pillage takes a newcomer's job away until it finds a workstation, as today's
            // game does below level two.
            int level = modern.getCompoundTag("VillagerData").getInteger("level");
            if (job && !modern.hasKey("Offers", 10) && (level >= 2 || !workstations)) {
                trades((EntityVillager) mob, Math.max(1, Math.min(5, level)));
            }
            return;
        }
        if (job && mob instanceof EntityZombieVillager) {
            EntityZombieVillager zombie = (EntityZombieVillager) mob;
            VillagerRegistry.VillagerProfession own = zombie.getForgeProfession();
            mob.onInitialSpawn(difficulty, null);
            zombie.setForgeProfession(own);
            return;
        }
        mob.onInitialSpawn(difficulty, null);
    }

    /** 1.12.2's data with its {@code id}: a horse's jump strength by its name here, and no stat this mob lacks. Since 1.9.0. */
    public static void fitAttributes(NBTTagCompound legacy) {
        MobAttributes.fit(legacy);
    }

    /** Today's entity NBT (from a pack: {@code summon}, {@code data merge}) to 1.12.2's. */
    public static NBTTagCompound toLegacy(NBTTagCompound modern) {
        NBTTagCompound out = (NBTTagCompound) legacify(modern);
        out.removeTag("UUID");
        if (modern.hasKey("VillagerData", 10)) {
            ModernNbt.legacyVillager(modern.getCompoundTag("VillagerData"), out);
        }
        oldAttributesToLegacy(out);
        if (modern.hasKey("data", 10)) {
            NBTTagCompound forge = out.getCompoundTag("ForgeData");
            forge.setTag(DATA, modern.getCompoundTag("data").copy());
            out.setTag("ForgeData", forge);
        }
        if (modern.hasKey("CustomName")) {
            NBTBase n = modern.getTag("CustomName");
            out.setString("CustomName", Texts.legacyText(n)); // its colors kept, as 1.12.2 shows them in a name
        }
        effectsToLegacy(modern, out);
        if (modern.hasKey("Passengers", 9)) {
            NBTTagList riders = modern.getTagList("Passengers", 10);
            NBTTagList legacy = new NBTTagList();
            for (int i = 0; i < riders.tagCount(); i++) {
                legacy.appendTag(toLegacyMob(riders.getCompoundTagAt(i)));
            }
            out.setTag("Passengers", legacy);
        }
        equipmentToLegacy(modern, out);
        if (modern.hasKey("drop_chances", 10)) {
            NBTTagCompound chances = modern.getCompoundTag("drop_chances");
            out.removeTag("drop_chances");
            out.setTag("ArmorDropChances", chances(chances, "feet", "legs", "chest", "head"));
            out.setTag("HandDropChances", chances(chances, "mainhand", "offhand"));
        }
        attributesToLegacy(modern, out);
        EntityFields.toLegacy(modern, out);
        return out;
    }

    /** {@code Attributes} as 1.16 to 1.20 wrote them. */
    private static void oldAttributesToLegacy(NBTTagCompound out) {
        if (out.hasKey("Attributes", 9)) {
            // 1.16 to 1.20's list: 1.12.2's shape with today's names (minecraft:generic.movement_speed).
            NBTTagList list = out.getTagList("Attributes", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound a = list.getCompoundTagAt(i);
                String name = a.getString("Name");
                if (CoreAttributes.isModern(name)) {
                    a.setString("Name", CoreAttributes.legacyName(name));
                }
                NBTTagList modifiers = a.getTagList("Modifiers", 10);
                for (int j = 0; j < modifiers.tagCount(); j++) {
                    // Four integers since 1.16. Unread, every one would be zero and each modifier replace the last.
                    NBTTagCompound m = modifiers.getCompoundTagAt(j);
                    int[] id = m.getIntArray("UUID");
                    if (id.length == 4) {
                        m.removeTag("UUID");
                        m.setUniqueId("UUID", new UUID((long) id[0] << 32 | id[1] & 0xFFFFFFFFL, (long) id[2] << 32 | id[3] & 0xFFFFFFFFL));
                    }
                }
            }
        }
    }

    /** {@code active_effects}. */
    private static void effectsToLegacy(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("active_effects", 9)) {
            NBTTagList effects = modern.getTagList("active_effects", 10);
            NBTTagList legacy = new NBTTagList();
            for (int i = 0; i < effects.tagCount(); i++) {
                NBTTagCompound fx = effects.getCompoundTagAt(i);
                Potion p = Potion.REGISTRY.getObject(ResourceIds.of(fx.getString("id")));
                if (p == null) {
                    continue;
                }
                NBTTagCompound l = new NBTTagCompound();
                l.setByte("Id", (byte) Potion.getIdFromPotion(p));
                l.setByte("Amplifier", fx.getByte("amplifier"));
                int ticks = fx.hasKey("duration") ? fx.getInteger("duration") : 1;
                l.setInteger("Duration", ticks < 0 ? InfiniteEffects.INFINITE : ticks);
                l.setBoolean("Ambient", fx.getBoolean("ambient"));
                l.setBoolean("ShowParticles", !fx.hasKey("show_particles") || fx.getBoolean("show_particles"));
                legacy.appendTag(l);
            }
            out.removeTag("active_effects");
            out.setTag("ActiveEffects", legacy);
        }
    }

    /** {@code equipment} as armor and hand items. */
    private static void equipmentToLegacy(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("equipment", 10)) {
            NBTTagCompound worn = modern.getCompoundTag("equipment").copy();
            for (String slot : worn.getKeySet()) {
                NBTTagCompound stack = worn.getCompoundTag(slot);
                if (stack.hasKey("id", 8) && !stack.hasKey("count") && !stack.hasKey("Count")) {
                    stack.setInteger("count", 1); // a file may leave a count of one out
                }
            }
            NBTTagCompound eq = (NBTTagCompound) legacify(worn);
            out.removeTag("equipment");
            NBTTagList armor = new NBTTagList();
            for (String slot : new String[] {"feet", "legs", "chest", "head"}) {
                armor.appendTag(eq.getCompoundTag(slot));
            }
            NBTTagList hands = new NBTTagList();
            hands.appendTag(eq.getCompoundTag("mainhand"));
            hands.appendTag(eq.getCompoundTag("offhand"));
            out.setTag("ArmorItems", armor);
            out.setTag("HandItems", hands);
        }
    }

    /** {@code attributes} as today writes them. */
    private static void attributesToLegacy(NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("attributes", 9)) {
            NBTTagList list = modern.getTagList("attributes", 10);
            NBTTagList legacy = new NBTTagList();
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound a = list.getCompoundTagAt(i);
                String name = CoreAttributes.legacyName(a.getString("id"));
                if (name.isEmpty() || !a.hasKey("base", 99)) {
                    continue;
                }
                NBTTagCompound l = new NBTTagCompound();
                l.setString("Name", name);
                l.setDouble("Base", a.getDouble("base"));
                if (a.hasKey("modifiers", 9)) {
                    l.setTag("Modifiers", EntityFields.modifiers(a.getTagList("modifiers", 10)));
                }
                legacy.appendTag(l);
            }
            out.removeTag("attributes");
            out.setTag("Attributes", legacy);
        }
    }

    /** Today's {@code drop_chances} by slot as 1.12.2's list; a slot it leaves out keeps 0.085. */
    private static NBTTagList chances(NBTTagCompound modern, String... slots) {
        NBTTagList out = new NBTTagList();
        for (String slot : slots) {
            out.appendTag(new NBTTagFloat(modern.hasKey(slot, 99) ? modern.getFloat(slot) : 0.085F));
        }
        return out;
    }

    // ---- walking

    private static NBTBase modernize(NBTBase t) {
        if (t instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) t;
            if (isLegacyItem(c)) {
                return itemToModern(c);
            }
            NBTTagCompound out = new NBTTagCompound();
            for (String k : c.getKeySet()) {
                out.setTag(k, modernize(c.getTag(k)));
            }
            return out;
        }
        if (t instanceof NBTTagList) {
            NBTTagList l = (NBTTagList) t;
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < l.tagCount(); i++) {
                out.appendTag(modernize(l.get(i)));
            }
            return out;
        }
        return t.copy();
    }

    private static NBTBase legacify(NBTBase t) {
        if (t instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) t;
            if (isModernItem(c)) {
                return itemToLegacy(c);
            }
            NBTTagCompound out = new NBTTagCompound();
            for (String k : c.getKeySet()) {
                out.setTag(k, legacify(c.getTag(k)));
            }
            return out;
        }
        if (t instanceof NBTTagList) {
            NBTTagList l = (NBTTagList) t;
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < l.tagCount(); i++) {
                out.appendTag(legacify(l.get(i)));
            }
            return out;
        }
        return t.copy();
    }

    static boolean isLegacyItem(NBTTagCompound c) {
        return c.hasKey("id", 8) && c.hasKey("Count", 99) && c.hasKey("Damage", 99);
    }

    static boolean isModernItem(NBTTagCompound c) {
        // 1.12.2's own item compounds always have a top-level Damage; today's never do.
        return c.hasKey("id", 8) && !c.hasKey("Damage", 99) && (c.hasKey("count", 99) || c.hasKey("Count", 99) || c.hasKey("components", 10));
    }

    // ---- items

    /** A 1.12.2 item compound ({@code id Count Damage tag}) as today's view. */
    public static NBTTagCompound itemToModern(NBTTagCompound legacy) {
        NBTTagCompound out = new NBTTagCompound();
        for (String k : legacy.getKeySet()) {
            if (!k.equals("id") && !k.equals("Count") && !k.equals("Damage") && !k.equals("tag")) {
                out.setTag(k, modernize(legacy.getTag(k)));
            }
        }
        ItemStack stack = new ItemStack(legacy);
        String id = legacy.getString("id");
        int damage = legacy.getShort("Damage");
        String modern = stack.isEmpty() ? null : ModernItems.todayName(stack.getItem(), stack.getMetadata());
        out.setString("id", modern != null ? modern : id);
        int count = legacy.getByte("Count");
        out.setByte("Count", (byte) count);
        out.setInteger("count", count);
        NBTTagCompound tag = legacy.hasKey("tag", 10) ? (NBTTagCompound) modernize(legacy.getCompoundTag("tag")) : null;
        boolean damageable = !stack.isEmpty() && stack.isItemStackDamageable();
        if (damageable && damage > 0) {
            if (tag == null) {
                tag = new NBTTagCompound();
            }
            tag.setInteger("Damage", damage);
        }
        if (tag != null) {
            out.setTag("tag", tag);
        }
        NBTTagCompound components = stack.isEmpty()
                ? ItemComponents.get().fromLegacy(legacy.hasKey("tag", 10) ? legacy.getCompoundTag("tag") : null, damage, damageable)
                : ItemComponents.get().read(stack);
        if (!components.isEmpty()) {
            out.setTag("components", components);
        }
        return out;
    }

    /** Today's item compound (any version's form) to 1.12.2's. */
    public static NBTTagCompound itemToLegacy(NBTTagCompound modern) {
        ItemStack stack = stack(modern);
        NBTTagCompound out = stack.writeToNBT(new NBTTagCompound());
        for (String k : modern.getKeySet()) {
            if (!k.equals("id") && !k.equals("Count") && !k.equals("count") && !k.equals("tag") && !k.equals("components")) {
                out.setTag(k, legacify(modern.getTag(k)));
            }
        }
        return out;
    }

    /**
     * 1.12.2's one wooden button, pressure plate and trapdoor for another wood's, which packs give an entity to carry
     * components; EMPTY for anything else.
     */
    private static ItemStack oak(String id) {
        Matcher m = WOODEN.matcher(id);
        return !m.matches() ? ItemStack.EMPTY : ModernItems.stack("minecraft:oak_" + m.group(1));
    }

    private static final Pattern WOODEN = Pattern.compile(
            "(?:minecraft:)?(?:spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|pale_oak|crimson|warped)_(button|pressure_plate|trapdoor)");

    /** A stack from today's item compound: {@code {id, Count, tag}} or {@code {id, count, components}}; EMPTY if unknown. */
    public static ItemStack stack(NBTTagCompound modern) {
        String id = modern.getString("id");
        ItemStack base = ModernItems.stack(id);
        if (base.isEmpty()) {
            Item item = Item.REGISTRY.getObject(ResourceIds.of(id));
            base = item == null ? oak(id) : new ItemStack(item);
            if (base.isEmpty()) {
                return base;
            }
        }
        int count = modern.hasKey("count", 99) ? modern.getInteger("count") : modern.hasKey("Count", 99) ? modern.getByte("Count") : 1;
        base.setCount(Math.max(1, count));
        NBTTagCompound tag = base.hasTagCompound() ? base.getTagCompound().copy() : new NBTTagCompound();
        int[] damage = {base.getItemDamage()};
        if (modern.hasKey("tag", 10)) {
            NBTTagCompound t = (NBTTagCompound) legacify(modern.getCompoundTag("tag"));
            if (t.hasKey("Damage", 99) && base.isItemStackDamageable()) {
                damage[0] = t.getInteger("Damage");
                t.removeTag("Damage");
            }
            if (t.hasKey("display", 10)) {
                NBTTagCompound d = t.getCompoundTag("display");
                if (d.hasKey("Name", 8)) {
                    d.setString("Name", Texts.legacyText(new NBTTagString(d.getString("Name"))));
                }
                if (d.hasKey("Lore", 9)) {
                    NBTTagList lore = d.getTagList("Lore", 8);
                    NBTTagList plain = new NBTTagList();
                    for (int i = 0; i < lore.tagCount(); i++) {
                        plain.appendTag(new NBTTagString(Texts.legacyText(new NBTTagString(lore.getStringTagAt(i)))));
                    }
                    d.setTag("Lore", plain);
                }
            }
            if (t.hasKey("Enchantments", 9) && !t.hasKey("ench")) {
                t.setTag("ench", legacyEnchantList(t.getTagList("Enchantments", 10)));
                t.removeTag("Enchantments");
            }
            tag.merge(t);
        }
        base.setItemDamage(damage[0]);
        base.setTagCompound(tag.isEmpty() ? null : tag);
        if (modern.hasKey("components", 10)) {
            base = ItemComponents.get().apply(base, modern.getCompoundTag("components"));
        }
        return base;
    }

    /** 1.13's {@code Enchantments:[{id:"minecraft:sharpness",lvl:1s}]} to 1.12.2's numeric {@code ench}. */
    static NBTTagList legacyEnchantList(NBTTagList modern) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < modern.tagCount(); i++) {
            NBTTagCompound c = modern.getCompoundTagAt(i);
            Enchantment e = Enchantment.REGISTRY.getObject(
                    ResourceIds.of(ItemComponents.Basic.legacyEnchantment(c.getString("id"))));
            if (e != null) {
                NBTTagCompound l = new NBTTagCompound();
                l.setShort("id", (short) Enchantment.getEnchantmentID(e));
                l.setShort("lvl", c.getShort("lvl"));
                out.appendTag(l);
            }
        }
        return out;
    }

    /** Today's view of a stack, for {@code /data get} of block and item NBT. */
    public static NBTTagCompound itemView(ItemStack stack) {
        return itemToModern(stack.writeToNBT(new NBTTagCompound()));
    }

    /** Block entity NBT: items inside become today's view. */
    public static NBTTagCompound blockToModern(NBTTagCompound raw) {
        return (NBTTagCompound) modernize(raw);
    }

    public static NBTTagCompound blockToLegacy(NBTTagCompound modern) {
        NBTTagCompound out = (NBTTagCompound) legacify(modern);
        if (modern.hasKey("CustomName")) {
            out.setString("CustomName", Texts.legacyText(modern.getTag("CustomName")));
        }
        return out;
    }

    static List<String> keys(NBTTagCompound c) {
        return new ArrayList<String>(c.getKeySet());
    }

    @Nullable
    static Integer intOf(NBTBase t) {
        return t instanceof NBTPrimitive ? ((NBTPrimitive) t).getInt() : null;
    }
}
