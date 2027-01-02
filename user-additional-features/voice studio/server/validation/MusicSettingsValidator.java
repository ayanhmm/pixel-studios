package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.abc.AbcNotation;
import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.Moods;
import pixelstudios.addons.voicestudio.api.Tune;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.MoodCards;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A music bed's settings: {@code {mood: calm | tense | epic | playful | devotional | hip-hop | dark-trap, key: C…B, tempo: 40–160 bpm,
 * length: 5–120 s, instruments: [tanpura, pad, flute, tabla, bass, piano], seed: 0–2147483647, abc?, melody?, beat?, volumes?}}
 * (beat and volumes: BeatSettingsValidator): anything left out comes from the mood
 * (its key, tempo, instruments); a seed left out is drawn and given back, to make the same track again.
 */
public final class MusicSettingsValidator {
    private MusicSettingsValidator() {}

    /** The settings checked and filled in from the mood; a seed left out is drawn. IllegalArgumentException says what is wrong. */
    public static Map<String, Object> settings(Map<String, Object> in) {
        for (String k : in.keySet()) if (!List.of("mood", "key", "tempo", "length", "instruments", "seed", "abc", "melody", "beat", "volumes").contains(k)) throw new IllegalArgumentException("A music bed has mood, key, tempo, length, instruments, seed, abc, melody, beat and volumes, not “" + k + "”.");
        Tune tune = null;
        String abc = null, melody = "flute";
        if (in.get(VoiceStudioKeys.ABC) != null) {   // (2026-12-09) a tune written in ABC notation: it is the melody, its chord symbols the chords
            if (!(in.get(VoiceStudioKeys.ABC) instanceof String a)) throw new IllegalArgumentException("abc is the tune written as text (ABC notation)");
            tune = AbcNotation.parse(a);
            abc = a;
            if (in.get(VoiceStudioKeys.MELODY) != null) melody = String.valueOf(in.get(VoiceStudioKeys.MELODY));
            if (!List.of("flute", "piano").contains(melody)) throw new IllegalArgumentException("melody is flute or piano");
        } else if (in.get(VoiceStudioKeys.MELODY) != null) throw new IllegalArgumentException("melody goes with an abc tune");
        String mood = in.get(VoiceStudioKeys.MOOD) == null ? "calm" : String.valueOf(in.get(VoiceStudioKeys.MOOD));
        Mood m = MoodCards.all().get(mood);
        if (m == null) throw new IllegalArgumentException("mood is " + String.join(", ", MoodCards.ids()));
        Map<String, Object> beat = BeatSettingsValidator.beat(in, m);   // (2026-12-30) the beat, and each instrument's volume
        Map<String, Object> volumes = BeatSettingsValidator.volumes(in.get(VoiceStudioKeys.VOLUMES));
        String key = in.get(Keys.KEY) == null ? Moods.KEYS.get(tune != null ? tune.tonic() : m.key()) : String.valueOf(in.get(Keys.KEY));
        if (!Moods.KEYS.contains(key)) throw new IllegalArgumentException("key is " + String.join(", ", Moods.KEYS));
        double dflt = tune != null && tune.quarterBpm() > 0 ? tune.quarterBpm() : m.tempo();
        if (in.get(VoiceStudioKeys.TEMPO) == null && (dflt < 40 || dflt > 160)) throw new IllegalArgumentException("the tune's Q: tempo is " + Math.round(dflt) + " quarter notes a minute; a music bed is 40 to 160 (change Q:)");
        double tempo = Values.num(in, "tempo", 40, 160, dflt);
        double tuneSecs = tune == null ? 0 : tune.length() * 240 / Math.round(tempo);
        double length = Values.num(in, "length", Moods.MIN_SECONDS, Moods.MAX_SECONDS, tune == null ? 30 : Math.max(Moods.MIN_SECONDS, Math.min(Moods.MAX_SECONDS, Math.ceil(tuneSecs) + 2)));
        List<Object> ins = new ArrayList<>();
        if (in.get(VoiceStudioKeys.INSTRUMENTS) == null) { ins.addAll(m.instruments()); if (tune != null) { ins.remove(VoiceStudioKeys.FLUTE); ins.remove(VoiceStudioKeys.PIANO); } }
        else {
            if (!(in.get(VoiceStudioKeys.INSTRUMENTS) instanceof List<?> l) || (l.isEmpty() && tune == null && beat == null)) throw new IllegalArgumentException("instruments is a list of at least one of " + String.join(", ", Moods.INSTRUMENTS));
            for (Object o : l) { String s = String.valueOf(o); if (!Moods.INSTRUMENTS.contains(s)) throw new IllegalArgumentException("an instrument is one of " + String.join(", ", Moods.INSTRUMENTS)); if (!ins.contains(s) && !(tune != null && (s.equals("flute") || s.equals("piano")))) ins.add(s); }   // (with an abc tune the melody instrument plays the tune)
        }
        long seed;
        if (in.get(VoiceStudioKeys.SEED) == null) seed = new Random().nextInt(Integer.MAX_VALUE);
        else {
            if (!(in.get(VoiceStudioKeys.SEED) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Integer.MAX_VALUE || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
            seed = n.longValue();
        }
        Map<String, Object> out = Util.obj(VoiceStudioKeys.MOOD, mood, Keys.KEY, key, VoiceStudioKeys.TEMPO, Math.round(tempo), Keys.LENGTH, Math.round(length), VoiceStudioKeys.INSTRUMENTS, ins, VoiceStudioKeys.SEED, seed);
        if (tune != null) { out.put(VoiceStudioKeys.ABC, abc); out.put(VoiceStudioKeys.MELODY, melody); }
        // old settings come back as they were: a beat only when there is one (or null when a mood's ready beat was turned off)
        if (beat != null || (in.containsKey(VoiceStudioKeys.BEAT) && m.beat() != null)) out.put(VoiceStudioKeys.BEAT, beat);
        if (volumes != null) out.put(VoiceStudioKeys.VOLUMES, volumes);
        return out;
    }
}
