package com.exiledradio.backportcore.predicate;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.registry.MobVariants;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.mcfunction.arg.Slots;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.text.Texts;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.monster.AbstractIllager;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The entity predicate's 1.21-26.x tests: {@code movement}, {@code entity_tags}, {@code slots}, {@code components}
 * (variants and colors) and {@code type_specific/raider}. Called by {@link ModernPredicates}.
 *
 * @since 1.9.0
 */
public final class EntityTests {

    /** Each online player's place at the end of the last tick and how far it moved in it: 1.12.2's server has no motion for players. */
    private static final Map<EntityPlayerMP, double[]> MOVED = new WeakHashMap<EntityPlayerMP, double[]>();

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (event.phase != TickEvent.Phase.END || server == null || server.getPlayerList() == null) {
            return;
        }
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
            double[] d = MOVED.get(p);
            if (d == null) {
                MOVED.put(p, new double[] {p.posX, p.posY, p.posZ, 0, 0, 0});
                continue;
            }
            double x = p.posX - d[0];
            double y = p.posY - d[1];
            double z = p.posZ - d[2];
            // More than 10 blocks in a tick is a teleport.
            boolean jumped = x * x + y * y + z * z > 100;
            d[0] = p.posX;
            d[1] = p.posY;
            d[2] = p.posZ;
            d[3] = jumped ? 0 : x;
            d[4] = jumped ? 0 : y;
            d[5] = jumped ? 0 : z;
        }
    }

    /** Speeds are blocks a second. */
    static boolean movement(JsonObject m, Entity e) {
        double x = e.motionX;
        double y = e.motionY;
        double z = e.motionZ;
        double[] moved = e instanceof EntityPlayerMP ? MOVED.get(e) : null;
        if (moved != null) {
            x = moved[3];
            y = moved[4];
            z = moved[5];
        }
        x *= 20;
        y *= 20;
        z *= 20;
        for (Map.Entry<String, JsonElement> t : m.entrySet()) {
            double have;
            switch (t.getKey()) {
                case "x": have = x; break;
                case "y": have = y; break;
                case "z": have = z; break;
                case "speed": have = Math.sqrt(x * x + y * y + z * z); break;
                case "horizontal_speed": have = Math.sqrt(x * x + z * z); break;
                case "vertical_speed": have = Math.abs(y); break;
                case "fall_distance": have = e.fallDistance; break;
                default:
                    return ModernPredicates.unread("movement " + t.getKey());
            }
            if (!ModernPredicates.within(t.getValue(), (float) have)) {
                return false;
            }
        }
        return true;
    }

    static boolean tags(JsonObject t, Set<String> have) {
        for (Map.Entry<String, JsonElement> e : t.entrySet()) {
            boolean any = false;
            boolean all = true;
            for (JsonElement w : e.getValue().getAsJsonArray()) {
                boolean has = have.contains(w.getAsString());
                any |= has;
                all &= has;
            }
            boolean ok;
            switch (e.getKey()) {
                case "any_of": ok = any; break;
                case "all_of": ok = all; break;
                case "none_of": ok = !any; break;
                default:
                    return ModernPredicates.unread("entity_tags " + e.getKey());
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** Each slot range must hold a matching item in one of its slots. */
    static boolean slots(JsonObject t, Entity entity, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : t.entrySet()) {
            Slots.Range range;
            try {
                range = Slots.range(true).parse(new StringReader(e.getKey()));
            } catch (CommandSyntaxException ex) {
                return ModernPredicates.unread("slots " + e.getKey());
            }
            boolean any = false;
            for (Slots.Slot s : Slots.of(entity, range)) {
                ItemStack stack = s.get();
                any |= ModernLoot.itemMatches(e.getValue().getAsJsonObject(), stack, format);
            }
            if (!any) {
                return false;
            }
        }
        return true;
    }

    static boolean raider(JsonObject t, Entity entity) {
        NBTTagCompound tag = entity.writeToNBT(new NBTTagCompound());
        // Village & Pillage's raiders: PatrolLeader, and the raid's id in Forge's entity data.
        NBTBase id = find(tag, "RaidId");
        boolean raid = id instanceof NBTPrimitive && ((NBTPrimitive) id).getInt() > 0;
        NBTBase leads = find(tag, "RaidLeader");
        boolean captain = tag.getBoolean("PatrolLeader")
                || leads instanceof NBTPrimitive && ((NBTPrimitive) leads).getByte() != 0;
        if (!raid && !tag.hasKey("PatrolLeader") && !(entity instanceof AbstractIllager)
                && !(entity instanceof EntityWitch)) {
            return false;
        }
        return raid == (t.has("has_raid") && t.get("has_raid").getAsBoolean())
                && captain == (t.has("is_captain") && t.get("is_captain").getAsBoolean());
    }

    /** Today's entity components: the variants and colors, read from the mob's NBT. */
    static boolean components(JsonObject t, Entity entity) {
        NBTTagCompound tag = null;
        for (Map.Entry<String, JsonElement> e : t.entrySet()) {
            if (tag == null) {
                tag = EntityNbt.read(entity);
            }
            String name = ModernLoot.name(e.getKey());
            if ("custom_name".equals(name)) {
                if (!entity.hasCustomName() || !Texts.build(e.getValue()).getUnformattedText()
                        .equals(TextFormatting.getTextWithoutFormattingCodes(entity.getCustomNameTag()))) {
                    return false;
                }
                continue;
            }
            String have = component(name, entity, tag);
            if (have == null) {
                return false;
            }
            JsonElement want = e.getValue();
            boolean any = false;
            if (want.isJsonArray()) {
                for (JsonElement w : want.getAsJsonArray()) {
                    any |= same(w.getAsString(), have);
                }
            } else if (want.isJsonPrimitive()) {
                any = same(want.getAsString(), have);
            } else {
                return ModernPredicates.unread("entity component " + name);
            }
            if (!any) {
                return false;
            }
        }
        return true;
    }

    private static boolean same(String want, String have) {
        return new ResourceLocation(want).equals(new ResourceLocation(have));
    }

    private static final String[] RABBITS = {"brown", "white", "black", "white_splotched", "gold", "salt"};
    private static final String[] PARROTS = {"red_blue", "blue", "green", "yellow_blue", "gray"};
    private static final String[] LLAMAS = {"creamy", "white", "brown", "gray"};
    private static final String[] HORSES = {"white", "creamy", "chestnut", "brown", "black", "gray", "dark_brown"};
    private static final String[] AXOLOTLS = {"lucy", "wild", "gold", "cyan", "blue"};

    @Nullable
    private static String component(String name, Entity entity, NBTTagCompound tag) {
        int slash = name.indexOf('/');
        if (slash < 0) {
            ModernPredicates.unread("entity component " + name);
            return null;
        }
        // "cow/variant" is only a cow's.
        String mob = name.substring(0, slash);
        ResourceLocation key = EntityList.getKey(entity);
        String path = key == null ? "" : key.getPath();
        boolean own = path.equals(mob) || mob.equals("llama") && path.contains("llama") || mob.equals("villager") && path.contains("villager");
        if (!own) {
            return null;
        }
        switch (name) {
            case "rabbit/variant":
                return tag.getInteger("RabbitType") == 99 ? "evil" : at(RABBITS, tag.getInteger("RabbitType"));
            case "parrot/variant":
                return at(PARROTS, tag.getInteger("Variant"));
            case "llama/variant":
                return at(LLAMAS, tag.getInteger("Variant"));
            case "horse/variant":
                return at(HORSES, tag.getInteger("Variant") & 255);
            case "axolotl/variant":
                return at(AXOLOTLS, tag.getInteger("Variant"));
            case "fox/variant":
            case "mooshroom/variant":
                return tag.hasKey("Type", 8) ? tag.getString("Type") : "red";
            case "sheep/color":
            case "shulker/color":
                return EnumDyeColor.byMetadata(tag.getByte("Color")).getName().replace("silver", "light_gray");
            case "wolf/collar":
                return EnumDyeColor.byDyeDamage(tag.getByte("CollarColor")).getName().replace("silver", "light_gray");
            case "cat/collar":
                return EnumDyeColor.byMetadata(tag.getByte("CollarColor")).getName().replace("silver", "light_gray");
            case "villager/variant":
                return tag.getCompoundTag("VillagerData").hasKey("type", 8) ? tag.getCompoundTag("VillagerData").getString("type") : "plains";
            case "cat/variant":
                if (tag.hasKey("CatType", 99)) {
                    return MobVariants.byInt(MobVariants.Kind.CAT, tag.getInteger("CatType"));
                }
                break;
            default:
                break;
        }
        if (name.endsWith("/variant")) {
            // The owner's string, on the mob or in its Forge entity data; a mob without one is the plain kind.
            NBTBase v = find(tag, "variant");
            if (v instanceof NBTTagString) {
                return ((NBTTagString) v).getString();
            }
            return mob.equals("wolf") ? "pale" : "temperate";
        }
        ModernPredicates.unread("entity component " + name);
        return null;
    }

    @Nullable
    private static String at(String[] names, int i) {
        return i >= 0 && i < names.length ? names[i] : null;
    }

    /** A key on the mob itself, else in what Forge saves with it. */
    @Nullable
    private static NBTBase find(NBTTagCompound tag, String key) {
        if (tag.hasKey(key)) {
            return tag.getTag(key);
        }
        for (String outer : new String[] {"ForgeData", "ForgeCaps"}) {
            NBTTagCompound data = tag.getCompoundTag(outer);
            if (data.hasKey(key)) {
                return data.getTag(key);
            }
            for (String inner : data.getKeySet()) {
                if (data.getCompoundTag(inner).hasKey(key)) {
                    return data.getCompoundTag(inner).getTag(key);
                }
            }
        }
        return null;
    }
}
