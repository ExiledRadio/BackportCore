package com.exiledradio.backportcore.pose.client;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.pose.CoreMoves;
import com.exiledradio.backportcore.pose.PoseAccess;
import com.exiledradio.backportcore.pose.PoseNetwork;
import com.exiledradio.backportcore.pose.Poses;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.input.Keyboard;

/**
 * Core's Crawl key (Controls, Movement; unbound by default): lie down and crawl on purpose, which 1.14 has no key
 * for (it crawls only where there is no room to stand). Toggle or hold by {@code movement.crawlKeyToggle}. The key
 * goes to the server, which sizes the player by it ({@code PoseNetwork.CrawlKeyPacket}), and only to a server that
 * said it takes it, so an older server and its client never disagree about the player's box.
 *
 * <p>Not registered while the pose engine stands down for a mod with its own crawling, such as Aqua Acrobatics, which
 * has its own Crawl key: the two never both show in Controls.
 */
@SideOnly(Side.CLIENT)
public final class CrawlKey {

    private static KeyBinding key;
    /** Toggle mode: crawling by the key now. */
    private static boolean toggled;
    /** What this client last told the server (and set on its own player). */
    private static boolean sent;
    /** The player object that was set; a respawn or a dimension change makes a new one. */
    private static EntityPlayer sentFor;

    private CrawlKey() {
    }

    /** From {@link PoseClient#init}, in pre-init. */
    static void init() {
        if (key != null || Poses.standsDown()) {
            return;
        }
        key = new KeyBinding("key.backportcore.crawl", KeyConflictContext.IN_GAME, Keyboard.KEY_NONE, "key.categories.backportcore");
        ClientRegistry.registerKeyBinding(key);
        MinecraftForge.EVENT_BUS.register(new CrawlKey());
    }

    /** @return the binding, or null when it is not registered (for the client self-test) */
    public static KeyBinding binding() {
        return key;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null) {
            toggled = false;
            sent = false;
            sentFor = null;
            return;
        }
        boolean pressed = false;
        while (key.isPressed()) {
            pressed = !pressed;
        }
        boolean down;
        if (CoreConfig.movement.crawlKeyToggle) {
            if (pressed) {
                toggled = !toggled;
            }
            down = toggled;
        } else {
            toggled = false;
            down = key.isKeyDown();
        }
        if (!CoreMoves.serverTakesCrawlKey()) {
            toggled = false;
            down = false;
        }
        if (player != sentFor) {
            // A new player object (respawn, dimension change): start it standing, and tell the server, whose player
            // may be the same one as before.
            toggled = false;
            down = false;
            sentFor = player;
            sent = !down;
        }
        if (down != sent) {
            sent = down;
            PoseAccess.setCrawlKey(player, down);
            PoseNetwork.sendCrawlKey(down);
        }
    }
}
