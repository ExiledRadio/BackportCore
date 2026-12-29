package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.WorldPacks;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;

import net.minecraft.command.CommandException;
import net.minecraft.command.CommandReload;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;

/**
 * 1.12.2's {@code /reload} (advancements, functions, loot tables), which since Core 1.6.0 also reads the drop-in packs
 * and every tag again, as today's {@code /reload} does.
 *
 * @since 1.6.0
 */
public final class ReloadCommand extends CommandReload {

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        PackFolders.once(() -> reload(server, sender, args));
    }

    private void reload(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        PackFiles.forget();
        super.execute(server, sender, args);
        Tags.reload();
        DataRegistries.reloadServer();
        // Since 1.9.0: data pack enchantment values too.
        ModernEnchantments.load(true);
        // And the world's own data packs' recipes and tags, sent again to clients with Core (since 1.9.0).
        WorldPacks.reload(server);
    }
}
