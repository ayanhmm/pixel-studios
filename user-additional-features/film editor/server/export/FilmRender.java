package pixelstudios.addons.filmeditor.export;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.addons.filmeditor.api.FilmProgress;
import pixelstudios.addons.filmeditor.api.RenderJob;
import java.nio.file.Path;

/** Rendering with ffmpeg, with its progress. */
public final class FilmRender {
    private FilmRender() {}

    public static void run(RenderJob j, String key) {
        U.Run r;
        try { r = U.runLines(j.cmd(), (line) -> {
            if (line.startsWith("out_time_us=")) {
                try { long us = Long.parseLong(line.substring(12).strip()); if (us >= 0) FilmProgress.PROGRESS.put(key, U.obj(Keys.STATE, "working", Keys.NOW, "Exporting", Keys.PERCENT, Math.min(99.0, 100 * us / 1e6 / j.total()))); }
                catch (NumberFormatException ignored) { /* N/A at the start */ }
            }
        });
        } finally { for (Path t : j.temps()) U.deleteQuietly(t); }   // (2026-12-08) its shape masks
        if (r.code() != 0) throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg failed" : U.tail(r.err(), 600));
    }
}
