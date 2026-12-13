package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.mcfunction.nbt.ItemComponents;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/**
 * The command engine's item components ({@code give @s stick[custom_name='"A"']}, {@code components} in entity NBT,
 * item predicates) through this package's codec, so commands and data packs read components alike. The tag-only
 * methods stay the engine's basic ones. Since 1.9.0.
 */
public final class CommandComponents implements ItemComponents {

    private final ItemComponents basic = new ItemComponents.Basic();

    private CommandComponents() {
    }

    public static void install() {
        if (!(ItemComponents.get() instanceof CommandComponents)) {
            ItemComponents.use(new CommandComponents());
        }
    }

    @Override
    public void toLegacy(NBTTagCompound components, NBTTagCompound tag, int[] damage) {
        this.basic.toLegacy(components, tag, damage);
    }

    @Override
    public NBTTagCompound fromLegacy(@Nullable NBTTagCompound tag, int damage, boolean damageable) {
        return this.basic.fromLegacy(tag, damage, damageable);
    }

    @Override
    public ItemStack apply(ItemStack stack, NBTTagCompound components) {
        return Components.apply(stack.copy(), components, null);
    }

    @Override
    public NBTTagCompound read(ItemStack stack) {
        JsonObject json = Components.encode(stack);
        NBTTagCompound out = json.size() == 0 ? null : Nbt.compound(json);
        if (out == null) {
            return new NBTTagCompound();
        }
        // Raw NBT components are SNBT text in JSON; commands walk into them.
        for (String key : Components.RAW_NBT) {
            if (out.hasKey(key, Constants.NBT.TAG_STRING)) {
                NBTTagCompound raw = Components.snbt(out.getString(key));
                if (raw != null) {
                    out.setTag(key, raw);
                }
            }
        }
        return out;
    }

    @Override
    public boolean has(ItemStack stack, String component, @Nullable NBTBase value) {
        String key = Components.full(component);
        if (value == null) {
            return Components.encode(stack).has(key) || StandardComponents.prototype(key, stack) != null;
        }
        JsonObject want = new JsonObject();
        JsonElement v = Nbt.toJson(value);
        want.add(key, v);
        return Components.matches(stack, want, null);
    }
}
