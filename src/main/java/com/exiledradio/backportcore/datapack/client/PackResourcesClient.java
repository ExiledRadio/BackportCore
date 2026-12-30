package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.client.modernpacks.PackLookup;
import com.exiledradio.backportcore.datapack.PackResources;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Tells the player once per world which of its data packs need a resource pack that is not on ({@link PackResources}),
 * and gets them: one that lies in {@code resourcepacks} is turned on; a data pack with assets of its own is copied
 * there; for the rest, Modrinth is asked by the data pack file's SHA-1 which resource pack belongs to that very version,
 * and that file is downloaded, checked and turned on.
 *
 * <p>By default without asking ({@code textures.downloadResourcePacks}), once for each data pack: one the player turned
 * off again is offered in chat with a click instead. On a server the player's Server Resource Packs setting for it
 * decides, as for the pack a server sends itself.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class PackResourcesClient {

    /** What the click "runs"; it never leaves the client (Forge raises its chat event before a clicked command is sent). */
    public static final String GET = "/backportcore:get-resource-packs";

    private static final String LOOKUP = "https://api.modrinth.com/v2/version_file/%s?algorithm=sha1";
    private static final String HOST = "cdn.modrinth.com";
    private static final long LARGEST = 512L << 20;
    /** In the world this long before the first word: the server's own resource pack may still come. */
    private static final int WAIT = 120;

    /** One data pack without its resource pack. */
    private static final class Need {
        final String name;
        final String sha1;
        @Nullable
        final File file;
        final boolean own;
        final Set<String> models;
        final Set<String> assets;

        Need(NBTTagCompound t) {
            this.name = t.getString("name");
            this.sha1 = t.getString("sha1");
            this.file = t.hasKey("file") ? new File(t.getString("file")) : null;
            this.own = t.getBoolean("own");
            this.models = PackResources.names(t, "model");
            this.assets = PackResources.names(t, "asset");
        }

        /** This very data pack: its name and its file's checksum, in one line. */
        String key() {
            return this.name.replaceAll("\\s+", " ") + " " + this.sha1;
        }
    }

    @Nullable
    private static volatile NBTTagCompound fromServer;
    @Nullable
    private NBTTagCompound looked;
    private int ticks;
    private final Set<String> told = new HashSet<String>();
    private List<Need> needs = new ArrayList<Need>();
    private volatile boolean busy;

    /** For the client self-test: the last line put in chat, and the names turned on. */
    private static volatile String lastSaid = "";
    private static volatile List<String> lastOn = new ArrayList<String>();

    private PackResourcesClient() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new PackResourcesClient());
    }

    /** From the network thread. */
    public static void receive(NBTTagCompound root) {
        fromServer = fromElsewhere(root);
    }

    /**
     * What another computer says, with nothing of it taken for a file of this one: a server could name any path, and one on
     * a network share ({@code \\\\host\\share}) sends the player's Windows login there as soon as it is looked at. A
     * SHA-1 that is none goes too, as it becomes part of a web address. Core's servers send no path.
     */
    public static NBTTagCompound fromElsewhere(NBTTagCompound root) {
        NBTTagList l = root.getTagList("packs", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound pack = l.getCompoundTagAt(i);
            pack.removeTag("file");
            if (!pack.getString("sha1").matches("[0-9a-f]{40}")) {
                pack.removeTag("sha1");
            }
        }
        return root;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            if (mc.getConnection() == null && (this.looked != null || this.ticks != 0)) {
                fromServer = null;
                this.looked = null;
                this.ticks = 0;
                this.told.clear();
                this.needs = new ArrayList<Need>();
            }
            return;
        }
        if (++this.ticks < WAIT || this.ticks % 20 != 0 || this.busy || mc.currentScreen != null) {
            return;
        }
        NBTTagCompound now = mc.isIntegratedServerRunning() ? PackResources.current() : fromServer;
        if (now == null || now == this.looked) {
            return;
        }
        this.looked = now;
        CoreConfig.PackResourceMode mode = mode(mc);
        if (mode == CoreConfig.PackResourceMode.OFF || !CoreConfig.textures.modernResourcePacks) {
            return;
        }
        List<Need> found = missing(now);
        boolean fresh = false;
        for (Need n : found) {
            fresh |= this.told.add(n.name);
        }
        this.needs = found;
        if (!fresh) {
            return;
        }
        BackportCore.LOGGER.warn("Data packs whose resource pack is not on (their items have missing textures without it): {}", names(found));
        if (mode == CoreConfig.PackResourceMode.ALWAYS) {
            Set<String> before = gotBefore();
            List<Need> fresher = new ArrayList<Need>();
            for (Need n : found) {
                if (!before.contains(n.key())) {
                    fresher.add(n);
                }
            }
            if (!fresher.isEmpty()) {
                get(fresher);
                return;
            }
        }
        offer(found);
    }

    /** The setting; on a server that of the player for its resource packs, where ours says to always get them. */
    private static CoreConfig.PackResourceMode mode(Minecraft mc) {
        CoreConfig.PackResourceMode mode = CoreConfig.textures.downloadResourcePacks;
        if (mode != CoreConfig.PackResourceMode.ALWAYS || mc.isIntegratedServerRunning()) {
            return mode;
        }
        ServerData server = mc.getCurrentServerData();
        return server == null ? CoreConfig.PackResourceMode.ASK : forServer(server.getResourceMode());
    }

    /** @return what a server's data packs get by the player's Server Resource Packs setting for it */
    public static CoreConfig.PackResourceMode forServer(ServerData.ServerResourceMode theirs) {
        switch (theirs) {
            case ENABLED: return CoreConfig.PackResourceMode.ALWAYS;
            case DISABLED: return CoreConfig.PackResourceMode.OFF;
            default: return CoreConfig.PackResourceMode.ASK;
        }
    }

    private static void offer(List<Need> found) {
        ITextComponent click = new TextComponentTranslation("backportcore.packresources.get");
        click.getStyle().setColor(TextFormatting.GREEN).setUnderlined(true)
                .setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, GET))
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentTranslation("backportcore.packresources.get.info")));
        say(new TextComponentTranslation("backportcore.packresources.missing", names(found)).appendText(" ").appendSibling(click));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onChat(ClientChatEvent event) {
        if (GET.equals(event.getMessage())) {
            event.setMessage("");
            get(this.needs);
        }
    }

    private static void say(ITextComponent text) {
        Minecraft mc = Minecraft.getMinecraft();
        lastSaid = text.getUnformattedText();
        if (mc.ingameGUI != null) {
            mc.ingameGUI.getChatGUI().printChatMessage(text);
        }
    }

    private static String names(Collection<Need> needs) {
        StringBuilder b = new StringBuilder();
        for (Need n : needs) {
            b.append(b.length() == 0 ? "" : ", ").append(n.name);
        }
        return b.toString();
    }

    /** @return the packs most of whose named models (or files, where it names no model) no resource pack that is on has */
    private static List<Need> missing(NBTTagCompound root) {
        List<Need> out = new ArrayList<Need>();
        NBTTagList l = root.getTagList("packs", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < l.tagCount(); i++) {
            Need n = new Need(l.getCompoundTagAt(i));
            int lacks = 0;
            Set<String> ask = n.models.isEmpty() ? n.assets : n.models;
            for (String id : ask) {
                lacks += n.models.isEmpty() ? PackLookup.hasFile(id) ? 0 : 1 : PackLookup.hasItemModel(id) ? 0 : 1;
            }
            if (lacks * 2 > ask.size()) {
                out.add(n);
            }
        }
        return out;
    }

    // ---- those Core turned on once

    /** The data packs whose resource pack Core has turned on before: if one is off now, the player wanted that. */
    private static File memory() {
        return new File(Minecraft.getMinecraft().gameDir, "backportcore/resource-packs.txt");
    }

    private static Set<String> gotBefore() {
        Set<String> out = new TreeSet<String>();
        try {
            if (memory().isFile()) {
                out.addAll(Files.readAllLines(memory().toPath(), StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Could not read {}: {}", memory(), e.toString());
        }
        return out;
    }

    private static void remember(Set<String> had) {
        Set<String> all = gotBefore();
        if (!all.addAll(had)) {
            return;
        }
        try {
            Files.createDirectories(memory().getParentFile().toPath());
            Files.write(memory().toPath(), all, StandardCharsets.UTF_8);
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Could not write {}: {}", memory(), e.toString());
        }
    }

    // ---- getting them

    private void get(List<Need> which) {
        Minecraft mc = Minecraft.getMinecraft();
        if (this.busy || which.isEmpty()) {
            return;
        }
        this.busy = true;
        List<Need> all = new ArrayList<Need>(which);
        List<Need> left = new ArrayList<Need>(this.needs);
        left.removeAll(all);
        File folder = mc.getResourcePackRepository().getDirResourcepacks();
        say(new TextComponentTranslation("backportcore.packresources.getting"));
        Thread t = new Thread(() -> {
            List<String> on = new ArrayList<String>();
            List<Need> not = new ArrayList<Need>();
            Set<String> had = new TreeSet<String>();
            for (Need n : all) {
                try {
                    String file = find(n, folder);
                    if (file == null) {
                        not.add(n);
                    } else {
                        had.add(n.key());
                        if (!on.contains(file)) {
                            on.add(file);
                        }
                    }
                } catch (Exception e) {
                    BackportCore.LOGGER.warn("Data pack {}: its resource pack could not be had ({}).", n.name, e.toString());
                    not.add(n);
                }
            }
            mc.addScheduledTask(() -> {
                try {
                    List<String> now = turnOn(mc, on);
                    lastOn = now;
                    if (!now.isEmpty()) {
                        say(new TextComponentTranslation("backportcore.packresources.on", String.join(", ", now)));
                    }
                    if (!not.isEmpty()) {
                        say(new TextComponentTranslation("backportcore.packresources.notFound", names(not)));
                        BackportCore.LOGGER.warn("No resource pack found for the data packs {}; look on the pack's own page.", names(not));
                    }
                    remember(had);
                    left.addAll(not);
                    this.needs = left;
                } finally {
                    this.busy = false;
                }
            });
        }, "Backport Core resource packs for data packs");
        t.setDaemon(true);
        t.start();
    }

    /** @return the name in {@code resourcepacks} of the pack that has what the data pack needs, put there if need be, or null */
    @Nullable
    private static String find(Need n, File folder) throws Exception {
        File[] here = folder.listFiles();
        if (here != null) {
            for (File f : here) {
                if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".zip") && covers(f, n)) {
                    return f.getName();
                }
            }
        }
        if (n.own && n.file != null && n.file.isFile() && covers(n.file, n)) {
            File to = free(folder, n.file.getName());
            Files.createDirectories(folder.toPath());
            Files.copy(n.file.toPath(), to.toPath());
            return to.getName();
        }
        return n.sha1.isEmpty() ? null : download(n, folder);
    }

    /** @return whether the zip has most of the pictures the data pack names */
    private static boolean covers(File zip, Need n) {
        Set<String> files = new HashSet<String>();
        try (ZipFile z = new ZipFile(zip)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements();) {
                String name = e.nextElement().getName();
                int a = name.startsWith("assets/") ? 0 : name.indexOf("/assets/") + 1;
                if (a > 0 || name.startsWith("assets/")) {
                    files.add(name.substring(a + 7));
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        Set<String> ask = n.models.isEmpty() ? n.assets : n.models;
        int has = 0;
        for (String id : ask) {
            int c = id.indexOf(':');
            String ns = id.substring(0, c);
            String path = id.substring(c + 1);
            if (n.models.isEmpty() ? files.contains(ns + "/" + path)
                    : files.contains(ns + "/items/" + path + ".json") || files.contains(ns + "/models/item/" + path + ".json")) {
                has++;
            }
        }
        return has * 2 > ask.size();
    }

    @Nullable
    private static String download(Need n, File folder) throws Exception {
        JsonObject version;
        HttpURLConnection c = open(new URL(String.format(Locale.ROOT, LOOKUP, n.sha1)));
        try {
            if (c.getResponseCode() == 404) {
                return null;
            }
            if (c.getResponseCode() != 200) {
                throw new IOException("Modrinth says " + c.getResponseCode());
            }
            try (InputStreamReader r = new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8)) {
                version = new JsonParser().parse(r).getAsJsonObject();
            }
        } finally {
            c.disconnect();
        }
        JsonObject file = choose(version, n.own);
        return file == null ? null : fetch(file, folder);
    }

    /** @return the version's resource pack: the one it requires, else its optional one, else the pack itself when it has assets */
    @Nullable
    public static JsonObject choose(JsonObject version, boolean own) {
        JsonArray files = version.getAsJsonArray("files");
        for (String type : new String[] {"required-resource-pack", "optional-resource-pack"}) {
            for (JsonElement e : files) {
                JsonElement t = e.getAsJsonObject().get("file_type");
                if (t != null && !t.isJsonNull() && type.equals(t.getAsString())) {
                    return e.getAsJsonObject();
                }
            }
        }
        for (JsonElement e : files) {
            if (own && e.getAsJsonObject().get("primary").getAsBoolean()) {
                return e.getAsJsonObject();
            }
        }
        return null;
    }

    private static String fetch(JsonObject file, File folder) throws Exception {
        URL url = new URL(file.get("url").getAsString());
        if (!"https".equals(url.getProtocol()) || !HOST.equals(url.getHost())) {
            throw new IOException("its file lies on " + url.getHost());
        }
        long size = file.get("size").getAsLong();
        if (size > LARGEST) {
            throw new IOException("it has " + (size >> 20) + " MB");
        }
        String sha1 = file.getAsJsonObject("hashes").get("sha1").getAsString();
        String name = clean(file.get("filename").getAsString());
        File to = new File(folder, name);
        if (to.isFile() && sha1.equals(sha1(to))) {
            return name;
        }
        to = free(folder, name);
        Files.createDirectories(folder.toPath());
        File part = new File(folder, to.getName() + ".part");
        HttpURLConnection c = open(url);
        try {
            if (c.getResponseCode() != 200) {
                throw new IOException("Modrinth says " + c.getResponseCode());
            }
            MessageDigest d = MessageDigest.getInstance("SHA-1");
            long n = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(part.toPath())) {
                byte[] b = new byte[65536];
                for (int r = in.read(b); r >= 0; r = in.read(b)) {
                    n += r;
                    if (n > size) {
                        throw new IOException("longer than the " + size + " bytes it should have");
                    }
                    d.update(b, 0, r);
                    out.write(b, 0, r);
                }
            }
            String is = Hex.encodeHexString(d.digest());
            if (!is.equals(sha1)) {
                throw new IOException("its checksum is " + is + ", not " + sha1);
            }
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            c.disconnect();
            Files.deleteIfExists(part.toPath());
        }
        BackportCore.LOGGER.info("Resource pack {} downloaded from {}.", to.getName(), url);
        return to.getName();
    }

    private static HttpURLConnection open(URL url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) url.openConnection(Minecraft.getMinecraft().getProxy());
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "BackportCore/" + BackportCore.VERSION);
        return c;
    }

    private static String sha1(File f) throws IOException {
        try (InputStream in = Files.newInputStream(f.toPath())) {
            return DigestUtils.sha1Hex(in);
        }
    }

    /** @return a plain file name that ends in {@code .zip}, whatever the site calls it */
    public static String clean(String name) {
        String s = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        while (s.startsWith(".")) {
            s = s.substring(1);
        }
        if (!s.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            s += ".zip";
        }
        return s.length() > 120 ? s.substring(0, 116) + ".zip" : s;
    }

    private static File free(File folder, String name) {
        File f = new File(folder, name);
        for (int i = 2; f.exists(); i++) {
            f = new File(folder, name.substring(0, name.length() - 4) + " (" + i + ").zip");
        }
        return f;
    }

    /** Turns packs on as the pack screen's Done does, on top of those that are. @return the names now on that were not */
    private static List<String> turnOn(Minecraft mc, List<String> names) {
        ResourcePackRepository repo = mc.getResourcePackRepository();
        repo.updateRepositoryEntriesAll();
        List<ResourcePackRepository.Entry> on = new ArrayList<ResourcePackRepository.Entry>(repo.getRepositoryEntries());
        List<String> added = new ArrayList<String>();
        for (String name : names) {
            for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
                if (e.getResourcePackName().equals(name) && !on.contains(e)) {
                    on.add(e);
                    added.add(name);
                }
            }
        }
        if (added.isEmpty()) {
            return added;
        }
        repo.setRepositories(on);
        mc.gameSettings.resourcePacks.clear();
        mc.gameSettings.incompatibleResourcePacks.clear();
        for (ResourcePackRepository.Entry e : on) {
            mc.gameSettings.resourcePacks.add(e.getResourcePackName());
            if (e.getPackFormat() != 3) {
                mc.gameSettings.incompatibleResourcePacks.add(e.getResourcePackName());
            }
        }
        mc.gameSettings.saveOptions();
        mc.refreshResources();
        return added;
    }

    public static String lastSaid() {
        return lastSaid;
    }

    public static void setLastSaid(String value) {
        lastSaid = value;
    }

    public static List<String> lastOn() {
        return lastOn;
    }
}
