package dev.blockphone.client;

import dev.blockphone.JsonFiles;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import dev.blockphone.net.Payloads;
import dev.blockphone.net.Payloads.IncomingMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import dev.blockphone.net.PacketDistributor;
import org.slf4j.Logger;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Nachrichten-App (Client): Unterhaltungen je Spieler, gespeichert pro Server/Welt in
 * config/blockphone/messages/&lt;server&gt;.json, damit sie einen Neustart ueberleben.
 */
public final class Messages {
    private Messages() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_PER_CHAT = 200;

    public static final class Msg {
        public boolean mine;
        public String text;
        public long time;
        /** Dateiname eines Fotos in screenshots/handy oder null bei Text. */
        public String photo;
        /** Minecraft-Tageszeit (Ticks) beim Senden/Empfangen, nur fuer die Anzeige. Fehlt bei alten Nachrichten. */
        public Long gameTime;

        Msg(boolean mine, String text, long time) {
            this.mine = mine;
            this.text = text;
            this.time = time;
            this.gameTime = dev.blockphone.api.client.GameClock.atRealTime(time);
        }

        /** Minecraft-Tageszeit der Nachricht (bei alten Nachrichten geschaetzt). */
        public long gameTime() {
            return gameTime != null ? gameTime : dev.blockphone.api.client.GameClock.atRealTime(time);
        }

        public java.io.File photoFile() {
            return photo == null ? null : new java.io.File(Photos.dir(), photo);
        }
    }

    public static final class Chat {
        public String name;
        public int unread;
        public long last;
        public List<Msg> msgs = new ArrayList<>();
    }

    private static Map<String, Chat> chats = new LinkedHashMap<>();
    private static Path file;
    /** Steigt beim Verlassen einer Welt: spaet fertige Fotos landen sonst in der naechsten. */
    private static int session;

    // Der Server verwirft zu schnelle Nachrichten (250 ms) und Fotos (2 s) still. Darum hier mit Abstand senden.
    private static final long TEXT_GAP_MS = 400, PHOTO_GAP_MS = 3000;
    private static final java.util.ArrayDeque<Payloads.SendMessage> TEXT_QUEUE = new java.util.ArrayDeque<>();
    private static final java.util.ArrayDeque<OutPhoto> PHOTO_QUEUE = new java.util.ArrayDeque<>();
    private static long nextText, nextPhoto;

    private record OutPhoto(UUID to, int id, byte[] jpeg) {}

    // ------------------------------------------------------------ Abfragen

    public static Chat chat(UUID id) {
        return chats.get(id.toString());
    }

    /** Alle Unterhaltungen, neueste zuerst. */
    public static List<Map.Entry<UUID, Chat>> list() {
        List<Map.Entry<UUID, Chat>> out = new ArrayList<>();
        for (var e : chats.entrySet()) out.add(Map.entry(UUID.fromString(e.getKey()), e.getValue()));
        out.sort(Comparator.comparingLong((Map.Entry<UUID, Chat> e) -> e.getValue().last).reversed());
        return out;
    }

    public static int unreadTotal() {
        int n = 0;
        for (Chat c : chats.values()) n += c.unread;
        return n;
    }

    public static void markRead(UUID id) {
        Chat c = chat(id);
        if (c != null && c.unread > 0) {
            c.unread = 0;
            save();
        }
    }

    // ------------------------------------------------------------ Senden / Empfangen

    public static boolean send(UUID to, String name, String text) {
        text = text.strip();
        if (text.isEmpty()) return false;
        if (text.length() > Payloads.MAX_MESSAGE) text = text.substring(0, Payloads.MAX_MESSAGE);
        if (!ClientCall.serverHasMod()) return false;
        TEXT_QUEUE.addLast(new Payloads.SendMessage(to, text));
        flushQueues();
        Chat c = chats.computeIfAbsent(to.toString(), k -> new Chat());
        c.name = name;
        add(c, new Msg(true, text, System.currentTimeMillis()));
        save();
        return true;
    }

    public static void onClientTick() {
        if (!TEXT_QUEUE.isEmpty() || !PHOTO_QUEUE.isEmpty()) flushQueues();
    }

    /** Das Naechste aus den Warteschlangen senden, sobald der Abstand zum vorigen reicht. */
    private static void flushQueues() {
        if (!ClientCall.serverHasMod()) return;
        long now = net.minecraft.Util.getMillis();
        if (now >= nextText && !TEXT_QUEUE.isEmpty()) {
            nextText = now + TEXT_GAP_MS;
            PacketDistributor.sendToServer(TEXT_QUEUE.removeFirst());
        }
        if (now >= nextPhoto && !PHOTO_QUEUE.isEmpty()) {
            OutPhoto p = PHOTO_QUEUE.removeFirst();
            nextPhoto = now + PHOTO_GAP_MS;
            int total = (p.jpeg().length + Payloads.PHOTO_CHUNK - 1) / Payloads.PHOTO_CHUNK;
            for (int i = 0; i < total; i++) {
                int from = i * Payloads.PHOTO_CHUNK;
                byte[] part = java.util.Arrays.copyOfRange(p.jpeg(), from, Math.min(p.jpeg().length, from + Payloads.PHOTO_CHUNK));
                PacketDistributor.sendToServer(new Payloads.PhotoChunk(p.to(), p.id(), i, total, part));
            }
        }
    }

    public static void onIncoming(IncomingMessage m) {
        received(m.from(), m.name(), new Msg(false, m.text(), m.time()));
    }

    private static void received(UUID from, String name, Msg msg) {
        Chat c = chats.computeIfAbsent(from.toString(), k -> new Chat());
        c.name = name;
        add(c, msg);
        Minecraft mc = Minecraft.getInstance();
        boolean reading = mc.screen instanceof PhoneScreen ps && ps.isReading(from);
        if (!reading) c.unread++;
        save();
        // Mitteilung auf dem Handy, kurzer Ton und Hinweis oben rechts (bei "Nicht stoeren" nur still in die Liste)
        PhoneNotifications.message(name, msg.text);
        if (PrivacyClient.dnd()) return;
        PhoneTones.playMessage();
        if (!reading) {
            String preview = msg.text.length() > 40 ? msg.text.substring(0, 40) + "…" : msg.text;
            SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.translatable("toast.blockphone.message_from", name), Component.literal(preview));
        }
    }

    // ------------------------------------------------------------ Fotos

    private static final int SEND_W = 540, SEND_H = 960;
    private static int transfer = (int) (System.nanoTime() & 0xFFFF);

    /** Foto verkleinern, als JPEG in Teilen an den Server schicken und in den Verlauf eintragen. */
    public static boolean sendPhoto(UUID to, String name, java.io.File file) {
        if (!ClientCall.serverHasMod() || file == null || !file.exists()) return false;
        long now = System.currentTimeMillis();
        Chat c = chats.computeIfAbsent(to.toString(), k -> new Chat());
        c.name = name;
        Msg msg = new Msg(true, net.minecraft.client.resources.language.I18n.get("screen.blockphone.photo_msg"), now);
        msg.photo = file.getName();
        add(c, msg);
        save();
        int id = ++transfer, startedIn = session;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> encodePhoto(file), net.minecraft.Util.backgroundExecutor())
                .thenAcceptAsync(jpeg -> {
                    if (jpeg == null || startedIn != session) return;
                    PHOTO_QUEUE.addLast(new OutPhoto(to, id, jpeg));
                    flushQueues();
                }, Minecraft.getInstance());
        return true;
    }

    static byte[] encodePhoto(java.io.File file) {
        return encodePhoto(file, SEND_W, SEND_H, Payloads.MAX_PHOTO_BYTES);
    }

    /** Foto auf hoechstens maxW x maxH verkleinern und als JPEG mit hoechstens maxBytes packen (null = geht nicht). */
    public static byte[] encodePhoto(java.io.File file, int maxW, int maxH, int maxBytes) {
        try (java.io.InputStream in = Files.newInputStream(file.toPath());
             com.mojang.blaze3d.platform.NativeImage src = com.mojang.blaze3d.platform.NativeImage.read(in);
             com.mojang.blaze3d.platform.NativeImage img = Photos.scaleToFit(src, maxW, maxH)) {
            int w = img.getWidth(), h = img.getHeight();
            java.awt.image.BufferedImage bi = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr = PhoneImageTexture.pixelAbgr(img, x, y);
                    bi.setRGB(x, y, (abgr & 0xFF) << 16 | (abgr & 0xFF00) | (abgr >> 16) & 0xFF);
                }
            }
            for (float q : new float[] {0.85f, 0.65f, 0.45f, 0.3f, 0.15f}) {
                byte[] jpeg = jpeg(bi, q);
                if (jpeg.length <= maxBytes) return jpeg;
            }
        } catch (Exception e) {
            LOG.warn("Blockphone: could not send photo ({})", file, e);
        }
        return null;
    }

    private static byte[] jpeg(java.awt.image.BufferedImage bi, float quality) throws java.io.IOException {
        javax.imageio.ImageWriter writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
        javax.imageio.ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(64 * 1024);
        try (javax.imageio.stream.ImageOutputStream ios = javax.imageio.ImageIO.createImageOutputStream(bos)) {
            writer.setOutput(ios);
            writer.write(null, new javax.imageio.IIOImage(bi, null, null), param);
        } finally {
            writer.dispose();
        }
        return bos.toByteArray();
    }

    /** Eingegangenes Foto: pruefen, als PNG in die Fotos legen, im Verlauf zeigen. */
    public static void onIncomingPhoto(Payloads.IncomingPhoto p) {
        String safeName = p.name().replaceAll("[^A-Za-z0-9_-]", "_");
        int startedIn = session;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> savePhoto(p.jpeg(), safeName), net.minecraft.Util.ioPool())
                .thenAcceptAsync(file -> {
                    if (file == null) return;
                    Msg msg = new Msg(false, net.minecraft.client.resources.language.I18n.get("screen.blockphone.photo_msg"), p.time());
                    msg.photo = file.getName();
                    Photos.rememberTime(file, msg.gameTime());
                    Photos.changed();
                    if (startedIn != session) return; // Welt inzwischen verlassen: Foto bleibt in der Galerie
                    received(p.from(), p.name(), msg);
                }, Minecraft.getInstance());
    }

    private static java.io.File savePhoto(byte[] jpeg, String from) {
        try (javax.imageio.stream.ImageInputStream iis = javax.imageio.ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(jpeg))) {
            var readers = javax.imageio.ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) return null;
            javax.imageio.ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                // keine riesigen Bilder entpacken
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 2_000_000L) return null;
                java.awt.image.BufferedImage bi = reader.read(0);
                java.io.File dir = Photos.dir();
                dir.mkdirs();
                String base = "von_" + from + "_" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss"));
                java.io.File f = new java.io.File(dir, base + ".png");
                for (int i = 2; f.exists(); i++) f = new java.io.File(dir, base + "_" + i + ".png");
                javax.imageio.ImageIO.write(bi, "png", f);
                return f;
            } finally {
                reader.dispose();
            }
        } catch (Exception e) {
            LOG.warn("Blockphone: could not save received photo", e);
            return null;
        }
    }

    private static void add(Chat c, Msg msg) {
        c.msgs.add(msg);
        while (c.msgs.size() > MAX_PER_CHAT) c.msgs.remove(0);
        c.last = Math.max(c.last, msg.time);
    }

    // ------------------------------------------------------------ Speichern

    /** Beim Betreten eines Servers / einer Welt: passende Datei laden. */
    public static void load() {
        Minecraft mc = Minecraft.getInstance();
        String key;
        if (mc.getSingleplayerServer() != null) {
            key = "welt-" + mc.getSingleplayerServer().getWorldData().getLevelName();
        } else if (mc.getCurrentServer() != null) {
            key = "server-" + mc.getCurrentServer().ip;
        } else {
            key = "unbekannt";
        }
        key = key.replaceAll("[^A-Za-z0-9._-]", "_");
        String player = mc.getUser().getName().replaceAll("[^A-Za-z0-9._-]", "_");
        file = mc.gameDirectory.toPath().resolve("config/blockphone/messages/" + player + "_" + key + ".json");
        chats = new LinkedHashMap<>();
        if (!Files.notExists(file)) {
            try {
                Type t = new TypeToken<LinkedHashMap<String, Chat>>() {}.getType();
                Map<String, Chat> loaded = JsonFiles.read(file, t);
                chats = new LinkedHashMap<>(loaded);
            } catch (Exception e) {
                LOG.warn("Blockphone: could not load messages ({})", file, e);
            }
        }
    }

    public static void save() {
        if (file == null) return;
        try {
            JsonFiles.write(file, chats);
        } catch (Exception e) {
            LOG.warn("Blockphone: could not save messages", e);
        }
    }

    public static void unload() {
        save();
        session++;
        TEXT_QUEUE.clear();
        PHOTO_QUEUE.clear();
        chats = new LinkedHashMap<>();
        file = null;
    }
}
