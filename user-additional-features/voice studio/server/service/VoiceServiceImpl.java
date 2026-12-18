package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.VoiceLimits;
import pixelstudios.addons.voicestudio.api.VoiceService;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.render.Autotune;
import pixelstudios.addons.voicestudio.render.EqualiserFilters;
import pixelstudios.addons.voicestudio.render.VoiceRenderChain;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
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
    @Override public Response addPiece(Path upload) throws IOException, InterruptedException {
        if (upload == null) return Response.err(400, "Send the recording or the audio file.");
        Path out = StudioFiles.newPiece();
        VoiceEffects.toWav(upload, out);
        double d = Probe.duration(out);
        if (d <= 0) { Files.deleteIfExists(out); return Response.err(400, "That couldn't be read as audio."); }
        if (d > VoiceLimits.MAX_SECONDS) { Files.deleteIfExists(out); return Response.err(400, "A piece is at most 10 minutes."); }
        return Response.ok(Util.obj(Keys.ID, out.getFileName().toString().replaceFirst("\\.wav$", ""), Keys.URL, StudioFiles.url(out), Keys.DURATION, d));
    }

    @Override public Response preview(Map<String, Object> plan) throws IOException, InterruptedException {
        Autotune.noteKeys();
        try {
            Path out = VoiceRenderChain.render(plan);
            return Response.ok(Util.obj(Keys.URL, StudioFiles.url(out), Keys.DURATION, Probe.duration(out), Keys.KEYS, new ArrayList<Object>(Autotune.keysFound())));   // the keys autotune found
        } finally { Autotune.stopNoting(); }
    }

    @Override public Response save(Map<String, Object> body) throws IOException, InterruptedException { return VoiceSaving.save(body); }

    @Override public Path applyEffects(Path wav, Map<String, Object> fx) throws IOException, InterruptedException {
        Path piece = StudioFiles.newPiece();
        VoiceEffects.toWav(wav, piece);
        try {
            Map<String, Object> plan = Util.obj(Keys.PIECES, List.of(Util.obj(Keys.PIECE, piece.getFileName().toString().replaceFirst("\\.wav$", ""), Keys.CLEAN, Util.map(fx.get(Keys.CLEAN)), Keys.VOICE, Util.map(fx.get(Keys.VOICE)))));
            String eq = fx.get(VoiceStudioKeys.EQ) instanceof String s ? s : "";   // (2026-12-18) the card's equaliser: one deleted since is left out
            if (EqualiserFilters.forId(eq) != null) plan.put(VoiceStudioKeys.EQ, eq);
            return VoiceRenderChain.render(plan);
        } finally { Files.deleteIfExists(piece); }
    }

    @Override public void tidy() {
        synchronized (Store.LOCK) {   // (2026-12-03) recordings saved before they said where they came from
            for (Map<String, Object> a : Store.AUDIO.values()) if (!Util.truthy(a, Keys.SOURCE) && Util.list(a.get(Keys.TAGS)).contains("user recording")) VoiceSaving.from(a);
        }
        StudioFiles.clearOld();
    }
}
