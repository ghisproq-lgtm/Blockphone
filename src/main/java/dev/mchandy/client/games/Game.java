package dev.mchandy.client.games;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

/**
 * Gemeinsamer Teil der drei Spiele: Zustand (bereit, laeuft, Pause, vorbei), Punkte, Spielzeit.
 * Die Spiel-Logik laeuft nur in {@link #tick()}, und das ruft die App nur auf, solange sie offen ist.
 */
abstract class Game {
    enum State { READY, RUNNING, PAUSED, OVER }

    final GameKind kind;
    State state = State.READY;
    int score;
    /** Reine Spielzeit in Ticks (ohne Pause). */
    int ticks;
    /** Neuer eigener Rekord in dieser Runde. */
    boolean newRecord;
    /** Ticks seit Spielende (fuer kleine Animationen). */
    int overTicks;
    final RandomSource random = RandomSource.create();

    Game(GameKind kind) {
        this.kind = kind;
    }

    // ------------------------------------------------------------ von den Spielen

    /** Neues Spiel vorbereiten (Feld leeren usw.). */
    abstract void reset();

    /** Ein Tick Spiel-Logik, nur solange es laeuft. */
    abstract void step();

    /** Was gezaehlt wird: Reihen, Aepfel oder gelegte Formen (fuer die grobe Pruefung auf dem Server). */
    abstract int count();

    /**
     * Zeichnet das Spiel in die Flaeche (x, y, w, h). Die Kopfzeile mit Name und Pause zeichnet die App.
     */
    abstract void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY);

    /** Taste beim Spielen. true = gehoert zum Spiel (dann geht sie nicht weiter ans Handy). */
    boolean key(int keyCode) {
        return false;
    }

    /** Ist das eine Steuertaste dieses Spiels? (Startet das Spiel aus "Bereit".) */
    boolean isControlKey(int keyCode) {
        return false;
    }

    boolean mouseClicked(double mx, double my, int button) {
        return false;
    }

    boolean mouseDragged(double mx, double my) {
        return false;
    }

    boolean mouseReleased(double mx, double my) {
        return false;
    }

    /** Steuerung in kurzen Zeilen fuer "Bereit" und "Pause". */
    abstract String[] controls();

    // ------------------------------------------------------------ Ablauf

    final void tick() {
        if (state == State.RUNNING) {
            ticks++;
            step();
        } else if (state == State.OVER) {
            overTicks++;
        }
    }

    void start() {
        if (GamesTest.ENABLED) org.slf4j.LoggerFactory.getLogger("GamesTest").info("SPIELETEST Start {}", kind,
                new Throwable("wer startet"));
        reset();
        score = 0;
        ticks = 0;
        overTicks = 0;
        newRecord = false;
        state = State.RUNNING;
    }

    void pause() {
        if (state == State.RUNNING) state = State.PAUSED;
    }

    void resume() {
        if (state == State.PAUSED) state = State.RUNNING;
    }

    /** Spiel vorbei: Rekord merken, an den Server schicken, Ton. */
    void gameOver() {
        if (state == State.OVER) return;
        state = State.OVER;
        overTicks = 0;
        newRecord = GameScores.submit(kind, score, count(), ticks);
        if (newRecord) {
            Sounds.play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING, 1.0f, 0.6f);
            Sounds.later(4, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING, 1.26f, 0.6f);
            Sounds.later(8, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING, 1.5f, 0.6f);
        } else {
            Sounds.play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_DIDGERIDOO, 0.7f, 0.6f);
        }
    }

    // ------------------------------------------------------------ Toene

    /** Kurze Minecraft-Toene (Notenblock usw.), leise, ueber die Menue-Lautstaerke. */
    static final class Sounds {
        private static final java.util.List<Object[]> queue = new java.util.ArrayList<>();

        static void play(Holder<SoundEvent> sound, float pitch, float volume) {
            play(sound.value(), pitch, volume);
        }

        static void play(SoundEvent sound, float pitch, float volume) {
            if (!GamesApp.soundOn()) return;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }

        /** Ton etwas spaeter (in Ticks), fuer kleine Melodien. */
        static void later(int ticks, Holder<SoundEvent> sound, float pitch, float volume) {
            queue.add(new Object[]{ticks, sound, pitch, volume});
        }

        /** Jeden Tick (aus der App). */
        @SuppressWarnings("unchecked")
        static void tick() {
            for (int i = queue.size() - 1; i >= 0; i--) {
                Object[] q = queue.get(i);
                int t = (Integer) q[0] - 1;
                if (t <= 0) {
                    queue.remove(i);
                    play((Holder<SoundEvent>) q[1], (Float) q[2], (Float) q[3]);
                } else {
                    q[0] = t;
                }
            }
        }

        static void clear() {
            queue.clear();
        }
    }
}
