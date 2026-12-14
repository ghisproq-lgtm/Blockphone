package dev.mchandy.api.client;

import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Eigene Punkte auf die Karte der Maps-App legen (nur Client).
 *
 * <pre>{@code
 * MapMarkers.register(ResourceLocation.fromNamespaceAndPath("meinaddon", "basen"), out -> {
 *     for (Basis b : meineBasen) out.accept(MapMarker.point(b.x(), b.z(), Component.literal(b.name()), PhoneUi.ORANGE));
 * });
 * }</pre>
 *
 * Der Provider wird bei jedem Bild der Karte gefragt, solange die Karte offen ist. Er soll also nur
 * fertige Listen ausgeben und nichts Langsames tun (kein Netzwerk, keine Dateien).
 * Wirft er einen Fehler, bleibt die Karte offen und der Fehler steht einmal im Log.
 */
public final class MapMarkers {
    /** ID der Maps-App (zum Oeffnen mit {@link PhoneApps#open}). */
    public static final ResourceLocation APP_ID = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "maps");

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<ResourceLocation, Provider> PROVIDERS = new LinkedHashMap<>();
    private static final Set<ResourceLocation> WARNED = new HashSet<>();
    private static Focus focus;

    private MapMarkers() {}

    /** Gibt die Punkte aus, die gerade auf der Karte sein sollen. */
    @FunctionalInterface
    public interface Provider {
        void collect(Consumer<MapMarker> out);
    }

    /** Anmelden (oder unter derselben ID ersetzen). Am besten einmal beim Start. */
    public static synchronized void register(ResourceLocation id, Provider provider) {
        PROVIDERS.put(Objects.requireNonNull(id), Objects.requireNonNull(provider));
    }

    public static synchronized void unregister(ResourceLocation id) {
        PROVIDERS.remove(id);
    }

    /** Oeffnet die Maps-App und zeigt diese Stelle in der Mitte. false, wenn man kein Handy hat. */
    public static boolean showOnMap(double x, double z) {
        focus = new Focus(x, z);
        boolean ok = PhoneApps.open(APP_ID);
        if (!ok) focus = null;
        return ok;
    }

    // ------------------------------------------------------------ intern (Maps-App)

    @ApiStatus.Internal
    public record Focus(double x, double z) {}

    /** Holt die gewuenschte Mitte einmal ab (oder null). */
    @ApiStatus.Internal
    public static Focus takeFocus() {
        Focus f = focus;
        focus = null;
        return f;
    }

    /** Alle Punkte aller Provider. */
    @ApiStatus.Internal
    public static List<MapMarker> collectAll() {
        List<Map.Entry<ResourceLocation, Provider>> list;
        synchronized (MapMarkers.class) {
            list = new ArrayList<>(PROVIDERS.entrySet());
        }
        List<MapMarker> out = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Provider> e : list) {
            try {
                e.getValue().collect(m -> {
                    if (m != null && m.name() != null) out.add(m);
                });
            } catch (RuntimeException | LinkageError ex) {
                if (WARNED.add(e.getKey())) LOGGER.error("MC-Handy: Karten-Punkte von {} gehen nicht", e.getKey(), ex);
            }
        }
        return out;
    }
}
