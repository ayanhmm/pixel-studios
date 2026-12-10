package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.PoseService;
import pixelstudios.catalog.validation.PoseJointsValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.TemplateData;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Listing, saving and deleting poses. */
public final class PoseServiceImpl implements PoseService {
    @Override public Resp list() { return Resp.ok(U.obj(Keys.POSES, Poses.list())); }

    @Override public Resp save(Map<String, Object> body) {
        String id = U.str(body, Keys.ID);
        if (Poses.builtins().stream().anyMatch(b -> U.str(b, Keys.ID).equals(id))) return Resp.err(400, "Built-in poses can't be changed: duplicate it (send from) to change it.");
        Map<String, Object> mine = id.isEmpty() ? null : Poses.MINE.get(id);
        if (!id.isEmpty() && mine == null) return Resp.err(400, "No such pose.");
        Map<String, Object> from = mine == null && U.truthy(body, Keys.FROM) ? Poses.get(U.str(body, Keys.FROM)) : null;
        if (mine == null && U.truthy(body, Keys.FROM) && from == null) return Resp.err(400, "No pose to start from: " + U.str(body, Keys.FROM));
        for (String k : body.keySet()) if (!List.of("id", "from", "name", "description", "tags", "type", "joints").contains(k)) return Resp.err(400, "A pose has name, description, tags, type and joints.");
        Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj(Keys.ID, U.newId("ps"), Keys.CREATED, U.stamp());
        String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : from != null ? U.str(from, Keys.NAME) + " (mine)" : U.str(m, Keys.NAME);
        if (name.isEmpty() || name.length() > 40) return Resp.err(400, "Give the pose a name of at most 40 characters.");
        for (Object o : Poses.list()) { Map<String, Object> x = U.map(o); if (!U.str(x, Keys.ID).equals(U.str(m, Keys.ID)) && U.str(x, Keys.NAME).equalsIgnoreCase(name)) return Resp.err(400, "There's already a pose called “" + name + "”."); }
        m.put(Keys.NAME, name);
        String type = body.containsKey(Keys.TYPE) ? U.str(body, Keys.TYPE) : mine != null ? Movements.typeOf(mine) : from != null ? Movements.typeOf(from) : "rigged-2d";
        if (!Movements.TYPES.contains(type)) return Resp.err(400, "type is one of " + Movements.TYPES + " (what the pose is for)");
        if (mine != null && !type.equals(Movements.typeOf(mine))) return Resp.err(400, "A pose's type can't change: make a new one.");
        m.put(Keys.TYPE, type);
        String desc = body.containsKey(Keys.DESCRIPTION) ? U.str(body, Keys.DESCRIPTION).strip() : from != null ? U.str(from, Keys.DESCRIPTION) : U.str(m, Keys.DESCRIPTION);
        if (desc.length() > 300) return Resp.err(400, "The description is at most 300 characters.");
        m.put(Keys.DESCRIPTION, desc);
        Object tagsIn = body.containsKey(Keys.TAGS) ? body.get(Keys.TAGS) : from != null ? from.get(Keys.TAGS) : m.get(Keys.TAGS);
        List<Object> tags = MediaDetails.tags(tagsIn == null ? List.of() : tagsIn);
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        m.put(Keys.TAGS, tags);
        Object joints = body.containsKey(CatalogKeys.JOINTS) ? body.get(CatalogKeys.JOINTS) : from != null ? from.get(CatalogKeys.JOINTS) : m.get(CatalogKeys.JOINTS);
        String bad = PoseJointsValidator.error(joints, type);
        if (bad != null) return Resp.err(400, bad);
        List<Object> clean = new ArrayList<>();
        for (Object o : U.list(joints)) clean.add(U.clean(U.map(o)));
        m.put(CatalogKeys.JOINTS, clean);
        m.put(Keys.UPDATED, U.stamp());
        Poses.MINE.put(U.str(m, Keys.ID), m);
        StoreFiles.writeJson(Poses.dir().resolve(U.str(m, Keys.ID) + ".json"), m);
        Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false);
        return Resp.ok(o);
    }

    @Override public Resp delete(String id) {
        if (Poses.builtins().stream().anyMatch(b -> U.str(b, Keys.ID).equals(id))) return Resp.err(400, "Built-in poses can't be removed.");
        Map<String, Object> gone = Poses.MINE.get(id);
        if (gone == null) return Resp.err(404, "No such pose.");
        List<String> users = new ArrayList<>();
        for (Map<String, Object> im : Store.IMAGES.values()) {
            if (Poses.names(im.get(Keys.MOVES), id)) users.add(U.str(im, Keys.NAME));
            else for (Map<String, Object> v : Variants.list(im)) if (Poses.names(v.get(Keys.MOVES), id)) { users.add(U.str(im, Keys.NAME) + " – " + U.str(v, Keys.NAME)); break; }
        }
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (Poses.names(t, id)) users.add("template “" + U.str(t, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> c : U.maps(r.get(Keys.CLIPS))) if (Poses.names(c.get(Keys.CAST), id)) { users.add("a scene of “" + U.str(r, Keys.TITLE) + "”"); break; }
        if (!users.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
        Poses.MINE.remove(id);
        Bin.put(Keys.POSE, U.str(gone, Keys.NAME), List.of(Poses.dir().resolve(id + ".json")), U.obj(Keys.ID, id));
        StoreChanges.touch(Poses.dir().resolve(id + ".json"));
        return Resp.ok(U.obj(Keys.OK, true));
    }
}
