package pixelstudios.ai;

import pixelstudios.ai.api.IdeaStore;
import pixelstudios.store.dao.IdeaDao;
import pixelstudios.util.Keys;
import pixelstudios.util.StorageException;
import pixelstudios.util.Util;
import pixelstudios.util.Who;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2027-01-02, the storage layer): the same rules for the ideas' store on files and the one in memory. */
public final class IdeaStoreTest {
    private IdeaStoreTest() {}

    public static void run() throws Exception {
        rules(new MemoryIdeaStore());
        JsonIdeaStore files = new JsonIdeaStore();
        files.reread(null);
        rules(files);
        onFiles();
    }

    private static Map<String, Object> idea(String id) {
        return Util.obj(Keys.ID, id, Keys.TITLE, "Tides", Keys.TEXT, "", Keys.IMAGES, new ArrayList<>(List.of(Util.obj(Keys.ID, "p-1", Keys.CAPTION, "moon"))));
    }

    /** What every store does the same. */
    static void rules(IdeaStore s) {
        Who me = Who.OWNER;
        String id = "i-test" + System.nanoTime();
        IdeaStore.Stored a = s.add(me, idea(id));
        eq(a.version(), 1L);
        // a copy: changing what was given back, deep inside too, changes nothing kept
        a.idea().put(Keys.TITLE, "Changed and not saved");
        Util.maps(a.idea().get(Keys.IMAGES)).get(0).put(Keys.CAPTION, "changed");
        IdeaStore.Stored b = s.one(me, id).orElseThrow();
        eq(Util.str(b.idea(), Keys.TITLE), "Tides");
        eq(Util.str(Util.maps(b.idea().get(Keys.IMAGES)).get(0), Keys.CAPTION), "moon");
        // a save keeps it and counts the version up; one from the older version is refused, and changes nothing
        b.idea().put(Keys.TITLE, "Tides and moon");
        IdeaStore.Stored c = s.save(me, b.idea(), b.version());
        eq(c.version(), 2L);
        Map<String, Object> late = a.idea();
        late.put(Keys.TITLE, "From the older version");
        boolean refused = false;
        try { s.save(me, late, a.version()); } catch (StorageException.Changed e) { refused = true; }
        check(refused, "a save from an older version was kept");
        eq(Util.str(s.one(me, id).orElseThrow().idea(), Keys.TITLE), "Tides and moon");
        // the same id twice is refused; all of them, in the order added
        refused = false;
        try { s.add(me, idea(id)); } catch (StorageException.Changed e) { refused = true; }
        check(refused, "the same id was added twice");
        check(s.all(me).stream().anyMatch(x -> Util.str(x.idea(), Keys.ID).equals(id)));
        s.remove(me, id);
        check(s.one(me, id).isEmpty(), "a removed idea is still there");
        refused = false;
        try { s.save(me, c.idea(), c.version()); } catch (StorageException e) { refused = true; }
        check(refused, "a removed idea was saved again");
    }

    /** The store on files writes one file per idea, as before, and reads it again. */
    static void onFiles() throws Exception {
        JsonIdeaStore s = new JsonIdeaStore();
        String id = "i-file" + System.nanoTime();
        s.add(Who.OWNER, idea(id));
        check(Files.isRegularFile(IdeaDao.file(id)), "no file for the idea");
        JsonIdeaStore again = new JsonIdeaStore();
        again.reread(null);
        eq(Util.str(again.one(Who.OWNER, id).orElseThrow().idea(), Keys.TITLE), "Tides");
        again.reread(id);
        check(again.one(Who.OWNER, id).orElseThrow().version() >= 1);
        Files.deleteIfExists(IdeaDao.file(id));
    }
}
