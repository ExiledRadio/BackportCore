package com.exiledradio.backportcore.config;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.waterlog.builtin.BuiltinWater;

import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Writes edits made through the in-game config screen back onto the fields of {@code CoreConfig}. */
public final class ConfigSync {

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (BackportCore.MOD_ID.equals(event.getModID())) {
            ConfigManager.sync(BackportCore.MOD_ID, Config.Type.INSTANCE);
            BuiltinWater.settingsChanged();
        }
    }
}
