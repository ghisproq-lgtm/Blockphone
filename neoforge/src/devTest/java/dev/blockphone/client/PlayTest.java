package dev.blockphone.client;

import dev.blockphone.Blockphone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Nur zum Ausprobieren von Hand mit drei Fenstern: gradlew runPlay1 (macht die Welt auf), danach
 * runPlay2 und runPlay3 (treten bei). Jeder bekommt ein Handy. Ohne diese Starts passiert hier nichts.
 */
final class PlayTest {
    private PlayTest() {}

    private static final String ROLE = System.getProperty("blockphone.playtest", "");
    private static int ticks;
    /** Nur fuer Werbebilder (-Dblockphone.playtest.real=true): Spieler mit echtem Konto und Skin. */
    private static final boolean REAL_ACCOUNTS = Boolean.getBoolean("blockphone.playtest.real");

    private static void cmd(IntegratedServer server, String command) {
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    static void tick(Minecraft mc) {
        if (ROLE.isEmpty() || mc.player == null) return;
        mc.options.pauseOnLostFocus = false; // sonst kommt beim Fensterwechsel das Pausenmenue
        IntegratedServer server = mc.getSingleplayerServer();
        if (!ROLE.equals("host") || server == null) return;
        ticks++;
        if (ticks == 20) server.execute(() -> {
            // Werbebilder: echte Konten (mit Skin) duerfen beitreten, Testnamen dann nicht mehr
            server.setUsesAuthentication(REAL_ACCOUNTS);
            dev.blockphone.client.NeoTestCompat.openLan(server, true, 25599);
            if (REAL_ACCOUNTS) {
                cmd(server, "gamerule doDaylightCycle false");
                cmd(server, "gamerule doWeatherCycle false");
                cmd(server, "time set 6000");
                cmd(server, "weather clear");
            }
        });
        // Befehle von aussen: jede Zeile in befehle.txt (im Spielordner) wird einmal ausgefuehrt
        if (REAL_ACCOUNTS && ticks > 40 && ticks % 10 == 0) {
            java.nio.file.Path f = mc.gameDirectory.toPath().resolve("befehle.txt");
            try {
                if (java.nio.file.Files.exists(f)) {
                    java.util.List<String> lines = java.nio.file.Files.readAllLines(f);
                    java.nio.file.Files.delete(f);
                    for (String line : lines) if (!line.isBlank()) cmd(server, line.trim());
                }
            } catch (java.io.IOException ignored) {
            }
        }
        if (ticks > 20 && ticks % 40 == 0) server.execute(() -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.getInventory().hasAnyMatching(st -> st.is(Blockphone.PHONE.get()))) {
                    p.getInventory().add(new ItemStack(Blockphone.PHONE.get()));
                }
            }
        });
    }
}
