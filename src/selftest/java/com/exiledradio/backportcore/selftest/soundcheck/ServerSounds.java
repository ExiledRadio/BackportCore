package com.exiledradio.backportcore.selftest.soundcheck;

import com.exiledradio.backportcore.sound.ModernSounds;

import com.mojang.authlib.GameProfile;

import net.minecraft.block.BlockPressurePlateWeighted;
import net.minecraft.block.BlockStoneSlab;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityEvoker;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntityPolarBear;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.entity.monster.EntityVindicator;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.passive.EntityZombieHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.soundcheck.SoundCheckMod.check;
import static com.exiledradio.backportcore.selftest.soundcheck.SoundCheckMod.has;

/** The changes made in code, through the game's own methods: what the server sends, with the newer sounds on and off. */
final class ServerSounds {

    /** One sound the world was told to send. */
    private static final class Heard {
        final EntityPlayer except;
        final String sound;
        final SoundCategory category;
        final float volume;
        final float pitch;

        Heard(EntityPlayer except, SoundEvent sound, SoundCategory category, float volume, float pitch) {
            this.except = except;
            this.sound = sound.getRegistryName().toString();
            this.category = category;
            this.volume = volume;
            this.pitch = pitch;
        }

        @Override
        public String toString() {
            return this.sound + " " + this.category + " v" + this.volume + " p" + this.pitch;
        }
    }

    private static final List<Heard> HEARD = new ArrayList<Heard>();

    /** Java's dynamic proxy would do, but a world calls this interface by its SRG names only after reobfuscation. */
    private static final class Ears implements net.minecraft.world.IWorldEventListener {
        @Override
        public void playSoundToAllNearExcept(EntityPlayer player, SoundEvent sound, SoundCategory category, double x, double y, double z,
                                             float volume, float pitch) {
            HEARD.add(new Heard(player, sound, category, volume, pitch));
        }

        @Override
        public void notifyBlockUpdate(World worldIn, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        }

        @Override
        public void notifyLightSet(BlockPos pos) {
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        }

        @Override
        public void playRecord(SoundEvent soundIn, BlockPos pos) {
        }

        @Override
        public void spawnParticle(int id, boolean ignoreRange, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... p) {
        }

        @Override
        public void spawnParticle(int id, boolean ignoreRange, boolean min, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed,
                                  int... p) {
        }

        @Override
        public void onEntityAdded(Entity entityIn) {
        }

        @Override
        public void onEntityRemoved(Entity entityIn) {
        }

        @Override
        public void broadcastSound(int soundID, BlockPos pos, int data) {
        }

        @Override
        public void playEvent(EntityPlayer player, int type, BlockPos blockPosIn, int data) {
        }

        @Override
        public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        }
    }

    /** A player whose packets are kept. */
    private static final class Listener {
        final EntityPlayerMP player;
        int thunder;
        float volume;

        Listener(WorldServer world, String name, double x, double z) {
            this.player = new EntityPlayerMP(world.getMinecraftServer(), world, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name),
                    new PlayerInteractionManager(world));
            this.player.connection = new NetHandlerPlayServer(world.getMinecraftServer(), new NetworkManager(EnumPacketDirection.SERVERBOUND), this.player) {
                @Override
                public void sendPacket(Packet<?> packet) {
                    // The packet's getters are client-only: read what it would send instead.
                    if (packet instanceof SPacketSoundEffect) {
                        net.minecraft.network.PacketBuffer buf = new net.minecraft.network.PacketBuffer(io.netty.buffer.Unpooled.buffer());
                        try {
                            ((SPacketSoundEffect) packet).writePacketData(buf);
                        } catch (java.io.IOException e) {
                            return;
                        }
                        int sound = buf.readVarInt();
                        buf.readVarInt(); // category
                        buf.readInt();
                        buf.readInt();
                        buf.readInt();
                        float volume = buf.readFloat();
                        if (net.minecraft.util.SoundEvent.REGISTRY.getObjectById(sound) == SoundEvents.ENTITY_LIGHTNING_THUNDER) {
                            Listener.this.thunder++;
                            Listener.this.volume = volume;
                        }
                    }
                }
            };
            this.player.setPosition(x, 200.0D, z);
        }

        void join(WorldServer world) {
            world.playerEntities.add(this.player);
            world.getMinecraftServer().getPlayerList().getPlayers().add(this.player);
        }

        void leave(WorldServer world) {
            world.playerEntities.remove(this.player);
            world.getMinecraftServer().getPlayerList().getPlayers().remove(this.player);
        }
    }

    private final WorldServer world;
    private final boolean on;
    private final Listener me;

    private ServerSounds(WorldServer world, boolean on, Listener me) {
        this.world = world;
        this.on = on;
        this.me = me;
    }

    static void run(MinecraftServer server) {
        rules();
        WorldServer world = server.getWorld(0);
        Ears ears = new Ears();
        world.addEventListener(ears);
        Listener me = new Listener(world, "SoundChecker", 8.5D, 8.5D);
        me.player.interactionManager.setGameType(GameType.SURVIVAL);
        me.join(world);
        try {
            for (boolean on : new boolean[] {true, false, true}) {
                SoundCheckMod.sounds(on);
                new ServerSounds(world, on, me).all();
            }
        } catch (Exception e) {
            SoundCheckMod.LOG.error("SOUNDCHECK server checks stopped", e);
            check("server checks ran to the end", false, e);
        } finally {
            me.leave(world);
            world.removeEventListener(ears);
            SoundCheckMod.sounds(true);
        }
    }

    /** Two versions change one sound: the newer wins, whichever mod loaded first. (An event vanilla does not have.) */
    private static void rules() {
        String event = "backportcore.soundcheck";
        boolean[] setting = {true};
        ModernSounds.version("26.1").volume(0.6F, event);
        ModernSounds.version("1.21.11").volume(0.5F, event).distance(12, event);
        ModernSounds.version("1.13").distance(8, event).entries(event, ModernSounds.entry("a"), ModernSounds.entry("b", 0.9F, 1.1F, 2));
        ModernSounds.version("26.4").when(() -> setting[0]).volume(0.1F, event);
        List<ModernSounds.Entry> old = java.util.Collections.singletonList(ModernSounds.entry("c"));
        check("newest of the settings that are on wins", ModernSounds.entries(event, old).toString().equals(
                "[minecraft:a v0.1 p1.0 w1 d12, minecraft:b v0.1 p1.1 w2 d12]"), ModernSounds.entries(event, old));
        setting[0] = false;
        check("the next newest wins, whatever the order of loading", ModernSounds.entries(event, old).toString().equals(
                "[minecraft:a v0.6 p1.0 w1 d12, minecraft:b v0.6 p1.1 w2 d12]"), ModernSounds.entries(event, old));
        SoundCheckMod.sounds(false);
        check("switched off nothing is changed", ModernSounds.entries(event, old).equals(old) && ModernSounds.changedEvents().isEmpty()
                && ModernSounds.fileGains().isEmpty() && ModernSounds.categories().isEmpty(), ModernSounds.changedEvents());
        SoundCheckMod.sounds(true);
    }

    private void is(String what, boolean ok, Object detail) {
        check((this.on ? "on: " : "off: ") + what, ok, detail);
    }

    private <E extends Entity> E at(E e) {
        e.setPosition(8.5D, 200.0D, 8.5D);
        return e;
    }

    /** The sound the action made, if it made exactly one of these. */
    private static Heard only(String part) {
        Heard found = null;
        for (Heard h : HEARD) {
            if (h.sound.contains(part)) {
                if (found != null) {
                    return null;
                }
                found = h;
            }
        }
        return found;
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 1.0E-4F;
    }

    private void all() throws Exception {
        thunder();
        splash();
        cats();
        mobs();
        blocks();
        hands();
        sliders();
    }

    private void thunder() {
        boolean cut = this.on && has("cc");
        int before = this.world.getMinecraftServer().getPlayerList().getViewDistance();
        // Distances from the bolt, level; the players are 100 blocks higher than it, which does not count.
        for (int[] c : new int[][] {{20, 255, 1}, {20, 257, 0}, {20, 1000, 0}, {10, 159, 1}, {10, 161, 0}}) {
            this.world.getMinecraftServer().getPlayerList().setViewDistance(c[0]);
            Listener far = new Listener(this.world, "Far" + c[1], c[1] + 0.0D, 0.0D);
            far.join(this.world);
            EntityLightningBolt bolt = new EntityLightningBolt(this.world, 0.0D, 100.0D, 0.0D, true);
            bolt.onUpdate();
            far.leave(this.world);
            int want = cut ? c[2] : 1;
            is("thunder " + c[1] + " blocks away with view distance " + c[0] + (want == 1 ? " is heard, at full volume" : " is not heard"),
                    far.thunder == want && (want == 0 || far.volume == 10000.0F), far.thunder + " packets, volume " + far.volume);
        }
        this.world.getMinecraftServer().getPlayerList().setViewDistance(before);
    }

    private void splash() {
        for (float v : new float[] {0.2F, 0.25F, 0.8F}) {
            HEARD.clear();
            this.me.player.playSound(SoundEvents.ENTITY_PLAYER_SPLASH, v, 1.0F);
            boolean fast = this.on && has("ua") && v >= 0.25F;
            Heard h = only("splash");
            is("a splash at " + v + " is the " + (fast ? "big" : "usual") + " one",
                    h != null && h.sound.equals(fast ? "updateaquaticbackport:entity.player.splash.high_speed" : "minecraft:entity.player.splash") && near(h.volume, v), HEARD);
        }
    }

    private void cats() {
        float want = this.on && has("vp") ? 1.0F : 0.4F;
        List<EntityLiving> cats = new ArrayList<EntityLiving>();
        EntityOcelot ocelot = at(new EntityOcelot(this.world));
        ocelot.setTamed(true);
        cats.add(ocelot);
        if (has("vp")) {
            Entity cat = EntityList.createEntityByIDFromName(new ResourceLocation("villagerbackport", "cat"), this.world);
            is("Village & Pillage's cat exists", cat instanceof EntityTameable, cat);
            if (cat instanceof EntityTameable) {
                ((EntityTameable) cat).setTamed(true);
                cats.add(at((EntityTameable) cat));
            }
        }
        for (EntityLiving cat : cats) {
            HEARD.clear();
            cat.playLivingSound();
            Heard h = only("entity.cat.");
            is(cat.getClass().getSimpleName() + " meows at " + want, h != null && near(h.volume, want), HEARD);
            HEARD.clear();
            cat.playSound(SoundEvents.ENTITY_CAT_HISS, 0.4F, 1.0F);
            h = only("entity.cat.hiss");
            is(cat.getClass().getSimpleName() + " hisses at " + want, h != null && near(h.volume, want), HEARD);
            HEARD.clear();
            cat.playSound(SoundEvents.ENTITY_CAT_PURR, 0.75F, 1.0F);
            h = only("entity.cat.purr");
            is("a sound with a volume of its own keeps it", h != null && near(h.volume, 0.75F), HEARD);
        }
    }

    private void mobs() throws Exception {
        boolean nu = this.on && has("nu");
        EntitySlime slime = at(new EntitySlime(this.world));
        HEARD.clear();
        slime.playSound(SoundEvents.ENTITY_SMALL_SLIME_JUMP, 0.4F, 0.8F);
        Heard h = only("small_slime.jump");
        is("the smallest slime jumps at pitch " + (nu ? 1.4F : 0.8F), h != null && near(h.pitch, nu ? 1.4F : 0.8F), HEARD);
        EntityMagmaCube cube = at(new EntityMagmaCube(this.world));
        HEARD.clear();
        cube.playSound(SoundEvents.ENTITY_MAGMACUBE_JUMP, 0.4F, 0.8F);
        h = only("magmacube.jump");
        is("the smallest magma cube jumps at pitch " + (nu ? 1.4F : 0.8F), h != null && near(h.pitch, nu ? 1.4F : 0.8F), HEARD);
        HEARD.clear();
        cube.playSound(SoundEvents.ENTITY_MAGMACUBE_JUMP, 0.8F, 0.8F);
        h = only("magmacube.jump");
        is("a bigger magma cube jumps at pitch 0.8", h != null && near(h.pitch, 0.8F), HEARD);

        EntitySnowman golem = at(new EntitySnowman(this.world));
        EntityZombie target = at(new EntityZombie(this.world));
        float lo = 9.0F;
        float hi = 0.0F;
        for (int i = 0; i < 50; i++) {
            HEARD.clear();
            golem.attackEntityWithRangedAttack(target, 1.0F);
            h = only("snowman.shoot");
            lo = h == null ? -1.0F : Math.min(lo, h.pitch);
            hi = h == null ? 99.0F : Math.max(hi, h.pitch);
        }
        // 1 / (0.8 to 1.2), times 0.4 in 1.16.
        float f = nu ? 0.4F : 1.0F;
        is("a snow golem throws at pitch " + f / 1.2F + " to " + f / 0.8F, lo >= f / 1.2F - 0.001F && hi <= f / 0.8F + 0.001F && hi > lo, lo + " to " + hi);

        EntityPolarBear bear = at(new EntityPolarBear(this.world));
        Method warn = ReflectionHelper.findMethod(EntityPolarBear.class, "playWarningSound", "func_189796_de");
        java.util.Set<Float> pitches = new java.util.TreeSet<Float>();
        for (int i = 0; i < 50; i++) {
            ReflectionHelper.setPrivateValue(EntityPolarBear.class, bear, 0, "warningSoundTicks", "field_189797_bB");
            HEARD.clear();
            warn.invoke(bear);
            h = only("polar_bear.warning");
            pitches.add(h == null ? -1.0F : h.pitch);
        }
        boolean vp = this.on && has("vp");
        is("a polar bear's warning " + (vp ? "varies between 0.8 and 1.2" : "is always at pitch 1"),
                vp ? pitches.size() > 20 && ((java.util.TreeSet<Float>) pitches).first() >= 0.8F && ((java.util.TreeSet<Float>) pitches).last() <= 1.2F
                        : pitches.size() == 1 && pitches.contains(1.0F), pitches.size() + " pitches");

        if (has("vp")) {
            Method cheer = Class.forName("com.exiledradio.villagerbackport.mechanics.VanillaSounds").getMethod("celebrate", EntityLiving.class);
            for (Object[] c : new Object[][] {{new EntityEvoker(this.world), "evoker", "evocation_illager"},
                    {new EntityVindicator(this.world), "vindicator", "vindication_illager"}, {new EntityWitch(this.world), "witch", "witch"}}) {
                HEARD.clear();
                cheer.invoke(null, at((EntityLiving) c[0]));
                String want = this.on ? "villagerbackport:entity." + c[1] + ".celebrate" : "minecraft:entity." + c[2] + ".ambient";
                is("a winning raid's " + c[1] + " plays " + want, HEARD.size() == 1 && HEARD.get(0).sound.equals(want), HEARD);
            }
        }

        boolean tr = this.on && has("tr");
        EntityZombieHorse horse = at(new EntityZombieHorse(this.world));
        HEARD.clear();
        horse.makeMad();
        is("an angry zombie horse " + (tr ? "neighs" : "is silent"), tr ? only("trickytrialsbackport:entity.zombie_horse.angry") != null && HEARD.size() == 1
                : HEARD.isEmpty(), HEARD);

        HEARD.clear();
        EntityZombie hurt = at(new EntityZombie(this.world));
        DamageSource thorns = DamageSource.causeThornsDamage(this.me.player);
        hurt.attackEntityFrom(thorns, 1.0F);
        h = only("enchant.thorns.hit");
        is("Thorns hitting a mob back " + (tr ? "is heard: HOSTILE, volume 1, pitch 1" : "is not heard"), tr ? h != null && h.except == null
                && h.category == SoundCategory.HOSTILE && h.volume == 1.0F && h.pitch == 1.0F : only("thorns") == null, HEARD);
        HEARD.clear();
        hurt.hurtResistantTime--;
        hurt.attackEntityFrom(thorns, 2.0F);
        is("more Thorns damage within the moment of safety is silent", only("thorns") == null, HEARD);
        HEARD.clear();
        hurt = at(new EntityZombie(this.world));
        hurt.attackEntityFrom(DamageSource.causePlayerDamage(this.me.player), 1.0F);
        is("a plain hit has no Thorns sound", only("thorns") == null, HEARD);
        HEARD.clear();
        this.me.player.hurtResistantTime = this.me.player.maxHurtResistantTime;
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(this.me.player, thorns, 1.0F));
        h = only("enchant.thorns.hit");
        is("Thorns hitting a player back " + (tr ? "is sent to the others (the player's own client plays it)" : "is left to 1.12.2"),
                tr ? h != null && h.except == this.me.player && h.category == SoundCategory.PLAYERS : h == null, HEARD);
        this.me.player.hurtResistantTime = 0;
    }

    private void blocks() throws Exception {
        BlockPos pos = new BlockPos(8, 200, 8);
        boolean tt = this.on && has("tt");
        for (Object[] c : new Object[][] {{Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, "gold"}, {Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, "iron"}}) {
            BlockPressurePlateWeighted plate = (BlockPressurePlateWeighted) c[0];
            for (boolean press : new boolean[] {true, false}) {
                Method m = press ? ReflectionHelper.findMethod(BlockPressurePlateWeighted.class, "playClickOnSound", "func_185507_b", World.class, BlockPos.class)
                        : ReflectionHelper.findMethod(BlockPressurePlateWeighted.class, "playClickOffSound", "func_185508_c", World.class, BlockPos.class);
                HEARD.clear();
                m.invoke(plate, this.world, pos);
                float want = press ? tt ? 0.75F : 0.9F : tt ? 0.65F : 0.75F;
                is("the " + c[1] + " pressure plate clicks " + (press ? "on" : "off") + " at pitch " + want,
                        HEARD.size() == 1 && near(HEARD.get(0).pitch, want) && near(HEARD.get(0).volume, 0.3F), HEARD);
            }
            SoundType type = plate.getSoundType();
            // Tricky Trials' iron sounds are a setting of their own, not part of this switch.
            boolean iron = plate == Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE && has("tr");
            is("the " + c[1] + " pressure plate sounds as " + (iron ? "Tricky Trials' iron" : tt ? "metal" : "wood"),
                    iron ? type.getBreakSound().getRegistryName().toString().equals("trickytrialsbackport:block.iron.break") : type == (tt ? SoundType.METAL : SoundType.WOOD),
                    type.getBreakSound().getRegistryName());
        }

        boolean nu = this.on && has("nu");
        IBlockState brick = Blocks.STONE_SLAB.getDefaultState().withProperty(BlockStoneSlab.VARIANT, BlockStoneSlab.EnumType.NETHERBRICK);
        IBlockState doubled = Blocks.DOUBLE_STONE_SLAB.getDefaultState().withProperty(BlockStoneSlab.VARIANT, BlockStoneSlab.EnumType.NETHERBRICK);
        for (IBlockState s : new IBlockState[] {brick, doubled, Blocks.STONE_SLAB.getDefaultState()}) {
            boolean nether = nu && s.getValue(BlockStoneSlab.VARIANT) == BlockStoneSlab.EnumType.NETHERBRICK;
            SoundType type = s.getBlock().getSoundType(s, this.world, pos, null);
            is(s + " sounds as " + (nether ? "nether bricks" : "stone"),
                    nether ? type.getBreakSound().getRegistryName().toString().equals("netherupdatebackport:block.nether_bricks.break") : type == SoundType.STONE,
                    type.getBreakSound().getRegistryName());
        }
    }

    private void hands() {
        EntityPlayerMP p = this.me.player;
        boolean cc = this.on && has("cc");
        boolean tr = this.on && has("tr");
        boolean gd = this.on && has("gd");

        BlockPos grass = new BlockPos(8, 200, 8);
        this.world.setBlockState(grass, Blocks.GRASS.getDefaultState());
        ItemStack meal = new ItemStack(Items.DYE, 4, EnumDyeColor.WHITE.getDyeDamage());
        p.setHeldItem(EnumHand.MAIN_HAND, meal);
        HEARD.clear();
        meal.onItemUse(p, this.world, grass, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
        Heard h = only("item.bone_meal.use");
        is("bone meal on grass " + (cc ? "crinkles" : "is silent"), meal.getCount() == 3 && (cc ? h != null && h.category == SoundCategory.BLOCKS
                && h.volume == 1.0F && h.pitch == 1.0F : h == null), HEARD);
        HEARD.clear();
        this.world.playEvent(2005, grass, 0);
        is("bees' and turtle eggs' growth particles stay silent", only("bone_meal") == null, HEARD);
        this.world.setBlockState(grass, Blocks.STONE.getDefaultState());
        HEARD.clear();
        meal.onItemUse(p, this.world, grass, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
        is("bone meal on stone is silent", only("bone_meal") == null, HEARD);
        this.world.setBlockToAir(grass);

        EntitySheep sheep = at(new EntitySheep(this.world));
        sheep.setFleeceColor(EnumDyeColor.WHITE);
        for (int i = 0; i < 2; i++) {
            p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.DYE, 4, EnumDyeColor.LIME.getDyeDamage()));
            HEARD.clear();
            p.interactOn(sheep, EnumHand.MAIN_HAND);
            h = only("item.dye.use");
            boolean want = cc && i == 0;
            is(i == 0 ? "dyeing a sheep " + (cc ? "has a sound" : "is silent") : "dyeing it the same color again is silent", sheep.getFleeceColor() == EnumDyeColor.LIME
                    && (want ? h != null && h.category == SoundCategory.PLAYERS && h.volume == 1.0F : only("item.dye") == null), HEARD);
        }

        List<EntityTameable> pets = new ArrayList<EntityTameable>();
        pets.add(at(new EntityWolf(this.world)));
        if (has("vp")) {
            pets.add(at((EntityTameable) EntityList.createEntityByIDFromName(new ResourceLocation("villagerbackport", "cat"), this.world)));
        }
        for (EntityTameable pet : pets) {
            pet.setTamed(true);
            pet.setOwnerId(p.getUniqueID());
            for (int i = 0; i < 2; i++) {
                p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.DYE, 4, EnumDyeColor.LIME.getDyeDamage()));
                HEARD.clear();
                p.interactOn(pet, EnumHand.MAIN_HAND);
                h = only("item.dye.use");
                boolean want = gd && i == 0;
                is(pet.getClass().getSimpleName() + (i == 0 ? "'s collar dyed " + (gd ? "has a sound" : "is silent") : "'s collar, same color again, is silent"),
                        want ? h != null && h.category == SoundCategory.PLAYERS && h.volume == 1.0F : only("item.dye") == null, HEARD);
            }
        }

        p.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        EntityPig pig = at(new EntityPig(this.world));
        pig.setLeashHolder(p, false);
        HEARD.clear();
        p.interactOn(pig, EnumHand.MAIN_HAND);
        is("taking a lead off " + (tr ? "has a sound" : "is silent"), !pig.getLeashed() && (tr ? only("trickytrialsbackport:item.lead.untied") != null
                : only("lead") == null), HEARD);
        EntityLeashKnot knot = new EntityLeashKnot(this.world, new BlockPos(8, 200, 8));
        HEARD.clear();
        knot.onBroken(null);
        String want = tr ? "trickytrialsbackport:item.lead.untied" : "minecraft:entity.leashknot.break";
        is("breaking a lead knot plays " + want, HEARD.size() == 1 && HEARD.get(0).sound.equals(want), HEARD);

        HEARD.clear();
        // ItemEnderEye's own call; a throw needs a stronghold.
        this.world.playSound(null, 8.5D, 200.0D, 8.5D, SoundEvents.ENTITY_ENDEREYE_LAUNCH, SoundCategory.NEUTRAL, 0.5F, 0.4F);
        is("a thrown eye of ender plays at " + (tr ? 1.0F : 0.5F), HEARD.size() == 1 && near(HEARD.get(0).volume, tr ? 1.0F : 0.5F), HEARD);
    }

    private void sliders() {
        for (Entity e : new Entity[] {new EntityItem(this.world), new EntityXPOrb(this.world)}) {
            SoundCategory was = e instanceof EntityItem || e instanceof EntityXPOrb ? SoundCategory.NEUTRAL : null;
            SoundCategory want = this.on && has("cc") ? SoundCategory.AMBIENT : was;
            is(e.getClass().getSimpleName() + " sounds on the " + want + " slider", e.getSoundCategory() == want, e.getSoundCategory());
        }
        for (Entity e : new Entity[] {new EntitySlime(this.world), new EntityMagmaCube(this.world)}) {
            SoundCategory want = this.on && has("tt") ? SoundCategory.HOSTILE : SoundCategory.NEUTRAL;
            is(e.getClass().getSimpleName() + " sounds on the " + want + " slider", e.getSoundCategory() == want, e.getSoundCategory());
        }
    }
}
