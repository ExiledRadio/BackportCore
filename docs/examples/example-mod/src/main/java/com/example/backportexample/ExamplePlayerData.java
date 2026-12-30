package com.example.backportexample;

import com.exiledradio.backportcore.attachment.Attachments;
import com.exiledradio.backportcore.attachment.AttachmentType;
import com.exiledradio.backportcore.attachment.SyncMode;
import com.exiledradio.backportcore.tag.BlockTag;
import com.exiledradio.backportcore.tag.Tags;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Two parts of Core: a number kept on each player (saved, kept after death, sent to that player's game), and a tag.
 * Together: a message for every 10 blocks of the tag #backportexample:counted a player breaks.
 */
@Mod.EventBusSubscriber(modid = ExampleMod.MOD_ID)
public final class ExamplePlayerData {

    public static final AttachmentType<Integer> BROKEN = Attachments.register(
            new ResourceLocation(ExampleMod.MOD_ID, "broken"),
            AttachmentType.ofInt(0).copyOnDeath().sync(SyncMode.OWNER));

    /** The file is data/backportexample/tags/block/counted.json. Data packs can add to it. */
    private static final BlockTag COUNTED = Tags.block("backportexample:counted");

    private ExamplePlayerData() {
    }

    /** Called in pre-init so the type above is registered before a world loads. */
    public static void register() {
    }

    @SubscribeEvent
    public static void broke(BlockEvent.BreakEvent event) {
        EntityPlayer player = event.getPlayer();
        if (!player.world.isRemote && COUNTED.contains(event.getState())) {
            int now = BROKEN.update(player, n -> n + 1);
            if (now % 10 == 0) {
                player.sendMessage(new TextComponentString("You broke " + now + " counted blocks."));
            }
        }
    }
}
