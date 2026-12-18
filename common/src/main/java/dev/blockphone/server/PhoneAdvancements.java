package dev.blockphone.server;

import dev.blockphone.Blockphone;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Fortschritte im Tab "Blockphone" (Dateien in data/blockphone/advancement/blockphone/).
 * Die Wurzel ("Handy bekommen") loest Minecraft selbst aus (inventory_changed). Alle anderen haben
 * nur ein Kriterium "minecraft:impossible" und werden hier vom Server vergeben, an den Stellen, an
 * denen der Server die Sache selbst geprueft hat. Der Client kann sie nicht ausloesen.
 */
public final class PhoneAdvancements {
    private PhoneAdvancements() {}

    public static final String FIRST_CALL = "first_call";
    public static final String GROUP_CALL = "group_call";
    public static final String SEND_MESSAGE = "send_message";
    public static final String SEND_PHOTO = "send_photo";
    public static final String FEED_POST = "feed_post";
    public static final String SHARE_LOCATION = "share_location";
    public static final String TRIPOD = "tripod";
    public static final String GAME_RECORD = "game_record";

    /** So viele Leute muessen gleichzeitig im Gespraech sein (= Payloads.MAX_MEMBERS). */
    public static final int GROUP_CALL_SIZE = 6;

    /** Fortschritt vergeben (alle offenen Kriterien). Nichts passiert, wenn es ihn nicht gibt oder er schon erreicht ist. */
    public static void award(ServerPlayer p, String name) {
        if (p == null || p.server == null) return;
        AdvancementHolder holder = p.server.getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "blockphone/" + name));
        if (holder == null) return; // z. B. von einem Datapack entfernt
        AdvancementProgress progress = p.getAdvancements().getOrStartProgress(holder);
        if (progress.isDone()) return;
        // Kopie, weil award() die Liste der offenen Kriterien aendert
        List<String> open = new ArrayList<>();
        for (String criterion : progress.getRemainingCriteria()) open.add(criterion);
        for (String criterion : open) p.getAdvancements().award(holder, criterion);
    }
}
