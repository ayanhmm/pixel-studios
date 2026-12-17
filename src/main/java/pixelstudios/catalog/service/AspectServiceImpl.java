package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.api.AspectService;
import pixelstudios.catalog.validation.AspectPositionsValidator;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Listing, saving and deleting movable aspects. */
public final class AspectServiceImpl implements AspectService {
    @Override public Response list() { return Response.ok(Util.obj(Keys.ASPECTS, Aspects.list())); }

    @Override public Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID).strip().replaceFirst("^ps-", "");
        if (!id.matches(Movements.PART_RE)) return Response.err(400, "Its id is the part's name in drawings: lower-case letters, numbers and -, e.g. trunk or antenna-l.");
        Map<String, Object> was = Aspects.MINE.get(id), b0 = Aspects.builtin(id);   // a built-in part can be changed too (as built comes back with DELETE)
        Map<String, Object> m = was != null ? new LinkedHashMap<>(was) : b0 != null ? new LinkedHashMap<>(b0) : Util.obj(Keys.ID, id, Keys.CREATED, Util.stamp());
        m.remove(Keys.BUILTIN); m.remove(Keys.EDITED);
        String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : Util.str(m, Keys.NAME);
        if (name.isEmpty() || name.length() > 40) return Response.err(400, "Give it a name of at most 40 characters.");
        m.put(Keys.NAME, name);
        String desc = body.containsKey(Keys.DESCRIPTION) ? Util.str(body, Keys.DESCRIPTION).strip() : Util.str(m, Keys.DESCRIPTION);
        if (desc.length() > 300) return Response.err(400, "The description is at most 300 characters.");
        m.put(Keys.DESCRIPTION, desc);
        List<Object> tags = MediaDetails.tags(body.containsKey(Keys.TAGS) ? body.get(Keys.TAGS) : m.getOrDefault(Keys.TAGS, List.of()));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        if (tags.stream().noneMatch(t -> Aspects.KINDS.contains(String.valueOf(t)))) return Response.err(400, "Tag it with what can have it: character, place or thing (one or more).");
        m.put(Keys.TAGS, tags);
        Map<String, Object> before = was != null ? was : b0;
        String type = body.containsKey(Keys.TYPE) ? Util.str(body, Keys.TYPE) : before != null ? Movements.typeOf(before) : "rigged-2d";
        if (!Movements.TYPES.contains(type)) return Response.err(400, "type is one of " + Movements.TYPES + " (what has this part)");
        if (before != null && !type.equals(Movements.typeOf(before))) return Response.err(400, "A part's type can't change: make a new one.");
        m.put(Keys.TYPE, type);
        String pivot = body.containsKey(Keys.PIVOT) ? Util.str(body, Keys.PIVOT) : Util.str(m, Keys.PIVOT);
        if (pivot.isEmpty()) pivot = "centre";
        if (!Aspects.PIVOTS.contains(pivot)) return Response.err(400, "pivot is where it turns from: " + Aspects.PIVOTS);
        m.put(Keys.PIVOT, pivot);
        if (body.containsKey(CatalogKeys.POSITIONS)) {
            List<Object> clean = new ArrayList<>();
            String bad = AspectPositionsValidator.clean(body.get(CatalogKeys.POSITIONS), clean);
            if (bad != null) return Response.err(400, bad);
            if (clean.isEmpty()) m.remove(CatalogKeys.POSITIONS); else m.put(CatalogKeys.POSITIONS, clean);
        }
        m.put(Keys.UPDATED, Util.stamp());
        Aspects.putMine(id, m);
        StoreFiles.writeJson(Aspects.dir().resolve(id + ".json"), m);
        return Response.ok(Aspects.get(id));
    }

    @Override public Response delete(String id) {
        if (!Aspects.MINE.containsKey(id)) return Response.err(Aspects.builtin(id) != null ? 400 : 404, Aspects.builtin(id) != null ? "It's as built: a built-in part can't be removed." : "No such part.");
        Map<String, Object> gone = Aspects.removeMine(id);
        if (Aspects.builtin(id) != null) {   // a changed built-in part: back to as built
            Bin.put(CatalogKeys.ASPECT, "Changes to “" + Util.str(gone, Keys.NAME) + "”", List.of(Aspects.dir().resolve(id + ".json")), Util.obj(Keys.ID, id));   // into Recently deleted (2026-12-02)
            StoreChanges.touch(Aspects.dir().resolve(id + ".json"));
            return Response.ok(Util.obj(Keys.OK, true, CatalogKeys.ASPECT, Aspects.get(id)));
        }
        Bin.put(CatalogKeys.ASPECT, Util.str(gone, Keys.NAME), List.of(Aspects.dir().resolve(id + ".json")), Util.obj(Keys.ID, id));
        StoreChanges.touch(Aspects.dir().resolve(id + ".json"));
        return Response.ok(Util.obj(Keys.OK, true));
    }
}
