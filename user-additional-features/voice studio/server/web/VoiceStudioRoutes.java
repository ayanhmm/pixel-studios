package pixelstudios.addons.voicestudio.web;

import pixelstudios.addons.voicestudio.api.EqualiserService;
import pixelstudios.addons.voicestudio.api.MusicBedService;
import pixelstudios.addons.voicestudio.api.SfxrService;
import pixelstudios.addons.voicestudio.api.SoundRecipeService;
import pixelstudios.addons.voicestudio.api.VoicePresetService;
import pixelstudios.addons.voicestudio.api.VoiceService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/**
 * 🎙 Voice studio (2026-12-02, asked by the owner; an add-on since 2026-12-03: Pixel Studios/user-additional-features/voice
 * studio, built with the studio when its folder is there, see AddOns): record a voice live in the page (or bring in files and Catalog audio), and
 * shape it with light ffmpeg filters, nothing heavy for an 8 GB Mac: join takes in any order with gaps, trim each, cut
 * silence, remove noise and rumble, a noise gate, de-ess, compress, level the loudness, change the pitch (rubberband) and
 * speed, echo, radio / telephone / robot looks, bass and treble, fades and gain, and sound effects at moments. The page
 * keeps the plan; the server renders it on demand.
 *
 * <ul>
 * <li>{@code POST /api/voice-studio/piece} (a file: a take from the microphone, or one from the Mac) → {id, url, duration}:
 *     kept as 48 kHz mono WAV in user-data/media/audio/files/voice-studio/ (working files; a day's old ones are cleared at
 *     start).</li>
 * <li>{@code POST /api/voice-studio/render {plan}} → {url, duration}: a preview of the plan.</li>
 * <li>{@code POST /api/voice-studio/save {plan, name, tags, reel?, clip?}} → {audio, clip?}: the result into Catalog →
 *     Audios (a voiceover, tagged "user recording" and the tags given), and the scene's voice when reel and clip are
 *     given.</li>
 * </ul>
 * A plan: {pieces: [{piece (a piece id) | audio (a Catalog audio id), from?, to? (seconds), gap? (silence after, s),
 * volume? (%), clean?, voice? (this take's own, else the plan's)}] (1–40), clean: {trim_silence, denoise: off|light|strong, rumble, gate, deess, compress, normalize},
 * voice: {pitch: -12–12 semitones, speed: 0.5–2, echo: none|room|hall|cave, look: none|radio|telephone|robot, bass:
 * -10–10 dB, treble: -10–10 dB}, finish: {fade_in, fade_out: 0–5 s, gain: -12–12 dB}, sfx: [{audio, at: s, volume: %}]
 * (up to 12), eq?: an equaliser (2026-12-18: its id or {bands, gain}, on the whole voice before the gain)}.
 */
public final class VoiceStudioRoutes {
    private final VoiceService voice;
    private final VoicePresetService presets;
    private final MusicBedRoutes music;
    private final SoundRecipeRoutes sfx;
    private final SfxrRoutes sfxr;
    private final EqualiserRoutes eq;

    public VoiceStudioRoutes(VoiceService voice, VoicePresetService presets, MusicBedService music, SoundRecipeService recipes, SfxrService sfxr, EqualiserService eq) {
        this.voice = voice;
        this.presets = presets;
        this.music = new MusicBedRoutes(music);
        this.sfx = new SoundRecipeRoutes(recipes);
        this.sfxr = new SfxrRoutes(sfxr);
        this.eq = new EqualiserRoutes(eq);
    }

    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("voice-studio")) return null;
        if (p.size() >= 2 && p.get(1).equals("voices")) return voices(q, p);   // (2026-12-08) the owner's own voices
        if (p.size() == 3 && p.get(1).equals("music")) return music.route(q);   // (2026-12-09) music beds
        if (p.size() == 3 && p.get(1).equals("sfx")) return sfx.route(q);   // (2026-12-09) sound effects from recipes
        if (p.size() == 3 && p.get(1).equals("sfxr")) return sfxr.route(q);   // (2026-12-09) sounds written as sfxr text
        if (p.size() >= 2 && p.get(1).equals("eq")) return eq.route(q);   // (2026-12-18) the equaliser
        if (p.size() != 2 || !q.method().equals("POST")) return null;
        try {
            return switch (p.get(1)) {
                case "piece" -> voice.addPiece(q.upload());
                case "render" -> voice.preview(q.body());
                case "save" -> voice.save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } catch (IOException e) {
            return Response.err(502, "The voice studio couldn't do it: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        }
    }

    /** GET voice-studio/voices; POST voice-studio/voices {id?, name, clean?, voice?} (a new one, or one renamed or
     *  changed: what isn't sent stays); DELETE voice-studio/voices/&lt;id&gt;. Each answers {voices}. */
    private Response voices(Request q, List<String> p) {
        String m = q.method();
        if (m.equals("GET") && p.size() == 2) return presets.list();
        if (m.equals("DELETE") && p.size() == 3) return presets.remove(p.get(2));
        if (!m.equals("POST") || p.size() != 2) return null;
        return presets.save(q.body());
    }
}
