package com.exiledradio.backportcore.loot;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Where a modifier's stacks come from: the table (or, for drops that use none, the table today's game would use), the
 * 1.12.2 {@link LootContext} the conditions are tested with, and what 1.12.2's context lacks (the block, the tool).
 *
 * <p>While modifiers run, and while a loot table Core wraps generates, {@link LootModifiers#current()} is this context,
 * so a 1.12.2 {@code LootCondition} (such as {@code minecraft:match_tool}) can read it.
 *
 * @since 1.6.0
 */
public final class LootModifierContext {

    /** What generated the stacks. */
    public enum Source {
        /** A container filled from a loot table ({@code LootTable.fillInventory}): chests, minecart chests, dispensers. */
        CHEST,
        /** A mob's death: its loot table, or its drops when it has none ({@code LivingDropsEvent}). */
        ENTITY,
        /** A broken block's drops ({@code HarvestDropsEvent}). */
        BLOCK,
        /** A fishing rod's catch ({@code gameplay/fishing}). */
        FISHING,
        /** Any other loot table use (a mod's own call, archaeology, gift tables). */
        OTHER
    }

    private final Source source;
    private final ResourceLocation tableId;
    private final LootContext loot;
    private final Random random;
    @Nullable
    private final BlockPos pos;
    @Nullable
    private final IBlockState state;
    private final ItemStack tool;
    private final int fortune;
    private final boolean silkTouch;

    LootModifierContext(Source source, ResourceLocation tableId, LootContext loot, Random random, @Nullable BlockPos pos,
            @Nullable IBlockState state, ItemStack tool, int fortune, boolean silkTouch) {
        this.source = source;
        this.tableId = tableId;
        this.loot = loot;
        this.random = random;
        this.pos = pos;
        this.state = state;
        this.tool = tool;
        this.fortune = fortune;
        this.silkTouch = silkTouch;
    }

    public Source source() {
        return this.source;
    }

    /**
     * The table's id. Block drops use {@code <block namespace>:blocks/<block path>} (1.12.2's registry name, so
     * {@code minecraft:blocks/stone} for every kind of stone) and a mob without a table
     * {@code <namespace>:entities/<entity path>}, as today's game names them.
     */
    public ResourceLocation tableId() {
        return this.tableId;
    }

    /** 1.12.2's context: world, luck, looted entity, player, damage source, the loot table manager. */
    public LootContext lootContext() {
        return this.loot;
    }

    public WorldServer world() {
        return this.loot.getWorld();
    }

    public Random random() {
        return this.random;
    }

    /** The block, or the looted entity's position; null for a container (1.12.2 does not say where it is). */
    @Nullable
    public BlockPos pos() {
        if (this.pos != null) {
            return this.pos;
        }
        Entity e = this.loot.getLootedEntity();
        return e == null ? null : new BlockPos(e);
    }

    /** The broken block's state; null for every source but {@link Source#BLOCK}. */
    @Nullable
    public IBlockState blockState() {
        return this.state;
    }

    /**
     * What {@code match_tool} tests: the breaking player's main hand item, the fishing rod, or the killing player's
     * main hand item. Empty for containers and for anything no player did.
     */
    public ItemStack tool() {
        return this.tool;
    }

    /** The mob that died, or the fishing hook. */
    @Nullable
    public Entity entity() {
        return this.loot.getLootedEntity();
    }

    /** The player who broke the block, killed the mob, fished or opened the container, if any. */
    @Nullable
    public EntityPlayer player() {
        Entity p = this.loot.getKillerPlayer();
        return p instanceof EntityPlayer ? (EntityPlayer) p : null;
    }

    /** Fortune on the tool for blocks, looting for mobs; 0 otherwise. */
    public int fortune() {
        return this.source == Source.ENTITY ? this.loot.getLootingModifier() : this.fortune;
    }

    public boolean silkTouch() {
        return this.silkTouch;
    }

    /** The rod a fishing player holds (main hand first), as the hook was cast from it. */
    static ItemStack rod(@Nullable EntityPlayer player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack main = player.getHeldItemMainhand();
        if (main.getItem() instanceof ItemFishingRod || main.getItem() == Items.FISHING_ROD) {
            return main;
        }
        ItemStack off = player.getHeldItemOffhand();
        return off.getItem() instanceof ItemFishingRod ? off : main;
    }

    @Override
    public String toString() {
        return this.source + " " + this.tableId;
    }
}
