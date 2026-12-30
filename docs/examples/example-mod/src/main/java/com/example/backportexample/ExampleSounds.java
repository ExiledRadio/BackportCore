package com.example.backportexample;

import com.exiledradio.backportcore.gameevent.GameEvents;

/** Turns game events on. Without a mod that asks for them, Core sends none, so nothing is slowed down for no reason. */
public final class ExampleSounds {

    private ExampleSounds() {
    }

    /** In pre-init. The version says whose rules to use; the second part can be your own setting. */
    public static void register() {
        GameEvents.require("1.20", () -> true);
    }
}
