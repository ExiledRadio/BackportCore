package com.exiledradio.backportcore.emulated.dialog;

import io.netty.buffer.ByteBuf;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.emulated.dialog.client.DialogClient;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 1.21.6's dialogs: {@code data/<ns>/dialog/<path>.json} from the world's packs and the global ones, shown with
 * {@code /dialog show} (or {@link #show}) and closed with {@code /dialog clear}.
 *
 * <p>The server reads the dialog and puts every dialog it names (a {@code show_dialog} action's, a
 * {@code dialog_list}'s) in its place, four deep, and sends the whole JSON to a client with Core 1.9.0+, which draws
 * it ({@code dialog/client/GuiDialog}). What is still named below that, as in two dialogs that lead to each other, goes
 * along once in a table ({@link #NAMED}). A client without Core gets the dialog as chat: its title, its text and its
 * buttons as clickable words.
 *
 * <p>A {@code custom} or {@code dynamic/custom} action comes back to the server as its id and payload, for the
 * listeners added with {@link #onCustom}; with none, it is logged. 1.12.2 has no server links: a {@code server_links}
 * dialog shows only its exit button.
 *
 * @since 1.9.0
 */
public final class Dialogs {

    public static final String CHANNEL = "backportcore_dlg";
    /** How deep named dialogs are put in place. */
    static final int DEPTH = 4;
    /** The field of a sent dialog with the dialogs it only names, by id. Core 1.9.4 and older pass over it. */
    static final String NAMED = "backportcore:named";

    private static SimpleNetworkWrapper channel;
    private static final List<BiConsumer<EntityPlayerMP, Custom>> CUSTOM = new ArrayList<BiConsumer<EntityPlayerMP, Custom>>();

    /** Dialogs sent so far: as the screen, and as chat to clients without one. */
    private static volatile int sentScreen;
    private static volatile int sentChat;

    private Dialogs() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(ShowHandler.class, Show.class, 0, Side.CLIENT);
        channel.registerMessage(CustomHandler.class, Custom.class, 1, Side.SERVER);
    }

    /** Adds a listener for {@code custom} actions (id, payload as JSON), called on the server thread. */
    public static synchronized void onCustom(BiConsumer<EntityPlayerMP, Custom> listener) {
        CUSTOM.add(listener);
    }

    // ---- reading

    /** @return the dialog of this id (the world's packs first, then the global ones), or null */
    @Nullable
    public static JsonObject find(ResourceLocation id) {
        WorldFiles.Sourced world = WorldFiles.dataSourced("dialog", id, ".json");
        JsonElement e = null;
        if (world != null) {
            e = read(world.file);
        }
        if (e == null) {
            e = DataPacks.json("data/" + id.getNamespace() + "/dialog/" + id.getPath() + ".json");
        }
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    /** @return every dialog id the packs have */
    public static Set<ResourceLocation> ids() {
        Set<ResourceLocation> out = new TreeSet<ResourceLocation>((a, b) -> a.toString().compareTo(b.toString()));
        out.addAll(WorldFiles.list("dialog", ".json").keySet());
        out.addAll(DataPacks.list("dialog", ".json").keySet());
        return out;
    }

    /** @return the ids in a dialog tag ({@code data/<ns>/tags/dialog/<path>.json}, every pack's copy merged) */
    public static Set<ResourceLocation> tag(ResourceLocation id, int depth) {
        Set<ResourceLocation> out = new LinkedHashSet<ResourceLocation>();
        String rel = "data/" + id.getNamespace() + "/tags/dialog/" + id.getPath() + ".json";
        List<JsonElement> copies = new ArrayList<JsonElement>(DataPacks.jsonAll(rel));
        for (WorldFiles.Sourced s : WorldFiles.copies(rel)) {
            copies.add(read(s.file));
        }
        for (JsonElement copy : copies) {
            if (copy == null || !copy.isJsonObject()) {
                continue;
            }
            JsonObject o = copy.getAsJsonObject();
            if (o.has("replace") && o.get("replace").getAsBoolean()) {
                out.clear();
            }
            if (!o.has("values") || !o.get("values").isJsonArray()) {
                continue;
            }
            for (JsonElement v : o.getAsJsonArray("values")) {
                String s = v.isJsonObject() && v.getAsJsonObject().has("id") ? v.getAsJsonObject().get("id").getAsString()
                        : v.isJsonPrimitive() ? v.getAsString() : null;
                if (s == null) {
                    continue;
                }
                if (s.startsWith("#")) {
                    if (depth > 0) {
                        out.addAll(tag(id(s.substring(1)), depth - 1));
                    }
                } else {
                    out.add(id(s));
                }
            }
        }
        return out;
    }

    /** @return {@code ns:path}, {@code minecraft} when it has no namespace (as today's ids read) */
    public static ResourceLocation id(String s) {
        return ResourceIds.of(s);
    }

    @Nullable
    private static JsonElement read(File file) {
        try (Reader r = new InputStreamReader(PackFolders.open(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r);
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not read dialog file {}.", file, e);
            return null;
        }
    }

    /**
     * @param text an id ({@code minecraft:foo}), or a dialog written out (JSON, or SNBT as today's command reads it)
     * @return the dialog with what it names in place, or null when there is no such dialog
     */
    @Nullable
    public static JsonObject parse(String text) {
        String t = text.trim();
        if (!t.startsWith("{")) {
            JsonObject found = find(id(t));
            return found == null ? null : withNamed(resolve(found, DEPTH));
        }
        JsonElement e;
        try {
            JsonReader reader = new JsonReader(new StringReader(t));
            reader.setLenient(true);
            e = new JsonParser().parse(reader);
        } catch (Exception json) {
            // Not JSON: today's command takes SNBT.
            try {
                e = Texts.nbtToJson(JsonToNBT.getTagFromJson(t), false);
            } catch (Exception snbt) {
                return null; // neither: the caller says there is no such dialog
            }
        }
        return e != null && e.isJsonObject() ? withNamed(resolve(e.getAsJsonObject(), DEPTH)) : null;
    }

    /**
     * @return a copy of the dialog with every dialog it names (by id or tag) written in place, {@code depth} deep (a
     *         name left at the bottom stays a name, for {@link #open})
     */
    public static JsonObject resolve(JsonObject dialog, int depth) {
        JsonObject out = copy(dialog);
        if (depth <= 0) {
            if ("dialog_list".equals(type(out)) && out.has("dialogs") && !out.get("dialogs").isJsonArray()) {
                // The client has no tags: their names go in one by one.
                JsonArray names = new JsonArray();
                refs(out.get("dialogs")).forEach(names::add);
                out.add("dialogs", names);
            }
            return out;
        }
        String type = type(out);
        if ("dialog_list".equals(type) && out.has("dialogs")) {
            JsonArray list = new JsonArray();
            for (JsonElement r : refs(out.get("dialogs"))) {
                JsonObject one = ref(r, depth - 1);
                if (one != null) {
                    list.add(one);
                }
            }
            out.add("dialogs", list);
        }
        for (Map.Entry<String, JsonElement> e : out.entrySet()) {
            if (!"dialogs".equals(e.getKey())) {
                walk(e.getValue(), depth);
            }
        }
        return out;
    }

    /** @return what a {@code dialog_list} lists: a list's entries, a {@code #tag}'s ids, or the one dialog */
    private static List<JsonElement> refs(JsonElement dialogs) {
        List<JsonElement> refs = new ArrayList<JsonElement>();
        if (dialogs.isJsonArray()) {
            dialogs.getAsJsonArray().forEach(refs::add);
        } else if (dialogs.isJsonPrimitive() && dialogs.getAsString().startsWith("#")) {
            for (ResourceLocation id : tag(id(dialogs.getAsString().substring(1)), 8)) {
                refs.add(new JsonPrimitive(id.toString()));
            }
        } else {
            refs.add(dialogs);
        }
        return refs;
    }

    /** Adds {@link #NAMED} to a resolved dialog that still names others: those, and each one they name in turn. */
    private static JsonObject withNamed(JsonObject dialog) {
        JsonObject table = new JsonObject();
        List<JsonElement> open = new ArrayList<JsonElement>();
        open.add(dialog);
        while (!open.isEmpty()) {
            Set<String> names = new LinkedHashSet<String>();
            names(open.remove(open.size() - 1), names);
            for (String name : names) {
                String id = id(name).toString();
                JsonObject found = table.has(id) ? null : find(id(name));
                if (found != null) {
                    JsonObject one = resolve(found, 0);
                    table.add(id, one);
                    open.add(one);
                }
            }
        }
        if (table.size() > 0) {
            dialog.add(NAMED, table);
        }
        return dialog;
    }

    /** Collects the ids {@code show_dialog} actions and {@code dialog_list}s in this element still name. */
    private static void names(JsonElement e, Set<String> out) {
        if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> names(x, out));
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            String type = type(o);
            JsonElement to = "show_dialog".equals(type) ? o.get("dialog") : null;
            if (to != null && to.isJsonPrimitive()) {
                out.add(to.getAsString());
            }
            if ("dialog_list".equals(type) && o.has("dialogs") && o.get("dialogs").isJsonArray()) {
                for (JsonElement d : o.getAsJsonArray("dialogs")) {
                    if (d.isJsonPrimitive()) {
                        out.add(d.getAsString());
                    }
                }
            }
            for (Map.Entry<String, JsonElement> x : o.entrySet()) {
                names(x.getValue(), out);
            }
        }
    }

    /**
     * @param from the dialog on the screen, as {@link #parse} or this method gave it
     * @param to a dialog in place or an id
     * @return the dialog to show next, able to lead on in the same way, or null when {@code from} does not know it
     */
    @Nullable
    public static JsonObject open(JsonObject from, @Nullable JsonElement to) {
        JsonElement table = from.get(NAMED);
        if (to != null && to.isJsonPrimitive() && table != null && table.isJsonObject()) {
            to = table.getAsJsonObject().get(id(to.getAsString()).toString());
        }
        if (to == null || !to.isJsonObject()) {
            return null;
        }
        JsonObject next = new JsonObject();
        for (Map.Entry<String, JsonElement> e : to.getAsJsonObject().entrySet()) {
            next.add(e.getKey(), e.getValue());
        }
        if (table != null) {
            next.add(NAMED, table);
        }
        return next;
    }

    /** Puts {@code show_dialog} actions' dialogs in place, anywhere in this element. */
    private static void walk(JsonElement e, int depth) {
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                walk(x, depth);
            }
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if ("show_dialog".equals(stripped(o.get("type"))) && o.has("dialog")) {
                JsonObject one = ref(o.get("dialog"), depth - 1);
                if (one != null) {
                    o.add("dialog", one);
                } else {
                    o.remove("dialog");
                }
                return;
            }
            for (Map.Entry<String, JsonElement> x : o.entrySet()) {
                walk(x.getValue(), depth);
            }
        }
    }

    @Nullable
    private static JsonObject ref(JsonElement r, int depth) {
        if (r.isJsonObject()) {
            return resolve(r.getAsJsonObject(), depth);
        }
        if (r.isJsonPrimitive()) {
            JsonObject found = find(id(r.getAsString()));
            return found == null ? null : resolve(found, depth);
        }
        return null;
    }

    /** @return the dialog's type without {@code minecraft:} ({@code notice}, {@code multi_action}...) */
    public static String type(JsonObject dialog) {
        return stripped(dialog.get("type"));
    }

    /** A deep copy (1.12.2's Gson has no public deepCopy). */
    public static JsonObject copy(JsonObject o) {
        return new JsonParser().parse(o.toString()).getAsJsonObject();
    }

    static String stripped(@Nullable JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) {
            return "";
        }
        String s = e.getAsString();
        return s.startsWith("minecraft:") ? s.substring(10) : s;
    }

    // ---- showing

    /** Shows a dialog (resolved, as {@link #parse} gives it) to a player: the screen with Core, chat without. */
    public static void show(EntityPlayerMP player, JsonObject dialog) {
        if (channel != null && WorldPackSync.hasClient(player)) {
            channel.sendTo(new Show(dialog.toString()), player);
            sentScreen++;
        } else {
            for (ITextComponent line : asChat(dialog)) {
                player.sendMessage(line);
            }
            sentChat++;
        }
    }

    /** Closes a dialog a player's client has open (as today's {@code /dialog clear}). */
    public static void clear(EntityPlayerMP player) {
        if (channel != null && WorldPackSync.hasClient(player)) {
            channel.sendTo(new Show(""), player);
        }
    }

    /** @return a dialog as chat lines for a client without Core: title, text, then the buttons that work from chat */
    public static List<ITextComponent> asChat(JsonObject dialog) {
        List<ITextComponent> out = new ArrayList<ITextComponent>();
        ITextComponent title = Texts.build(dialog.get("title"));
        title.getStyle().setBold(true);
        out.add(title);
        if (dialog.has("body")) {
            JsonElement body = dialog.get("body");
            for (JsonElement b : body.isJsonArray() ? body.getAsJsonArray() : single(body)) {
                JsonElement words = b.isJsonObject() ? words(b.getAsJsonObject()) : null;
                if (words != null) {
                    out.add(Texts.build(words));
                }
            }
        }
        ITextComponent row = new TextComponentString("");
        int n = 0;
        for (JsonObject button : buttons(dialog)) {
            ClickEvent click = chatClick(button.get("action"));
            if (click == null) {
                continue;
            }
            ITextComponent label = new TextComponentString("[").appendSibling(Texts.build(button.get("label"))).appendText("]");
            Style s = label.getStyle().setColor(TextFormatting.GREEN).setClickEvent(click);
            if (button.has("tooltip")) {
                s.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Texts.build(button.get("tooltip"))));
            }
            if (n++ > 0) {
                row.appendText(" ");
            }
            row.appendSibling(label);
        }
        if (n > 0) {
            out.add(row);
        }
        return out;
    }

    /** @return the text of one part of a dialog's body: a message's, or the one beside an item; null when it has none */
    @Nullable
    private static JsonElement words(JsonObject part) {
        String type = stripped(part.get("type"));
        if ("plain_message".equals(type)) {
            return part.get("contents");
        }
        JsonElement beside = "item".equals(type) ? part.get("description") : null;
        return beside != null && beside.isJsonObject() && beside.getAsJsonObject().has("contents") ? beside.getAsJsonObject().get("contents") : beside;
    }

    private static Collection<JsonElement> single(JsonElement e) {
        List<JsonElement> l = new ArrayList<JsonElement>();
        l.add(e);
        return l;
    }

    /** @return a dialog's buttons, in the order the screen shows them (the exit button last) */
    public static List<JsonObject> buttons(JsonObject dialog) {
        List<JsonObject> out = new ArrayList<JsonObject>();
        switch (type(dialog)) {
            case "notice":
                out.add(dialog.has("action") ? dialog.getAsJsonObject("action") : okButton());
                break;
            case "confirmation":
                add(out, dialog.get("yes"));
                add(out, dialog.get("no"));
                break;
            case "multi_action":
                if (dialog.has("actions")) {
                    for (JsonElement a : dialog.getAsJsonArray("actions")) {
                        add(out, a);
                    }
                }
                break;
            default:
                break;
        }
        if (!"notice".equals(type(dialog)) && !"confirmation".equals(type(dialog))) {
            add(out, dialog.get("exit_action"));
        }
        return out;
    }

    private static void add(List<JsonObject> out, @Nullable JsonElement e) {
        if (e != null && e.isJsonObject()) {
            out.add(e.getAsJsonObject());
        }
    }

    /** @return a notice's default button: "OK", closing it */
    public static JsonObject okButton() {
        JsonObject ok = new JsonObject();
        JsonObject label = new JsonObject();
        label.addProperty("translate", "gui.ok");
        ok.add("label", label);
        return ok;
    }

    /** @return a chat click for a button's action, or null when chat can't do it (dialogs, inputs, custom) */
    @Nullable
    public static ClickEvent chatClick(@Nullable JsonElement action) {
        if (action == null || !action.isJsonObject()) {
            return null;
        }
        JsonObject a = copy(action.getAsJsonObject());
        String type = stripped(a.get("type"));
        if ("copy_to_clipboard".equals(type)) {
            return null;
        }
        a.addProperty("action", type);
        return Texts.click(a);
    }

    /** @return {@code template} with each {@code $(key)} replaced by that input's value (as today's dynamic actions do) */
    public static String fill(String template, Map<String, String> values) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            int start = template.indexOf("$(", i);
            int end = start < 0 ? -1 : template.indexOf(')', start + 2);
            if (start < 0 || end < 0) {
                out.append(template, i, template.length());
                break;
            }
            out.append(template, i, start);
            String key = template.substring(start + 2, end);
            String v = values.get(key);
            out.append(v != null ? v : "");
            i = end + 1;
        }
        return out.toString();
    }

    // ---- network

    /** Server to client: a dialog's JSON (empty: close it). */
    public static final class Show implements IMessage {
        public String json;

        public Show() {
        }

        public Show(String json) {
            this.json = json;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            byte[] b = new byte[ByteBufUtils.readVarInt(buf, 5)];
            buf.readBytes(b);
            this.json = new String(b, StandardCharsets.UTF_8);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            byte[] b = this.json.getBytes(StandardCharsets.UTF_8);
            ByteBufUtils.writeVarInt(buf, b.length, 5);
            buf.writeBytes(b);
        }
    }

    /** Client to server: a {@code custom} action's id and payload (JSON). */
    public static final class Custom implements IMessage {
        public String id;
        public String payload;

        public Custom() {
        }

        public Custom(String id, String payload) {
            this.id = id;
            this.payload = payload;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.id = ByteBufUtils.readUTF8String(buf);
            this.payload = ByteBufUtils.readUTF8String(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, this.id);
            ByteBufUtils.writeUTF8String(buf, this.payload.length() > 30000 ? "" : this.payload);
        }
    }

    /** Client: sends a custom action. */
    public static void sendCustom(String id, String payload) {
        if (channel != null) {
            channel.sendToServer(new Custom(id, payload));
        }
    }

    public static final class ShowHandler implements IMessageHandler<Show, IMessage> {
        @Override
        public IMessage onMessage(Show message, MessageContext ctx) {
            DialogClient.receive(message.json);
            return null;
        }
    }

    public static final class CustomHandler implements IMessageHandler<Custom, IMessage> {
        @Override
        public IMessage onMessage(final Custom message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final MinecraftServer server = player.getServer();
            if (server != null) {
                server.addScheduledTask(() -> custom(player, message));
            }
            return null;
        }
    }

    /** Server: a custom action came back. */
    public static synchronized void custom(EntityPlayerMP player, Custom message) {
        if (CUSTOM.isEmpty()) {
            BackportCore.LOGGER.info("Dialog action {} from {}: {}", message.id, player.getName(), message.payload);
            return;
        }
        for (BiConsumer<EntityPlayerMP, Custom> l : CUSTOM) {
            l.accept(player, message);
        }
    }

    /** For Core's self-tests: {@link #sentScreen}. */
    public static int sentScreenForTests() {
        return sentScreen;
    }

    /** For Core's self-tests: {@link #sentChat}. */
    public static int sentChatForTests() {
        return sentChat;
    }
}
