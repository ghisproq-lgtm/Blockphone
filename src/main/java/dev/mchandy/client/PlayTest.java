package dev.mchandy.client;

import dev.mchandy.MCHandy;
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

    private static final String ROLE = System.getProperty("mchandy.playtest", "");
    private static int ticks;

    static void tick(Minecraft mc) {
        if (ROLE.isEmpty() || mc.player == null) return;
        mc.options.pauseOnLostFocus = false; // sonst kommt beim Fensterwechsel das Pausenmenue
        IntegratedServer server = mc.getSingleplayerServer();
        if (!ROLE.equals("host") || server == null) return;
        ticks++;
        if (ticks == 20) server.execute(() -> {
            server.setUsesAuthentication(false); // Testnamen haben kein Konto
            server.publishServer(GameType.CREATIVE, true, 25599);
        });
        if (ticks > 20 && ticks % 40 == 0) server.execute(() -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.getInventory().hasAnyMatching(st -> st.is(MCHandy.PHONE.get()))) {
                    p.getInventory().add(new ItemStack(MCHandy.PHONE.get()));
                }
            }
        });
    }
}
