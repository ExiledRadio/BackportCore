package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * Today's NBT path ({@code Inventory[{Slot:0b}].tag.display.Name}, {@code {a:1b}}, {@code list[]}, {@code list[-1]}):
 * read, written, inserted into and removed through, as {@code /data}, {@code /execute store} and selectors do.
 *
 * @since 1.9.0
 */
public final class NbtPath {

    public static final DynamicCommandExceptionType NOTHING_FOUND = Errors.dynamic("Found no elements matching %s");
    public static final SimpleCommandExceptionType INVALID_NODE = Errors.simple("Invalid NBT path element");
    public static final DynamicCommandExceptionType TOO_DEEP = Errors.dynamic("Too deep: %s");
    public static final SimpleCommandExceptionType EXPECTED_LIST = Errors.simple("Expected list, got: %s");

    private final String text;
    private final List<Node> nodes;

    private NbtPath(String text, List<Node> nodes) {
        this.text = text;
        this.nodes = nodes;
    }

    @Override
    public String toString() {
        return text;
    }

    public boolean isRoot() {
        return nodes.isEmpty();
    }

    // ---- parsing

    public static NbtPath parse(String s) throws CommandSyntaxException {
        StringReader r = new StringReader(s);
        NbtPath p = read(r);
        if (r.canRead()) {
            throw Snbt.TRAILING.createWithContext(r);
        }
        return p;
    }

    public static NbtPath read(StringReader r) throws CommandSyntaxException {
        List<Node> nodes = new ArrayList<Node>();
        int start = r.getCursor();
        boolean root = true;
        while (r.canRead() && r.peek() != ' ') {
            nodes.add(node(r, root));
            root = false;
            if (r.canRead()) {
                char c = r.peek();
                if (c != ' ' && c != '[' && c != '{') {
                    r.expect('.');
                }
            }
        }
        if (nodes.isEmpty()) {
            throw INVALID_NODE.createWithContext(r);
        }
        return new NbtPath(r.getString().substring(start, r.getCursor()), nodes);
    }

    private static Node node(StringReader r, boolean root) throws CommandSyntaxException {
        char c = r.peek();
        switch (c) {
            case '"':
            case '\'': {
                String key = r.readQuotedString();
                return child(r, key);
            }
            case '[': {
                r.skip();
                char d = r.peek();
                if (d == '{') {
                    NBTTagCompound pattern = Snbt.readCompound(r);
                    r.expect(']');
                    return new MatchElement(pattern);
                }
                if (d == ']') {
                    r.skip();
                    return AllElements.INSTANCE;
                }
                int i = r.readInt();
                r.expect(']');
                return new Index(i);
            }
            case '{': {
                if (!root) {
                    throw INVALID_NODE.createWithContext(r);
                }
                return new MatchRoot(Snbt.readCompound(r));
            }
            default: {
                int start = r.getCursor();
                while (r.canRead() && allowedInKey(r.peek())) {
                    r.skip();
                }
                if (r.getCursor() == start) {
                    throw INVALID_NODE.createWithContext(r);
                }
                return child(r, r.getString().substring(start, r.getCursor()));
            }
        }
    }

    private static Node child(StringReader r, String key) throws CommandSyntaxException {
        if (r.canRead() && r.peek() == '{') {
            return new MatchObject(key, Snbt.readCompound(r));
        }
        return new Child(key);
    }

    private static boolean allowedInKey(char c) {
        return c != ' ' && c != '"' && c != '\'' && c != '[' && c != ']' && c != '.' && c != '{' && c != '}';
    }

    // ---- operations

    /** @return every tag the path finds; fails when none */
    public List<NBTBase> get(NBTBase root) throws CommandSyntaxException {
        List<NBTBase> at = Collections.singletonList(root);
        for (Node n : nodes) {
            at = apply(at, n::get);
            if (at.isEmpty()) {
                throw NOTHING_FOUND.create(text);
            }
        }
        return at;
    }

    public int count(NBTBase root) {
        List<NBTBase> at = Collections.singletonList(root);
        try {
            for (Node n : nodes) {
                at = apply(at, n::get);
                if (at.isEmpty()) {
                    return 0;
                }
            }
        } catch (CommandSyntaxException e) {
            return 0;
        }
        return at.size();
    }

    private List<NBTBase> parents(NBTBase root, boolean create) throws CommandSyntaxException {
        List<NBTBase> at = Collections.singletonList(root);
        for (int i = 0; i < nodes.size() - 1; i++) {
            Node n = nodes.get(i);
            Node next = nodes.get(i + 1);
            if (create) {
                at = apply(at, (t, out) -> n.getOrCreate(t, next::preferredParent, out));
            } else {
                at = apply(at, n::get);
            }
            if (at.isEmpty()) {
                throw NOTHING_FOUND.create(text);
            }
        }
        return at;
    }

    /** Sets every match (creating missing parents) to a fresh copy of the value. @return how many changed */
    public int set(NBTBase root, NBTBase value) throws CommandSyntaxException {
        Node last = nodes.get(nodes.size() - 1);
        int changed = 0;
        for (NBTBase parent : parents(root, true)) {
            changed += last.set(parent, value::copy);
        }
        return changed;
    }

    /** @return every match, creating the path where it is missing (for merge and append) */
    public List<NBTBase> getOrCreate(NBTBase root, Supplier<NBTBase> fresh) throws CommandSyntaxException {
        Node last = nodes.get(nodes.size() - 1);
        List<NBTBase> out = new ArrayList<NBTBase>();
        for (NBTBase parent : parents(root, true)) {
            last.getOrCreate(parent, fresh, out);
        }
        return out;
    }

    /** Inserts copies of the values into every list the path finds. @return how many lists changed */
    public int insert(int index, NBTTagCompound root, List<NBTBase> values) throws CommandSyntaxException {
        List<NBTBase> lists = getOrCreate(root, NBTTagList::new);
        int changed = 0;
        for (NBTBase t : lists) {
            if (!(t instanceof NBTTagList || t instanceof NBTTagIntArray || t instanceof NBTTagByteArray)) {
                throw Errors.dynamic("Expected list, got: %s").create(Snbt.write(t));
            }
            boolean any = false;
            int at = index < 0 ? size(t) + index + 1 : index;
            for (NBTBase v : values) {
                if (!insertInto(t, at, v.copy())) {
                    return changed;
                }
                at++;
                any = true;
            }
            if (any) {
                changed++;
            }
        }
        return changed;
    }

    public int remove(NBTBase root) {
        try {
            Node last = nodes.get(nodes.size() - 1);
            int removed = 0;
            for (NBTBase parent : parents(root, false)) {
                removed += last.remove(parent);
            }
            return removed;
        } catch (CommandSyntaxException e) {
            return 0;
        }
    }

    private interface Step {
        void run(NBTBase t, List<NBTBase> out) throws CommandSyntaxException;
    }

    private static List<NBTBase> apply(List<NBTBase> in, Step step) throws CommandSyntaxException {
        List<NBTBase> out = new ArrayList<NBTBase>();
        for (NBTBase t : in) {
            step.run(t, out);
        }
        return out;
    }

    static int size(NBTBase t) {
        if (t instanceof NBTTagList) {
            return ((NBTTagList) t).tagCount();
        }
        if (t instanceof NBTTagIntArray) {
            return ((NBTTagIntArray) t).getIntArray().length;
        }
        if (t instanceof NBTTagByteArray) {
            return ((NBTTagByteArray) t).getByteArray().length;
        }
        return 0;
    }

    /** Inserts into a list (same type only, as 1.12.2 lists are) or an array (numbers only). */
    static boolean insertInto(NBTBase list, int index, NBTBase v) {
        int size = size(list);
        if (index < 0 || index > size) {
            return false;
        }
        if (list instanceof NBTTagList) {
            NBTTagList l = (NBTTagList) list;
            if (l.tagCount() > 0 && l.getTagType() != v.getId()) {
                return false;
            }
            l.appendTag(v);
            // move it into place
            for (int i = l.tagCount() - 1; i > index; i--) {
                NBTBase a = l.get(i - 1);
                l.set(i - 1, l.get(i));
                l.set(i, a);
            }
            return true;
        }
        if (!(v instanceof NBTPrimitive)) {
            return false;
        }
        // 1.12.2's arrays are fixed: grow by replacing the array inside the tag is not possible, so a parent must hold it.
        return false;
    }

    static boolean setIn(NBTBase list, int index, NBTBase v) {
        if (list instanceof NBTTagList) {
            NBTTagList l = (NBTTagList) list;
            if (l.getTagType() != v.getId() && l.tagCount() > 1) {
                return false;
            }
            l.set(index, v);
            return true;
        }
        if (list instanceof NBTTagIntArray && v instanceof NBTPrimitive) {
            ((NBTTagIntArray) list).getIntArray()[index] = ((NBTPrimitive) v).getInt();
            return true;
        }
        if (list instanceof NBTTagByteArray && v instanceof NBTPrimitive) {
            ((NBTTagByteArray) list).getByteArray()[index] = ((NBTPrimitive) v).getByte();
            return true;
        }
        return false;
    }

    static NBTBase elementOf(NBTBase list, int index) {
        if (list instanceof NBTTagList) {
            return ((NBTTagList) list).get(index);
        }
        if (list instanceof NBTTagIntArray) {
            return new NBTTagInt(((NBTTagIntArray) list).getIntArray()[index]);
        }
        return new NBTTagByte(((NBTTagByteArray) list).getByteArray()[index]);
    }

    /** True when every key of the pattern is in the tag with a matching value (lists: every pattern element found). */
    public static boolean matches(NBTBase pattern, NBTBase tag) {
        return NBTUtil.areNBTEquals(pattern, tag, true);
    }

    // ---- nodes

    private interface Node {
        void get(NBTBase t, List<NBTBase> out);

        void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out);

        NBTBase preferredParent();

        int set(NBTBase t, Supplier<NBTBase> value);

        int remove(NBTBase t);
    }

    private static final class Child implements Node {
        final String key;

        Child(String key) {
            this.key = key;
        }

        @Override
        public void get(NBTBase t, List<NBTBase> out) {
            if (t instanceof NBTTagCompound) {
                NBTBase v = ((NBTTagCompound) t).getTag(key);
                if (((NBTTagCompound) t).hasKey(key)) {
                    out.add(v);
                }
            }
        }

        @Override
        public void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out) {
            if (t instanceof NBTTagCompound) {
                NBTTagCompound c = (NBTTagCompound) t;
                if (!c.hasKey(key)) {
                    c.setTag(key, fresh.get());
                }
                out.add(c.getTag(key));
            }
        }

        @Override
        public NBTBase preferredParent() {
            return new NBTTagCompound();
        }

        @Override
        public int set(NBTBase t, Supplier<NBTBase> value) {
            if (t instanceof NBTTagCompound) {
                NBTTagCompound c = (NBTTagCompound) t;
                NBTBase v = value.get();
                NBTBase old = c.hasKey(key) ? c.getTag(key) : null;
                c.setTag(key, v);
                return v.equals(old) ? 0 : 1;
            }
            return 0;
        }

        @Override
        public int remove(NBTBase t) {
            if (t instanceof NBTTagCompound && ((NBTTagCompound) t).hasKey(key)) {
                ((NBTTagCompound) t).removeTag(key);
                return 1;
            }
            return 0;
        }
    }

    private static final class Index implements Node {
        final int index;

        Index(int index) {
            this.index = index;
        }

        private int at(NBTBase t) {
            int size = size(t);
            int i = index < 0 ? size + index : index;
            return i >= 0 && i < size ? i : -1;
        }

        @Override
        public void get(NBTBase t, List<NBTBase> out) {
            int i = at(t);
            if (i >= 0) {
                out.add(elementOf(t, i));
            }
        }

        @Override
        public void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out) {
            get(t, out);
        }

        @Override
        public NBTBase preferredParent() {
            return new NBTTagList();
        }

        @Override
        public int set(NBTBase t, Supplier<NBTBase> value) {
            int i = at(t);
            if (i < 0) {
                return 0;
            }
            NBTBase old = elementOf(t, i);
            NBTBase v = value.get();
            if (v.equals(old)) {
                return 0;
            }
            return setIn(t, i, v) ? 1 : 0;
        }

        @Override
        public int remove(NBTBase t) {
            int i = at(t);
            if (i >= 0 && t instanceof NBTTagList) {
                ((NBTTagList) t).removeTag(i);
                return 1;
            }
            return 0;
        }
    }

    private static final class AllElements implements Node {
        static final AllElements INSTANCE = new AllElements();

        @Override
        public void get(NBTBase t, List<NBTBase> out) {
            int size = size(t);
            for (int i = 0; i < size; i++) {
                out.add(elementOf(t, i));
            }
        }

        @Override
        public void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out) {
            if (t instanceof NBTTagList) {
                NBTTagList l = (NBTTagList) t;
                if (l.tagCount() == 0) {
                    NBTBase v = fresh.get();
                    l.appendTag(v);
                    out.add(v);
                } else {
                    get(t, out);
                }
            }
        }

        @Override
        public NBTBase preferredParent() {
            return new NBTTagList();
        }

        @Override
        public int set(NBTBase t, Supplier<NBTBase> value) {
            int size = size(t);
            if (size == 0) {
                return insertInto(t, 0, value.get()) ? 1 : 0;
            }
            int changed = 0;
            for (int i = 0; i < size; i++) {
                NBTBase v = value.get();
                if (!v.equals(elementOf(t, i)) && setIn(t, i, v)) {
                    changed++;
                }
            }
            return changed;
        }

        @Override
        public int remove(NBTBase t) {
            if (t instanceof NBTTagList) {
                NBTTagList l = (NBTTagList) t;
                int n = l.tagCount();
                while (l.tagCount() > 0) {
                    l.removeTag(0);
                }
                return n;
            }
            return 0;
        }
    }

    private static final class MatchElement implements Node {
        final NBTTagCompound pattern;

        MatchElement(NBTTagCompound pattern) {
            this.pattern = pattern;
        }

        @Override
        public void get(NBTBase t, List<NBTBase> out) {
            if (t instanceof NBTTagList) {
                NBTTagList l = (NBTTagList) t;
                for (int i = 0; i < l.tagCount(); i++) {
                    if (matches(pattern, l.get(i))) {
                        out.add(l.get(i));
                    }
                }
            }
        }

        @Override
        public void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out) {
            if (t instanceof NBTTagList) {
                int before = out.size();
                get(t, out);
                if (out.size() == before) {
                    NBTTagCompound c = pattern.copy();
                    NBTTagList l = (NBTTagList) t;
                    if (l.tagCount() == 0 || l.getTagType() == c.getId()) {
                        l.appendTag(c);
                        out.add(c);
                    }
                }
            }
        }

        @Override
        public NBTBase preferredParent() {
            return new NBTTagList();
        }

        @Override
        public int set(NBTBase t, Supplier<NBTBase> value) {
            int changed = 0;
            if (t instanceof NBTTagList) {
                NBTTagList l = (NBTTagList) t;
                for (int i = 0; i < l.tagCount(); i++) {
                    if (matches(pattern, l.get(i))) {
                        NBTBase v = value.get();
                        if (!v.equals(l.get(i)) && setIn(l, i, v)) {
                            changed++;
                        }
                    }
                }
            }
            return changed;
        }

        @Override
        public int remove(NBTBase t) {
            int removed = 0;
            if (t instanceof NBTTagList) {
                NBTTagList l = (NBTTagList) t;
                for (int i = l.tagCount() - 1; i >= 0; i--) {
                    if (matches(pattern, l.get(i))) {
                        l.removeTag(i);
                        removed++;
                    }
                }
            }
            return removed;
        }
    }

    private static final class MatchObject implements Node {
        final String key;
        final NBTTagCompound pattern;

        MatchObject(String key, NBTTagCompound pattern) {
            this.key = key;
            this.pattern = pattern;
        }

        @Override
        public void get(NBTBase t, List<NBTBase> out) {
            if (t instanceof NBTTagCompound) {
                NBTBase v = ((NBTTagCompound) t).getTag(key);
                if (((NBTTagCompound) t).hasKey(key) && matches(pattern, v)) {
                    out.add(v);
                }
            }
        }

        @Override
        public void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out) {
            if (t instanceof NBTTagCompound) {
                NBTTagCompound c = (NBTTagCompound) t;
                if (!c.hasKey(key)) {
                    c.setTag(key, pattern.copy());
                    out.add(c.getTag(key));
                } else if (matches(pattern, c.getTag(key))) {
                    out.add(c.getTag(key));
                }
            }
        }

        @Override
        public NBTBase preferredParent() {
            return new NBTTagCompound();
        }

        @Override
        public int set(NBTBase t, Supplier<NBTBase> value) {
            if (t instanceof NBTTagCompound) {
                NBTTagCompound c = (NBTTagCompound) t;
                if (c.hasKey(key) && matches(pattern, c.getTag(key))) {
                    NBTBase v = value.get();
                    if (!v.equals(c.getTag(key))) {
                        c.setTag(key, v);
                        return 1;
                    }
                }
            }
            return 0;
        }

        @Override
        public int remove(NBTBase t) {
            if (t instanceof NBTTagCompound) {
                NBTTagCompound c = (NBTTagCompound) t;
                if (c.hasKey(key) && matches(pattern, c.getTag(key))) {
                    c.removeTag(key);
                    return 1;
                }
            }
            return 0;
        }
    }

    private static final class MatchRoot implements Node {
        final NBTTagCompound pattern;

        MatchRoot(NBTTagCompound pattern) {
            this.pattern = pattern;
        }

        @Override
        public void get(NBTBase t, List<NBTBase> out) {
            if (t instanceof NBTTagCompound && matches(pattern, t)) {
                out.add(t);
            }
        }

        @Override
        public void getOrCreate(NBTBase t, Supplier<NBTBase> fresh, List<NBTBase> out) {
            get(t, out);
        }

        @Override
        public NBTBase preferredParent() {
            return new NBTTagCompound();
        }

        @Override
        public int set(NBTBase t, Supplier<NBTBase> value) {
            return 0;
        }

        @Override
        public int remove(NBTBase t) {
            return 0;
        }
    }
}
