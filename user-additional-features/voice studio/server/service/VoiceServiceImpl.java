package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.VoiceLimits;
import pixelstudios.addons.voicestudio.api.VoiceService;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.render.Autotune;
import pixelstudios.addons.voicestudio.render.VoiceRenderChain;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.U;
import pixelstudios.voices.VoiceEffects;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Takes, previews, saving (VoiceSaving), a voice card's effects, and the start-up tidy. */
public final class VoiceServiceImpl implements VoiceService {
    /** A take or a file, made 48 kHz mono WAV. */
    @Override public Resp addPiece(Path upload) throws IOException, InterruptedException {
        if (upload == null) return Resp.err(400, "Send the recording or the audio file.");
        Path out = StudioFiles.newPiece();
        VoiceEffects.toWav(upload, out);
        double d = Probe.duration(out);
        if (d <= 0) { Files.deleteIfExists(out); return Resp.err(400, "That couldn't be read as audio."); }
        if (d > VoiceLimits.MAX_SECONDS) { Files.deleteIfExists(out); return Resp.err(400, "A piece is at most 10 minutes."); }
        return Resp.ok(U.obj(Keys.ID, out.getFileName().toString().replaceFirst("\\.wav$", ""), Keys.URL, StudioFiles.url(out), Keys.DURATION, d));
    }

    @Override public Resp preview(Map<String, Object> plan) throws IOException, InterruptedException {
        Autotune.FOUND.set(new ArrayList<>());
        try {
            Path out = VoiceRenderChain.render(plan);
            return Resp.ok(U.obj(Keys.URL, StudioFiles.url(out), Keys.DURATION, Probe.duration(out), Keys.KEYS, new ArrayList<Object>(Autotune.FOUND.get())));   // the keys autotune found
        } finally { Autotune.FOUND.remove(); }
    }

    @Override public Resp save(Map<String, Object> body) throws IOException, InterruptedException { return VoiceSaving.save(body); }

    @Override public Path applyEffects(Path wav, Map<String, Object> fx) throws IOException, InterruptedException {
        Path piece = StudioFiles.newPiece();
        VoiceEffects.toWav(wav, piece);
        try {
            return VoiceRenderChain.render(U.obj(Keys.PIECES, List.of(U.obj(Keys.PIECE, piece.getFileName().toString().replaceFirst("\\.wav$", ""), Keys.CLEAN, U.map(fx.get(Keys.CLEAN)), Keys.VOICE, U.map(fx.get(Keys.VOICE))))));
        } finally { Files.deleteIfExists(piece); }
    }

    @Override public void tidy() {
        synchronized (Store.LOCK) {   // (2026-12-03) recordings saved before they said where they came from
            for (Map<String, Object> a : Store.AUDIO.values()) if (!U.truthy(a, Keys.SOURCE) && U.list(a.get(Keys.TAGS)).contains("user recording")) VoiceSaving.from(a);
        }
        StudioFiles.clearOld();
    }
}
