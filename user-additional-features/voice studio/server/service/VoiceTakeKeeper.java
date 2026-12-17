package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.voices.VoiceEffects;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The takes of a saved voice, kept so the studio can open it again. */
final class VoiceTakeKeeper {
    private VoiceTakeKeeper() {}

    /** (2026-12-02) The plan as kept with a saved voice: its studio takes copied to kept/, each with its address. */
    static Map<String, Object> keep(Map<String, Object> plan) throws IOException, InterruptedException {
        Files.createDirectories(StudioFiles.keptDir());
        List<Object> ps = new ArrayList<>();
        Map<String, String> copied = new java.util.HashMap<>();   // a take split in two is kept once
        for (Map<String, Object> x : Util.maps(plan.get(Keys.PIECES))) {
            Map<String, Object> y = new java.util.LinkedHashMap<>(x);
            // a take, or (2026-12-02) a Catalog audio: kept as a copy, as editing a voice sends the one before to Recently deleted
            String src = Util.str(x, Keys.PIECE).startsWith("piece-") ? Util.str(x, Keys.PIECE) : Util.truthy(x, Keys.AUDIO) ? "audio:" + Util.str(x, Keys.AUDIO) : "";
            if (!src.isEmpty()) {
                String id = copied.get(src);
                if (id == null) {
                    id = "kept-" + Util.hex(6);
                    if (src.startsWith("audio:")) VoiceEffects.toWav(StudioFiles.pieceFile(x), StudioFiles.keptDir().resolve(id + ".wav")); else Files.copy(StudioFiles.pieceFile(x), StudioFiles.keptDir().resolve(id + ".wav"));
                    copied.put(src, id);
                }
                y.remove(Keys.AUDIO);
                y.put(Keys.PIECE, id);
            }
            if (Util.truthy(y, Keys.PIECE)) y.put(Keys.URL, StudioFiles.url((Util.str(y, Keys.PIECE).startsWith("kept-") ? StudioFiles.keptDir() : StudioFiles.dir()).resolve(Util.str(y, Keys.PIECE) + ".wav")));
            if (Util.str(y, Keys.NAME).length() > 40) y.put(Keys.NAME, Util.head(Util.str(y, Keys.NAME), 40));
            ps.add(y);
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>(plan);
        out.put(Keys.PIECES, ps);
        return out;
    }
}
