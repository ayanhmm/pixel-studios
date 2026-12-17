package pixelstudios.addons.voicestudio.service;

import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What saving a made sound (a music bed, a sound effect) has in common. */
final class MadeSounds {
    private MadeSounds() {}

    /** The sound's own tags first, then the owner's, at most 12. */
    static List<Object> tags(List<Object> own, List<Object> tags) {
        List<Object> all = new ArrayList<>(own);
        for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
        return all;
    }

    /** Into Catalog → Audios, with what it was made from kept under field, to make or change it again. */
    static Response keep(Path wav, String name, String kind, List<Object> tags, String note, String field, Map<String, Object> madeFrom) throws IOException {
        synchronized (Store.LOCK) {
            Map<String, Object> a = MediaStore.keepAudio(wav, name, kind, tags, note);
            a.put(field, madeFrom);
            MediaStore.saveAudio(a);
            return Response.ok(Util.obj(Keys.AUDIO, Library.audioOut(a)));
        }
    }
}
