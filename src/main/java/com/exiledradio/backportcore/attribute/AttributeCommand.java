package com.exiledradio.backportcore.attribute;

import com.exiledradio.backportcore.command.Args;

import com.mojang.authlib.GameProfile;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 26.3's {@code /attribute} (1.16, with 1.21's {@code base reset} and named modifiers), permission level 2:
 * <pre>
 * /attribute &lt;target&gt; &lt;attribute&gt; get [&lt;scale&gt;]
 * /attribute &lt;target&gt; &lt;attribute&gt; base get [&lt;scale&gt;]
 * /attribute &lt;target&gt; &lt;attribute&gt; base set &lt;value&gt;
 * /attribute &lt;target&gt; &lt;attribute&gt; base reset
 * /attribute &lt;target&gt; &lt;attribute&gt; modifier add &lt;id&gt; &lt;value&gt; add_value|add_multiplied_base|add_multiplied_total
 * /attribute &lt;target&gt; &lt;attribute&gt; modifier remove &lt;id&gt;
 * /attribute &lt;target&gt; &lt;attribute&gt; modifier value get &lt;id&gt; [&lt;scale&gt;]
 * </pre>
 * The attribute is today's id ({@code minecraft:scale}, {@code minecraft:max_health}) or 1.12.2's name
 * ({@code generic.maxHealth}). A modifier's id is a name ({@code example:boost}), stored as 1.12.2's modifier with that
 * name and a UUID made from it, or a UUID. The result of {@code get} is the value times the scale, rounded down.
 */
public final class AttributeCommand extends CommandBase {

    private static final String[] OPERATIONS = {"add_value", "add_multiplied_base", "add_multiplied_total"};

    @Override
    public String getName() {
        return "attribute";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.attribute.usage";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 3) {
            throw new WrongUsageException(getUsage(sender));
        }
        Entity found = Args.entity(server, sender, args[0]);
        if (!(found instanceof EntityLivingBase)) {
            throw new CommandException("commands.attribute.failed.entity", found.getDisplayName());
        }
        EntityLivingBase target = (EntityLivingBase) found;
        IAttributeInstance attribute = CoreAttributes.byName(target, args[1]);
        if (attribute == null) {
            throw new CommandException("commands.attribute.failed.no_attribute", target.getDisplayName(), new TextComponentString(args[1]));
        }
        ITextComponent name = name(attribute);
        String verb = args[2];
        if ("get".equals(verb) && args.length <= 4) {
            double value = attribute.getAttributeValue();
            result(sender, value, args.length == 4 ? scale(args[3]) : 1.0D);
            notifyCommandListener(sender, this, "commands.attribute.value.get.success", name, target.getDisplayName(), number(value));
        } else if ("base".equals(verb) && args.length >= 4) {
            base(sender, target, attribute, name, args);
        } else if ("modifier".equals(verb) && args.length >= 5) {
            modifier(sender, target, attribute, name, args);
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    private void base(ICommandSender sender, EntityLivingBase target, IAttributeInstance attribute, ITextComponent name,
            String[] args) throws CommandException {
        if ("get".equals(args[3]) && args.length <= 5) {
            double value = attribute.getBaseValue();
            result(sender, value, args.length == 5 ? scale(args[4]) : 1.0D);
            notifyCommandListener(sender, this, "commands.attribute.base_value.get.success", name, target.getDisplayName(), number(value));
        } else if ("set".equals(args[3]) && args.length == 5) {
            double value = parseDouble(args[4]);
            attribute.setBaseValue(value);
            CoreAttributes.refreshSize(target);
            notifyCommandListener(sender, this, "commands.attribute.base_value.set.success", name, target.getDisplayName(), number(value));
        } else if ("reset".equals(args[3]) && args.length == 4) {
            double value = defaultBase(target, attribute);
            attribute.setBaseValue(value);
            CoreAttributes.refreshSize(target);
            notifyCommandListener(sender, this, "commands.attribute.base_value.reset.success", name, target.getDisplayName(), number(value));
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    /**
     * The bases a new player starts with, by attribute name: a player has no (World) constructor, so one is made once
     * here. Packs reset a player's attributes every tick.
     */
    @Nullable
    private static Map<String, Double> playerBases;

    /** The base a new entity of the same kind starts with (1.21.4's {@code base reset}). */
    private static double defaultBase(EntityLivingBase target, IAttributeInstance attribute) {
        String name = attribute.getAttribute().getName();
        Double base = null;
        try {
            if (target instanceof EntityPlayer) {
                if (playerBases == null && target.world instanceof WorldServer) {
                    playerBases = bases(new FakePlayer((WorldServer) target.world, new GameProfile(UUID.randomUUID(), "[Attributes]")));
                }
                base = playerBases == null ? null : playerBases.get(name);
            } else {
                // Not EntityList.newEntity: it prints a stack trace for a class it cannot build.
                base = bases(target.getClass().getConstructor(World.class).newInstance(target.world)).get(name);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // a mob that cannot be built away from the world: the attribute's own default
        }
        return base == null ? attribute.getAttribute().getDefaultValue() : base;
    }

    private static Map<String, Double> bases(EntityLivingBase fresh) {
        Map<String, Double> out = new HashMap<String, Double>();
        for (IAttributeInstance i : fresh.getAttributeMap().getAllAttributes()) {
            out.put(i.getAttribute().getName(), i.getBaseValue());
        }
        return out;
    }

    private void modifier(ICommandSender sender, EntityLivingBase target, IAttributeInstance attribute, ITextComponent name,
            String[] args) throws CommandException {
        String op = args[3];
        if ("add".equals(op) && args.length == 7) {
            String id = args[4];
            UUID uuid = uuid(id);
            if (attribute.getModifier(uuid) != null) {
                throw new CommandException("commands.attribute.failed.modifier_already_present", new TextComponentString(id), name,
                        target.getDisplayName());
            }
            double amount = parseDouble(args[5]);
            int operation = Arrays.asList(OPERATIONS).indexOf(args[6].toLowerCase(Locale.ROOT));
            if (operation < 0) {
                throw new WrongUsageException(getUsage(sender));
            }
            attribute.applyModifier(new AttributeModifier(uuid, id, amount, operation));
            CoreAttributes.refreshSize(target);
            notifyCommandListener(sender, this, "commands.attribute.modifier.add.success", new TextComponentString(id), name,
                    target.getDisplayName());
        } else if ("remove".equals(op) && args.length == 5) {
            String id = args[4];
            UUID uuid = uuid(id);
            if (attribute.getModifier(uuid) == null) {
                throw new CommandException("commands.attribute.failed.no_modifier", name, target.getDisplayName(), new TextComponentString(id));
            }
            attribute.removeModifier(uuid);
            CoreAttributes.refreshSize(target);
            notifyCommandListener(sender, this, "commands.attribute.modifier.remove.success", new TextComponentString(id), name,
                    target.getDisplayName());
        } else if ("value".equals(op) && args.length >= 6 && args.length <= 7 && "get".equals(args[4])) {
            String id = args[5];
            AttributeModifier m = attribute.getModifier(uuid(id));
            if (m == null) {
                throw new CommandException("commands.attribute.failed.no_modifier", name, target.getDisplayName(), new TextComponentString(id));
            }
            result(sender, m.getAmount(), args.length == 7 ? scale(args[6]) : 1.0D);
            notifyCommandListener(sender, this, "commands.attribute.modifier.value.get.success", new TextComponentString(id), name,
                    target.getDisplayName(), number(m.getAmount()));
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    /** A modifier id: a UUID as itself, anything else (a name like {@code example:boost}) as a UUID made from it. */
    static UUID uuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException notUuid) {
            return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static double scale(String word) throws CommandException {
        return parseDouble(word);
    }

    private static void result(ICommandSender sender, double value, double scale) {
        sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, (int) Math.floor(value * scale));
    }

    private static String number(double value) {
        return String.valueOf(value);
    }

    /** The attribute's name as today's game shows it ({@code attribute.name.scale}, "Scale"). */
    private static ITextComponent name(IAttributeInstance attribute) {
        String id = CoreAttributes.modernId(attribute.getAttribute());
        String path = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        return new TextComponentTranslation("attribute.name." + path);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        switch (args.length) {
            case 1:
                return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
            case 2:
                return getListOfStringsMatchingLastWord(args, CoreAttributes.knownIds());
            case 3:
                return getListOfStringsMatchingLastWord(args, "get", "base", "modifier");
            case 4:
                return "base".equals(args[2]) ? getListOfStringsMatchingLastWord(args, "get", "set", "reset")
                        : "modifier".equals(args[2]) ? getListOfStringsMatchingLastWord(args, "add", "remove", "value")
                        : Collections.<String>emptyList();
            case 5:
                return "modifier".equals(args[2]) && "value".equals(args[3]) ? getListOfStringsMatchingLastWord(args, "get")
                        : Collections.<String>emptyList();
            case 7:
                return "modifier".equals(args[2]) && "add".equals(args[3]) ? getListOfStringsMatchingLastWord(args, OPERATIONS)
                        : Collections.<String>emptyList();
            default:
                return Collections.emptyList();
        }
    }

    /** None: the target is one entity ({@link Args#entity}), not one run per match. */
    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }
}
