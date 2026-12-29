package com.exiledradio.backportcore.selftest.entity;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

import com.exiledradio.backportcore.goat.EntityGoat;
import com.exiledradio.backportcore.goat.Goats;
import com.exiledradio.backportcore.selftest.SelfTestMod;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The goat Core supplies since 1.6.0 ({@code goat/Goats}): registered only for a backport that asks (the self-test mod
 * asks here, as Caves &amp; Cliffs and Wild Update do), under {@code backportcore:goat}; both old names and their 17 sound
 * events become Core's; the saved tags read and write back unchanged. A world saved with either backport's own goat
 * is loaded by those backports' self-tests ({@code goatcarry}) and the release check.
 */
public final class GoatTests {

    /** The self-test mod's goat settings: Caves &amp; Cliffs' defaults. */
    static final Goats.Settings SETTINGS = new Goats.Settings() {
        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public int spawnWeight() {
            return 10;
        }

        @Override
        public String[] spawnBiomes() {
            return new String[] {"minecraft:extreme_hills", "minecraft:smaller_extreme_hills"};
        }

        @Override
        public boolean ramming() {
            return true;
        }
    };

    private GoatTests() {
    }

    /** From the self-test mod's constructor: ask for the goat as a backport does. */
    public static void request() {
        Goats.request(SelfTestMod.MOD_ID, SETTINGS);
    }

    public static void schedule() {
        then(1, "goat", world -> {
            if (!check("goat: registered for the self-test mod that asked", Goats.registered(), Goats.requesters())) {
                return;
            }
            EntityEntry entry = ForgeRegistries.ENTITIES.getValue(Goats.GOAT);
            check("goat: backportcore:goat is the goat class", entry != null && entry.getEntityClass() == EntityGoat.class);
            check("goat: Core's entity id 3", EntityRegistry.instance().lookupModSpawn(EntityGoat.class, false).getModEntityId() == Goats.ENTITY_ID);
            check("goat: spawn egg in the goat's colors", entry != null && entry.getEgg() != null
                    && entry.getEgg().primaryColor == 0xA59B8E && entry.getEgg().secondaryColor == 0x55493E);
            check("goat: the egg is placed as minecraft:goat_spawn_egg (1.21.5 texture and Spawn Eggs order)",
                    "minecraft:goat_spawn_egg".equals(com.exiledradio.backportcore.creative.CreativePlacement.modernEggId(Goats.GOAT)),
                    com.exiledradio.backportcore.creative.CreativePlacement.modernEggId(Goats.GOAT));
            check("goat: translation key entity.backportcore.goat.name", "backportcore.goat".equals(EntityList.getTranslationName(Goats.GOAT)),
                    EntityList.getTranslationName(Goats.GOAT));
            int sounds = 0;
            for (String path : Goats.SOUND_PATHS) {
                SoundEvent s = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("backportcore", path));
                if (s != null && s == Goats.soundEvent(path)) {
                    sounds++;
                }
            }
            check("goat: 17 sound events under backportcore", sounds == 17 && Goats.SOUND_PATHS.size() == 17, sounds);
            check("goat: no older backport's goat in this game", Goats.legacy() == null, Goats.legacy());
            check("goat: the asker's settings are used", Goats.settings() == SETTINGS && Goats.ramming());
            check("goat: no horn snapping without the update that owns horns", Goats.hornSnapping() == null);

            // The old names.
            check("goat: cavesandcliffsbackport:goat becomes Core's", remapEntity(new ResourceLocation("cavesandcliffsbackport", "goat")) == entry);
            check("goat: wildupdatebackport:goat becomes Core's", remapEntity(new ResourceLocation("wildupdatebackport", "goat")) == entry);
            check("goat: another mod's goat is left alone", remapEntity(new ResourceLocation("othermod", "goat")) == null);
            check("goat: another family entity is left alone", remapEntity(new ResourceLocation("cavesandcliffsbackport", "axolotl")) == null);
            int renamed = 0;
            for (String ns : Arrays.asList("cavesandcliffsbackport", "wildupdatebackport")) {
                for (String path : Goats.SOUND_PATHS) {
                    SoundEvent to = remapSound(new ResourceLocation(ns, path));
                    if (to != null && to == Goats.soundEvent(path)) {
                        renamed++;
                    }
                }
            }
            check("goat: both backports' 17 goat sounds become Core's", renamed == 34, renamed);
            check("goat: Wild Update's horn break sound is not the goat's", remapSound(new ResourceLocation("wildupdatebackport", "entity.goat.horn_break")) == null);
            check("goat: Core's own names are not touched while Core's goat is registered", remapEntity(Goats.GOAT) == null);

            // Spawn eggs (P101): an egg's id goes through EntityAliases, which leaves registered and unknown names alone.
            check("goat: P101 applied (spawn eggs follow renamed entities)", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P101")),
                    com.exiledradio.backportcore.asm.Asm.state("P101"));
            net.minecraft.item.ItemStack egg = new net.minecraft.item.ItemStack(net.minecraft.init.Items.SPAWN_EGG);
            net.minecraft.item.ItemMonsterPlacer.applyEntityIdToItemStack(egg, Goats.GOAT);
            check("goat: Core's egg names backportcore:goat", Goats.GOAT.equals(net.minecraft.item.ItemMonsterPlacer.getNamedIdFrom(egg)));
            ResourceLocation unknown = new ResourceLocation("othermod", "goat");
            check("goat: an egg naming no entity is left as it is", unknown.equals(com.exiledradio.backportcore.ownership.EntityAliases.eggId(unknown)));
            check("goat: an id with an egg is left as it is", new ResourceLocation("minecraft", "cow").equals(
                    com.exiledradio.backportcore.ownership.EntityAliases.eggId(new ResourceLocation("minecraft", "cow"))));

            // The saved tags.
            EntityGoat goat = new EntityGoat(world);
            goat.setPosition(0.5D, 200.0D, 0.5D);
            goat.setScreamingGoat(true);
            goat.setHorns(false, true);
            goat.setRamCooldown(1234);
            goat.setJumpCooldown(777);
            NBTTagCompound saved = goat.writeToNBT(new NBTTagCompound());
            check("goat: IsScreamingGoat, HasLeftHorn, HasRightHorn", saved.getBoolean("IsScreamingGoat") && saved.hasKey("HasLeftHorn")
                    && !saved.getBoolean("HasLeftHorn") && saved.getBoolean("HasRightHorn"));
            NBTTagCompound memories = saved.getCompoundTag("Brain").getCompoundTag("memories");
            check("goat: the cooldowns as brain memories", memories.getCompoundTag("minecraft:ram_cooldown_ticks").getInteger("value") == 1234
                    && memories.getCompoundTag("minecraft:long_jump_cooling_down").getInteger("value") == 777, memories);
            NBTTagCompound withId = saved.copy();
            withId.setString("id", Goats.GOAT.toString());
            Entity read = EntityList.createEntityFromNBT(withId, world);
            check("goat: a saved goat loads as Core's", read instanceof EntityGoat);
            if (read instanceof EntityGoat) {
                NBTTagCompound again = read.writeToNBT(new NBTTagCompound());
                check("goat: and saves back tag for tag", again.equals(saved), diff(saved, again));
            }
        });
    }

    /** @return the entry Core's missing-names handler remaps this name to, or null */
    private static EntityEntry remapEntity(ResourceLocation name) {
        IForgeRegistry<EntityEntry> registry = ForgeRegistries.ENTITIES;
        RegistryEvent.MissingMappings.Mapping<EntityEntry> m = new RegistryEvent.MissingMappings.Mapping<EntityEntry>(registry, registry, name, 9999);
        List<RegistryEvent.MissingMappings.Mapping<EntityEntry>> list = new ArrayList<RegistryEvent.MissingMappings.Mapping<EntityEntry>>();
        list.add(m);
        Goats.missingEntities(new RegistryEvent.MissingMappings<EntityEntry>(name, registry, list));
        return m.getAction() == RegistryEvent.MissingMappings.Action.REMAP ? m.getTarget() : null;
    }

    private static SoundEvent remapSound(ResourceLocation name) {
        IForgeRegistry<SoundEvent> registry = ForgeRegistries.SOUND_EVENTS;
        RegistryEvent.MissingMappings.Mapping<SoundEvent> m = new RegistryEvent.MissingMappings.Mapping<SoundEvent>(registry, registry, name, 9999);
        List<RegistryEvent.MissingMappings.Mapping<SoundEvent>> list = new ArrayList<RegistryEvent.MissingMappings.Mapping<SoundEvent>>();
        list.add(m);
        Goats.missingSounds(new RegistryEvent.MissingMappings<SoundEvent>(name, registry, list));
        return m.getAction() == RegistryEvent.MissingMappings.Action.REMAP ? m.getTarget() : null;
    }

    private static String diff(NBTTagCompound a, NBTTagCompound b) {
        StringBuilder out = new StringBuilder();
        for (String key : a.getKeySet()) {
            if (!String.valueOf(a.getTag(key)).equals(String.valueOf(b.getTag(key)))) {
                out.append(key).append(": ").append(a.getTag(key)).append(" -> ").append(b.getTag(key)).append("; ");
            }
        }
        for (String key : b.getKeySet()) {
            if (!a.hasKey(key)) {
                out.append("+").append(key).append("; ");
            }
        }
        return out.toString();
    }
}
