package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.waterlog.BucketUse;
import com.exiledradio.backportcore.waterlog.KeptLiquids;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/**
 * Which liquids blocks may keep, and when a bucket reaches them. The server's settings decide: it sends them at login,
 * so that a client shows the same thing in the frame its player places or breaks a block.
 */
public final class LiquidSettings {

    private static final int OTHER_LIQUIDS = 1;
    private static final int FLOWING = 2;
    private static final int BUCKET_SHIFT = 2;

    /** Client: the connected server's settings as {@link #own} packs them; null until it says, and for an older Core. */
    private static volatile Integer server;

    private LiquidSettings() {
    }

    /** This game's own settings in one number, as they are sent. */
    static int own() {
        CoreConfig.WaterloggingSettings settings = CoreConfig.waterlogging;
        return (settings.liquids == KeptLiquids.ALL ? OTHER_LIQUIDS : 0) | (settings.flowingLiquids ? FLOWING : 0)
                | settings.bucketUse.ordinal() << BUCKET_SHIFT;
    }

    static void serverSaid(@Nullable Integer settings) {
        server = settings;
    }

    private static int of(World world) {
        Integer said = world.isRemote ? server : null;
        return said != null ? said : own();
    }

    /** @return whether anything but a water source may be kept somewhere: without it, only the water source paths run */
    static boolean isMoreThanWater() {
        Integer said = server;
        return ChunkWater.anyLiquidKept() || (own() & (OTHER_LIQUIDS | FLOWING)) != 0
                || said != null && (said & (OTHER_LIQUIDS | FLOWING)) != 0;
    }

    /** @return whether liquids run into blocks that can hold them, and stay there at their own level */
    static boolean isFlowing(World world) {
        return (of(world) & FLOWING) != 0;
    }

    /** @return whether a block may keep this liquid here, going by the settings alone */
    static boolean allows(World world, IBlockState liquid) {
        return allows(of(world), liquid);
    }

    /** As {@link #allows(World, IBlockState)}, by this game's own settings: for reading a saved chunk. */
    static boolean ownAllows(IBlockState liquid) {
        return allows(own(), liquid);
    }

    private static boolean allows(int settings, IBlockState liquid) {
        if ((settings & OTHER_LIQUIDS) == 0 && !LiquidStates.isWater(liquid)) {
            return false;
        }
        // A finite fluid has no source: a block that holds it gives away what it has and runs dry.
        return (settings & FLOWING) != 0 || LiquidStates.isSource(liquid) && !LiquidStates.isFinite(liquid);
    }

    /** @return whether this player's bucket goes for the block that holds a liquid, rather than for the space in front of it */
    static boolean bucketReaches(World world, @Nullable EntityPlayer player) {
        BucketUse use = BucketUse.values()[of(world) >> BUCKET_SHIFT & 3];
        return player == null || use == BucketUse.ALWAYS || player.isSneaking() == (use == BucketUse.SNEAKING);
    }
}
