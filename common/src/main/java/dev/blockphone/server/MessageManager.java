package dev.blockphone.server;

import dev.blockphone.Blockphone;
import dev.blockphone.net.Payloads;
import dev.blockphone.net.Payloads.IncomingMessage;
import dev.blockphone.net.Payloads.IncomingPhoto;
import dev.blockphone.net.Payloads.PhotoChunk;
import dev.blockphone.net.Payloads.SendMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import dev.blockphone.net.PacketDistributor;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Leitet Handy-Nachrichten und Fotos weiter. Ist der Empfaenger offline, bleiben bis zu 50 Nachrichten
 * (davon hoechstens 5 Fotos) im Speicher des Servers und kommen beim naechsten Einloggen an
 * (bis zum Server-Neustart).
 */
public final class MessageManager {
    private MessageManager() {}

    private static final int MAX_PENDING = 50;
    private static final int MAX_PENDING_PHOTOS = 5;
    /** Hoechstens so viele wartende Fotos von einem Absender, ueber alle Empfaenger (gegen Spam). */
    private static final int MAX_PENDING_PHOTOS_PER_SENDER = 20;
    /** Hoechstens so viele Bytes wartende Fotos auf dem ganzen Server. */
    private static final long MAX_PENDING_PHOTO_BYTES = 64L * 1024 * 1024;
    private static final long MIN_GAP_MS = 250;
    private static final long MIN_PHOTO_GAP_MS = 2000;
    /** So viele duerfen nach einer Pause dicht hintereinander kommen (Ruckler, langsame Leitung). */
    private static final int TEXT_BURST = 4, PHOTO_BURST = 3;

    private static final Map<UUID, Deque<CustomPacketPayload>> PENDING = new HashMap<>();
    private static final Map<UUID, Long> LAST_SENT = new HashMap<>();
    private static final Map<UUID, Long> LAST_PHOTO = new HashMap<>();
    private static final Map<UUID, Upload> UPLOADS = new HashMap<>();

    /** Ein Foto, das gerade in Teilen ankommt. */
    private static final class Upload {
        final UUID to;
        final int transfer;
        final byte[][] parts;
        int received;
        int bytes;

        Upload(UUID to, int transfer, int total) {
            this.to = to;
            this.transfer = transfer;
            this.parts = new byte[total][];
        }
    }

    private static boolean hasPhone(ServerPlayer p) {
        return p.getInventory().hasAnyMatching(s -> s.is(Blockphone.PHONE.get()))
                || dev.blockphone.tripod.TripodManager.hasPhoneOnTripod(p); // Handy auf dem Stativ zaehlt mit
    }

    /** Im Schnitt hoechstens eine Sendung je gap, kurz bis zu burst auf einmal. Die Map merkt, bis wann das Guthaben verbraucht ist. */
    private static boolean tooFast(Map<UUID, Long> used, UUID who, long now, long gap, int burst) {
        long until = Math.max(used.getOrDefault(who, 0L), now) + gap;
        if (until - now > gap * burst) return true;
        used.put(who, until);
        return false;
    }

    public static void onSend(ServerPlayer from, SendMessage msg) {
        String text = msg.text().strip();
        if (text.isEmpty() || text.length() > Payloads.MAX_MESSAGE) return;
        if (msg.to().equals(from.getUUID())) return;
        if (!hasPhone(from)) return; // nur mit Handy
        long now = System.currentTimeMillis();
        if (tooFast(LAST_SENT, from.getUUID(), now, MIN_GAP_MS, TEXT_BURST)) return; // gegen Spam

        if (deliver(from, msg.to(), new IncomingMessage(from.getUUID(), from.getGameProfile().getName(), text, now))) {
            PhoneAdvancements.award(from, PhoneAdvancements.SEND_MESSAGE);
        }
    }

    /** Teil eines Fotos. Ist es vollstaendig, geht es als Ganzes an den Empfaenger. */
    public static void onPhotoChunk(ServerPlayer from, PhotoChunk chunk) {
        if (chunk.to().equals(from.getUUID()) || !hasPhone(from)) return;
        if (chunk.total() < 1 || chunk.total() > Payloads.MAX_PHOTO_CHUNKS) return;
        if (chunk.index() < 0 || chunk.index() >= chunk.total() || chunk.data().length == 0) return;

        Upload up = UPLOADS.get(from.getUUID());
        if (chunk.index() == 0 || up == null || up.transfer != chunk.transfer()) {
            if (chunk.index() != 0) return; // Anfang verpasst
            up = new Upload(chunk.to(), chunk.transfer(), chunk.total());
            UPLOADS.put(from.getUUID(), up);
        }
        if (up.parts.length != chunk.total() || !up.to.equals(chunk.to()) || up.parts[chunk.index()] != null) return;
        up.bytes += chunk.data().length;
        if (up.bytes > Payloads.MAX_PHOTO_BYTES) {
            UPLOADS.remove(from.getUUID());
            return;
        }
        up.parts[chunk.index()] = chunk.data();
        if (++up.received < up.parts.length) return;

        UPLOADS.remove(from.getUUID());
        long now = System.currentTimeMillis();
        if (tooFast(LAST_PHOTO, from.getUUID(), now, MIN_PHOTO_GAP_MS, PHOTO_BURST)) return; // gegen Spam

        ByteArrayOutputStream all = new ByteArrayOutputStream(up.bytes);
        for (byte[] part : up.parts) all.writeBytes(part);
        if (deliver(from, up.to, new IncomingPhoto(from.getUUID(), from.getGameProfile().getName(), all.toByteArray(), now))) {
            PhoneAdvancements.award(from, PhoneAdvancements.SEND_PHOTO);
        }
    }

    /** @return true, wenn die Nachricht zugestellt oder fuer spaeter aufgehoben wurde */
    private static boolean deliver(ServerPlayer from, UUID to, CustomPacketPayload out) {
        if (PrivacyManager.refusesMessage(from, to)) return false; // blockiert: nur "Nicht erreichbar"
        ServerPlayer target = from.server.getPlayerList().getPlayer(to);
        if (target != null) {
            if (!PacketDistributor.canSend(target, out.type())) {
                //? if >=26.4 {
                /*from.sendOverlayMessage(Component.translatable("message.blockphone.no_phone_mod", target.getGameProfile().getName()));
                *///?} else {
                from.displayClientMessage(Component.translatable("message.blockphone.no_phone_mod", target.getGameProfile().getName()), true);
                //?}
                return false;
            }
            PacketDistributor.sendToPlayer(target, out);
        } else if (!mayWait(from, to, out)) {
            //? if >=26.4 {
            /*from.sendOverlayMessage(Component.translatable("message.blockphone.not_reachable"));
            *///?} else {
            from.displayClientMessage(Component.translatable("message.blockphone.not_reachable"), true);
            //?}
            return false;
        } else {
            Deque<CustomPacketPayload> queue = PENDING.computeIfAbsent(to, id -> new ArrayDeque<>());
            if (out instanceof IncomingPhoto) {
                long photos = queue.stream().filter(m -> m instanceof IncomingPhoto).count();
                if (photos >= MAX_PENDING_PHOTOS) queue.stream().filter(m -> m instanceof IncomingPhoto).findFirst().ifPresent(queue::remove);
            }
            queue.addLast(out);
            while (queue.size() > MAX_PENDING) queue.removeFirst();
            //? if >=26.4 {
            /*from.sendOverlayMessage(Component.translatable("message.blockphone.delivered_later"));
            *///?} else {
            from.displayClientMessage(Component.translatable("message.blockphone.delivered_later"), true);
            //?}
        }
        return true;
    }

    /** Nur fuer Spieler aufheben, die es hier wirklich gibt, und nur begrenzt viele Fotos. */
    private static boolean mayWait(ServerPlayer from, UUID to, CustomPacketPayload out) {
        if (!dev.blockphone.server.call.MissedCalls.knownPlayer(from.server, to)) return false;
        if (!(out instanceof IncomingPhoto photo)) return true;
        int mine = 0;
        long bytes = photo.jpeg().length;
        for (Deque<CustomPacketPayload> queue : PENDING.values()) {
            for (CustomPacketPayload m : queue) {
                if (!(m instanceof IncomingPhoto p)) continue;
                bytes += p.jpeg().length;
                if (p.from().equals(from.getUUID())) mine++;
            }
        }
        return mine < MAX_PENDING_PHOTOS_PER_SENDER && bytes <= MAX_PENDING_PHOTO_BYTES;
    }

    public static void onLogin(ServerPlayer p) {
        Deque<CustomPacketPayload> queue = PENDING.remove(p.getUUID());
        if (queue == null) return;
        Deque<CustomPacketPayload> keep = new ArrayDeque<>();
        for (CustomPacketPayload m : queue) {
            if (PrivacyManager.blocksPayload(p.getUUID(), m)) continue;
            if (PacketDistributor.canSend(p, m.type())) PacketDistributor.sendToPlayer(p, m);
            else keep.addLast(m); // ohne (passende) Mod eingeloggt: fuer das naechste Mal aufheben
        }
        if (!keep.isEmpty()) PENDING.put(p.getUUID(), keep);
    }

    public static void onLogout(ServerPlayer p) {
        UPLOADS.remove(p.getUUID());
    }

    public static void onServerStopped() {
        PENDING.clear();
        LAST_SENT.clear();
        LAST_PHOTO.clear();
        UPLOADS.clear();
    }
}
