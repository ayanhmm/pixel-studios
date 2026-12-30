package pixelstudios.store;

import pixelstudios.config.Config;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2026-12-29, owner): the search's to-do list. Which line a changed file makes, each line once, a line kept
 *  when its item changed again while it was being read, and a list that was missing or damaged asking for one full check. */
public final class ChangedItemsTest {
    private ChangedItemsTest() {}

    public static void run() {
        try { lines(); list(); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void lines() {
        eq(ChangedItems.lineFor("media/image-library/img-1.json"), "images/img-1");
        eq(ChangedItems.lineFor("media/audio/a1.json"), "audio/a1");
        eq(ChangedItems.lineFor("media/videos/v1.json"), "videos/v1");
        eq(ChangedItems.lineFor("work/projects/p1.json"), "projects/p1");
        eq(ChangedItems.lineFor("catalog/movements/m1.json"), "movements/m1");
        eq(ChangedItems.lineFor("catalog/poses/o1.json"), "poses/o1");
        eq(ChangedItems.lineFor("catalog/aspects/s1.json"), "aspects/s1");
        eq(ChangedItems.lineFor("catalog/templates/t1.json"), "templates/*");
        eq(ChangedItems.lineFor("catalog/blocks/intro/b1.json"), "blocks/*");
        eq(ChangedItems.lineFor("work/instructions/i1.json"), "instructions/*");
        eq(ChangedItems.lineFor("work/styles/s1.json"), "styles/*");
        eq(ChangedItems.lineFor("work/guides/g1.json"), "guides/*");
        eq(ChangedItems.lineFor("work/reels/some-folder/reel.json"), "reels/*");   // a folder no video has (yet): the list
        for (String none : new String[] {"versions/media/audio/a1.json", "work/bin/x/media/audio/a1.json", "media/audio/a1.json.tmp", "media/audio/files/a1.mp3", "settings.json"})
            eq(ChangedItems.lineFor(none), null, none);
    }

    private static void list() throws IOException {
        ChangedItems.reset();
        Path f = ChangedItems.file();
        Files.deleteIfExists(f);
        check(!ChangedItems.trustworthy() && ChangedItems.distrust().equals("missing"), "no file yet: one full check");
        ChangedItems.trusted();
        int[] told = {0};
        ChangedItems.onChange(() -> told[0]++);
        ChangedItems.note(Config.ud().resolve("media").resolve("audio").resolve("a1.json"));
        ChangedItems.note(Config.ud().resolve("media").resolve("audio").resolve("a1.json"));
        ChangedItems.noteItem("images", "p1");
        ChangedItems.noteList("readymades");
        ChangedItems.noteItem("Bad Source", "x");   // not a line: left out
        eq((long) ChangedItems.size(), 3L);
        eq((long) told[0], 4L);
        eq(Files.readString(f), "audio/a1\nimages/p1\nreadymades/*\n");   // each once, only which item changed
        Map<String, Long> taken = ChangedItems.take();
        ChangedItems.noteItem("images", "p1");   // changed again while it was being read
        ChangedItems.done(taken);
        eq(ChangedItems.take().keySet().stream().toList(), java.util.List.of("images/p1"));
        eq(Files.readString(f), "images/p1\n");
        // after a restart the list is read again from its file
        ChangedItems.reset();
        check(ChangedItems.trustworthy() && ChangedItems.size() == 1, "read back");
        // a damaged line: what reads is kept and one full check is asked for
        Files.writeString(f, "images/p1\n<garbage>\naudio/a2\n", StandardCharsets.UTF_8);
        ChangedItems.reset();
        check(ChangedItems.distrust().equals("damaged") && ChangedItems.size() == 2, ChangedItems.take());
        ChangedItems.trusted();
        ChangedItems.noteEverything();
        check(ChangedItems.take().containsKey(ChangedItems.EVERYTHING), "a backup brought back");
        ChangedItems.done(ChangedItems.take());
        eq((long) ChangedItems.size(), 0L);
        ChangedItems.onChange(null);
    }
}
