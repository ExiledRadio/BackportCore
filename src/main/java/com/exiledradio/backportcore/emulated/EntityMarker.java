package com.exiledradio.backportcore.emulated;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 1.17's {@code minecraft:marker}: an entity that does nothing. Function packs keep positions and data in it
 * ({@code data} holds any compound), find it with selectors and kill it. Never sent to clients, never ticked, never
 * pushed or hurt, no size. Registered as {@code backportcore:marker}; today's id names it in data packs.
 *
 * @since 1.9.0
 */
public class EntityMarker extends Entity {

    private NBTTagCompound data = new NBTTagCompound();

    public EntityMarker(World world) {
        super(world);
        setSize(0.0F, 0.0F);
        this.noClip = true;
        setNoGravity(true);
        setInvisible(true);
        setSilent(true);
    }

    @Override
    protected void entityInit() {
    }

    /** @return the marker's {@code data} compound (live: changes stay) */
    public NBTTagCompound data() {
        return this.data;
    }

    @Override
    public void onUpdate() {
        // A marker never ticks.
    }

    @Override
    public void onEntityUpdate() {
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.data = tag.getCompoundTag("data").copy();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setTag("data", this.data.copy());
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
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
    public boolean isEntityInvulnerable(DamageSource source) {
        return source != DamageSource.OUT_OF_WORLD;
    }

    @Override
    public boolean isSpectatedByPlayer(EntityPlayerMP player) {
        return false;
    }

    @Override
    public boolean doesEntityNotTriggerPressurePlate() {
        return true;
    }

    @Override
    public boolean canTrample(World world, Block block, BlockPos pos, float fallDistance) {
        return false;
    }

    @Override
    public boolean isImmuneToExplosions() {
        return true;
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return false;
    }

    @Override
    protected boolean canBeRidden(Entity entity) {
        return false;
    }
}
