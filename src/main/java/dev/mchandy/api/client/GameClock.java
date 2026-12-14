package dev.mchandy.api.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import java.time.LocalTime;

/**
 * Die Uhr des Handys: zeigt die Minecraft-Uhrzeit der Welt, nicht die echte Uhrzeit.
 * Tick 0 = 06:00, 6000 = 12:00, 18000 = 00:00 (dann beginnt ein neuer Tag).
 * Werte sind "Tageszeit" wie in {@code Level.getDayTime()} (mit Tageszaehler).
 * Fuer Logik (Timeouts usw.) weiter die echte Zeit nehmen, das hier ist nur fuer die Anzeige.
 */
public final class GameClock {
    private GameClock() {}

    public static final int TICKS_PER_DAY = 24000;
    /** Tick 0 ist 06:00 Uhr morgens. */
    private static final int OFFSET = 6000;

    /** Aktuelle Tageszeit der Welt (Ticks seit Weltbeginn, mit Tagen), 0 ohne Welt. */
    public static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getDayTime();
    }

    /**
     * Schaetzt die Tageszeit zu einem echten Zeitpunkt (Millisekunden) in der Vergangenheit:
     * 20 Ticks pro Sekunde zurueckgerechnet. Stimmt nur, solange die Welt lief.
     */
    public static long atRealTime(long epochMs) {
        long ago = Math.max(0, System.currentTimeMillis() - epochMs);
        return Math.max(0, now() - ago / 50);
    }

    /** Ticks seit Mitternacht (0 bis 23999). */
    private static long sinceMidnight(long dayTime) {
        return Math.floorMod(dayTime + OFFSET, TICKS_PER_DAY);
    }

    public static int hour(long dayTime) {
        return (int) (sinceMidnight(dayTime) / 1000);
    }

    public static int minute(long dayTime) {
        return (int) (sinceMidnight(dayTime) % 1000 * 60 / 1000);
    }

    /** Tag 1, 2, 3 ... (wechselt um Mitternacht). */
    public static long day(long dayTime) {
        return Math.floorDiv(dayTime + OFFSET, TICKS_PER_DAY) + 1;
    }

    /** "HH:MM" zur angegebenen Tageszeit. */
    public static String hhmm(long dayTime) {
        return String.format("%02d:%02d", hour(dayTime), minute(dayTime));
    }

    /** Aktuelle Uhrzeit "HH:MM". */
    public static String hhmm() {
        return hhmm(now());
    }

    /** Aktuelle Uhrzeit als LocalTime (fuer Code, der mit LocalTime arbeitet). */
    public static LocalTime localTime() {
        long t = now();
        return LocalTime.of(hour(t), minute(t));
    }

    /** "Tag N". */
    public static String dayLabel(long dayTime) {
        return I18n.get("phone.mchandy.day", day(dayTime));
    }

    /** "Tag N, HH:MM". */
    public static String dayAndTime(long dayTime) {
        return I18n.get("phone.mchandy.day_time", day(dayTime), hhmm(dayTime));
    }

    /** Kurz wie auf dem iPhone: heute nur "HH:MM", sonst "Tag N". */
    public static String shortStamp(long dayTime) {
        return day(dayTime) == day(now()) ? hhmm(dayTime) : dayLabel(dayTime);
    }
}
