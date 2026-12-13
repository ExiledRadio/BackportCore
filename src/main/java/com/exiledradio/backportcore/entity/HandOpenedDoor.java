package com.exiledradio.backportcore.entity;

/**
 * A {@code BlockDoor} of another material than wood that opens by hand: today's {@code BlockSetType.canOpenByHand}, true
 * for copper. Mobs treat it as a wooden door, as {@code DoorBlock.isWoodenDoor} does: zombies that break doors break it
 * on hard, and villagers open it (patches P186 and P187). Wooden doors need no marker; iron doors stay shut.
 *
 * @since 1.9.0
 */
public interface HandOpenedDoor {
}
