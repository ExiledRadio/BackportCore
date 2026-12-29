package com.exiledradio.backportcore.emulated;

import java.util.LinkedHashMap;
import java.util.Map;

import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.19.4's display entities: {@code block_display}, {@code item_display} and {@code text_display}, drawn by the client
 * with Core (registered as {@code backportcore:block_display} and so on; today's ids name them in data packs). They
 * read and save today's NBT: {@code transformation} (a row-major matrix of 16, or translation, left_rotation, scale,
 * right_rotation, a rotation as a quaternion or {@code {angle, axis}}), {@code billboard}, {@code brightness},
 * {@code view_range}, {@code shadow_radius}, {@code shadow_strength}, {@code interpolation_duration}, then
 * {@code block_state}, {@code item} and {@code item_display}, or {@code text}, {@code line_width}, {@code background},
 * {@code text_opacity}, {@code shadow}, {@code see_through}, {@code default_background}, {@code alignment}.
 *
 * <p>The server works the NBT out into what the client draws (a block state id, an item stack, 1.12.2 text JSON, a
 * column-major matrix) and sends that in one tracked compound. A client without Core sees nothing (the entity is
 * unknown there, as today's game is to an older client). No hitbox, never ticks, never hurt.
 *
 * @since 1.9.0
 */
public abstract class EntityDisplay extends Entity {

    /** The display's state as the client draws it. */
    public static final DataParameter<NBTTagCompound> DRAW = EntityDataManager.createKey(EntityDisplay.class, DataSerializers.COMPOUND_TAG);

    /** Today's keys of every display. */
    private static final String[] COMMON = {"transformation", "billboard", "brightness", "view_range", "shadow_radius", "shadow_strength", "width",
            "height", "glow_color_override", "interpolation_duration", "start_interpolation", "teleport_duration"};

    /** The entity's own today's NBT, as read and saved. */
    protected final NBTTagCompound modern = new NBTTagCompound();

    // Client: what is drawn, worked out from DRAW, and the interpolation.
    @SideOnly(Side.CLIENT)
    public float[] matrix;
    @SideOnly(Side.CLIENT)
    public float[] previous;
    @SideOnly(Side.CLIENT)
    public int interpolationStart;
    @SideOnly(Side.CLIENT)
    public NBTTagCompound drawn;

    protected EntityDisplay(World world) {
        super(world);
        setSize(0.0F, 0.0F);
        this.noClip = true;
        this.ignoreFrustumCheck = true;
        setNoGravity(true);
        setSilent(true);
        if (world != null && !world.isRemote) {
            // A display summoned with no NBT draws its defaults.
            update();
        }
    }

    @Override
    protected void entityInit() {
        this.dataManager.register(DRAW, new NBTTagCompound());
    }

    /** @return the keys of this kind of display, besides {@link #COMMON} */
    protected abstract String[] own();

    /** Server: what the client draws of this kind, from {@link #modern}, into {@code out}. */
    protected abstract void draw(NBTTagCompound out);

    @Override
    public void onUpdate() {
        // Displays never move or tick on their own; commands move them.
        if (!this.world.isRemote) {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
        } else {
            super.onUpdate();
        }
    }

    @Override
    public void onEntityUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.prevRotationYaw = this.rotationYaw;
        this.prevRotationPitch = this.rotationPitch;
        this.ticksExisted++;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        for (String key : COMMON) {
            copy(tag, key);
        }
        for (String key : own()) {
            copy(tag, key);
        }
        update();
    }

    private void copy(NBTTagCompound from, String key) {
        if (from.hasKey(key)) {
            this.modern.setTag(key, from.getTag(key).copy());
        } else {
            this.modern.removeTag(key);
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        for (String key : this.modern.getKeySet()) {
            tag.setTag(key, this.modern.getTag(key).copy());
        }
    }

    /** @return the display's today's NBT (a copy) */
    public NBTTagCompound modernNbt() {
        return this.modern.copy();
    }

    /** Sets today's keys (as {@code /data merge} would) and sends the change to clients. */
    public void merge(NBTTagCompound changes) {
        for (String key : changes.getKeySet()) {
            this.modern.setTag(key, changes.getTag(key).copy());
        }
        update();
    }

    /** Works {@link #modern} out into {@link #DRAW}. */
    protected void update() {
        NBTTagCompound out = new NBTTagCompound();
        float[] m = matrix(this.modern.getTag("transformation"));
        NBTTagList list = new NBTTagList();
        for (float f : m) {
            list.appendTag(new NBTTagFloat(f));
        }
        out.setTag("m", list);
        out.setString("billboard", this.modern.hasKey("billboard") ? this.modern.getString("billboard") : "fixed");
        if (this.modern.hasKey("brightness", 10)) {
            NBTTagCompound b = this.modern.getCompoundTag("brightness");
            out.setInteger("light", (clamp(b.getInteger("block")) << 4) | (clamp(b.getInteger("sky")) << 20));
        }
        out.setFloat("view", this.modern.hasKey("view_range") ? this.modern.getFloat("view_range") : 1.0F);
        out.setFloat("shadow", this.modern.getFloat("shadow_radius"));
        out.setFloat("shadowStrength", this.modern.hasKey("shadow_strength") ? this.modern.getFloat("shadow_strength") : 1.0F);
        out.setInteger("interp", this.modern.getInteger("interpolation_duration"));
        draw(out);
        this.dataManager.set(DRAW, out);
        this.dataManager.setDirty(DRAW);
    }

    private static int clamp(int light) {
        return Math.max(0, Math.min(15, light));
    }

    // ---- transformation

    /** @return the transformation as a column-major 4x4 matrix (OpenGL's order); identity when absent */
    public static float[] matrix(NBTBase t) {
        float[] row = identity();
        if (t instanceof NBTTagList && ((NBTTagList) t).tagCount() == 16) {
            NBTTagList l = (NBTTagList) t;
            for (int i = 0; i < 16; i++) {
                row[i] = number(l.get(i));
            }
        } else if (t instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) t;
            float[] tr = vec(c.getTag("translation"), 0.0F);
            float[] sc = vec(c.getTag("scale"), 1.0F);
            float[] left = rotation(c.getTag("left_rotation"));
            float[] right = rotation(c.getTag("right_rotation"));
            float[] m = identity();
            m[3] = tr[0];
            m[7] = tr[1];
            m[11] = tr[2];
            m = mul(m, left);
            m = mul(m, scale(sc));
            row = mul(m, right);
        }
        // Row-major to column-major.
        float[] col = new float[16];
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                col[c * 4 + r] = row[r * 4 + c];
            }
        }
        return col;
    }

    static float[] identity() {
        return new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    private static float[] scale(float[] s) {
        return new float[] {s[0], 0, 0, 0, 0, s[1], 0, 0, 0, 0, s[2], 0, 0, 0, 0, 1};
    }

    /** Row-major product a * b. */
    static float[] mul(float[] a, float[] b) {
        float[] out = new float[16];
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                float s = 0;
                for (int k = 0; k < 4; k++) {
                    s += a[r * 4 + k] * b[k * 4 + c];
                }
                out[r * 4 + c] = s;
            }
        }
        return out;
    }

    private static float[] vec(NBTBase t, float fallback) {
        float[] v = {fallback, fallback, fallback};
        if (t instanceof NBTTagList && ((NBTTagList) t).tagCount() == 3) {
            for (int i = 0; i < 3; i++) {
                v[i] = number(((NBTTagList) t).get(i));
            }
        }
        return v;
    }

    /** @return a rotation's row-major matrix: a quaternion {@code [x, y, z, w]} or {@code {angle, axis: [x, y, z]}} */
    private static float[] rotation(NBTBase t) {
        float x = 0;
        float y = 0;
        float z = 0;
        float w = 1;
        if (t instanceof NBTTagList && ((NBTTagList) t).tagCount() == 4) {
            NBTTagList l = (NBTTagList) t;
            x = number(l.get(0));
            y = number(l.get(1));
            z = number(l.get(2));
            w = number(l.get(3));
        } else if (t instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) t;
            float angle = c.getFloat("angle");
            float[] axis = vec(c.getTag("axis"), 0.0F);
            float len = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
            if (len > 0) {
                float s = (float) Math.sin(angle / 2) / len;
                x = axis[0] * s;
                y = axis[1] * s;
                z = axis[2] * s;
                w = (float) Math.cos(angle / 2);
            }
        }
        float n = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (n > 0) {
            x /= n;
            y /= n;
            z /= n;
            w /= n;
        }
        return new float[] {
                1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w), 0,
                2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w), 0,
                2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y), 0,
                0, 0, 0, 1};
    }

    private static float number(NBTBase t) {
        return t instanceof NBTPrimitive ? ((NBTPrimitive) t).getFloat() : 0.0F;
    }

    // ---- client

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (this.world.isRemote && DRAW.equals(key)) {
            clientChanged();
        }
    }

    @SideOnly(Side.CLIENT)
    private void clientChanged() {
        NBTTagCompound d = this.dataManager.get(DRAW);
        NBTTagList l = d.getTagList("m", 5);
        float[] next = identity();
        if (l.tagCount() == 16) {
            for (int i = 0; i < 16; i++) {
                next[i] = l.getFloatAt(i);
            }
        }
        int interp = d.getInteger("interp");
        this.previous = this.matrix != null && interp > 0 ? currentMatrix(0.0F) : null;
        this.interpolationStart = this.ticksExisted;
        this.matrix = next;
        this.drawn = d;
    }

    /** @return the matrix to draw now, part way from the last one when it changed with an interpolation duration */
    @SideOnly(Side.CLIENT)
    public float[] currentMatrix(float partialTicks) {
        if (this.matrix == null) {
            return identity();
        }
        int interp = this.drawn == null ? 0 : this.drawn.getInteger("interp");
        if (this.previous == null || interp <= 0) {
            return this.matrix;
        }
        float t = (this.ticksExisted - this.interpolationStart + partialTicks) / interp;
        if (t >= 1.0F) {
            this.previous = null;
            return this.matrix;
        }
        float[] out = new float[16];
        for (int i = 0; i < 16; i++) {
            out[i] = this.previous[i] + (this.matrix[i] - this.previous[i]) * Math.max(0.0F, t);
        }
        return out;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender() {
        NBTTagCompound d = this.drawn;
        return d != null && d.hasKey("light") ? d.getInteger("light") : super.getBrightnessForRender();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        float view = this.drawn == null ? 1.0F : this.drawn.getFloat("view");
        double d = 64.0D * view * getRenderDistanceWeight();
        return distanceSq < d * d;
    }

    // ---- never hurt, pushed or hit

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isEntityInvulnerable(DamageSource source) {
        return source != DamageSource.OUT_OF_WORLD;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean isPushedByWater() {
        return false;
    }

    @Override
    public boolean doesEntityNotTriggerPressurePlate() {
        return true;
    }

    @Override
    public boolean isImmuneToExplosions() {
        return true;
    }

    @Override
    public boolean isSpectatedByPlayer(EntityPlayerMP player) {
        return true;
    }

    // ---- the three kinds

    /** {@code block_display}: one block state, its corner at the entity. */
    public static class BlockDisplay extends EntityDisplay {
        public BlockDisplay(World world) {
            super(world);
        }

        @Override
        protected String[] own() {
            return new String[] {"block_state"};
        }

        @Override
        protected void draw(NBTTagCompound out) {
            out.setInteger("state", Block.getStateId(state(this.modern.getCompoundTag("block_state"))));
        }

        /** @return 1.12.2's state for today's {@code {Name, Properties}}; air when nothing has it */
        public static IBlockState state(NBTTagCompound tag) {
            String name = tag.getString("Name");
            if (name.isEmpty()) {
                return Blocks.AIR.getDefaultState();
            }
            Map<String, String> props = new LinkedHashMap<String, String>();
            NBTTagCompound p = tag.getCompoundTag("Properties");
            for (String key : p.getKeySet()) {
                props.put(key, p.getString(key));
            }
            try {
                ModernPalette.Resolved r = ModernPalette.resolveUpToDate(ResourceIds.full(name), props);
                return r.state == null ? Blocks.AIR.getDefaultState() : r.state;
            } catch (RuntimeException e) {
                return Blocks.AIR.getDefaultState();
            }
        }
    }

    /** {@code item_display}: one item stack, centered, drawn in one of the item model's transforms. */
    public static class ItemDisplay extends EntityDisplay {
        public ItemDisplay(World world) {
            super(world);
        }

        @Override
        protected String[] own() {
            return new String[] {"item", "item_display"};
        }

        @Override
        protected void draw(NBTTagCompound out) {
            out.setTag("item", stack(this.modern.getCompoundTag("item")).writeToNBT(new NBTTagCompound()));
            out.setString("mode", this.modern.hasKey("item_display") ? this.modern.getString("item_display") : "none");
        }

        /** @return 1.12.2's stack of today's {@code {id, count, components}} (or 1.12.2's own {@code {id, Count, Damage, tag}}) */
        public static ItemStack stack(NBTTagCompound tag) {
            String id = tag.getString("id");
            if (id.isEmpty()) {
                return ItemStack.EMPTY;
            }
            int count = tag.hasKey("count") ? tag.getInteger("count") : tag.hasKey("Count") ? tag.getByte("Count") : 1;
            ItemStack s;
            Item own = Item.getByNameOrId(id);
            if (own != null && (tag.hasKey("Damage") || tag.hasKey("tag"))) {
                s = new ItemStack(tag);
            } else {
                s = ModernLoot.item(id, null);
                s = s.isEmpty() && own != null ? new ItemStack(own) : s.copy();
                if (tag.hasKey("tag", 10)) {
                    s.setTagCompound(tag.getCompoundTag("tag").copy());
                }
            }
            if (!s.isEmpty()) {
                s.setCount(Math.max(1, count));
            }
            return s;
        }
    }

    /** {@code text_display}: a text component, wrapped to {@code line_width}, on a background. */
    public static class TextDisplay extends EntityDisplay {
        public TextDisplay(World world) {
            super(world);
        }

        @Override
        protected String[] own() {
            return new String[] {"text", "line_width", "background", "text_opacity", "shadow", "see_through", "default_background", "alignment"};
        }

        @Override
        protected void draw(NBTTagCompound out) {
            ITextComponent text = Texts.ofNbt(this.modern.getTag("text"));
            out.setString("text", ITextComponent.Serializer.componentToJson(text));
            out.setInteger("width", this.modern.hasKey("line_width") ? this.modern.getInteger("line_width") : 200);
            out.setInteger("background", this.modern.hasKey("background") ? this.modern.getInteger("background") : 0x40000000);
            out.setInteger("opacity", this.modern.hasKey("text_opacity") ? this.modern.getByte("text_opacity") & 255 : 255);
            out.setBoolean("shadow", this.modern.getBoolean("shadow"));
            out.setBoolean("seeThrough", this.modern.getBoolean("see_through"));
            out.setBoolean("defaultBackground", this.modern.getBoolean("default_background"));
            out.setString("alignment", this.modern.hasKey("alignment") ? this.modern.getString("alignment") : "center");
        }
    }

    /** @return the kind's today's id ({@code minecraft:text_display}) */
    public static ResourceLocation modernId(Class<? extends EntityDisplay> kind) {
        return new ResourceLocation("minecraft", kind == BlockDisplay.class ? "block_display" : kind == ItemDisplay.class ? "item_display" : "text_display");
    }
}
