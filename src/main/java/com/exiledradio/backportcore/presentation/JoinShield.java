package com.exiledradio.backportcore.presentation;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The joining player is not ticked and takes no damage while the client's world-loading screen still covers the view,
 * as 1.21.4 on: {@code ServerPlayer.hasClientLoaded} stays false (the player invulnerable) until the client says it has
 * loaded or 60 ticks pass, and the client does not tick its {@code LocalPlayer} before then. 1.12.2 has neither, so
 * without this a player spawned under water drowned behind the screen.
 *
 * <p>Only for the singleplayer owner of an integrated server, the one game whose client screen
 * ({@code JoinLoadingScreen}) shares this JVM: the client raises {@link #screenUp} while its screen is up, and the
 * server shields the owner from the login until the flag drops, or {@link #MAX_MS} after the login, whatever the
 * client does. The client side freezes its own player ({@code JoinLoadingScreen.Events}).
 *
 * <p>The shield lasts as long as the screen: in a large pack the first world of a game session can take minutes to
 * load around the player, and a player let go after a fixed 40 seconds drowned while still waiting.
 */
public final class JoinShield {

    /** The longest the server shields the player after the login: the screen's own 10 minute cap, and a minute more. */
    public static final long MAX_MS = 660000L;

    /** True while the client's join screen is up (set and cleared by the client). */
    private static volatile boolean screenUp;
    @Nullable
    private static volatile UUID shielded;
    private static volatile long shieldEnds;

    /** For the self-test: the joining player's living ticks skipped and the damage cancelled on the server. */
    private static volatile int ticksHeld;
    private static volatile int damageCancelled;

    private JoinShield() {
    }

    /** The client's join screen opened. */
    public static void screenOpened() {
        screenUp = true;
    }

    /** The client's join screen closed, or another screen took its place. */
    public static void screenClosed() {
        screenUp = false;
        shielded = null;
    }

    public static void resetStats() {
        ticksHeld = 0;
        damageCancelled = 0;
    }

    /** @return true while the server keeps this player still and unharmed */
    public static boolean shields(@Nullable Entity entity) {
        if (!screenUp || !(entity instanceof EntityPlayerMP) || entity.world.isRemote) {
            return false;
        }
        UUID id = shielded;
        if (id == null || !id.equals(entity.getUniqueID())) {
            return false;
        }
        if (System.currentTimeMillis() > shieldEnds) {
            shielded = null;
            return false;
        }
        return true;
    }

    /** Registered on Forge's event bus by Core. */
    public static final class Events {

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            EntityPlayer player = event.player;
            if (!screenUp || !(player instanceof EntityPlayerMP)) {
                return;
            }
            MinecraftServer server = ((EntityPlayerMP) player).getServer();
            if (server == null || server.isDedicatedServer() || !player.getName().equals(server.getServerOwner())) {
                return;
            }
            shieldEnds = System.currentTimeMillis() + MAX_MS;
            shielded = player.getUniqueID();
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.player.getUniqueID().equals(shielded)) {
                shielded = null;
            }
        }

        /** {@code EntityLivingBase.onUpdate} returns at once: no air, drowning, fire, effects or movement. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
            if (shields(event.getEntityLiving())) {
                event.setCanceled(true);
                ticksHeld++;
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onAttack(LivingAttackEvent event) {
            if (shields(event.getEntityLiving())) {
                event.setCanceled(true);
                damageCancelled++;
            }
        }
    }

    /** For Core's self-tests: {@link #ticksHeld}. */
    public static int ticksHeldForTests() {
        return ticksHeld;
    }

    /** For Core's self-tests: {@link #damageCancelled}. */
    public static int damageCancelledForTests() {
        return damageCancelled;
    }
}
