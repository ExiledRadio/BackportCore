package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.brigadier.suggestion.SuggestionProvider;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.PostEffects;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;

/**
 * 26.3's {@code posteffect add|remove <targets> <posteffect>}, {@code posteffect clear <targets>} and
 * {@code posteffect list <target>}, permission level 2 ({@code PostEffectCommand}). add, remove and clear count the
 * players they changed ({@code CommandResponseTracker}, non-zero elements): none fails, one names the player, more
 * give the count. list never fails and gives the number of effects. The id is not checked against anything (26.3's
 * server does not know the client's post effects either); the state and packet are {@link PostEffects}.
 *
 * @since 1.9.0
 */
public final class PostEffectCommands {

    static final SimpleCommandExceptionType ADD_FAILED = Errors.simple("Player already has the specified post effect");
    static final SimpleCommandExceptionType CLEAR_FAILED = Errors.simple("Player does not have any post effects to remove");
    static final SimpleCommandExceptionType REMOVE_FAILED = Errors.simple("Player does not have the specified post effect");

    /** {@code SuggestionProviders.POST_EFFECTS}: the post effects Core can draw, matched as {@code suggestResource}. */
    static final SuggestionProvider<Source> SUGGEST = (ctx, b) -> {
        String in = b.getRemaining().toLowerCase(Locale.ROOT);
        for (String id : PostEffects.known(ctx.getSource().entity)) {
            String path = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : null;
            if (id.startsWith(in) || path != null && path.startsWith(in)) {
                b.suggest(id);
            }
        }
        return b.buildFuture();
    };

    private PostEffectCommands() {
    }

    private interface Change {
        boolean apply(EntityPlayerMP p);
    }

    public static void register(CommandDispatcher<Source> d) {
        LiteralArgumentBuilder<Source> root = literal("posteffect");
        root.requires(level(2));
        root.then(literal("add").then(argument("targets", EntityArg.players()).then(argument("posteffect", Ids.id()).suggests(SUGGEST)
                .executes(ctx -> {
                    ResourceLocation id = Ids.id(ctx, "posteffect");
                    return change(ctx, p -> PostEffects.add(p, id), ADD_FAILED, "commands.posteffect.add.success", id);
                }))));
        root.then(literal("clear").then(argument("targets", EntityArg.players())
                .executes(ctx -> change(ctx, PostEffects::clear, CLEAR_FAILED, "commands.posteffect.clear.success", null))));
        root.then(literal("list").then(argument("target", EntityArg.player()).executes(PostEffectCommands::list)));
        root.then(literal("remove").then(argument("targets", EntityArg.players()).then(argument("posteffect", Ids.id()).suggests(SUGGEST)
                .executes(ctx -> {
                    ResourceLocation id = Ids.id(ctx, "posteffect");
                    return change(ctx, p -> PostEffects.remove(p, id), REMOVE_FAILED, "commands.posteffect.remove.success", id);
                }))));
        d.register(root);
    }

    private static int change(CommandContext<Source> ctx, Change change, SimpleCommandExceptionType failed, String key, ResourceLocation id)
            throws CommandSyntaxException {
        Collection<EntityPlayerMP> players = EntityArg.getPlayers(ctx, "targets");
        int changed = 0;
        EntityPlayerMP only = null;
        for (EntityPlayerMP p : players) {
            if (change.apply(p)) {
                changed++;
                only = changed == 1 ? p : null;
            }
        }
        if (changed == 0) {
            throw failed.create();
        }
        Object who = changed == 1 ? only.getDisplayName() : changed;
        TextComponentTranslation message = id == null
                ? new TextComponentTranslation(key + (changed == 1 ? ".single" : ".multiple"), who)
                : new TextComponentTranslation(key + (changed == 1 ? ".single" : ".multiple"), id.toString(), who);
        ctx.getSource().success(message, true);
        return changed;
    }

    private static int list(CommandContext<Source> ctx) throws CommandSyntaxException {
        EntityPlayerMP p = EntityArg.getPlayer(ctx, "target");
        List<ResourceLocation> ids = PostEffects.get(p);
        if (ids.isEmpty()) {
            ctx.getSource().success(new TextComponentTranslation("commands.posteffect.list.empty", p.getDisplayName()), false);
        } else {
            StringBuilder names = new StringBuilder();
            for (ResourceLocation id : ids) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(id);
            }
            ctx.getSource().success(new TextComponentTranslation("commands.posteffect.list.success", p.getDisplayName(), ids.size(),
                    names.toString()), false);
        }
        return ids.size();
    }
}
