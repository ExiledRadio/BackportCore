package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.gametest.GameTestInfo;
import com.exiledradio.backportcore.gametest.GameTestInstance;
import com.exiledradio.backportcore.gametest.GameTestRegistry;
import com.exiledradio.backportcore.gametest.GameTestRunner;
import com.exiledradio.backportcore.gametest.GameTestTicker;
import com.exiledradio.backportcore.gametest.FailedTestTracker;
import com.exiledradio.backportcore.gametest.TestCommand;
import com.exiledradio.backportcore.gametest.TestStructures;
import com.exiledradio.backportcore.structure.ModernTemplate;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.File;
import java.util.Collections;
import java.util.function.Consumer;

/**
 * 1.21.5's {@code TestInstanceBlockEntity}: the test it runs, the structure's size, its rotation, whether entities are
 * left out, its status (cleared, running, finished) and the error of a failed run, saved under {@code data} as today's
 * game saves them (the error as text component JSON). The structure sits at {@code (0, 1, 1)} from the block. Since
 * Core 1.8.0.
 */
public class TileEntityTestInstance extends TileEntity {

    /** 1.21.5's {@code STRUCTURE_OFFSET}. */
    public static final BlockPos STRUCTURE_OFFSET = new BlockPos(0, 1, 1);

    /** 1.21.5's {@code TestInstanceBlockEntity.Status}. */
    public enum Status {
        CLEARED("cleared"),
        RUNNING("running"),
        FINISHED("finished");

        private final String id;

        Status(String id) {
            this.id = id;
        }

        public String getName() {
            return this.id;
        }

        static Status byName(String name) {
            for (Status s : values()) {
                if (s.id.equals(name)) {
                    return s;
                }
            }
            return CLEARED;
        }
    }

    /** 1.21.5's {@code TestInstanceBlockEntity.Data}. */
    public static final class Data {
        @Nullable
        public final ResourceLocation test;
        public final BlockPos size;
        public final Rotation rotation;
        public final boolean ignoreEntities;
        public final Status status;
        @Nullable
        public final ITextComponent errorMessage;

        public Data(@Nullable ResourceLocation test, BlockPos size, Rotation rotation, boolean ignoreEntities, Status status,
                    @Nullable ITextComponent errorMessage) {
            this.test = test;
            this.size = size;
            this.rotation = rotation;
            this.ignoreEntities = ignoreEntities;
            this.status = status;
            this.errorMessage = errorMessage;
        }

        public Data withSize(BlockPos size) {
            return new Data(this.test, size, this.rotation, this.ignoreEntities, this.status, this.errorMessage);
        }

        public Data withStatus(Status status) {
            return new Data(this.test, this.size, this.rotation, this.ignoreEntities, status, null);
        }

        public Data withError(ITextComponent error) {
            return new Data(this.test, this.size, this.rotation, this.ignoreEntities, Status.FINISHED, error);
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            if (this.test != null) {
                tag.setString("test", this.test.toString());
            }
            tag.setTag("size", new NBTTagIntArray(new int[] {this.size.getX(), this.size.getY(), this.size.getZ()}));
            tag.setString("rotation", GameTestInstance.rotationName(this.rotation));
            tag.setBoolean("ignore_entities", this.ignoreEntities);
            tag.setString("status", this.status.getName());
            if (this.errorMessage != null) {
                tag.setString("error_message", ITextComponent.Serializer.componentToJson(this.errorMessage));
            }
            return tag;
        }

        @Nullable
        static Data read(NBTTagCompound tag) {
            try {
                int[] s = tag.getIntArray("size");
                if (s.length != 3) {
                    return null;
                }
                ResourceLocation test = tag.hasKey("test", Constants.NBT.TAG_STRING) ? new ResourceLocation(tag.getString("test")) : null;
                ITextComponent error = null;
                if (tag.hasKey("error_message", Constants.NBT.TAG_STRING)) {
                    String text = tag.getString("error_message");
                    try {
                        error = ITextComponent.Serializer.jsonToComponent(text);
                    } catch (RuntimeException e) {
                        error = new TextComponentString(text);
                    }
                }
                return new Data(test, new BlockPos(s[0], s[1], s[2]), GameTestInstance.rotation(tag.getString("rotation")),
                        tag.getBoolean("ignore_entities"), Status.byName(tag.getString("status")), error);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    private Data data = new Data(null, BlockPos.ORIGIN, Rotation.NONE, false, Status.CLEARED, null);
    /** What a client can't look up (today's client has the test registry): the test's own rotation, and if it's required. */
    private Rotation clientTestRotation = Rotation.NONE;
    private boolean clientRequired = true;

    public void set(Data data) {
        this.data = data;
        markDirty();
    }

    public Data data() {
        return this.data;
    }

    @Nullable
    public ResourceLocation test() {
        return this.data.test;
    }

    /** 1.21.5's {@code getTestName}: the id, or {@code [invalid]}. */
    public ITextComponent getTestName() {
        return this.data.test != null ? new TextComponentString(this.data.test.toString())
                : new TextComponentTranslation("test_instance_block.invalid");
    }

    @Nullable
    private GameTestInstance testHolder() {
        return this.world == null || this.world.isRemote ? null : GameTestRegistry.get(this.data.test);
    }

    public boolean ignoreEntities() {
        return this.data.ignoreEntities;
    }

    public BlockPos getSize() {
        return this.data.size;
    }

    /** The test's own rotation turned by the block's; a client knows only the block's. */
    public Rotation getRotation() {
        if (this.world != null && this.world.isRemote) {
            return this.clientTestRotation.add(this.data.rotation);
        }
        GameTestInstance t = testHolder();
        return (t == null ? Rotation.NONE : t.rotation()).add(this.data.rotation);
    }

    /** 1.21.5's {@code getBeamSections}, as an RGB color: none when cleared. */
    public int beamColor() {
        switch (this.data.status) {
            case RUNNING: return 0x808080;
            case FINISHED:
                if (this.data.errorMessage == null) {
                    return 0x00FF00;
                }
                GameTestInstance t = testHolder();
                boolean required = this.world != null && this.world.isRemote ? this.clientRequired : t == null || t.required();
                return required ? 0xFF0000 : 0xFF8000;
            default: return -1;
        }
    }

    @Nullable
    public ITextComponent errorMessage() {
        return this.data.errorMessage;
    }

    public Status status() {
        return this.data.status;
    }

    public void setErrorMessage(ITextComponent error) {
        set(this.data.withError(error));
    }

    public void setSuccess() {
        set(this.data.withStatus(Status.FINISHED));
        removeBarriers();
    }

    public void setRunning() {
        set(this.data.withStatus(Status.RUNNING));
    }

    /** 1.21.5's {@code setChanged}: saved, and every client near is sent the block's data. */
    @Override
    public void markDirty() {
        super.markDirty();
        if (this.world instanceof WorldServer) {
            IBlockState state = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, Blocks.AIR.getDefaultState(), state, 3);
        }
    }

    public static BlockPos structurePos(BlockPos blockPos) {
        return blockPos.add(STRUCTURE_OFFSET);
    }

    public BlockPos getStructurePos() {
        return structurePos(this.pos);
    }

    /** The size turned: x and z swap for a quarter turn. */
    public BlockPos getTransformedSize() {
        BlockPos s = getSize();
        Rotation r = getRotation();
        boolean quarter = r == Rotation.CLOCKWISE_90 || r == Rotation.COUNTERCLOCKWISE_90;
        return new BlockPos(quarter ? s.getZ() : s.getX(), s.getY(), quarter ? s.getX() : s.getZ());
    }

    public StructureBoundingBox getStructureBoundingBox() {
        BlockPos a = getStructurePos();
        BlockPos b = a.add(getTransformedSize()).add(-1, -1, -1);
        return new StructureBoundingBox(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
    }

    public AxisAlignedBB getStructureBounds() {
        StructureBoundingBox b = getStructureBoundingBox();
        return new AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX + 1, b.maxY + 1, b.maxZ + 1);
    }

    /** 1.21.5's {@code getStartCorner}: where the template's (0, 0, 0) goes once turned. */
    public BlockPos getStartCorner() {
        BlockPos s = getSize();
        BlockPos p = getStructurePos();
        switch (getRotation()) {
            case CLOCKWISE_90: return p.add(s.getZ() - 1, 0, 0);
            case CLOCKWISE_180: return p.add(s.getX() - 1, 0, s.getZ() - 1);
            case COUNTERCLOCKWISE_90: return p.add(0, 0, s.getX() - 1);
            default: return p;
        }
    }

    // ---- what the screen's buttons do

    /** Reset and Load: barriers taken away, the structure placed again, the status cleared. */
    public void resetTest(Consumer<ITextComponent> out) {
        removeBarriers();
        if (placeStructure()) {
            ITextComponent c = new TextComponentTranslation("test_instance_block.reset_success", getTestName());
            c.getStyle().setColor(TextFormatting.GREEN);
            out.accept(c);
        }
        set(this.data.withStatus(Status.CLEARED));
    }

    /**
     * Save Structure: the blocks in the box saved as the test's structure (named as the test names it, else as the
     * test's id).
     *
     * @return the structure's id, or null
     */
    @Nullable
    public ResourceLocation saveTest(Consumer<ITextComponent> out) {
        GameTestInstance t = testHolder();
        ResourceLocation id = t != null ? t.structure() : this.data.test;
        if (id == null) {
            ITextComponent c = new TextComponentTranslation("test_instance_block.error.unable_to_save", this.pos.getX(), this.pos.getY(),
                    this.pos.getZ());
            c.getStyle().setColor(TextFormatting.RED);
            out.accept(c);
            return null;
        }
        if (this.world instanceof WorldServer) {
            TestStructures.save((WorldServer) this.world, id, getStructurePos(), getSize(), ignoreEntities());
        }
        return id;
    }

    /** Export: saved, then written out as text NBT ({@link TestStructures#export}). @return true on failure */
    public boolean exportTest(Consumer<ITextComponent> out) {
        ResourceLocation id = saveTest(out);
        return id != null && this.world instanceof WorldServer && export((WorldServer) this.world, id, out);
    }

    /** @return true on failure, as today's */
    public static boolean export(WorldServer world, ResourceLocation id, Consumer<ITextComponent> out) {
        File file = TestStructures.export(world, id);
        if (file == null) {
            ITextComponent c = new TextComponentString("Failed to export " + id);
            c.getStyle().setColor(TextFormatting.RED);
            out.accept(c);
            return true;
        }
        out.accept(new TextComponentString("Exported " + id + " to " + file.getAbsolutePath()));
        return false;
    }

    /** Load and Run: the structure placed and the test started, as {@code /test} runs one. */
    public void runTest(Consumer<ITextComponent> out) {
        if (!(this.world instanceof WorldServer)) {
            return;
        }
        WorldServer world = (WorldServer) this.world;
        GameTestInstance t = testHolder();
        if (t == null) {
            ITextComponent c = new TextComponentTranslation("test_instance_block.error.no_test", this.pos.getX(), this.pos.getY(), this.pos.getZ());
            c.getStyle().setColor(TextFormatting.RED);
            out.accept(c);
        } else if (!placeStructure()) {
            ITextComponent c = new TextComponentTranslation("test_instance_block.error.no_test_structure", this.pos.getX(), this.pos.getY(),
                    this.pos.getZ());
            c.getStyle().setColor(TextFormatting.RED);
            out.accept(c);
        } else {
            GameTestTicker.SINGLETON.clear();
            FailedTestTracker.forgetFailedTests();
            out.accept(new TextComponentTranslation("test_instance_block.starting", t.id().toString()));
            GameTestInfo info = new GameTestInfo(t, this.data.rotation, world, GameTestInfo.RetryOptions.noRetries());
            info.setTestBlockPos(this.pos);
            GameTestRunner runner = GameTestRunner.Builder.fromInfo(Collections.singletonList(info), world).build();
            TestCommand.trackAndStartRunner(world.getMinecraftServer(), runner);
        }
    }

    /** @return whether the test's structure was found and placed */
    public boolean placeStructure() {
        if (!(this.world instanceof WorldServer) || this.data.test == null) {
            return false;
        }
        GameTestInstance t = testHolder();
        ModernTemplate template = t == null ? null : TestStructures.get(t.structure());
        if (template == null) {
            return false;
        }
        removeEntities();
        TestStructures.place((WorldServer) this.world, template, getStartCorner(), getRotation(), ignoreEntities());
        return true;
    }

    private void removeEntities() {
        for (Entity e : this.world.getEntitiesWithinAABB(Entity.class, getStructureBounds(), e -> !(e instanceof EntityPlayer))) {
            e.setDead();
        }
    }

    /** Barriers around the structure (and over it, unless the test wants the sky). */
    public void encaseStructure() {
        processStructureBoundary(p -> {
            if (!(this.world.getBlockState(p).getBlock() instanceof BlockTestInstance)) {
                this.world.setBlockState(p, Blocks.BARRIER.getDefaultState());
            }
        });
    }

    public void removeBarriers() {
        processStructureBoundary(p -> {
            if (this.world.getBlockState(p).getBlock() == Blocks.BARRIER) {
                this.world.setBlockToAir(p);
            }
        });
    }

    /** 1.21.5's {@code processStructureBoundary}: the sides and the floor one block out, the top too without sky access. */
    public void processStructureBoundary(Consumer<BlockPos> action) {
        StructureBoundingBox b = getStructureBoundingBox();
        GameTestInstance t = testHolder();
        boolean roof = t == null || !t.skyAccess();
        BlockPos min = new BlockPos(b.minX - 1, b.minY - 1, b.minZ - 1);
        BlockPos max = new BlockPos(b.maxX + 1, b.maxY + 1, b.maxZ + 1);
        for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(min, max)) {
            boolean side = p.getX() == min.getX() || p.getX() == max.getX() || p.getZ() == min.getZ() || p.getZ() == max.getZ()
                    || p.getY() == min.getY();
            boolean top = p.getY() == max.getY();
            if (side || top && roof) {
                action.accept(p.toImmutable());
            }
        }
    }

    // ---- saving and syncing

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("data", this.data.write());
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag.hasKey("data", Constants.NBT.TAG_COMPOUND)) {
            Data d = Data.read(tag.getCompoundTag("data"));
            if (d != null) {
                this.data = d;
            }
        }
    }

    @Override
    public boolean onlyOpsCanSetNbt() {
        return true;
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(this.pos, 0, getUpdateTag());
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = writeToNBT(new NBTTagCompound());
        GameTestInstance t = testHolder();
        tag.setString("test_rotation", GameTestInstance.rotationName(t == null ? Rotation.NONE : t.rotation()));
        tag.setBoolean("required", t == null || t.required());
        return tag;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.handleUpdateTag(tag);
        readClientHints(tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        readFromNBT(pkt.getNbtCompound());
        readClientHints(pkt.getNbtCompound());
    }

    private void readClientHints(NBTTagCompound tag) {
        try {
            this.clientTestRotation = GameTestInstance.rotation(tag.getString("test_rotation"));
        } catch (IllegalArgumentException e) {
            this.clientTestRotation = Rotation.NONE;
        }
        this.clientRequired = !tag.hasKey("required") || tag.getBoolean("required");
    }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    /** The box and the beam draw far from the block. */
    @SideOnly(Side.CLIENT)
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public double getMaxRenderDistanceSquared() {
        // Today's BeaconRenderer view distance (256) and the bounding box renderer's (96): the larger.
        return 256.0 * 256.0;
    }
}
