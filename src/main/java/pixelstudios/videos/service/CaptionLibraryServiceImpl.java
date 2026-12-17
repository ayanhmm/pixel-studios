package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import pixelstudios.videos.Extras;
import pixelstudios.videos.api.CaptionLibraryService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Saving and deleting captions and hashtag sets. */
public final class CaptionLibraryServiceImpl implements CaptionLibraryService {
    @Override public Response save(Map<String, Object> body) throws IOException {
        String id = Util.str(body, Keys.ID);
        Map<String, Object> x = id.isEmpty() ? null : Store.LIBRARY.get(id);
        String kind = body.containsKey(Keys.KIND) ? Util.str(body, Keys.KIND) : x == null ? "caption" : Util.str(x, Keys.KIND);
        if (!List.of("caption", "hashtags").contains(kind)) return Response.err(400, "kind must be 'caption' or 'hashtags'.");
        String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : Util.str(x, Keys.NAME);
        String text = body.containsKey(Keys.TEXT) ? Util.str(body, Keys.TEXT).strip() : Util.str(x, Keys.TEXT);
        if (name.isEmpty() || name.length() > 60) return Response.err(400, "Give it a name (at most 60 characters).");
        if (text.isEmpty() || text.length() > 2200) return Response.err(400, "Its text must be 1 to 2,200 characters (Instagram's caption limit).");
        List<Object> tags = body.containsKey(Keys.TAGS) ? MediaDetails.tags(body.get(Keys.TAGS)) : new ArrayList<>(Util.list(x == null ? null : x.get(Keys.TAGS)));   // (2026-12-01) like other cards
        if (tags == null) return Response.err(400, "At most " + MediaDetails.MAX_TAGS + " tags, each at most " + MediaDetails.MAX_TAG_LEN + " characters.");
        if (x == null) x = Util.obj(Keys.ID, Util.newId("lib"), Keys.CREATED, Util.stamp());
        if (tags.isEmpty()) x.remove(Keys.TAGS); else x.put(Keys.TAGS, tags);
        x.put(Keys.KIND, kind);
        x.put(Keys.NAME, name);
        x.put(Keys.TEXT, text);
        if (body.containsKey(Keys.DEMO)) { if (Util.truthy(body, Keys.DEMO)) x.put(Keys.DEMO, true); else x.remove(Keys.DEMO); }   // an example the studio started with
        Store.putCaptionCard(Util.str(x, Keys.ID), x);
        StoreFiles.writeJson(Extras.libDir().resolve(Util.str(x, Keys.ID) + ".json"), x);
        return Response.ok(x);
    }

    @Override public Response remove(String id) throws IOException {
        Map<String, Object> x = Store.removeCaptionCard(id);
        if (x == null) return Response.err(404, "Not in the library.");
        Bin.put(Keys.LIBRARY, Util.str(x, Keys.NAME), List.of(Extras.libDir().resolve(id + ".json")), Util.obj(Keys.ID, id));   // into Recently deleted (2026-12-02)
        StoreChanges.touch(Extras.libDir().resolve(id + ".json"));
        return Response.ok(Util.obj(Keys.OK, true));
    }
}
