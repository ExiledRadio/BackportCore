package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackRepository;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.List;

/**
 * Today's {@code minecraft:entities/player} loot table, which 1.12.2 never reads: what a pack puts there drops when a
 * player dies. As today, {@code doMobLoot} turns it off, {@code keepInventory} does not, and a spectator drops nothing.
 *
 * @since 1.9.0
 */
public final class PlayerLoot {

    public static final ResourceLocation TABLE = new ResourceLocation("minecraft", "entities/player");

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || !PackRepository.active()) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        if (!(player.world instanceof WorldServer) || player.isSpectator() || !player.world.getGameRules().getBoolean("doMobLoot")
                || PackLootTables.find(TABLE.toString()) == null) {
            return;
        }
        try {
            for (ItemStack stack : roll(player, TABLE, event.getSource())) {
                player.entityDropItem(stack, 0.0F);
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("The player loot table could not be dropped for {}.", player.getName(), e);
        }
    }

    /** Rolls a table for a mob or player that died, killed by the player who hit it in the last five seconds (as EntityLiving.dropLoot). */
    static List<ItemStack> roll(EntityLivingBase dead, ResourceLocation id, DamageSource source) {
        WorldServer world = (WorldServer) dead.world;
        LootTable table = world.getLootTableManager().getLootTableFromLocation(id);
        LootContext.Builder b = new LootContext.Builder(world).withLootedEntity(dead).withDamageSource(source);
        EntityPlayer killer = ObfuscationReflectionHelper.getPrivateValue(EntityLivingBase.class, dead, "field_70717_bb");
        int recentlyHit = ObfuscationReflectionHelper.<Integer, EntityLivingBase>getPrivateValue(EntityLivingBase.class, dead, "field_70718_bc");
        if (killer != null && recentlyHit > 0) {
            b.withPlayer(killer).withLuck(killer.getLuck());
        }
        return table.generateLootForPools(dead.getRNG(), b.build());
    }
}
