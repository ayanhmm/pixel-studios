package pixelstudios.addons.voicestudio.synth;

import pixelstudios.addons.voicestudio.abc.AbcNotation;
import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.Moods;
import pixelstudios.addons.voicestudio.api.Tune;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.util.Keys;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 🎼 Music beds (2026-12-09, asked by the owner: "Music beds made on the Mac ... and the hard part is taste", added to the voice
 * studio): quiet music under narration, made by code from notes on a fixed seed, so the same settings always give the same
 * track. No samples, no AI model, no outside service, no libraries: sine waves added together, envelopes, a little noise
 * and a small reverb, written straight to a 48 kHz mono WAV. (The sound effects were made the same way, in Python.)
 *
 * <p>What it is good at: ambient and drone beds (a tanpura and a soft pad over slow chords), and simple rhythmic beds (a
 * tabla-style loop with a bass). What it is not: composed melodies or a rich orchestra: it sounds like a synthesiser.
 */
public final class BedSynth {
    private BedSynth() {}

    static final int SR = 48000, BLOCK = 480;

    // ------------------------------------------------------------ the track

    /** The settings rendered into a new 48 kHz mono WAV in the studio's working folder (16 bit, its peak at -3 dB). */
    public static Path render(Map<String, Object> s) throws IOException {
        Mood m = Moods.MOODS.get(String.valueOf(s.get(VoiceStudioKeys.MOOD)));
        int key = Moods.KEYS.indexOf(String.valueOf(s.get(Keys.KEY)));
        double tempo = ((Number) s.get(VoiceStudioKeys.TEMPO)).doubleValue(), secs = ((Number) s.get(Keys.LENGTH)).doubleValue();
        long seed = ((Number) s.get(VoiceStudioKeys.SEED)).longValue();
        List<?> ins = (List<?>) s.get(VoiceStudioKeys.INSTRUMENTS);
        Tune tune = s.get(VoiceStudioKeys.ABC) == null ? null : AbcNotation.parse(String.valueOf(s.get(VoiceStudioKeys.ABC)));
        float[] mix = new float[(int) Math.round(secs * SR)];
        // each instrument its own random stream, so adding one never changes another's notes
        if (ins.contains("tanpura")) BedInstruments.tanpura(mix, key, tempo, secs, new Random(seed * 31 + 1));
        if (tune != null) {
            BedTunes.abcChords(mix, tune, ins.contains("pad"), ins.contains("bass"), tempo, secs);
            BedTunes.abcMelody(mix, tune, "piano".equals(s.get(VoiceStudioKeys.MELODY)), tempo, secs, new Random(seed * 31 + 3));
        } else {
            if (ins.contains("pad")) BedInstruments.pad(mix, m, key, tempo, secs);
            if (ins.contains("bass")) BedInstruments.bass(mix, m, key, tempo, secs);
            if (ins.contains("piano")) BedInstruments.piano(mix, m, key, tempo, secs, new Random(seed * 31 + 2));
            if (ins.contains("flute")) BedInstruments.flute(mix, m, key, tempo, secs, new Random(seed * 31 + 3));
        }
        if (ins.contains("tabla")) BedInstruments.tabla(mix, m, key, tempo, secs, new Random(seed * 31 + 4));
        Reverb.reverb(mix, m.reverb());
        // soft limit, fades, then the peak to -3 dB
        double peak = 0;
        for (int i = 0; i < mix.length; i++) { mix[i] = (float) Math.tanh(mix[i] * 1.2); peak = Math.max(peak, Math.abs(mix[i])); }
        double k = peak > 0 ? 0.708 / peak : 1, fin = Math.min(2, secs * 0.1) * SR, fout = Math.min(4, secs * 0.15) * SR;
        ByteBuffer bb = ByteBuffer.allocate(44 + mix.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + mix.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(SR).putInt(SR * 2).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(mix.length * 2);
        for (int i = 0; i < mix.length; i++) {
            double g = Math.min(1, i / fin) * Math.min(1, (mix.length - i) / fout);
            bb.putShort((short) Math.round(Math.max(-1, Math.min(1, mix[i] * k * g)) * 32767));
        }
        return StudioFiles.writeRender(bb.array());
    }
}
