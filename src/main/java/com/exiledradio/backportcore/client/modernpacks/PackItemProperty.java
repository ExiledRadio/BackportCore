package com.exiledradio.backportcore.client.modernpacks;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.structure.ModernNbt;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.Block;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.IItemPropertyGetter;
import net.minecraft.item.Item;
import net.minecraft.item.ItemElytra;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * What an item model definition can ask ({@code property}), as 26.4 answers it, from 1.12.2's stack and world; and the
 * predicates of the older {@code overrides}.
 */
@SideOnly(Side.CLIENT)
final class PackItemProperty {

    interface Condition {
        boolean get(PackItemNode.Context c);
    }

    interface Range {
        float get(PackItemNode.Context c);
    }

    interface Select {
        @Nullable
        JsonElement get(PackItemNode.Context c);

        /** @return whether the values are ids ({@code minecraft:} may be left out) */
        boolean names();
    }

    private PackItemProperty() {
    }

    private static String property(JsonObject o) {
        return PackItemNode.strip(o.get("property").getAsString());
    }

    private static int index(JsonObject o) {
        return o.has("index") ? o.get("index").getAsInt() : 0;
    }

    private static boolean flag(JsonObject o, String key, boolean or) {
        return o.has(key) ? o.get(key).getAsBoolean() : or;
    }

    // ---- custom_model_data

    /** @return one of {@code custom_model_data}'s lists; a plain number is the first of the floats */
    @Nullable
    static JsonArray customModelData(ItemStack stack, String list) {
        if (!stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey("CustomModelData") && !tag.hasKey("BCComponents")) {
            return null;
        }
        JsonObject o = PackItemNode.object(stack, "minecraft:custom_model_data");
        return o != null && o.has(list) && o.get(list).isJsonArray() ? o.getAsJsonArray(list) : null;
    }

    private static float customFloat(ItemStack stack, int index) {
        JsonArray a = customModelData(stack, "floats");
        return a != null && index < a.size() ? a.get(index).getAsFloat() : 0;
    }

    // ---- condition

    static Condition condition(JsonObject o) {
        String p = property(o);
        switch (p) {
            case "using_item":
                return c -> using(c);
            case "broken":
                return c -> c.stack.isItemStackDamageable() && c.stack.getItemDamage() >= c.stack.getMaxDamage() - 1;
            case "damaged":
                return c -> c.stack.isItemDamaged();
            case "has_component": {
                String id = Components.full(o.get("component").getAsString());
                boolean own = flag(o, "ignore_default", false);
                return c -> has(c.stack, id, own);
            }
            case "fishing_rod/cast":
                return c -> cast(c);
            case "bundle/has_selected_item":
                return c -> !selected(c.stack).isEmpty();
            case "selected":
                return c -> c.holder instanceof EntityPlayerSP && ((EntityPlayer) c.holder).inventory.getCurrentItem() == c.stack;
            case "carried":
                return c -> c.holder instanceof EntityPlayerSP && ((EntityPlayer) c.holder).inventory.getItemStack() == c.stack;
            case "extended_view":
                return c -> "gui".equals(c.display) && GuiScreen.isShiftKeyDown();
            case "keybind_down": {
                String name = o.get("keybind").getAsString();
                return c -> {
                    for (KeyBinding k : Minecraft.getMinecraft().gameSettings.keyBindings) {
                        if (k.getKeyDescription().equals(name)) {
                            return k.isKeyDown();
                        }
                    }
                    return false;
                };
            }
            case "view_entity":
                return c -> {
                    Entity view = Minecraft.getMinecraft().getRenderViewEntity();
                    return c.holder == (view != null ? view : Minecraft.getMinecraft().player);
                };
            case "custom_model_data": {
                int index = index(o);
                return c -> {
                    JsonArray a = customModelData(c.stack, "flags");
                    return a != null && index < a.size() && truth(a.get(index));
                };
            }
            case "component": {
                JsonObject test = new JsonObject();
                test.add(Components.full(o.get("predicate").getAsString()), o.get("value"));
                return c -> Components.matchesPredicates(c.stack, test, null);
            }
            default:
                throw new JsonParseException("unknown condition " + p);
        }
    }

    private static boolean truth(JsonElement e) {
        JsonPrimitive p = e.getAsJsonPrimitive();
        return p.isBoolean() ? p.getAsBoolean() : p.isNumber() ? p.getAsInt() != 0 : Boolean.parseBoolean(p.getAsString());
    }

    private static boolean using(PackItemNode.Context c) {
        return c.holder != null && c.holder.isHandActive() && c.holder.getActiveItemStack() == c.stack;
    }

    private static boolean cast(PackItemNode.Context c) {
        if (!(c.holder instanceof EntityPlayer) || ((EntityPlayer) c.holder).fishEntity == null) {
            return false;
        }
        EntityPlayer p = (EntityPlayer) c.holder;
        boolean main = p.getHeldItemMainhand().getItem() instanceof ItemFishingRod;
        return (main ? p.getHeldItemMainhand() : p.getHeldItemOffhand()) == c.stack;
    }

    /** Components every item has today. */
    private static final Set<String> EVERY = new HashSet<>(Arrays.asList(
            "minecraft:max_stack_size", "minecraft:lore", "minecraft:enchantments", "minecraft:repair_cost", "minecraft:attribute_modifiers",
            "minecraft:rarity", "minecraft:item_name", "minecraft:item_model", "minecraft:break_sound", "minecraft:tooltip_display",
            "minecraft:use_effects", "minecraft:swing_animation"));

    static boolean has(ItemStack s, String id, boolean own) {
        if (Components.value(s, id) != null) {
            return !own || !"minecraft:damage".equals(id) || s.isItemDamaged();
        }
        if (own || Components.removed(s, id)) {
            return false;
        }
        if (EVERY.contains(id) || Components.valueOrDefault(s, id) != null) {
            return true;
        }
        Item item = s.getItem();
        switch (id) {
            case "minecraft:damage":
            case "minecraft:max_damage":
                return s.isItemStackDamageable();
            case "minecraft:food":
            case "minecraft:consumable":
                return item instanceof ItemFood;
            case "minecraft:tool":
                return item instanceof ItemTool || item instanceof ItemSword
                        || item instanceof ItemShears;
            case "minecraft:weapon":
                return item instanceof ItemTool || item instanceof ItemSword;
            case "minecraft:enchantable":
                return item.getItemEnchantability(s) > 0;
            case "minecraft:equippable":
                return EntityLiving.getSlotForItemStack(s).getSlotType() == EntityEquipmentSlot.Type.ARMOR;
            case "minecraft:glider":
                return item instanceof ItemElytra;
            case "minecraft:stored_enchantments":
                return item == Items.ENCHANTED_BOOK;
            case "minecraft:potion_contents":
                return item instanceof ItemPotion || item == Items.TIPPED_ARROW;
            case "minecraft:fireworks":
                return item == Items.FIREWORKS;
            case "minecraft:bundle_contents":
                return Components.modernId(s).endsWith("bundle");
            case "minecraft:container":
                return Block.getBlockFromItem(item) instanceof BlockShulkerBox;
            case "minecraft:banner_patterns":
                return item == Items.BANNER || item == Items.SHIELD;
            case "minecraft:map_color":
            case "minecraft:map_decorations":
                return item == Items.FILLED_MAP;
            case "minecraft:writable_book_content":
                return item == Items.WRITABLE_BOOK;
            default:
                return false;
        }
    }

    /** @return the item a bundle has picked ({@code SelectedItem}, set while the mouse is over it), or empty */
    static ItemStack selected(ItemStack bundle) {
        NBTTagCompound tag = bundle.getTagCompound();
        if (tag == null || !tag.hasKey("SelectedItem", 99)) {
            return ItemStack.EMPTY;
        }
        int at = tag.getInteger("SelectedItem");
        NBTTagList items = tag.getTagList("BundleContents", 10);
        return at >= 0 && at < items.tagCount() ? new ItemStack(items.getCompoundTagAt(at)) : ItemStack.EMPTY;
    }

    /** @return how full a bundle is, 1 a full one: each item its share of a stack, a bundle in it a 16th more than it holds */
    private static float fullness(ItemStack bundle, int depth) {
        NBTTagCompound tag = bundle.getTagCompound();
        if (tag == null || !tag.hasKey("BundleContents", 9) || depth > 8) {
            return 0;
        }
        NBTTagList items = tag.getTagList("BundleContents", 10);
        float full = 0;
        for (int i = 0; i < items.tagCount(); i++) {
            ItemStack s = new ItemStack(items.getCompoundTagAt(i));
            if (!s.isEmpty()) {
                boolean inner = s.hasTagCompound() && s.getTagCompound().hasKey("BundleContents", 9);
                full += inner ? 1 / 16F + fullness(s, depth + 1) : (float) s.getCount() / s.getMaxStackSize();
            }
        }
        return full;
    }

    // ---- select

    private interface Name {
        @Nullable
        String of(PackItemNode.Context c);
    }

    private static Select named(boolean names, Name name) {
        return new Select() {
            @Override
            public JsonElement get(PackItemNode.Context c) {
                String s = name.of(c);
                return s == null ? null : new JsonPrimitive(s);
            }

            @Override
            public boolean names() {
                return names;
            }
        };
    }

    static Select select(JsonObject o) {
        String p = property(o);
        switch (p) {
            case "main_hand":
                return named(false, c -> c.holder == null ? null : c.holder.getPrimaryHand() == EnumHandSide.LEFT ? "left" : "right");
            case "charge_type":
                return named(false, PackItemProperty::charge);
            case "trim_material":
                return named(true, PackItemProperty::trim);
            case "block_state": {
                String key = o.get("block_state_property").getAsString();
                return named(false, c -> {
                    JsonObject t = PackItemNode.object(c.stack, "minecraft:block_state");
                    return t == null || !t.has(key) ? null : t.get(key).getAsString();
                });
            }
            case "display_context":
                return named(false, c -> c.display);
            case "local_time":
                return named(false, new LocalTime(o));
            case "context_entity_type":
                return named(true, c -> c.holder == null ? null : ModernNbt.todayEntity(c.holder));
            case "context_dimension":
                return named(true, c -> world(c) == null ? null : dimension(world(c)));
            case "custom_model_data": {
                int index = index(o);
                return named(false, c -> {
                    JsonArray a = customModelData(c.stack, "strings");
                    return a != null && index < a.size() ? a.get(index).getAsString() : null;
                });
            }
            case "component": {
                String id = Components.full(o.get("component").getAsString());
                return new Select() {
                    @Override
                    public JsonElement get(PackItemNode.Context c) {
                        return Components.valueOrDefault(c.stack, id);
                    }

                    @Override
                    public boolean names() {
                        return true;
                    }
                };
            }
            default:
                throw new JsonParseException("unknown selection " + p);
        }
    }

    private static String dimension(World w) {
        int id = w.provider.getDimension();
        return id == 0 ? "minecraft:overworld" : id == -1 ? "minecraft:the_nether" : id == 1 ? "minecraft:the_end"
                : Components.full(w.provider.getDimensionType().getName());
    }

    @Nullable
    private static String trim(PackItemNode.Context c) {
        JsonObject t = PackItemNode.object(c.stack, "minecraft:trim");
        return t == null || !t.has("material") || !t.get("material").isJsonPrimitive() ? null : t.get("material").getAsString();
    }

    private static String charge(PackItemNode.Context c) {
        JsonElement e = Components.value(c.stack, "minecraft:charged_projectiles");
        if (e != null && e.isJsonArray()) {
            return e.getAsJsonArray().size() == 0 ? "none" : e.toString().contains("firework_rocket") ? "rocket" : "arrow";
        }
        return own("charged", c) < 1 ? "none" : own("firework", c) >= 1 ? "rocket" : "arrow";
    }

    /** The clock on the wall. Java's own formats: 1.12.2's ICU came without its calendars' data. */
    private static final class LocalTime implements Name {
        private final SimpleDateFormat format;
        private long next;
        private String last = "";

        LocalTime(JsonObject o) {
            Locale locale = Locale.forLanguageTag(o.has("locale") ? o.get("locale").getAsString().replace('_', '-') : "");
            format = new SimpleDateFormat(o.get("pattern").getAsString(), locale);
            if (o.has("time_zone")) {
                format.setTimeZone(TimeZone.getTimeZone(o.get("time_zone").getAsString()));
            }
            format.format(new Date());
        }

        @Override
        public String of(PackItemNode.Context c) {
            long now = Minecraft.getSystemTime();
            if (now >= next) {
                next = now + 1000;
                last = format.format(new Date());
            }
            return last;
        }
    }

    /** @return whether a value is a case's: ids with or without {@code minecraft:}, numbers by value, true and 1 alike */
    static boolean same(JsonElement a, JsonElement b, boolean names) {
        if (a.isJsonPrimitive() && b.isJsonPrimitive()) {
            JsonPrimitive p = a.getAsJsonPrimitive();
            JsonPrimitive q = b.getAsJsonPrimitive();
            if (p.isString() && q.isString()) {
                return p.getAsString().equals(q.getAsString())
                        || names && Components.full(p.getAsString()).equals(Components.full(q.getAsString()));
            }
            return p.isString() == q.isString() && number(p) == number(q);
        }
        if (a.isJsonArray() && b.isJsonArray()) {
            JsonArray x = a.getAsJsonArray();
            JsonArray y = b.getAsJsonArray();
            if (x.size() != y.size()) {
                return false;
            }
            for (int i = 0; i < x.size(); i++) {
                if (!same(x.get(i), y.get(i), names)) {
                    return false;
                }
            }
            return true;
        }
        if (a.isJsonObject() && b.isJsonObject()) {
            JsonObject x = a.getAsJsonObject();
            JsonObject y = b.getAsJsonObject();
            if (x.size() != y.size()) {
                return false;
            }
            for (Map.Entry<String, JsonElement> e : x.entrySet()) {
                JsonElement v = y.get(e.getKey());
                if (v == null) {
                    v = y.get(PackItemNode.strip(e.getKey()));
                }
                if (v == null || !same(e.getValue(), v, names)) {
                    return false;
                }
            }
            return true;
        }
        return a.equals(b);
    }

    private static double number(JsonPrimitive p) {
        return p.isBoolean() ? p.getAsBoolean() ? 1 : 0 : p.getAsDouble();
    }

    // ---- range_dispatch

    static Range range(JsonObject o) {
        String p = property(o);
        switch (p) {
            case "custom_model_data": {
                int index = index(o);
                return c -> customFloat(c.stack, index);
            }
            case "bundle/fullness":
                return c -> fullness(c.stack, 0);
            case "damage": {
                boolean share = flag(o, "normalize", true);
                return c -> {
                    float most = c.stack.getMaxDamage();
                    float d = c.stack.isItemStackDamageable() ? c.stack.getItemDamage() : 0;
                    return share ? most == 0 ? 0 : MathHelper.clamp(d / most, 0, 1) : MathHelper.clamp(d, 0, most);
                };
            }
            case "count": {
                boolean share = flag(o, "normalize", true);
                return c -> {
                    float most = c.stack.getMaxStackSize();
                    return share ? MathHelper.clamp(c.stack.getCount() / most, 0, 1) : MathHelper.clamp(c.stack.getCount(), 0, most);
                };
            }
            case "cooldown":
                return c -> c.holder instanceof EntityPlayer ? ((EntityPlayer) c.holder).getCooldownTracker().getCooldown(c.stack.getItem(), 0) : 0;
            case "use_duration": {
                boolean left = flag(o, "remaining", false);
                return c -> !using(c) ? 0 : left ? c.holder.getItemInUseCount() : c.stack.getMaxItemUseDuration() - c.holder.getItemInUseCount();
            }
            case "use_cycle": {
                float period = o.has("period") ? o.get("period").getAsFloat() : 1;
                return c -> !using(c) ? 0 : c.holder.getItemInUseCount() % period;
            }
            case "crossbow/pull":
                return c -> !using(c) || !"none".equals(charge(c)) ? 0 : pull(c);
            case "time":
                return new Time(o);
            case "compass":
                return new Compass(o);
            default:
                throw new JsonParseException("unknown range " + p);
        }
    }

    /** How far a crossbow is drawn: its item's own answer (quick charge counted), else over today's 25 ticks. */
    private static float pull(PackItemNode.Context c) {
        float own = own("pull", c);
        return own != Float.NEGATIVE_INFINITY ? own : (c.stack.getMaxItemUseDuration() - c.holder.getItemInUseCount()) / 25F;
    }

    @Nullable
    private static World world(PackItemNode.Context c) {
        return c.world != null ? c.world : c.holder != null ? c.holder.world : Minecraft.getMinecraft().world;
    }

    /** @return what has the stack: its holder, its frame, or the dropped item it is (only a world without a holder says so) */
    @Nullable
    private static Entity owner(PackItemNode.Context c) {
        if (c.holder != null || c.stack.isOnItemFrame()) {
            return c.holder != null ? c.holder : c.stack.getItemFrame();
        }
        if (c.world != null) {
            for (Entity e : c.world.loadedEntityList) {
                if (e instanceof EntityItem && ((EntityItem) e).getItem() == c.stack) {
                    return e;
                }
            }
        }
        return null;
    }

    /** A needle that swings to where it points, as 1.12.2's and today's do: once a tick. */
    private static final class Needle {
        private final float slow;
        private final boolean wobble;
        private float at;
        private float speed;
        private long tick = Long.MIN_VALUE;

        Needle(boolean wobble, float slow) {
            this.wobble = wobble;
            this.slow = slow;
        }

        float to(long now, float target) {
            if (!wobble) {
                return at = target;
            }
            if (tick != now) {
                tick = now;
                speed += (wrap(target - at + 0.5F) - 0.5F) * 0.1F;
                speed *= slow;
                at = wrap(at + speed);
            }
            return at;
        }
    }

    private static float wrap(double v) {
        return MathHelper.positiveModulo((float) v, 1.0F);
    }

    private static final class Time implements Range {
        private final String source;
        private final Needle needle;
        private final Random random = new Random();

        Time(JsonObject o) {
            source = o.get("source").getAsString();
            if (!source.equals("random") && !source.equals("daytime") && !source.equals("moon_phase")) {
                throw new JsonParseException("unknown time source " + source);
            }
            needle = new Needle(flag(o, "wobble", true), 0.9F);
        }

        @Override
        public float get(PackItemNode.Context c) {
            World w = world(c);
            if (w == null || owner(c) == null) {
                return 0;
            }
            float target = source.equals("random") ? random.nextFloat() : source.equals("daytime") ? w.getCelestialAngle(1.0F) : w.getMoonPhase() / 8F;
            return needle.to(w.getTotalWorldTime(), target);
        }
    }

    private static final class Compass implements Range {
        private final String target;
        private final Needle needle;
        private final Needle lost;
        private final Random random = new Random();

        Compass(JsonObject o) {
            target = o.get("target").getAsString();
            if (!target.equals("none") && !target.equals("lodestone") && !target.equals("spawn") && !target.equals("recovery")) {
                throw new JsonParseException("unknown compass target " + target);
            }
            boolean wobble = flag(o, "wobble", true);
            needle = new Needle(wobble, 0.8F);
            lost = new Needle(wobble, 0.8F);
        }

        @Override
        public float get(PackItemNode.Context c) {
            World w = world(c);
            Entity at = owner(c);
            if (w == null || at == null) {
                return 0;
            }
            if (target.equals("recovery") || target.equals("lodestone")) {
                // A backport's compass knows its own target (Wild Update's recovery compass, the Nether Update's lodestones).
                float own = own("angle", c);
                if (own != Float.NEGATIVE_INFINITY && c.stack.getItem() != Items.COMPASS) {
                    return own;
                }
            }
            long now = w.getTotalWorldTime();
            BlockPos to = to(c, w);
            if (to == null || at.getDistanceSqToCenter(to) < 1.0E-5F) {
                return wrap(lost.to(now, random.nextFloat()) + c.seed * 1327217883 / 2.1474836E9F);
            }
            float angle = (float) (Math.atan2(to.getZ() + 0.5 - at.posZ, to.getX() + 0.5 - at.posX) / (Math.PI * 2));
            if (at == Minecraft.getMinecraft().player) {
                return wrap(angle + needle.to(now, 0.5F - (wrap(at.rotationYaw / 360.0) - 0.25F)));
            }
            float yaw = at instanceof EntityItemFrame
                    ? 180 + ((EntityItemFrame) at).facingDirection.getHorizontalIndex() * 90
                    : at instanceof EntityLivingBase ? ((EntityLivingBase) at).renderYawOffset : at.rotationYaw;
            return wrap(0.5F - (wrap(yaw / 360.0) - 0.25F - angle));
        }

        @Nullable
        private BlockPos to(PackItemNode.Context c, World w) {
            if (target.equals("spawn")) {
                return w.provider.isSurfaceWorld() ? w.getSpawnPoint() : null;
            }
            if (target.equals("lodestone")) {
                JsonObject t = PackItemNode.object(c.stack, "minecraft:lodestone_tracker");
                JsonObject p = t != null && t.has("target") && t.get("target").isJsonObject() ? t.getAsJsonObject("target") : null;
                if (p != null && p.has("pos") && p.get("pos").isJsonArray()) {
                    JsonArray a = p.getAsJsonArray("pos");
                    String d = p.has("dimension") ? Components.full(p.get("dimension").getAsString()) : "minecraft:overworld";
                    return d.equals(dimension(w)) ? new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()) : null;
                }
            }
            return null;
        }
    }

    // ---- overrides' predicates

    /** @return the item's own 1.12.2 property (vanilla's or a backport's), or negative infinity */
    private static float own(String name, PackItemNode.Context c) {
        IItemPropertyGetter g = c.stack.getItem().getPropertyGetter(new ResourceLocation("minecraft", name));
        if (g == null && c.stack.getItem().getRegistryName() != null) {
            g = c.stack.getItem().getPropertyGetter(new ResourceLocation(c.stack.getItem().getRegistryName().getNamespace(), name));
        }
        return g == null ? Float.NEGATIVE_INFINITY : g.apply(c.stack, c.world, c.holder);
    }

    /** @return the value of a 1.14 to 1.21.3 predicate, negative infinity for one the item does not have */
    static float predicate(String name, PackItemNode.Context c) {
        if ("custom_model_data".equals(name)) {
            return customFloat(c.stack, 0);
        }
        if ("trim_type".equals(name)) {
            String m = trim(c);
            int i = m == null ? -1 : Arrays.asList("quartz", "iron", "netherite", "redstone", "copper", "gold", "emerald", "diamond",
                    "lapis", "amethyst").indexOf(PackItemNode.strip(m));
            return i < 0 ? Float.NEGATIVE_INFINITY : (i + 1) / 10F;
        }
        float own = own(name, c);
        if (own != Float.NEGATIVE_INFINITY) {
            return own;
        }
        switch (name) {
            case "brushing":
                return using(c) ? c.holder.getItemInUseCount() % 10 / 10F : 0;
            case "tooting":
            case "throwing":
                return using(c) ? 1 : 0;
            case "damage":
                return c.stack.isItemStackDamageable() ? (float) c.stack.getItemDamage() / c.stack.getMaxDamage() : 0;
            case "damaged":
                return c.stack.isItemDamaged() ? 1 : 0;
            case "level":
            case "honey_level": {
                boolean light = "level".equals(name);
                JsonObject t = PackItemNode.object(c.stack, "minecraft:block_state");
                return t == null || !t.has(name) ? light ? 1 : 0 : t.get(name).getAsInt() / (light ? 16F : 5F);
            }
            default:
                return Float.NEGATIVE_INFINITY;
        }
    }
}
