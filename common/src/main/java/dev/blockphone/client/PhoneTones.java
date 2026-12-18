package dev.blockphone.client;

import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * Klingelton, Nachrichtenton und Lautstaerke des Handys. Alles nur auf diesem PC (settings.json),
 * die Toene hoert nur man selbst. Die Melodien bestehen aus Notenblock-Toenen.
 *
 * <p>Standard = die Toene von frueher (Doppelglocke, Klangspiel bei 1.6, Lautstaerke 50 %).
 */
public final class PhoneTones {
    private PhoneTones() {}

    /** Lautstaerke von SimpleSoundInstance.forUI ohne Angabe (so laut war es frueher). */
    private static final float BASE_VOLUME = 0.25f;
    public static final int VOLUME_MAX = 10;
    public static final int VOLUME_DEFAULT = 5;

    /** Ein Ton einer Melodie: nach tick Ticks (ab Beginn) dieser Notenblock-Klang in dieser Hoehe. */
    public record Note(int tick, Holder<SoundEvent> sound, float pitch) {}

    /** Eine Melodie. loop = Laenge eines Durchgangs in Ticks (beim Klingeln wird wiederholt). */
    public record Tone(String id, int loop, List<Note> notes) {
        public Component name() {
            return Component.translatable("settings.blockphone.tone." + id);
        }
    }

    /** Tonhoehe eines Notenblocks nach n Klicks (0 bis 24), wie im Spiel. */
    private static float p(int n) {
        return (float) Math.pow(2.0, (n - 12) / 12.0);
    }

    private static Note n(int tick, Holder<SoundEvent> sound, int clicks) {
        return new Note(tick, sound, p(clicks));
    }

    // ------------------------------------------------------------ eingebaute Melodien (eigene, kurze Motive)

    public static final List<Tone> RINGTONES = List.of(
            // frueher fest eingebaut: zwei kurze Glockentoene, dann Pause
            new Tone("twin_bell", 30, List.of(
                    new Note(0, SoundEvents.NOTE_BLOCK_BELL, 1.0f),
                    new Note(4, SoundEvents.NOTE_BLOCK_BELL, 1.26f))),
            new Tone("meadow", 40, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_FLUTE, 7), n(3, SoundEvents.NOTE_BLOCK_FLUTE, 11),
                    n(6, SoundEvents.NOTE_BLOCK_FLUTE, 14), n(9, SoundEvents.NOTE_BLOCK_FLUTE, 19),
                    n(15, SoundEvents.NOTE_BLOCK_FLUTE, 14), n(18, SoundEvents.NOTE_BLOCK_FLUTE, 19))),
            new Tone("lantern", 40, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_CHIME, 17), n(4, SoundEvents.NOTE_BLOCK_CHIME, 12),
                    n(8, SoundEvents.NOTE_BLOCK_CHIME, 14), n(12, SoundEvents.NOTE_BLOCK_CHIME, 9))),
            new Tone("minecart", 32, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_XYLOPHONE, 12), n(2, SoundEvents.NOTE_BLOCK_XYLOPHONE, 12),
                    n(4, SoundEvents.NOTE_BLOCK_XYLOPHONE, 16), n(6, SoundEvents.NOTE_BLOCK_XYLOPHONE, 19),
                    n(10, SoundEvents.NOTE_BLOCK_XYLOPHONE, 16), n(12, SoundEvents.NOTE_BLOCK_XYLOPHONE, 21))),
            new Tone("deep_cave", 36, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_BASS, 6), n(0, SoundEvents.NOTE_BLOCK_BELL, 6),
                    n(6, SoundEvents.NOTE_BLOCK_BASS, 6), n(9, SoundEvents.NOTE_BLOCK_BELL, 13),
                    n(12, SoundEvents.NOTE_BLOCK_BASS, 1), n(15, SoundEvents.NOTE_BLOCK_BELL, 10))),
            new Tone("village", 36, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_HARP, 6), n(2, SoundEvents.NOTE_BLOCK_HARP, 10),
                    n(4, SoundEvents.NOTE_BLOCK_HARP, 13), n(6, SoundEvents.NOTE_BLOCK_HARP, 18),
                    n(8, SoundEvents.NOTE_BLOCK_HARP, 13), n(10, SoundEvents.NOTE_BLOCK_HARP, 18),
                    n(12, SoundEvents.NOTE_BLOCK_COW_BELL, 18))));

    public static final List<Tone> MESSAGE_TONES = List.of(
            // frueher fest eingebaut
            new Tone("chime", 0, List.of(new Note(0, SoundEvents.NOTE_BLOCK_CHIME, 1.6f))),
            new Tone("pling", 0, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_PLING, 12), n(2, SoundEvents.NOTE_BLOCK_PLING, 19))),
            new Tone("drop", 0, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_XYLOPHONE, 21), n(2, SoundEvents.NOTE_BLOCK_XYLOPHONE, 14))),
            new Tone("pixel", 0, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_BIT, 14), n(2, SoundEvents.NOTE_BLOCK_BIT, 18),
                    n(4, SoundEvents.NOTE_BLOCK_BIT, 21))),
            new Tone("bird", 0, List.of(
                    n(0, SoundEvents.NOTE_BLOCK_FLUTE, 19), n(2, SoundEvents.NOTE_BLOCK_FLUTE, 23),
                    n(5, SoundEvents.NOTE_BLOCK_FLUTE, 19))),
            new Tone("none", 0, List.of()));

    // ------------------------------------------------------------ Auswahl (settings.json)

    private static Tone find(List<Tone> list, String id) {
        for (Tone t : list) if (t.id().equals(id)) return t;
        return list.get(0);
    }

    public static Tone ringtone() {
        return find(RINGTONES, PhoneSettings.getString("ringtone", RINGTONES.get(0).id()));
    }

    public static void setRingtone(Tone t) {
        PhoneSettings.setString("ringtone", t.id());
    }

    public static Tone messageTone() {
        return find(MESSAGE_TONES, PhoneSettings.getString("message_tone", MESSAGE_TONES.get(0).id()));
    }

    public static void setMessageTone(Tone t) {
        PhoneSettings.setString("message_tone", t.id());
    }

    /** Lautstaerke-Stufe 0 bis {@link #VOLUME_MAX}. */
    public static int volume() {
        return Math.max(0, Math.min(VOLUME_MAX, PhoneSettings.getInt("tone_volume", VOLUME_DEFAULT)));
    }

    public static void setVolume(int level) {
        PhoneSettings.setInt("tone_volume", Math.max(0, Math.min(VOLUME_MAX, level)));
    }

    /** Lautstaerke fuer forUI: Stufe 5 = so laut wie frueher. */
    private static float gain(int level) {
        return BASE_VOLUME * level / VOLUME_DEFAULT;
    }

    // ------------------------------------------------------------ Abspielen

    private static void play(Holder<SoundEvent> sound, float pitch, float volume) {
        if (volume <= 0) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.value(), pitch, volume));
    }

    /** Gewaehlten Nachrichtenton spielen (Nachricht oder Mitteilung einer App). */
    public static void playMessage() {
        startPreview(messageTone(), volume(), false);
    }

    /** Toene, die noch kommen: Tick (ab jetzt), Note, Lautstaerke. */
    private record Pending(long at, Note note, float volume) {}

    private static final List<Pending> QUEUE = new ArrayList<>();
    private static long now;
    private static int ringTicks;

    /** Melodie einmal vorspielen (Auswahl in den Einstellungen). Ein laufendes Vorhoeren endet. */
    public static void preview(Tone t, int volumeLevel) {
        startPreview(t, volumeLevel, true);
    }

    private static synchronized void startPreview(Tone t, int volumeLevel, boolean replace) {
        if (replace) QUEUE.clear();
        float vol = gain(volumeLevel);
        for (Note n : t.notes()) {
            if (n.tick() == 0) play(n.sound(), n.pitch(), vol);
            else QUEUE.add(new Pending(now + n.tick(), n, vol));
        }
    }

    public static void onClientTick() {
        synchronized (PhoneTones.class) {
            now++;
            QUEUE.removeIf(p -> {
                if (p.at() > now) return false;
                play(p.note().sound(), p.note().pitch(), p.volume());
                return true;
            });
        }
        ring();
    }

    /** Klingelton bei eingehendem Anruf, Freizeichen beim Anrufen. */
    private static void ring() {
        CallState s = ClientCall.state();
        if (s == CallState.RINGING_IN) {
            Tone t = ringtone();
            int tick = ringTicks++ % Math.max(1, t.loop());
            float vol = gain(volume());
            for (Note n : t.notes()) {
                if (n.tick() == tick) play(n.sound(), n.pitch(), vol);
            }
        } else if (s == CallState.RINGING_OUT) {
            if (ringTicks++ % 40 == 0) play(SoundEvents.NOTE_BLOCK_PLING, 0.8f, gain(volume()));
        } else {
            ringTicks = 0;
        }
    }
}
