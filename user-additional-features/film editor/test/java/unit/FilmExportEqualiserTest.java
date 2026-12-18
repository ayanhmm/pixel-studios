package addontests.filmeditor.unit;

import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.PieceSource;
import pixelstudios.addons.filmeditor.api.RenderJob;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-18, the owner: "fix the above mentioned gaps": a video finished in post production lost its equaliser):
 * the export puts the video's equaliser on the final sound, before the levelling; without one, or with text that isn't plain
 * filter text, the command is exactly what it was.
 */
public final class FilmExportEqualiserTest {
    private FilmExportEqualiserTest() {}

    private static String graph(RenderJob j) { return j.cmd().get(j.cmd().indexOf("-filter_complex") + 1); }

    public static void run() {
        Map<String, Object> doc = Util.obj(Keys.W, 1080, Keys.H, 1920, Keys.LOUDNESS, "normal",
                Keys.TRACKS, List.of(Util.obj(Keys.ID, "v1", Keys.KIND, "video", Keys.NAME, "Video")),
                Keys.ITEMS, List.of(Util.obj(Keys.ID, "p1", Keys.TRACK, "v1", Keys.AT, 0, FilmEditorKeys.LEN, 2)));
        Map<String, PieceSource> srcs = Map.of("p1", new PieceSource(Path.of("still.png"), true, false));
        Path dst = Path.of("out", "film.mp4");
        String before = graph(FilmExportJob.job(doc, srcs, dst));
        check(before.contains("[m]loudnorm=I=-16"), before);
        String eq = "equalizer=f=3000:t=q:w=1:g=3,volume=0.8913";
        String with = graph(FilmExportJob.job(doc, srcs, dst, eq));
        eq(with, before.replace("[m]loudnorm=", "[m]" + eq + ",loudnorm="));
        eq(graph(FilmExportJob.job(doc, srcs, dst, null)), before);
        eq(graph(FilmExportJob.job(doc, srcs, dst, "")), before);
        eq(graph(FilmExportJob.job(doc, srcs, dst, "volume=0[x];[x]anull")), before);   // not plain filter text: left out
        doc.put(Keys.LOUDNESS, "off");
        check(graph(FilmExportJob.job(doc, srcs, dst, eq)).contains("[m]" + eq + ",alimiter="), "no levelling: the equaliser before the limiter");
    }
}
