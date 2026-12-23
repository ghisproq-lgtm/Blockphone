package dev.blockphone.client;

import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Echter Dreiergespraech-Test auf dem vom Runner isolierten Loopback-Server. */
final class MatrixGroupCases {
    private static final Map<String, String> ROLES = Map.of(
            "group_host", "BlockphoneHost", "group_guest", "BlockphoneGuest", "group_third", "BlockphoneThird");
    private static boolean connecting, initialAction, invited, observedDeath, respawnRequested, reinvited;
    private static int stage;
    private static LocalPlayer deadPlayer;
    private static UUID thirdId, hostId, guestId;
    private static int initialCall;

    private MatrixGroupCases() {}

    static boolean tick(Minecraft mc, String role, MatrixHarness.Checks checks) throws Exception {
        if (!ROLES.containsKey(role)) throw new IllegalArgumentException("Invalid group test role");
        Path local = mc.gameDirectory.toPath().toRealPath();
        Path group = Path.of(System.getProperty("blockphone.matrix.groupDir")).toRealPath();
        if (!local.equals(group.resolve(role).resolve("game"))
                || !Files.isRegularFile(local.resolve(".blockphone-matrix-run"), java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new IllegalStateException("Group client directory not owned by matrix");
        boolean host = role.equals("group_host");
        boolean third = role.equals("group_third");
        if (host && Boolean.getBoolean("blockphone.matrix.groupLan")) connecting = true;
        if (!connecting) {
            if (!(mc.screen instanceof TitleScreen)) return false;
            int port = Integer.parseInt(System.getProperty("blockphone.matrix.port"));
            if (port < 1024 || port > 65535) throw new IllegalArgumentException("Invalid group fixture port");
            String address = "127.0.0.1:" + port;
            connecting = true;
            ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(address),
                    new ServerData("Blockphone group test", address, ServerData.Type.OTHER), false, null);
            return false;
        }
        if (mc.player == null || mc.getConnection() == null || !ClientCall.serverHasMod()) return false;
        if (stage <= 1) {
            if (!PhoneAppsImpl.hasPhone(mc.player)) return false;
            Map<String, UUID> players = new HashMap<>();
            for (var info : mc.getConnection().getOnlinePlayers()) {
                String name = info.getProfile().getName();
                if (!ROLES.containsValue(name)) throw new IllegalStateException("Unexpected non-fixture player");
                players.put(name, info.getProfile().getId());
            }
            if (players.size() != 3 || !mc.player.getUUID().equals(players.get(ROLES.get(role)))) return false;
            hostId = players.get(ROLES.get("group_host"));
            guestId = players.get(ROLES.get("group_guest"));
            thirdId = players.get(ROLES.get("group_third"));
            mark(local, "group-phone-ready");
            if (!allMarked(group, "group-phone-ready")) return false;
        }
        CallState state = ClientCall.state();
        switch (stage) {
            case 0 -> {
                if (host && !initialAction) {
                    initialAction = true;
                    ClientCall.call(guestId);
                }
                if (!host && !third && state == CallState.RINGING_IN && hostId.equals(ClientCall.partner())) {
                    ClientCall.accept();
                }
                if (host && !invited && state == CallState.ACTIVE && joined(guestId)) {
                    invited = true;
                    ClientCall.call(thirdId);
                }
                if (third && state == CallState.RINGING_IN && hostId.equals(ClientCall.partner())) {
                    ClientCall.accept();
                }
                if (!fullGroup(third)) return false;
                initialCall = ClientCall.callId();
                mark(local, "group-active");
                checks.run("live.group_call", () -> {});
                stage++;
            }
            case 1 -> {
                if (!allMarked(group, "group-active")) return false;
                if (third) {
                    Path temp = local.resolve("matrix.group-death.tmp");
                    Files.writeString(temp, "BlockphoneThird\n", java.nio.charset.StandardCharsets.US_ASCII,
                            java.nio.file.StandardOpenOption.CREATE_NEW);
                    Files.move(temp, local.resolve("matrix.group-death"), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                }
                stage++;
            }
            case 2 -> {
                if (third) {
                    if (!mc.player.isAlive()) {
                        observedDeath = true;
                        deadPlayer = mc.player;
                    }
                    if (!observedDeath) return false;
                    if (!respawnRequested && !state.isLive()) {
                        respawnRequested = true;
                        mc.player.respawn();
                    }
                    if (!respawnRequested || mc.player == deadPlayer || !mc.player.isAlive()
                            || !PhoneAppsImpl.hasPhone(mc.player)) return false;
                    if (ClientCall.state().isLive()) throw new IllegalStateException("Dead peer retained its call on respawn");
                    mark(local, "group-respawned");
                } else {
                    if (state != CallState.ACTIVE || ClientCall.callId() != initialCall)
                        throw new IllegalStateException("Death ended the call for surviving participants");
                    if (ClientCall.isMember(thirdId)) return false;
                    UUID survivingPeer = host ? guestId : hostId;
                    if (ClientCall.joined().size() != 1 || !joined(survivingPeer))
                        throw new IllegalStateException("Wrong surviving participants after death");
                    mark(local, "group-survived");
                }
                stage++;
            }
            case 3 -> {
                if (!marked(group, "group_host", "group-survived") || !marked(group, "group_guest", "group-survived")
                        || !marked(group, "group_third", "group-respawned")) return false;
                if (host && !reinvited) {
                    reinvited = true;
                    ClientCall.call(thirdId);
                }
                if (third && state == CallState.RINGING_IN && hostId.equals(ClientCall.partner())) ClientCall.accept();
                if (!fullGroup(third)) return false;
                if (!third && ClientCall.callId() != initialCall)
                    throw new IllegalStateException("Survivors joined another call instead of keeping the existing call");
                mark(local, "group-rejoined");
                checks.run("live.group_death_respawn", () -> {});
                stage++;
            }
            case 4 -> {
                return allMarked(group, "group-rejoined");
            }
            default -> throw new IllegalStateException("Invalid group client stage");
        }
        return false;
    }

    private static boolean fullGroup(boolean third) {
        int ownRole = System.getProperty("blockphone.matrix.role").equals("group_host") ? 0 : third ? 2 : 1;
        return ClientCall.state() == CallState.ACTIVE && ClientCall.joined().size() == 2
                && (ownRole == 0 || joined(hostId))
                && (ownRole == 1 || joined(guestId))
                && (ownRole == 2 || joined(thirdId));
    }

    private static boolean joined(UUID id) {
        return ClientCall.joined().stream().anyMatch(member -> member.id().equals(id));
    }

    private static boolean allMarked(Path group, String name) {
        return ROLES.keySet().stream().allMatch(role -> marked(group, role, name));
    }

    private static boolean marked(Path group, String role, String name) {
        return Files.isRegularFile(group.resolve(role).resolve("game").resolve(name));
    }

    private static void mark(Path local, String name) throws java.io.IOException {
        Path mark = local.resolve(name);
        if (!Files.exists(mark)) Files.createFile(mark);
    }
}
