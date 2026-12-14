package dev.mchandy.client;

import dev.mchandy.MCHandy;
import dev.mchandy.net.AvatarPose;
import dev.mchandy.net.Payloads.CallState;
import dev.mchandy.net.Payloads.Member;
import dev.mchandy.net.Payloads.Note;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Alles, was auf einem Handy-Bildschirm zu sehen ist: fuer das eigene Handy aus
 * dem eigenen Zustand, fuer fremde Handys aus den Daten vom Server.
 * peers = die anderen im Anruf, der wichtigste (Anrufer oder erster im Gespraech) zuerst.
 */
public record PhoneView(boolean own, UUID holder, String holderName, AvatarPose holderPose,
                        CallState state, long startMs, List<Peer> peers, List<Note> notes, boolean cameraOff) {

    /** Ein anderer Teilnehmer, wie ihn der Bildschirm zeigt. */
    public record Peer(UUID id, String name, AvatarPose pose, boolean ringing, boolean muted, boolean cameraOff) {}

    public static boolean phoneInOffhand(Player p) {
        return !p.getMainHandItem().is(MCHandy.PHONE.get()) && p.getOffhandItem().is(MCHandy.PHONE.get());
    }

    public static PhoneView forSelf() {
        Player me = Minecraft.getInstance().player;
        if (me == null) return null;
        List<Peer> peers = new ArrayList<>();
        for (Member m : ClientCall.members()) {
            peers.add(new Peer(m.id(), m.name(), ClientCall.pose(m.id()), m.ringing(), m.muted(), m.cameraOff()));
        }
        if (peers.isEmpty() && ClientCall.partner() != null && ClientCall.state() != CallState.NONE) {
            peers.add(new Peer(ClientCall.partner(), ClientCall.partnerName(), ClientCall.partnerPose(), false, false, false));
        }
        return new PhoneView(true, me.getUUID(), me.getGameProfile().getName(),
                AvatarPose.of(me, 1f, phoneInOffhand(me)),
                ClientCall.state(), ClientCall.startMs(), peers, PhoneNotifications.latestNotes(3),
                ClientCall.isCameraOff());
    }

    public static PhoneView of(Player holder) {
        AvatarPose holderPose = AvatarPose.of(holder, 1f, phoneInOffhand(holder));
        ClientCall.Display d = ClientCall.display(holder.getUUID());
        if (d == null) {
            return new PhoneView(false, holder.getUUID(), holder.getGameProfile().getName(), holderPose,
                    CallState.NONE, 0, List.of(), List.of(), false);
        }
        List<Peer> peers = new ArrayList<>();
        for (var p : d.msg().peers()) {
            Member m = p.member();
            peers.add(new Peer(m.id(), m.name(), d.pose(m.id()), m.ringing(), m.muted(), m.cameraOff()));
        }
        return new PhoneView(false, holder.getUUID(), holder.getGameProfile().getName(), holderPose,
                d.msg().state(), d.startMs(), peers, d.msg().notes(), false);
    }

    /** Wichtigster anderer Teilnehmer oder null. */
    public Peer main() {
        return peers.isEmpty() ? null : peers.get(0);
    }

    public UUID partner() {
        Peer p = main();
        return p == null ? null : p.id();
    }

    public String partnerName() {
        Peer p = main();
        return p == null ? "" : p.name();
    }

    public AvatarPose partnerPose() {
        Peer p = main();
        return p == null ? AvatarPose.NEUTRAL : p.pose();
    }

    /** Die anderen, die schon im Gespraech sind. */
    public List<Peer> joined() {
        List<Peer> list = new ArrayList<>();
        for (Peer p : peers) if (!p.ringing()) list.add(p);
        return list;
    }

    /** Gruppenanruf: mehr als eine andere Person. */
    public boolean group() {
        return peers.size() >= 2;
    }

    /** Name fuer die Anzeige: eine Person oder "A, B, C". */
    public String title() {
        if (peers.size() <= 1) return partnerName();
        return ClientCall.groupTitle(peers.stream().map(Peer::name).toList());
    }

    public String timer() {
        long s = Math.max(0, (System.currentTimeMillis() - startMs) / 1000);
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
