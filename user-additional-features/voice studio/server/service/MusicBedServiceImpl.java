package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.abc.AbcNotation;
import pixelstudios.addons.voicestudio.api.BeatPatterns;
import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.Moods;
import pixelstudios.addons.voicestudio.api.MusicBedService;
import pixelstudios.addons.voicestudio.api.Tune;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.MoodCards;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.synth.BedSynth;
import pixelstudios.addons.voicestudio.validation.BeatSettingsValidator;
import pixelstudios.addons.voicestudio.validation.MusicSettingsValidator;
import pixelstudios.addons.voicestudio.validation.SoundNameValidator;
import pixelstudios.catalog.AudioRhythm;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Music beds: the moods offered, a tune read, a preview, and one kept in Catalog → Audios. */
public final class MusicBedServiceImpl implements MusicBedService {
    @Override public Response moods() { return Response.ok(catalog()); }

    @Override public Response readTune(Map<String, Object> body) {
        if (!(body.get(VoiceStudioKeys.ABC) instanceof String a)) throw new IllegalArgumentException("abc is the tune written as text (ABC notation)");
        Tune t = AbcNotation.parse(a);
        return Response.ok(Util.obj(Keys.TITLE, t.title(), Keys.KEY, t.key(), VoiceStudioKeys.TONIC, Moods.KEYS.get(t.tonic()), VoiceStudioKeys.TEMPO, Math.round(t.quarterBpm()), Keys.NOTES, t.noteCount(), Keys.VOICES, t.voices().size(), VoiceStudioKeys.CHORDS, t.chords().size(), VoiceStudioKeys.BEATS, Math.round(t.length() * 4 * 100) / 100.0));
    }

    @Override public Response preview(Map<String, Object> body) throws IOException {
        Map<String, Object> s = MusicSettingsValidator.settings(Util.map(body.get(Keys.SETTINGS)));
        Path out = BedSynth.render(s);
        return Response.ok(Util.obj(Keys.URL, StudioFiles.url(out), Keys.DURATION, Probe.duration(out), Keys.SETTINGS, s));
    }

    @Override public Response save(Map<String, Object> body) throws IOException {
        String name = Util.str(body, Keys.NAME).strip();
        String badName = SoundNameValidator.error(name);
        if (badName != null) return Response.err(400, badName);
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        Map<String, Object> s = MusicSettingsValidator.settings(Util.map(body.get(Keys.SETTINGS)));
        List<Object> all = MadeSounds.tags(List.of("music bed", String.valueOf(s.get(VoiceStudioKeys.MOOD)), "music"), tags);
        Path out = BedSynth.render(s);
        // (2026-12-30) its rhythm goes on the record too: the tempo, the first beat at the start, the beats in a bar from the tune's M:
        Map<String, Object> rhythm = AudioRhythm.clean(Util.obj(AudioRhythm.TEMPO, s.get(VoiceStudioKeys.TEMPO), AudioRhythm.FIRST, 0, AudioRhythm.BAR, barOf(s.get(VoiceStudioKeys.ABC))));
        return MadeSounds.keep(out, name, "music", all, "Made in the voice studio: a " + s.get(VoiceStudioKeys.MOOD) + " music bed in " + s.get(Keys.KEY) + " at " + s.get(VoiceStudioKeys.TEMPO) + " bpm", VoiceStudioKeys.MUSIC, s, rhythm);
    }

    /** The beats in a bar: a tune's M: in quarter notes (2 to 12), else 4. */
    static int barOf(Object abc) {
        if (!(abc instanceof String a)) return 4;
        Matcher m = Pattern.compile("(?m)^M:\\s*(\\d+)\\s*/\\s*4\\s*$").matcher(a);
        if (!m.find()) return 4;
        int n = Integer.parseInt(m.group(1));
        return n >= 2 && n <= 12 ? n : 4;
    }

    private static Map<String, Object> catalog() {
        List<Object> moods = new ArrayList<>();
        for (Mood m : MoodCards.all().values()) moods.add(Util.obj(Keys.ID, m.id(), Keys.NAME, m.name(), VoiceStudioKeys.ABOUT, m.about(), Keys.KEY, Moods.KEYS.get(m.key()), VoiceStudioKeys.TEMPO, m.tempo(), VoiceStudioKeys.INSTRUMENTS, new ArrayList<Object>(m.instruments()),
                Keys.SCALE, Arrays.stream(m.scale()).boxed().map(Object.class::cast).toList(), VoiceStudioKeys.BEAT, m.beat() == null ? null : BeatSettingsValidator.ready(BeatPatterns.PATTERNS.get(m.beat()))));
        // (2026-12-30) the beat's rows and the ready patterns to start from
        List<Object> patterns = new ArrayList<>();
        for (BeatPatterns.Pattern p : BeatPatterns.PATTERNS.values()) patterns.add(Util.obj(Keys.ID, p.id(), Keys.NAME, p.name(), VoiceStudioKeys.ABOUT, p.about(), VoiceStudioKeys.BEAT, BeatSettingsValidator.ready(p)));
        return Util.obj(VoiceStudioKeys.MOODS, moods, Keys.KEYS, new ArrayList<Object>(Moods.KEYS), VoiceStudioKeys.INSTRUMENTS, new ArrayList<Object>(Moods.INSTRUMENTS),
                VoiceStudioKeys.LIMITS, Util.obj(VoiceStudioKeys.TEMPO, List.of(40, 160), Keys.LENGTH, List.of(Moods.MIN_SECONDS, Moods.MAX_SECONDS), VoiceStudioKeys.BARS, List.of(1, BeatPatterns.MAX_BARS), Keys.SWING, List.of(0, BeatPatterns.MAX_SWING), VoiceStudioKeys.VOLUMES, List.of(0, 200)),
                VoiceStudioKeys.ROWS, new ArrayList<Object>(BeatPatterns.ROWS), VoiceStudioKeys.STEPS, BeatPatterns.STEPS, VoiceStudioKeys.PATTERNS, patterns);
    }
}
