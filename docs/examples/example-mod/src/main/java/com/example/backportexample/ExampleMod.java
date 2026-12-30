package com.example.backportexample;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/**
 * Start here. Every other class shows one part of Backport Core. Most of them use the blocks and items in ExampleBlocks.
 *
 * "required-after" makes Forge ask for Backport Core when it is missing, and loads it before this mod.
 */
@Mod(modid = ExampleMod.MOD_ID, name = "Backport Example", version = "1.0.0",
        dependencies = "required-after:backportcore@[1.9.5,)")
public class ExampleMod {

    public static final String MOD_ID = "backportexample";

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        // Blocks and items register themselves in ExampleBlocks (Forge's registry events).
        ExampleTrades.register();
        ExampleLoot.register();
        ExampleSounds.register();
        ExamplePlayerData.register();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ExampleSmithing.register();
        ExampleCopper.register();
    }
}
