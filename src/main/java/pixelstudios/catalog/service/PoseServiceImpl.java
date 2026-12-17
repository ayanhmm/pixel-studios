package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.PoseService;
import pixelstudios.catalog.validation.PoseJointsValidator;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.TemplateData;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Listing, saving and deleting poses. */
public final class PoseServiceImpl implements PoseService {
    @Override public Response list() { return Response.ok(Util.obj(Keys.POSES, Poses.list())); }

    @Override public Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID);
        if (Poses.builtins().stream().anyMatch(b -> Util.str(b, Keys.ID).equals(id))) return Response.err(400, "Built-in poses can't be changed: duplicate it (send from) to change it.");
        Map<String, Object> mine = id.isEmpty() ? null : Poses.MINE.get(id);
        if (!id.isEmpty() && mine == null) return Response.err(400, "No such pose.");
        Map<String, Object> from = mine == null && Util.truthy(body, Keys.FROM) ? Poses.get(Util.str(body, Keys.FROM)) : null;
        if (mine == null && Util.truthy(body, Keys.FROM) && from == null) return Response.err(400, "No pose to start from: " + Util.str(body, Keys.FROM));
        for (String k : body.keySet()) if (!List.of("id", "from", "name", "description", "tags", "type", "joints").contains(k)) return Response.err(400, "A pose has name, description, tags, type and joints.");
        Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : Util.obj(Keys.ID, Util.newId("ps"), Keys.CREATED, Util.stamp());
        String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : from != null ? Util.str(from, Keys.NAME) + " (mine)" : Util.str(m, Keys.NAME);
        if (name.isEmpty() || name.length() > 40) return Response.err(400, "Give the pose a name of at most 40 characters.");
        for (Object o : Poses.list()) { Map<String, Object> x = Util.map(o); if (!Util.str(x, Keys.ID).equals(Util.str(m, Keys.ID)) && Util.str(x, Keys.NAME).equalsIgnoreCase(name)) return Response.err(400, "There's already a pose called “" + name + "”."); }
        m.put(Keys.NAME, name);
        String type = body.containsKey(Keys.TYPE) ? Util.str(body, Keys.TYPE) : mine != null ? Movements.typeOf(mine) : from != null ? Movements.typeOf(from) : "rigged-2d";
        if (!Movements.TYPES.contains(type)) return Response.err(400, "type is one of " + Movements.TYPES + " (what the pose is for)");
        if (mine != null && !type.equals(Movements.typeOf(mine))) return Response.err(400, "A pose's type can't change: make a new one.");
        m.put(Keys.TYPE, type);
        String desc = body.containsKey(Keys.DESCRIPTION) ? Util.str(body, Keys.DESCRIPTION).strip() : from != null ? Util.str(from, Keys.DESCRIPTION) : Util.str(m, Keys.DESCRIPTION);
        if (desc.length() > 300) return Response.err(400, "The description is at most 300 characters.");
        m.put(Keys.DESCRIPTION, desc);
        Object tagsIn = body.containsKey(Keys.TAGS) ? body.get(Keys.TAGS) : from != null ? from.get(Keys.TAGS) : m.get(Keys.TAGS);
        List<Object> tags = MediaDetails.tags(tagsIn == null ? List.of() : tagsIn);
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        m.put(Keys.TAGS, tags);
        Object joints = body.containsKey(CatalogKeys.JOINTS) ? body.get(CatalogKeys.JOINTS) : from != null ? from.get(CatalogKeys.JOINTS) : m.get(CatalogKeys.JOINTS);
        String bad = PoseJointsValidator.error(joints, type);
        if (bad != null) return Response.err(400, bad);
        List<Object> clean = new ArrayList<>();
        for (Object o : Util.list(joints)) clean.add(Util.clean(Util.map(o)));
        m.put(CatalogKeys.JOINTS, clean);
        m.put(Keys.UPDATED, Util.stamp());
        Poses.putMine(Util.str(m, Keys.ID), m);
        StoreFiles.writeJson(Poses.dir().resolve(Util.str(m, Keys.ID) + ".json"), m);
        Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false);
        return Response.ok(o);
    }

    @Override public Response delete(String id) {
        if (Poses.builtins().stream().anyMatch(b -> Util.str(b, Keys.ID).equals(id))) return Response.err(400, "Built-in poses can't be removed.");
        Map<String, Object> gone = Poses.MINE.get(id);
        if (gone == null) return Response.err(404, "No such pose.");
        List<String> users = new ArrayList<>();
        for (Map<String, Object> im : Store.IMAGES.values()) {
            if (Poses.names(im.get(Keys.MOVES), id)) users.add(Util.str(im, Keys.NAME));
            else for (Map<String, Object> v : Variants.list(im)) if (Poses.names(v.get(Keys.MOVES), id)) { users.add(Util.str(im, Keys.NAME) + " – " + Util.str(v, Keys.NAME)); break; }
        }
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (Poses.names(t, id)) users.add("template “" + Util.str(t, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) if (Poses.names(c.get(Keys.CAST), id)) { users.add("a scene of “" + Util.str(r, Keys.TITLE) + "”"); break; }
        if (!users.isEmpty()) return Response.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
        Poses.removeMine(id);
        Bin.put(Keys.POSE, Util.str(gone, Keys.NAME), List.of(Poses.dir().resolve(id + ".json")), Util.obj(Keys.ID, id));
        StoreChanges.touch(Poses.dir().resolve(id + ".json"));
        return Response.ok(Util.obj(Keys.OK, true));
    }
}
