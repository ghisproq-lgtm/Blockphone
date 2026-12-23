package dev.blockphone.client;

import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import java.awt.image.BufferedImage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Benutzt ausschliesslich regulaere Handyaktionen gegen die lokale Testinstanz. */
final class MatrixPeerCases {
    private static final String TEXT = "Blockphone matrix chat";
    private static boolean connecting;
    private static int stage;

    private MatrixPeerCases() {}

    static boolean tick(Minecraft mc, String role, MatrixHarness.Checks checks) throws Exception {
        boolean host = role.equals("host");
        if (!host && !role.equals("guest")) throw new IllegalArgumentException("Invalid matrix peer role");
        Path local = mc.gameDirectory.toPath().toRealPath();
        Path remote = Path.of(System.getProperty("blockphone.matrix.peerDir")).toRealPath();
        if (local.equals(remote) || !local.getParent().getParent().equals(remote.getParent().getParent()))
            throw new IllegalArgumentException("Matrix peer directories must be distinct paths in the same fixture");

        if (!connecting) {
            if (!(mc.screen instanceof TitleScreen)) return false;
            int port = Integer.parseInt(System.getProperty("blockphone.matrix.port"));
            if (port < 1024 || port > 65535) throw new IllegalArgumentException("Invalid fixture port");
            String address = "127.0.0.1:" + port;
            connecting = true;
            ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(address),
                    new ServerData("Blockphone matrix", address, ServerData.Type.OTHER), false, null);
            return false;
        }
        if (mc.player == null || mc.getConnection() == null || !ClientCall.serverHasMod()
                || !PhoneAppsImpl.hasPhone(mc.player)) return false;
        mark(local, "peer-ready");
        if (!Files.isRegularFile(remote.resolve("peer-ready"))) return false;
        var candidates = mc.getConnection().getOnlinePlayers().stream()
                .filter(entry -> !entry.getProfile().getId().equals(mc.player.getUUID())).toList();
        if (candidates.size() != 1) return false;
        var other = candidates.getFirst();
        UUID partner = other.getProfile().getId();
        String targetName = other.getProfile().getName();
        CallState state = ClientCall.state();

        switch (stage) {
            case 0 -> {
                if (host) {
                    ClientCall.call(partner);
                } else {
                    if (state != CallState.RINGING_IN || !partner.equals(ClientCall.partner())) return false;
                    ClientCall.accept();
                }
                stage++;
            }
            case 1 -> {
                if (state.isFinal()) throw new IllegalStateException("Call failed before ACTIVE: " + state);
                if (state != CallState.ACTIVE || !partner.equals(ClientCall.partner())) return false;
                mark(local, "peer-call-active");
                stage++;
            }
            case 2 -> {
                if (host) {
                    if (!Files.isRegularFile(remote.resolve("peer-call-active"))) return false;
                    ClientCall.declineOrHangUp();
                }
                stage++;
            }
            case 3 -> {
                if (state.isLive()) return false;
                if (state != CallState.ENDED && state != CallState.NONE)
                    throw new IllegalStateException("Unexpected final call state " + state);
                checks.run("live.calls", () -> {});
                if (host) {
                    if (!Messages.send(partner, targetName, TEXT)) throw new IllegalStateException("Chat did not send");
                    Path pic = local.resolve("matrix-reference.png");
                    var image = new BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB);
                    image.setRGB(5, 5, 0x4C91FF);
                    if (!javax.imageio.ImageIO.write(image, "png", pic.toFile()))
                        throw new IllegalStateException("PNG fixture writer unavailable");
                    if (!Messages.sendPhoto(partner, targetName, pic.toFile()))
                        throw new IllegalStateException("Photo did not send");
                }
                stage++;
            }
            case 4 -> {
                if (host) {
                    if (!Files.isRegularFile(remote.resolve("peer-delivery-verified"))) return false;
                } else {
                    var chat = Messages.chat(partner);
                    if (chat == null || chat.msgs.stream().noneMatch(m -> !m.mine && TEXT.equals(m.text))) return false;
                    var photo = chat.msgs.stream().filter(m -> !m.mine && m.photo != null).findFirst().orElse(null);
                    if (photo == null) return false;
                    var decoded = javax.imageio.ImageIO.read(Photos.dir().toPath().resolve(photo.photo).toFile());
                    if (decoded == null || decoded.getWidth() != 16 || decoded.getHeight() != 12)
                        throw new IllegalStateException("Delivered gallery image did not decode to the expected dimensions");
                    mark(local, "peer-delivery-verified");
                }
                checks.run("live.chat_photo", () -> {});
                return true;
            }
            default -> throw new IllegalStateException("Invalid matrix peer stage");
        }
        return false;
    }

    private static void mark(Path game, String name) throws java.io.IOException {
        Path file = game.resolve(name);
        if (!Files.exists(file)) Files.createFile(file);
    }
}
