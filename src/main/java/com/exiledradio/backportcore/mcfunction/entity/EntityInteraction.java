package com.exiledradio.backportcore.mcfunction.entity;

import com.exiledradio.backportcore.mcfunction.nbt.Snbt;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;

/**
 * Today's {@code minecraft:interaction} (1.19.4): an invisible box players can click and hit. It records the last
 * {@code interaction} and {@code attack} ({@code player} UUID, {@code timestamp}) for packs to read, and with
 * {@code response} the click swings the player's arm. {@code width} and {@code height} size the box on both sides.
 *
 * @since 1.9.0
 */
public class EntityInteraction extends Entity {

    private static final DataParameter<Float> WIDTH = EntityDataManager.createKey(EntityInteraction.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> HEIGHT = EntityDataManager.createKey(EntityInteraction.class, DataSerializers.FLOAT);
    private static final DataParameter<Boolean> RESPONSE = EntityDataManager.createKey(EntityInteraction.class, DataSerializers.BOOLEAN);

    private NBTTagCompound interaction;
    private NBTTagCompound attack;

    public EntityInteraction(World world) {
        super(world);
        this.noClip = true;
        this.setNoGravity(true);
        this.setSize(1F, 1F);
    }

    @Override
    protected void entityInit() {
        this.dataManager.register(WIDTH, 1F);
        this.dataManager.register(HEIGHT, 1F);
        this.dataManager.register(RESPONSE, false);
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (WIDTH.equals(key) || HEIGHT.equals(key)) {
            resize();
        }
    }

    private void resize() {
        float w = this.dataManager.get(WIDTH);
        float h = this.dataManager.get(HEIGHT);
        // setSize keeps the old box's corner when it grows: set it around the feet again
        this.width = w;
        this.height = h;
        double half = w / 2.0D;
        this.setEntityBoundingBox(new AxisAlignedBB(posX - half, posY, posZ - half, posX + half, posY + h, posZ + half));
    }

    @Override
    public void onUpdate() {
        // still: no movement, no gravity
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean isPushedByWater() {
        return false;
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        if (!world.isRemote) {
            interaction = record(player);
        }
        return this.dataManager.get(RESPONSE);
    }

    @Override
    public boolean hitByEntity(Entity by) {
        if (by instanceof EntityPlayer && !world.isRemote) {
            attack = record((EntityPlayer) by);
        }
        // today's interaction takes no damage; the hit is only recorded
        return !this.dataManager.get(RESPONSE);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    private NBTTagCompound record(EntityPlayer player) {
        NBTTagCompound c = new NBTTagCompound();
        c.setTag("player", Snbt.uuidTag(player.getUniqueID()));
        c.setLong("timestamp", world.getTotalWorldTime());
        return c;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound nbt) {
        if (nbt.hasKey("width", 99)) {
            this.dataManager.set(WIDTH, nbt.getFloat("width"));
        }
        if (nbt.hasKey("height", 99)) {
            this.dataManager.set(HEIGHT, nbt.getFloat("height"));
        }
        if (nbt.hasKey("response", 99)) {
            this.dataManager.set(RESPONSE, nbt.getBoolean("response"));
        }
        interaction = nbt.hasKey("interaction", 10) ? nbt.getCompoundTag("interaction") : null;
        attack = nbt.hasKey("attack", 10) ? nbt.getCompoundTag("attack") : null;
        resize();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound nbt) {
        nbt.setFloat("width", this.dataManager.get(WIDTH));
        nbt.setFloat("height", this.dataManager.get(HEIGHT));
        nbt.setBoolean("response", this.dataManager.get(RESPONSE));
        if (interaction != null) {
            nbt.setTag("interaction", interaction);
        }
        if (attack != null) {
            nbt.setTag("attack", attack);
        }
    }

    @Override
    public void setPosition(double x, double y, double z) {
        super.setPosition(x, y, z);
        if (this.dataManager != null) {
            resize();
        }
    }
}
