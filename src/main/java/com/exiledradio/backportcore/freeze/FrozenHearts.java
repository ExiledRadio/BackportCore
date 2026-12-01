package com.exiledradio.backportcore.freeze;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.util.math.MathHelper;

/**
 * 1.17's frozen hearts ({@code Gui.HeartType.FROZEN}): a fully frozen player's hearts are drawn from the frozen
 * sprites, unless poison or wither picks its own ({@code HeartType.forPlayer}: poisoned, withered, frozen, normal).
 * The sprites are 1.17's {@code icons.png} (the 1.17 texture layer): full at u 178, half at 187, the hardcore row
 * at v 45. Frozen hearts do not blink ({@code canBlink} false), so the hearts just lost show frozen too.
 *
 * <p>Forge's {@code GuiIngameForge.renderHealth} draws the bar; {@link #draws} replays its loop and gives the frozen
 * sprites over the red and blinking hearts it drew (the frozen shapes cover both), and an absorption heart again where
 * a frozen one went over it. Nothing here touches the client, so the server self-tests check it.
 */
public final class FrozenHearts {

    public static final int FULL_U = 178;
    public static final int HALF_U = 187;
    /** Forge's {@code MARGIN} for normal hearts: absorption full at +144, half at +153. */
    private static final int MARGIN = 16;

    private FrozenHearts() {
    }

    /** @return whether a player's hearts are frozen ones: fully frozen, without poison or wither */
    public static boolean frozen(EntityLivingBase player) {
        return FreezeTicks.fullyFrozen(player) && !player.isPotionActive(MobEffects.POISON)
                && !player.isPotionActive(MobEffects.WITHER);
    }

    /** @return whether the sprites are there: the 1.17 texture layer applies (Look &amp; Feel's textures at 1.17 or later) */
    public static boolean shown() {
        return Presentation.isAtLeast(LookArea.TEXTURES, "1.17");
    }

    /**
     * {@code GuiIngameForge.renderHealth}'s loop, at its own positions.
     *
     * @return {x, y, u} per sprite to draw over the bar Forge drew, in order (v is the bar's row)
     */
    public static List<int[]> draws(int health, int healthLast, boolean highlight, float healthMax, float absorb,
                                    int updateCounter, boolean regenActive, int left, int top) {
        List<int[]> out = new ArrayList<int[]>();
        int healthRows = MathHelper.ceil((healthMax + absorb) / 2.0F / 10.0F);
        int rowHeight = Math.max(10 - (healthRows - 2), 3);
        Random rand = new Random((long) (updateCounter * 312871));
        int regen = regenActive ? updateCounter % 25 : -1;
        float absorbRemaining = absorb;
        for (int i = MathHelper.ceil((healthMax + absorb) / 2.0F) - 1; i >= 0; --i) {
            int row = MathHelper.ceil((float) (i + 1) / 10.0F) - 1;
            int x = left + i % 10 * 8;
            int y = top - row * rowHeight;
            if (health <= 4) {
                y += rand.nextInt(2);
            }
            if (i == regen) {
                y -= 2;
            }
            boolean over = false;
            if (highlight) {
                if (i * 2 + 1 < healthLast) {
                    out.add(new int[] {x, y, FULL_U});
                    over = true;
                } else if (i * 2 + 1 == healthLast) {
                    out.add(new int[] {x, y, HALF_U});
                    over = true;
                }
            }
            if (absorbRemaining > 0.0F) {
                int u;
                if (absorbRemaining == absorb && absorb % 2.0F == 1.0F) {
                    u = MARGIN + 153;
                    absorbRemaining -= 1.0F;
                } else {
                    u = MARGIN + 144;
                    absorbRemaining -= 2.0F;
                }
                if (over) {
                    out.add(new int[] {x, y, u});
                }
            } else if (i * 2 + 1 < health) {
                out.add(new int[] {x, y, FULL_U});
            } else if (i * 2 + 1 == health) {
                out.add(new int[] {x, y, HALF_U});
            }
        }
        return out;
    }
}
