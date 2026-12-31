package com.exiledradio.backportcore.pose.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.pose.CoreMoves;
import com.exiledradio.backportcore.pose.Pose;
import com.exiledradio.backportcore.pose.Poses;
import com.exiledradio.backportcore.pose.Swimming;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.util.MovementInput;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

import java.lang.reflect.Field;

/**
 * {@link Swimming} on the player's own client, where 1.12.2 moves the player (moved here from Update Aquatic Backport
 * in 1.6.0).
 *
 * <ul>
 *   <li><b>Input</b> ({@code InputUpdateEvent}, right after vanilla reads the keys): swimming is not slowed by sneak;
 *       1.14 slows by pose, 1.12.2 by the sneak key. Crawling's sneaking speed is {@code PoseClient}'s.</li>
 *   <li><b>Sprinting</b> (patch P2, after vanilla's own sprint checks, Fluidlogged API's in-water sprint stop among
 *       them, and before the player moves): decided again by 1.14.4's {@code ClientPlayerEntity.livingTick}, from the
 *       state the tick started with. A sprint can start in water with the eyes under, by double tap or the sprint
 *       key; any forward input keeps a swim going under water; bumping a wall does not end a swim; a swim ends when
 *       sprinting stops, on leaving the water, or when hunger runs out away from the ground. Double-tapping jump does
 *       not start or stop creative flight mid-swim. Sneaking in water sinks a little faster.</li>
 * </ul>
 * The sprint key's toggle mode (1.15's Sneak and Sprint: Toggle, or a sprint mod that holds the key down) reaches
 * here as the key being down, which is all these rules read.
 */
public final class SwimmingClient {

    private static final float SNEAK_SPEED = 0.3F;
    private static final float USE_SPEED = 0.2F;

    private static Field sprintToggleTimer;
    private static Field flyToggleTimer;
    private static boolean warned;

    /** The tick's state when vanilla's sprint checks began (captured at the input event). */
    private static boolean captured;
    private static boolean sprintingBefore;
    private static int sprintTimerBefore;
    private static boolean flyingBefore;
    private static int flyTimerBefore;
    private static float forwardInput;

    /** The input as the last tick left it: what 1.14's sprint checks read as "before" (flag1, flag2). */
    private static float lastForward;
    private static boolean lastSneak;

    private SwimmingClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new SwimmingClient());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onInput(InputUpdateEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (player != Minecraft.getMinecraft().player || !Poses.active() || !Swimming.on() || Poses.turned(player)) {
            captured = false;
            return;
        }
        MovementInput input = event.getMovementInput();
        // Crawling's sneaking speed is PoseClient's; a swimmer is not slowed by sneak.
        if (Poses.get(player) == Pose.SWIMMING && Swimming.inWater(player)) {
            if (input.sneak) {
                input.moveStrafe = (float) ((double) input.moveStrafe / SNEAK_SPEED);
                input.moveForward = (float) ((double) input.moveForward / SNEAK_SPEED);
            }
        }
        captured = true;
        sprintingBefore = player.isSprinting();
        sprintTimerBefore = getInt(sprintToggleTimer(), player);
        flyingBefore = player.capabilities.isFlying;
        flyTimerBefore = getInt(flyToggleTimer(), player);
        forwardInput = input.moveForward;
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Swimming.receivedServerSwitch(null);
        CoreMoves.receivedServerSwitches(null, null);
    }

    /** A server says nothing until it has this library: until then (or ever, on an older one) Core's switch is off. */
    @SubscribeEvent
    public void onConnect(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        Swimming.receivedServerSwitch(Boolean.FALSE);
        CoreMoves.receivedServerSwitches(Boolean.FALSE, Boolean.FALSE);
    }

    /** Patch P2 (through {@code SwimMovement}): the sprint decided again, the 1.14 way. */
    public static void beforeMove(EntityPlayer p) {
        if (!(p instanceof EntityPlayerSP) || !captured) {
            return;
        }
        captured = false;
        EntityPlayerSP player = (EntityPlayerSP) p;
        Minecraft mc = Minecraft.getMinecraft();
        MovementInput input = player.movementInput;

        boolean handSlowed = player.isHandActive() && !player.isRiding();
        float forward = handSlowed ? forwardInput * USE_SPEED : forwardInput;
        int timer = handSlowed ? 0 : sprintTimerBefore;
        boolean canSwim = Swimming.canSwim(player);
        boolean inWater = Swimming.inWater(player);
        boolean hasFood = (float) player.getFoodStats().getFoodLevel() > 6.0F || player.capabilities.allowFlying;
        boolean blind = player.isPotionActive(MobEffects.BLINDNESS);
        boolean sprintKey = mc.gameSettings.keyBindSprint.isKeyDown();
        boolean wasStrong = canSwim ? lastForward > 1.0E-5F : lastForward >= 0.8F;
        boolean strong = canSwim ? forward > 1.0E-5F : forward >= 0.8F;

        boolean sprint = sprintingBefore;
        if ((player.onGround || canSwim) && !lastSneak && !wasStrong && strong && !sprint && hasFood && !player.isHandActive() && !blind) {
            if (timer <= 0 && !sprintKey) {
                timer = 7;
            } else {
                sprint = true;
            }
        }
        if (!sprint && (!inWater || canSwim) && strong && hasFood && !player.isHandActive() && !blind && sprintKey) {
            sprint = true;
        }
        if (sprint) {
            boolean noForward = !(forward > 1.0E-5F) || !hasFood;
            if (Swimming.isSwimming(player)) {
                if (!player.onGround && !input.sneak && noForward || !inWater) {
                    sprint = false;
                }
            } else if (noForward || player.collidedHorizontally || inWater && !canSwim) {
                sprint = false;
            }
        }
        if (player.isSprinting() != sprint) {
            player.setSprinting(sprint);
        }
        setInt(sprintToggleTimer(), player, timer);

        // 1.14 never toggles creative flight while swimming; the second tap leaves the timer as it was.
        if (Swimming.isSwimming(player) && player.capabilities.isFlying != flyingBefore && !mc.playerController.isSpectatorMode()) {
            player.capabilities.isFlying = flyingBefore;
            player.sendPlayerAbilities();
            setInt(flyToggleTimer(), player, flyTimerBefore);
        }

        // 1.14.4's handleFluidSneak: sneaking in water sinks.
        if (inWater && input.sneak) {
            player.motionY += -0.04F * player.getEntityAttribute(EntityLivingBase.SWIM_SPEED).getAttributeValue();
        }

        lastForward = input.moveForward;
        lastSneak = input.sneak;
    }

    private static Field sprintToggleTimer() {
        if (sprintToggleTimer == null) {
            sprintToggleTimer = find(EntityPlayerSP.class, "field_71156_d");
        }
        return sprintToggleTimer;
    }

    private static Field flyToggleTimer() {
        if (flyToggleTimer == null) {
            flyToggleTimer = find(EntityPlayer.class, "field_71101_bC");
        }
        return flyToggleTimer;
    }

    private static Field find(Class<?> owner, String srg) {
        try {
            return ObfuscationReflectionHelper.findField(owner, srg);
        } catch (RuntimeException e) {
            warn(e);
            return null;
        }
    }

    private static int getInt(Field field, Object target) {
        try {
            return field == null ? 0 : field.getInt(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
            return 0;
        }
    }

    private static void setInt(Field field, Object target, int value) {
        try {
            if (field != null) {
                field.setInt(target, value);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
    }

    private static void warn(Exception e) {
        if (!warned) {
            warned = true;
            BackportCore.LOGGER.warn("Swimming: a sprint timer could not be reached; sprint starts may differ.", e);
        }
    }
}
