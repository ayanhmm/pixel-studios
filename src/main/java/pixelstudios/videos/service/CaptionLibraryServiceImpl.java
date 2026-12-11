package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import pixelstudios.videos.Extras;
import pixelstudios.videos.api.CaptionLibraryService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Saving and deleting captions and hashtag sets. */
public final class CaptionLibraryServiceImpl implements CaptionLibraryService {
    @Override public Resp save(Map<String, Object> body) throws IOException {
        String id = U.str(body, Keys.ID);
        Map<String, Object> x = id.isEmpty() ? null : Store.LIBRARY.get(id);
        String kind = body.containsKey(Keys.KIND) ? U.str(body, Keys.KIND) : x == null ? "caption" : U.str(x, Keys.KIND);
        if (!List.of("caption", "hashtags").contains(kind)) return Resp.err(400, "kind must be 'caption' or 'hashtags'.");
        String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : U.str(x, Keys.NAME);
        String text = body.containsKey(Keys.TEXT) ? U.str(body, Keys.TEXT).strip() : U.str(x, Keys.TEXT);
        if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give it a name (at most 60 characters).");
        if (text.isEmpty() || text.length() > 2200) return Resp.err(400, "Its text must be 1 to 2,200 characters (Instagram's caption limit).");
        List<Object> tags = body.containsKey(Keys.TAGS) ? MediaDetails.tags(body.get(Keys.TAGS)) : new ArrayList<>(U.list(x == null ? null : x.get(Keys.TAGS)));   // (2026-12-01) like other cards
        if (tags == null) return Resp.err(400, "At most " + MediaDetails.MAX_TAGS + " tags, each at most " + MediaDetails.MAX_TAG_LEN + " characters.");
        if (x == null) x = U.obj(Keys.ID, U.newId("lib"), Keys.CREATED, U.stamp());
        if (tags.isEmpty()) x.remove(Keys.TAGS); else x.put(Keys.TAGS, tags);
        x.put(Keys.KIND, kind);
        x.put(Keys.NAME, name);
        x.put(Keys.TEXT, text);
        if (body.containsKey(Keys.DEMO)) { if (U.truthy(body, Keys.DEMO)) x.put(Keys.DEMO, true); else x.remove(Keys.DEMO); }   // an example the studio started with
        Store.putCaptionCard(U.str(x, Keys.ID), x);
        StoreFiles.writeJson(Extras.libDir().resolve(U.str(x, Keys.ID) + ".json"), x);
        return Resp.ok(x);
    }

    @Override public Resp remove(String id) throws IOException {
        Map<String, Object> x = Store.removeCaptionCard(id);
        if (x == null) return Resp.err(404, "Not in the library.");
        Bin.put(Keys.LIBRARY, U.str(x, Keys.NAME), List.of(Extras.libDir().resolve(id + ".json")), U.obj(Keys.ID, id));   // into Recently deleted (2026-12-02)
        StoreChanges.touch(Extras.libDir().resolve(id + ".json"));
        return Resp.ok(U.obj(Keys.OK, true));
    }
}
