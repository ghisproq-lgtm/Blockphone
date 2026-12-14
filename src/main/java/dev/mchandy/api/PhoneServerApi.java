package dev.mchandy.api;

import dev.mchandy.MCHandy;
import dev.mchandy.net.Payloads.AppNotify;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Helfer fuer Zusatzmods auf dem Server (oder im Einzelspieler auf der Server-Seite).
 *
 * <pre>{@code
 * PhoneServerApi.notify(player, ResourceLocation.fromNamespaceAndPath("meinaddon", "bank"),
 *         "Bank", "Du hast 50 Smaragde bekommen");
 * }</pre>
 */
public final class PhoneServerApi {
    private PhoneServerApi() {}

    /**
     * Mitteilung auf dem Handy des Spielers: Sperrbildschirm, kurz oben im Bild und als Zahl am
     * App-Symbol. Spieler ohne die Handy-Mod bekommen nichts (kein Fehler).
     */
    public static void notify(ServerPlayer player, ResourceLocation app, String title, String text) {
        if (player.connection != null && player.connection.hasChannel(AppNotify.TYPE)) {
            PacketDistributor.sendToPlayer(player, new AppNotify(app, title, text));
        }
    }

    /** true, wenn der Spieler ein Handy im Inventar hat (oder sein Handy auf einem Stativ steht). */
    public static boolean hasPhone(Player player) {
        return player.getInventory().hasAnyMatching(stack -> stack.is(MCHandy.PHONE.get()))
                || (player instanceof ServerPlayer sp && dev.mchandy.tripod.TripodManager.hasPhoneOnTripod(sp));
    }
}
