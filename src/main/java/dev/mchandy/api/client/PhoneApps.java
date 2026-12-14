package dev.mchandy.api.client;

import dev.mchandy.client.PhoneAppsImpl;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * Alle Apps auf dem Handy und ein paar Helfer fuer Zusatzmods (nur Client).
 *
 * <p>Apps meldet man am besten in {@link RegisterPhoneAppsEvent} an. {@link #register} geht aber
 * auch direkt, solange es auf dem Client passiert.
 */
public final class PhoneApps {
    private PhoneApps() {}

    /** App anmelden. Jede ID darf es nur einmal geben. */
    public static void register(PhoneApp app) {
        PhoneAppsImpl.register(app);
    }

    public static Optional<PhoneApp> get(ResourceLocation id) {
        return Optional.ofNullable(PhoneAppsImpl.get(id));
    }

    /** Alle Apps in der Reihenfolge des Startbildschirms. */
    public static List<PhoneApp> all() {
        return PhoneAppsImpl.all();
    }

    /**
     * Handy oeffnen (wenn der Spieler eins dabeihat) und direkt diese App zeigen.
     * @return false, wenn es die App nicht gibt oder der Spieler kein Handy hat
     */
    public static boolean open(ResourceLocation id) {
        return PhoneAppsImpl.open(id);
    }

    /** true, wenn das Handy gerade auf dem Bildschirm offen ist. */
    public static boolean isPhoneOpen() {
        return PhoneAppsImpl.isPhoneOpen();
    }

    /** true, wenn genau diese App gerade offen ist. */
    public static boolean isOpen(ResourceLocation id) {
        return PhoneAppsImpl.isOpen(id);
    }

    /**
     * Mitteilung einer App: erscheint auf dem Sperrbildschirm des Handys, kurz oben im Bild
     * und als Zahl am App-Symbol, bis die App geoeffnet wird.
     * Vom Server aus geht dasselbe mit {@code dev.mchandy.api.PhoneServerApi.notify}.
     */
    public static void notify(ResourceLocation app, String title, String text) {
        PhoneAppsImpl.notify(app, title, text);
    }

    /** Ungelesene Mitteilungen dieser App. */
    public static int unseen(ResourceLocation app) {
        return PhoneAppsImpl.unseen(app);
    }
}
