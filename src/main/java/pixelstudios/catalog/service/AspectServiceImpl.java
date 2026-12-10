package pixelstudios.catalog.service;

import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.api.AspectService;
import pixelstudios.catalog.validation.AspectPositionsValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Listing, saving and deleting movable aspects. */
public final class AspectServiceImpl implements AspectService {
    @Override public Resp list() { return Resp.ok(U.obj("aspects", Aspects.list())); }

    @Override public Resp save(Map<String, Object> body) {
        String id = U.str(body, "id").strip().replaceFirst("^ps-", "");
        if (!id.matches(Movements.PART_RE)) return Resp.err(400, "Its id is the part's name in drawings: lower-case letters, numbers and -, e.g. trunk or antenna-l.");
        Map<String, Object> was = Aspects.MINE.get(id), b0 = Aspects.builtin(id);   // a built-in part can be changed too (as built comes back with DELETE)
        Map<String, Object> m = was != null ? new LinkedHashMap<>(was) : b0 != null ? new LinkedHashMap<>(b0) : U.obj("id", id, "created", U.stamp());
        m.remove("builtin"); m.remove("edited");
        String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(m, "name");
        if (name.isEmpty() || name.length() > 40) return Resp.err(400, "Give it a name of at most 40 characters.");
        m.put("name", name);
        String desc = body.containsKey("description") ? U.str(body, "description").strip() : U.str(m, "description");
        if (desc.length() > 300) return Resp.err(400, "The description is at most 300 characters.");
        m.put("description", desc);
        List<Object> tags = MediaDetails.tags(body.containsKey("tags") ? body.get("tags") : m.getOrDefault("tags", List.of()));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        if (tags.stream().noneMatch(t -> Aspects.KINDS.contains(String.valueOf(t)))) return Resp.err(400, "Tag it with what can have it: character, place or thing (one or more).");
        m.put("tags", tags);
        Map<String, Object> before = was != null ? was : b0;
        String type = body.containsKey("type") ? U.str(body, "type") : before != null ? Movements.typeOf(before) : "rigged-2d";
        if (!Movements.TYPES.contains(type)) return Resp.err(400, "type is one of " + Movements.TYPES + " (what has this part)");
        if (before != null && !type.equals(Movements.typeOf(before))) return Resp.err(400, "A part's type can't change: make a new one.");
        m.put("type", type);
        String pivot = body.containsKey("pivot") ? U.str(body, "pivot") : U.str(m, "pivot");
        if (pivot.isEmpty()) pivot = "centre";
        if (!Aspects.PIVOTS.contains(pivot)) return Resp.err(400, "pivot is where it turns from: " + Aspects.PIVOTS);
        m.put("pivot", pivot);
        if (body.containsKey("positions")) {
            List<Object> clean = new ArrayList<>();
            String bad = AspectPositionsValidator.clean(body.get("positions"), clean);
            if (bad != null) return Resp.err(400, bad);
            if (clean.isEmpty()) m.remove("positions"); else m.put("positions", clean);
        }
        m.put("updated", U.stamp());
        Aspects.MINE.put(id, m);
        StoreFiles.writeJson(Aspects.dir().resolve(id + ".json"), m);
        return Resp.ok(Aspects.get(id));
    }

    @Override public Resp delete(String id) {
        if (!Aspects.MINE.containsKey(id)) return Resp.err(Aspects.builtin(id) != null ? 400 : 404, Aspects.builtin(id) != null ? "It's as built: a built-in part can't be removed." : "No such part.");
        Map<String, Object> gone = Aspects.MINE.remove(id);
        if (Aspects.builtin(id) != null) {   // a changed built-in part: back to as built
            Bin.put("aspect", "Changes to “" + U.str(gone, "name") + "”", List.of(Aspects.dir().resolve(id + ".json")), U.obj("id", id));   // into Recently deleted (2026-12-02)
            StoreChanges.touch(Aspects.dir().resolve(id + ".json"));
            return Resp.ok(U.obj("ok", true, "aspect", Aspects.get(id)));
        }
        Bin.put("aspect", U.str(gone, "name"), List.of(Aspects.dir().resolve(id + ".json")), U.obj("id", id));
        StoreChanges.touch(Aspects.dir().resolve(id + ".json"));
        return Resp.ok(U.obj("ok", true));
    }
}
