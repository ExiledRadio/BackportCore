package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.enchantment.EffectContext;
import com.exiledradio.backportcore.enchantment.FunctionRunner;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.util.ResourceIds;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/**
 * An enchantment's {@code run_function} through today's command engine, as today's game runs it: the entity as the
 * source at function level 2, at the effect's place. Without the engine (functions off, no server yet) or for an id no
 * pack has, the runner before it (1.12.2's function engine) takes it. Since 1.9.0.
 */
final class EffectFunctions extends FunctionRunner {

    private final FunctionRunner fallback;

    private EffectFunctions(FunctionRunner fallback) {
        this.fallback = fallback;
    }

    static void install() {
        if (!(FunctionRunner.get() instanceof EffectFunctions)) {
            FunctionRunner.set(new EffectFunctions(FunctionRunner.get()));
        }
    }

    @Override
    public void reload() {
        this.fallback.reload();
    }

    @Override
    public void run(String function, EffectContext ctx, @Nullable Entity as, @Nullable Vec3d at) {
        Engine engine = Engine.get();
        Functions functions = Functions.get();
        McFunction fn = null;
        if (engine != null && functions != null && !function.isEmpty() && ctx.world instanceof WorldServer) {
            try {
                fn = functions.function(ResourceIds.of(function));
            } catch (RuntimeException e) {
                fn = null;
            }
        }
        if (fn == null) {
            this.fallback.run(function, ctx, as, at);
            return;
        }
        Source source = as != null ? Source.entity(as, Functions.LEVEL)
                : Source.server(ctx.world.getMinecraftServer()).withLevel(Functions.LEVEL).withWorld((WorldServer) ctx.world);
        if (at != null) {
            source = source.withPos(at);
        }
        try {
            Exec.call(engine, fn, source.withSilent(), null);
        } catch (CommandSyntaxException e) {
            BackportCore.LOGGER.debug("Enchantment function {} failed: {}", function, e.getMessage());
        }
    }
}
