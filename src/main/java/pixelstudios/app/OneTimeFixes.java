package pixelstudios.app;

import java.util.Map;
import pixelstudios.catalog.VariantsFromCutouts;
import pixelstudios.store.ClipNames;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.Facing;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.Media;
import pixelstudios.voices.VoiceRetime;

/**
 * What the studio puts right in saved data as it starts (2026-12-17, out of {@code Main}, same order). Each step is
 * how old saved projects keep working with newer code: it changes data written by an older version, once, and does
 * nothing the next time. Not run for one tool on its own.
 */
final class OneTimeFixes {
    private OneTimeFixes() {}

    /** Call holding {@link Store#LOCK}. */
    static void run() {
        Media.dropCroppedCopies();   // cropping now happens at Build
        VariantsFromCutouts.fromCutouts();   // (2026-12-03) pictures without their background are a variant of their picture now
        Templates.load();
        Facing.convert();   // (2026-12-03) the second character's automatic turn written out, once, so nothing turns
        ClipNames.migrate();   // (2026-12-08) unnamed clips keep the label they showed, once, so reordering never renames them
        for (Map<String, Object> reel : Store.REELS.values()) Media.ensureProbed(reel);   // length and size of every clip, saved
        for (Map<String, Object> reel : Store.REELS.values()) if (VoiceRetime.dropFingerprintWords(reel)) StoreSaves.saveReel(reel);   // (2026-12-02) wrong subtitle timings from a bug
        for (Map<String, Object> reel : Store.REELS.values())
            for (Map<String, Object> clip : Util.maps(reel.get(Keys.CLIPS)))
                if (Util.str(clip, Keys.STATUS).equals("processing") && Util.truthy(clip, Keys.ORIGINAL)) Media.reprocess(reel, clip);   // interrupted last time: redo
    }
}
