package com.exiledradio.backportcore.selftest.entity;

import com.exiledradio.backportcore.attachment.AttachmentHolder;
import com.exiledradio.backportcore.attachment.AttachmentSync;
import com.exiledradio.backportcore.attachment.AttachmentType;
import com.exiledradio.backportcore.attachment.Attachments;
import com.exiledradio.backportcore.attachment.NbtCodec;
import com.exiledradio.backportcore.attachment.SyncMode;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.mojang.authlib.GameProfile;

import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.WorldCapabilityData;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Core 1.6.0's data attachments ({@code attachment/}): defaults, save and load on entities, tile entities, chunks and
 * worlds, saved values of unregistered types kept, death and End clones, and the sync queue. The client half is
 * {@code ClientAttachmentTests}.
 */
public final class AttachmentTests {

    public static final AttachmentType<Integer> POINTS = Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "points"),
            AttachmentType.ofInt(7).copyOnDeath().sync(SyncMode.TRACKING));
    public static final AttachmentType<Boolean> SECRET = Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "secret"),
            AttachmentType.ofBoolean(false).sync(SyncMode.OWNER));
    static final AttachmentType<String> LOST = Attachments.register(SelfTestMod.MOD_ID + ":lost",
            AttachmentType.ofString("none"));
    static final AttachmentType<List<String>> NAMES = Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "names"),
            AttachmentType.ofList(NbtCodec.STRING).copyOnDeath());
    public static final AttachmentType<BlockPos> HOME = Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "home"),
            AttachmentType.builder(() -> BlockPos.ORIGIN, NbtCodec.BLOCK_POS));
    static final AttachmentType<NBTTagCompound> EXTRA = Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "extra"),
            AttachmentType.ofNbt().sync(SyncMode.TRACKING));
    public static final AttachmentType<String> REGION = Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "region"),
            AttachmentType.ofString("").sync(SyncMode.TRACKING));

    private AttachmentTests() {
    }

    /** Loads the class, so both sides register the types in pre-init. */
    public static void preInit() {
    }

    private static BlockPos area(WorldServer world) {
        BlockPos s = world.getSpawnPoint();
        return new BlockPos(s.getX() - 400, 200, s.getZ() + 400);
    }

    private static NBTTagCompound caps(NBTTagCompound saved) {
        return saved.getCompoundTag("ForgeCaps").getCompoundTag(Attachments.KEY.toString());
    }

    public static void schedule() {
        then(1, "attachments: entity", world -> {
            BlockPos at = area(world);
            world.getChunk(at);
            EntityPig pig = new EntityPig(world);
            pig.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            AttachmentHolder h = Attachments.holder(pig);
            check("attachments: every entity has a holder", h != null && Attachments.holder(world) != null
                    && Attachments.holder(world.getChunk(at)) != null);
            check("attachments: an item stack is not a holder", Attachments.holder(new ItemStack(Items.APPLE)) == null);
            check("attachments: nothing set, has() is false", !POINTS.has(pig) && POINTS.getExisting(pig) == null);
            check("attachments: get() gives the default", POINTS.get(pig) == 7, POINTS.get(pig));
            check("attachments: set() returns the old value", POINTS.set(pig, 42) == 7 && POINTS.get(pig) == 42);
            check("attachments: update()", POINTS.update(pig, v -> v + 1) == 43 && Attachments.get(pig, POINTS) == 43);
            NAMES.get(pig).add("alex");
            NAMES.get(pig).add("sam");
            HOME.set(pig, new BlockPos(1, 2, 3));
            EXTRA.get(pig).setInteger("k", 5);
            LOST.set(pig, "here");
            check("attachments: remove() gives the value back, then the default", "here".equals(LOST.remove(pig))
                    && !LOST.has(pig) && "none".equals(LOST.get(pig)));
            LOST.remove(pig);

            NBTTagCompound saved = pig.writeToNBT(new NBTTagCompound());
            NBTTagCompound ours = caps(saved);
            check("attachments: saved under ForgeCaps/backportcore:attachments", ours.getInteger(SelfTestMod.MOD_ID + ":points") == 43
                    && !ours.hasKey(SelfTestMod.MOD_ID + ":lost"), ours);
            // A value of a type nobody registers (its mod removed), and a value of the wrong tag type.
            ours.setString("gone:thing", "kept");
            ours.setString(SelfTestMod.MOD_ID + ":secret", "not a byte");
            EntityPig loaded = new EntityPig(world);
            loaded.readFromNBT(saved);
            check("attachments: entity round trip (int, list, pos, nbt)", POINTS.get(loaded) == 43
                    && Arrays.asList("alex", "sam").equals(NAMES.get(loaded)) && new BlockPos(1, 2, 3).equals(HOME.get(loaded))
                    && EXTRA.get(loaded).getInteger("k") == 5, POINTS.get(loaded) + " " + NAMES.get(loaded) + " " + HOME.get(loaded));
            check("attachments: a bad saved tag reads as the default", !SECRET.get(loaded));
            NBTTagCompound again = caps(loaded.writeToNBT(new NBTTagCompound()));
            check("attachments: an unregistered type's value is kept", "kept".equals(again.getString("gone:thing"))
                    && Attachments.holder(loaded).ids().contains(new ResourceLocation("gone", "thing")), again);
            check("attachments: a late read still finds the saved value", again.getInteger(SelfTestMod.MOD_ID + ":points") == 43);

            boolean threw = false;
            try {
                AttachmentType.ofInt(0).build().get(pig);
            } catch (IllegalStateException e) {
                threw = true;
            }
            check("attachments: an unregistered type throws", threw);
            threw = false;
            try {
                Attachments.register(new ResourceLocation(SelfTestMod.MOD_ID, "points"), AttachmentType.ofInt(1));
            } catch (IllegalStateException e) {
                threw = true;
            }
            check("attachments: an id registers once", threw);
        });

        then(1, "attachments: tile entity and chunk", world -> {
            BlockPos at = area(world).down(100);
            world.setBlockState(at, Blocks.CHEST.getDefaultState());
            TileEntity te = world.getTileEntity(at);
            Chunk chunk = world.getChunk(at);
            chunk.setModified(false);
            REGION.set(te, "chest");
            check("attachments: setting on a tile entity marks its chunk", chunk.needsSaving(false));
            TileEntityChest loaded = new TileEntityChest();
            loaded.readFromNBT(te.writeToNBT(new NBTTagCompound()));
            check("attachments: tile entity round trip", "chest".equals(REGION.get(loaded)), REGION.get(loaded));

            chunk.setModified(false);
            REGION.set(chunk, "north");
            NAMES.get(chunk).add("a");
            check("attachments: setting on a chunk marks it for saving", chunk.needsSaving(false));
            NBTTagCompound saved = chunk.getCapabilities().serializeNBT();
            Chunk fresh = new Chunk(world, chunk.x + 1000, chunk.z);
            fresh.getCapabilities().deserializeNBT(saved);
            check("attachments: chunk round trip", "north".equals(REGION.get(fresh)) && NAMES.get(fresh).size() == 1, saved);
            REGION.remove(te);
            world.setBlockToAir(at);
        });

        then(1, "attachments: world", world -> {
            REGION.set(world, "overworld");
            WorldCapabilityData data = (WorldCapabilityData) world.getPerWorldStorage().getOrLoadData(WorldCapabilityData.class, WorldCapabilityData.ID);
            NBTTagCompound saved = data == null ? new NBTTagCompound() : data.writeToNBT(new NBTTagCompound());
            check("attachments: a world's value goes into data/capabilities.dat",
                    "overworld".equals(saved.getCompoundTag(Attachments.KEY.toString()).getString(SelfTestMod.MOD_ID + ":region")), saved);
            check("attachments: worlds are separate", !REGION.has(world.getMinecraftServer().getWorld(-1)));
            REGION.remove(world);
        });

        then(1, "attachments: clones", world -> {
            FakePlayer old = FakePlayerFactory.get(world, new GameProfile(new UUID(0xA77AL, 1), "[Attach1]"));
            FakePlayer died = FakePlayerFactory.get(world, new GameProfile(new UUID(0xA77AL, 2), "[Attach2]"));
            FakePlayer back = FakePlayerFactory.get(world, new GameProfile(new UUID(0xA77AL, 3), "[Attach3]"));
            POINTS.set(old, 12);
            NAMES.get(old).add("x");
            LOST.set(old, "only in life");
            SECRET.set(old, true);
            Attachments.holder(old).deserializeNBT(withUnknown(Attachments.holder(old).serializeNBT()));
            died.copyFrom(old, false);
            check("attachments: death copies copyOnDeath types", POINTS.get(died) == 12 && NAMES.get(died).size() == 1,
                    POINTS.get(died) + " " + NAMES.get(died));
            check("attachments: death drops the rest", !LOST.has(died) && !SECRET.has(died)
                    && !Attachments.holder(died).ids().contains(new ResourceLocation("gone", "thing")));
            check("attachments: the copy is a copy", NAMES.get(died) != NAMES.get(old));
            back.copyFrom(old, true);
            check("attachments: leaving the End copies everything", POINTS.get(back) == 12 && "only in life".equals(LOST.get(back))
                    && SECRET.get(back) && "kept".equals(caps(back.writeToNBT(new NBTTagCompound())).getString("gone:thing")));
        });

        final EntityPig[] pig = new EntityPig[1];
        then(1, "attachments: sync queue", world -> {
            AttachmentSync.flush();
            BlockPos at = area(world);
            pig[0] = new EntityPig(world);
            pig[0].setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            world.spawnEntity(pig[0]);
            HOME.set(pig[0], BlockPos.ORIGIN.up());
            check("attachments: an unsynced type queues nothing", AttachmentSync.queuedCount() == 0, AttachmentSync.queuedCount());
            POINTS.set(pig[0], 1);
            POINTS.set(pig[0], 2);
            EXTRA.get(pig[0]).setBoolean("b", true);
            EXTRA.markChanged(pig[0]);
            check("attachments: two sets of one value queue it once", AttachmentSync.queuedCount() == 2, AttachmentSync.queuedCount());
        });
        then(2, "attachments: sync queue flushed", world -> {
            check("attachments: the queue empties at the end of the tick", AttachmentSync.queuedCount() == 0, AttachmentSync.queuedCount());
            pig[0].setDead();
        });
    }

    private static NBTTagCompound withUnknown(NBTTagCompound tag) {
        tag.setTag("gone:thing", new NBTTagString("kept"));
        return tag;
    }
}
