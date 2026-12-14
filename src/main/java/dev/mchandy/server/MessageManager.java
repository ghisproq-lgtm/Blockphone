package dev.mchandy.server;

import dev.mchandy.MCHandy;
import dev.mchandy.net.Payloads;
import dev.mchandy.net.Payloads.IncomingMessage;
import dev.mchandy.net.Payloads.IncomingPhoto;
import dev.mchandy.net.Payloads.PhotoChunk;
import dev.mchandy.net.Payloads.SendMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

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
    private static final long MIN_GAP_MS = 250;
    private static final long MIN_PHOTO_GAP_MS = 2000;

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
        return p.getInventory().hasAnyMatching(s -> s.is(MCHandy.PHONE.get()))
                || dev.mchandy.tripod.TripodManager.hasPhoneOnTripod(p); // Handy auf dem Stativ zaehlt mit
    }

    public static void onSend(ServerPlayer from, SendMessage msg) {
        String text = msg.text().strip();
        if (text.isEmpty() || text.length() > Payloads.MAX_MESSAGE) return;
        if (msg.to().equals(from.getUUID())) return;
        if (!hasPhone(from)) return; // nur mit Handy
        long now = System.currentTimeMillis();
        Long last = LAST_SENT.get(from.getUUID());
        if (last != null && now - last < MIN_GAP_MS) return; // gegen Spam
        LAST_SENT.put(from.getUUID(), now);

        deliver(from, msg.to(), new IncomingMessage(from.getUUID(), from.getGameProfile().getName(), text, now));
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
        Long last = LAST_PHOTO.get(from.getUUID());
        if (last != null && now - last < MIN_PHOTO_GAP_MS) return; // gegen Spam
        LAST_PHOTO.put(from.getUUID(), now);

        ByteArrayOutputStream all = new ByteArrayOutputStream(up.bytes);
        for (byte[] part : up.parts) all.writeBytes(part);
        deliver(from, up.to, new IncomingPhoto(from.getUUID(), from.getGameProfile().getName(), all.toByteArray(), now));
    }

    private static void deliver(ServerPlayer from, UUID to, CustomPacketPayload out) {
        if (PrivacyManager.refusesMessage(from, to)) return; // blockiert: nur "Nicht erreichbar"
        ServerPlayer target = from.server.getPlayerList().getPlayer(to);
        if (target != null) {
            if (!target.connection.hasChannel(out.type())) {
                from.displayClientMessage(Component.translatable("message.mchandy.no_phone_mod", target.getGameProfile().getName()), true);
                return;
            }
            PacketDistributor.sendToPlayer(target, out);
        } else {
            Deque<CustomPacketPayload> queue = PENDING.computeIfAbsent(to, id -> new ArrayDeque<>());
            if (out instanceof IncomingPhoto) {
                long photos = queue.stream().filter(m -> m instanceof IncomingPhoto).count();
                if (photos >= MAX_PENDING_PHOTOS) queue.stream().filter(m -> m instanceof IncomingPhoto).findFirst().ifPresent(queue::remove);
            }
            queue.addLast(out);
            while (queue.size() > MAX_PENDING) queue.removeFirst();
            from.displayClientMessage(Component.translatable("message.mchandy.delivered_later"), true);
        }
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Deque<CustomPacketPayload> queue = PENDING.remove(p.getUUID());
        if (queue == null) return;
        for (CustomPacketPayload m : queue) {
            if (p.connection.hasChannel(m.type()) && !PrivacyManager.blocksPayload(p.getUUID(), m)) PacketDistributor.sendToPlayer(p, m);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UPLOADS.remove(event.getEntity().getUUID());
    }

    public static void onServerStopped() {
        PENDING.clear();
        LAST_SENT.clear();
        LAST_PHOTO.clear();
        UPLOADS.clear();
    }
}
