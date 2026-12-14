package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Leaves a mob's saved attributes out that its kind does not have here ({@code attack_damage} on a slime or an iron
 * golem, which hit for a fixed amount in 1.12.2). As in today's game nothing is said about them; 1.12.2 would log
 * each one. A horse's jump strength gets 1.12.2's name.
 */
final class MobAttributes {

    private static final Map<String, Set<String>> KNOWN = new ConcurrentHashMap<String, Set<String>>();

    private MobAttributes() {
    }

    /** For 1.12.2's data of a mob that does not exist yet, by its {@code id}. */
    static void fit(NBTTagCompound legacy) {
        if (legacy.getTagList("Attributes", 10).tagCount() == 0) {
            return;
        }
        Set<String> names = names(legacy.getString("id"));
        if (names != null) {
            fit(legacy, names);
        }
    }

    static void fit(NBTTagCompound legacy, Set<String> names) {
        if (!legacy.hasKey("Attributes", 9)) {
            return;
        }
        NBTTagList list = legacy.getTagList("Attributes", 10);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound a = list.getCompoundTagAt(i);
            if (names.contains("horse.jumpStrength") && a.getString("Name").equals(CoreAttributes.JUMP_STRENGTH.getName())) {
                a.setString("Name", "horse.jumpStrength");
            }
            if (names.contains(a.getString("Name"))) {
                out.appendTag(a);
            }
        }
        legacy.setTag("Attributes", out);
    }

    static Set<String> names(EntityLivingBase mob) {
        Set<String> names = new HashSet<String>();
        for (IAttributeInstance i : mob.getAttributeMap().getAllAttributes()) {
            names.add(i.getAttribute().getName());
        }
        return names;
    }

    /** Null when nothing can be said: no such mob, or no world to make one in. */
    private static Set<String> names(String id) {
        Set<String> known = KNOWN.get(id);
        if (known != null) {
            return known;
        }
        World world = DimensionManager.getWorld(0);
        if (id.isEmpty() || world == null) {
            return null;
        }
        Entity e;
        try {
            e = EntityList.createEntityByIDFromName(new ResourceLocation(id), world);
        } catch (RuntimeException ex) {
            return null;
        }
        if (e == null) {
            return null;
        }
        Set<String> names = e instanceof EntityLivingBase ? names((EntityLivingBase) e) : Collections.<String>emptySet();
        KNOWN.put(id, names);
        return names;
    }
}
