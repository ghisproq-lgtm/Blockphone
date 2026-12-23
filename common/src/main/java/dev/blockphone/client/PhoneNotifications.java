package dev.blockphone.client;

import dev.blockphone.net.Payloads.Note;

import dev.blockphone.api.client.GameClock;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Mitteilungen auf dem eigenen Handy (Client). Neueste zuerst.
 * Quellen: private Nachrichten (/msg), verpasste Anrufe, Apps von Zusatzmods und /handytest.
 * Bei jeder Aenderung gehen die neuesten 3 an den Server, damit andere sie sehen.
 */
public final class PhoneNotifications {
    public enum Type { CALL, MESSAGE, APP }

    private static final int MAX = 20;
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    /** appName und color nur bei Type.APP. */
    public record Entry(Type type, String title, String text, LocalTime time, String appName, int color) {
        public Entry(Type type, String title, String text, LocalTime time) {
            this(type, title, text, time, "", 0);
        }

        public Note toNote() {
            byte t = switch (type) {
                case CALL -> Note.CALL;
                case MESSAGE -> Note.MESSAGE;
                case APP -> Note.APP;
            };
            return new Note(t, title, text, time.format(HHMM), appName, color);
        }
    }

    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();

    private PhoneNotifications() {}

    public static void push(Entry entry) {
        synchronized (ENTRIES) {
            ENTRIES.addFirst(entry);
            while (ENTRIES.size() > MAX) ENTRIES.removeLast();
        }
        sync();
    }

    public static void message(String from, String text) {
        push(new Entry(Type.MESSAGE, from, text, GameClock.localTime()));
    }

    public static void missedCall(String from) {
        push(new Entry(Type.CALL, from, "", GameClock.localTime()));
    }

    /** Verpasste Anrufe, waehrend man offline war (vom Server beim Einloggen). Text leer = "Verpasster Videoanruf". */
    public static void missedCalls(String from, int count) {
        String text = count > 1 ? net.minecraft.client.resources.language.I18n.get("phone.blockphone.missed_calls_count", count) : "";
        push(new Entry(Type.CALL, from, text, GameClock.localTime()));
    }

    /** Mitteilung einer App (auch von Zusatzmods). */
    public static void app(String appName, int color, String title, String text) {
        push(new Entry(Type.APP, title, text, GameClock.localTime(), appName, color));
    }

    public static List<Entry> latest(int count) {
        synchronized (ENTRIES) {
            List<Entry> list = new ArrayList<>();
            for (Entry e : ENTRIES) {
                list.add(e);
                if (list.size() >= count) break;
            }
            return list;
        }
    }

    public static List<Note> latestNotes(int count) {
        List<Note> notes = new ArrayList<>();
        for (Entry e : latest(count)) notes.add(e.toNote());
        return notes;
    }

    public static void clear() {
        clearSession();
        sync();
    }

    static void clearSession() {
        synchronized (ENTRIES) {
            ENTRIES.clear();
        }
    }

    /** Andere sehen nur, von wem (oder von welcher App) etwas kam - nicht den Inhalt (Privatsphaere). */
    public static void sync() {
        List<Note> notes = new ArrayList<>();
        for (Entry e : latest(3)) {
            Note n = e.toNote();
            // Bei Apps sehen andere nicht einmal den Titel (koennte privat sein), nur den Namen der App
            String title = e.type() == Type.APP ? "" : n.title();
            notes.add(e.type() == Type.CALL ? n : new Note(n.type(), title, "", n.time(), n.app(), n.color()));
        }
        ClientCall.syncNotes(notes);
    }
}
