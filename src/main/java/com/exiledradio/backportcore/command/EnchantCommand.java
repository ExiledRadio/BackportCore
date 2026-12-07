package com.exiledradio.backportcore.command;

import net.minecraft.command.CommandEnchant;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 26.3's {@code /enchant <targets> <enchantment> [<level>]} (setting {@code commands.modernSyntax}): any living
 * entities' main-hand items, by today's ids (the family's enchantments are under {@code minecraft:}) or 1.12.2's
 * numbers, level 0 up to the enchantment's highest. 26.3's messages and errors; the result is the number of items
 * enchanted. 1.12.2's lines read the same, so they get 26.3's behavior (one player, by name, still works).
 */
public final class EnchantCommand extends CommandEnchant {

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.enchant.usage";
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2 || args.length > 3) {
            throw new WrongUsageException(getUsage(sender));
        }
        List<Entity> targets = Args.entities(server, sender, args[0]);
        Enchantment enchantment = enchantment(args[1]);
        if (enchantment == null) {
            throw new CommandException("argument.resource.not_found", id(args[1]), "minecraft:enchantment");
        }
        int level = args.length == 3 ? Args.intArg(args[2], 0, Integer.MAX_VALUE) : 1;
        if (level > enchantment.getMaxLevel()) {
            throw new CommandException("commands.enchant.failed.level", level, enchantment.getMaxLevel());
        }
        Responses<Entity> tracker = new Responses<Entity>();
        boolean one = targets.size() == 1;
        for (Entity entity : targets) {
            if (!(entity instanceof EntityLivingBase)) {
                if (one) {
                    throw new CommandException("commands.enchant.failed.entity", entity.getDisplayName().getUnformattedText());
                }
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) entity;
            ItemStack item = living.getHeldItemMainhand();
            if (item.isEmpty()) {
                if (one) {
                    throw new CommandException("commands.enchant.failed.itemless", living.getDisplayName().getUnformattedText());
                }
                continue;
            }
            if (enchantment.canApply(item) && compatible(item, enchantment)) {
                if (level > 0) {
                    item.addEnchantment(enchantment, level);
                }
                tracker.track(entity);
            } else if (one) {
                throw new CommandException("commands.enchant.failed.incompatible", item.getDisplayName());
            }
        }
        ITextComponent name = fullName(enchantment, level);
        tracker.send(sender, this, new CommandException("commands.enchant.failed"), true,
                "commands.enchant.success.single", "commands.enchant.success.multiple", who -> new Object[] {name, who});
    }

    /** 26.3's {@code isEnchantmentCompatible}: compatible with every enchantment the item has (itself included). */
    private static boolean compatible(ItemStack item, Enchantment enchantment) {
        for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(item).entrySet()) {
            if (!enchantment.isCompatibleWith(e.getKey())) {
                return false;
            }
        }
        return true;
    }

    /** 26.3's {@code Enchantment.getFullname}: red for a curse, gray otherwise, the level unless it is a one-level 1. */
    static ITextComponent fullName(Enchantment enchantment, int level) {
        ITextComponent out = new TextComponentTranslation(enchantment.getName());
        out.getStyle().setColor(enchantment.isCurse() ? TextFormatting.RED : TextFormatting.GRAY);
        if (level != 1 || enchantment.getMaxLevel() != 1) {
            out.appendText(" ").appendSibling(new TextComponentTranslation("enchantment.level." + level));
        }
        return out;
    }

    /** By today's id ({@code sharpness}, {@code minecraft:swift_sneak}) or 1.12.2's number. */
    @Nullable
    private static Enchantment enchantment(String word) {
        try {
            Enchantment byNumber = Enchantment.getEnchantmentByID(Integer.parseInt(word));
            if (byNumber != null) {
                return byNumber;
            }
        } catch (NumberFormatException ignored) {
            // a name
        }
        return Enchantment.REGISTRY.getObject(id(word));
    }

    /** By namespace and path: 1.12.2's one-string constructor drops a one-letter namespace. */
    private static ResourceLocation id(String word) {
        int colon = word.indexOf(':');
        return colon < 0 ? new ResourceLocation("minecraft", word) : new ResourceLocation(word.substring(0, colon), word.substring(colon + 1));
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2) {
            return getListOfStringsMatchingLastWord(args, Enchantment.REGISTRY.getKeys());
        }
        return Collections.emptyList();
    }
}
