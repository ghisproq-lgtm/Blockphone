package dev.mchandy.api.client;

import com.mojang.logging.LogUtils;
import dev.mchandy.client.PhoneSettings;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Eigene Schalter in der Einstellungen-App des Handys (nur Client). Am besten zusammen mit der App in
 * {@link RegisterPhoneAppsEvent} anmelden.
 *
 * <pre>{@code
 * public static PhoneAppSettings.Toggle TOENE;
 *
 * TOENE = PhoneAppSettings.addToggle(ResourceLocation.fromNamespaceAndPath("meinaddon", "toene"),
 *         Component.translatable("settings.meinaddon.toene"),
 *         Component.translatable("settings.meinaddon.toene_hint"), true);
 *
 * if (TOENE.get()) spieleTon();
 * }</pre>
 *
 * Die Schalter stehen unter denen des Handys, in der Reihenfolge der Anmeldung. Gleiche ID nochmal = ersetzt.
 */
public final class PhoneAppSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Eintraege des Handys haben 0 bis 30. */
    private static final int ORDER = 100;

    private PhoneAppSettings() {}

    /** Ein Schalter, dessen Wert das Handy speichert (in {@code config/mchandy/settings.json}, gilt fuer alle Welten). */
    public static final class Toggle {
        private final String key;
        private final boolean def;

        private Toggle(String key, boolean def) {
            this.key = key;
            this.def = def;
        }

        public boolean get() {
            return PhoneSettings.getBool(key, def);
        }

        public void set(boolean on) {
            PhoneSettings.setBool(key, on);
        }
    }

    /**
     * Schalter, dessen Wert das Handy selbst speichert.
     * @param hint graue Erklaerung darunter oder null
     * @param def  Wert, solange der Spieler nichts geaendert hat
     */
    public static Toggle addToggle(ResourceLocation id, Component label, @Nullable Component hint, boolean def) {
        Toggle t = new Toggle(id.toString(), def);
        addToggle(id, label, hint, t::get, t::set);
        return t;
    }

    /** Schalter, dessen Wert das Add-on selbst haelt (z. B. in der eigenen Config). */
    public static void addToggle(ResourceLocation id, Component label, @Nullable Component hint,
                                 BooleanSupplier get, Consumer<Boolean> set) {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(get, "get");
        Objects.requireNonNull(set, "set");
        // Fehler hier abfangen, sonst ginge die ganze Einstellungen-App nicht mehr auf
        PhoneSettings.addToggle(id.toString(), ORDER, () -> label, hint == null ? null : () -> hint,
                () -> {
                    try {
                        return get.getAsBoolean();
                    } catch (RuntimeException | LinkageError e) {
                        return false;
                    }
                },
                on -> {
                    try {
                        set.accept(on);
                    } catch (RuntimeException | LinkageError e) {
                        LOGGER.error("MC-Handy: Schalter {} konnte nicht umgestellt werden", id, e);
                    }
                });
    }
}
