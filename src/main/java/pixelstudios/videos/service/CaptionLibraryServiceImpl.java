package pixelstudios.videos.service;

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
        String id = U.str(body, "id");
        Map<String, Object> x = id.isEmpty() ? null : Store.LIBRARY.get(id);
        String kind = body.containsKey("kind") ? U.str(body, "kind") : x == null ? "caption" : U.str(x, "kind");
        if (!List.of("caption", "hashtags").contains(kind)) return Resp.err(400, "kind must be 'caption' or 'hashtags'.");
        String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(x, "name");
        String text = body.containsKey("text") ? U.str(body, "text").strip() : U.str(x, "text");
        if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give it a name (at most 60 characters).");
        if (text.isEmpty() || text.length() > 2200) return Resp.err(400, "Its text must be 1 to 2,200 characters (Instagram's caption limit).");
        List<Object> tags = body.containsKey("tags") ? MediaDetails.tags(body.get("tags")) : new ArrayList<>(U.list(x == null ? null : x.get("tags")));   // (2026-12-01) like other cards
        if (tags == null) return Resp.err(400, "At most " + MediaDetails.MAX_TAGS + " tags, each at most " + MediaDetails.MAX_TAG_LEN + " characters.");
        if (x == null) x = U.obj("id", U.newId("lib"), "created", U.stamp());
        if (tags.isEmpty()) x.remove("tags"); else x.put("tags", tags);
        x.put("kind", kind);
        x.put("name", name);
        x.put("text", text);
        if (body.containsKey("demo")) { if (U.truthy(body, "demo")) x.put("demo", true); else x.remove("demo"); }   // an example the studio started with
        Store.LIBRARY.put(U.str(x, "id"), x);
        StoreFiles.writeJson(Extras.libDir().resolve(U.str(x, "id") + ".json"), x);
        return Resp.ok(x);
    }

    @Override public Resp remove(String id) throws IOException {
        Map<String, Object> x = Store.LIBRARY.remove(id);
        if (x == null) return Resp.err(404, "Not in the library.");
        Bin.put("library", U.str(x, "name"), List.of(Extras.libDir().resolve(id + ".json")), U.obj("id", id));   // into Recently deleted (2026-12-02)
        StoreChanges.touch(Extras.libDir().resolve(id + ".json"));
        return Resp.ok(U.obj("ok", true));
    }
}
