package pixelstudios.catalog.service;

import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.MovementService;
import pixelstudios.catalog.validation.MovementValidator;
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

/** Listing, saving and deleting movements. */
public final class MovementServiceImpl implements MovementService {
    @Override public Resp list() { return Resp.ok(U.obj("movements", Movements.list())); }

    @Override public Resp save(Map<String, Object> body) {
        String id = U.str(body, "id");
        boolean isBuiltin = Movements.builtins().stream().anyMatch(b -> U.str(b, "id").equals(id));
        return isBuiltin ? saveWays(id, body) : saveMine(id, body);
    }

    /** A built-in one: only its ways for kinds of picture (variants) can be set. */
    private static Resp saveWays(String id, Map<String, Object> body) {
        String bad = MovementValidator.builtinError(body);
        if (bad != null) return Resp.err(400, bad);
        List<Object> vs = Movements.cleanVariants(body.get("variants"));
        if (vs.isEmpty()) { Movements.MINE.remove(id); Bin.put("movement", "Ways of “" + U.str(Movements.get(id), "name") + "”", List.of(Movements.dir().resolve(id + ".json")), U.obj("id", id)); StoreChanges.touch(Movements.dir().resolve(id + ".json")); }   // into Recently deleted (2026-12-02)
        else { Map<String, Object> ov = U.obj("id", id, "overlay", true, "variants", vs, "updated", U.stamp()); Movements.MINE.put(id, ov); StoreFiles.writeJson(Movements.dir().resolve(id + ".json"), ov); }
        return Resp.ok(Movements.typed(Movements.get(id)));
    }

    /** One of the owner's: what isn't sent stays as it was, or comes from the movement it starts from. */
    private static Resp saveMine(String id, Map<String, Object> body) {
        Map<String, Object> mine = id.isEmpty() ? null : Movements.MINE.get(id);
        if (!id.isEmpty() && (mine == null || Movements.overlay(mine))) return Resp.err(400, "No such movement.");
        Map<String, Object> from = mine == null && U.truthy(body, "from") ? Movements.get(U.str(body, "from")) : null;
        if (mine == null && U.truthy(body, "from") && from == null) return Resp.err(400, "No movement to start from: " + U.str(body, "from"));
        if (from != null && U.truthy(from, "action")) return Resp.err(400, "“" + U.str(from, "name") + "” is drawn by the studio itself: it can't be copied. Make a new movement from parts instead.");
        Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("mv"), "created", U.stamp());
        String name = body.containsKey("name") ? U.str(body, "name").strip() : from != null ? U.str(from, "name") + " (mine)" : U.str(m, "name");
        String badName = MovementValidator.nameError(name, U.str(m, "id"));
        if (badName != null) return Resp.err(400, badName);
        m.put("name", name);
        String type = body.containsKey("type") ? U.str(body, "type") : mine != null ? Movements.typeOf(mine) : from != null ? Movements.typeOf(from) : "rigged-2d";
        String badType = MovementValidator.typeError(type, mine);
        if (badType != null) return Resp.err(400, badType);
        m.put("type", type);
        String desc = body.containsKey("description") ? U.str(body, "description").strip() : from != null ? U.str(from, "description") : U.str(m, "description");
        String badDesc = MovementValidator.descriptionError(desc);
        if (badDesc != null) return Resp.err(400, badDesc);
        m.put("description", desc);
        Object tagsIn = body.containsKey("tags") ? body.get("tags") : from != null ? from.get("tags") : m.get("tags");
        List<Object> tags = MediaDetails.tags(tagsIn == null ? List.of() : tagsIn);
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        m.put("tags", tags);
        Object steps = body.containsKey("steps") ? body.get("steps") : from != null ? from.get("steps") : m.get("steps");
        String bad = Movements.stepsError(steps);
        if (bad == null) bad = Movements.typeTurnError(steps, type);
        if (bad != null) return Resp.err(400, bad);
        List<Object> clean = new ArrayList<>();
        for (Object o : U.list(steps)) clean.add(U.clean(U.map(o)));
        m.put("steps", clean);
        String when = body.containsKey("when") ? U.str(body, "when") : from != null ? U.str(from, "when") : U.str(m, "when");
        if (when.isEmpty()) when = "always";
        String badWhen = MovementValidator.whenError(when);
        if (badWhen != null) return Resp.err(400, badWhen);
        m.put("when", when);
        // plays once (2026-12-01): each step one cycle, from when it starts (else over and over)
        Object once = body.containsKey("once") ? body.get("once") : from != null ? from.get("once") : m.get("once");
        String badOnce = MovementValidator.onceError(once);
        if (badOnce != null) return Resp.err(400, badOnce);
        if (Boolean.TRUE.equals(once)) m.put("once", true); else m.remove("once");
        if (body.containsKey("variants")) {
            String badV = Movements.variantsError(body.get("variants"));
            if (badV != null) return Resp.err(400, badV);
            List<Object> vs = Movements.cleanVariants(body.get("variants"));
            if (vs.isEmpty()) m.remove("variants"); else m.put("variants", vs);
        } else if (from != null && from.get("variants") != null) m.put("variants", from.get("variants"));
        m.put("updated", U.stamp());
        Movements.MINE.put(U.str(m, "id"), m);
        StoreFiles.writeJson(Movements.dir().resolve(U.str(m, "id") + ".json"), m);
        Map<String, Object> o = new LinkedHashMap<>(m); o.put("builtin", false);
        return Resp.ok(o);
    }

    @Override public Resp delete(String id) {
        if (Movements.builtins().stream().anyMatch(b -> U.str(b, "id").equals(id))) return Resp.err(400, "Built-in movements can't be removed.");
        Map<String, Object> gone = Movements.MINE.get(id);
        if (gone == null) return Resp.err(404, "No such movement.");
        List<String> users = usersOf(id);
        if (!users.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
        Movements.MINE.remove(id);
        Bin.put("movement", U.str(gone, "name"), List.of(Movements.dir().resolve(id + ".json")), U.obj("id", id));
        StoreChanges.touch(Movements.dir().resolve(id + ".json"));
        return Resp.ok(U.obj("ok", true));
    }

    /** Everything that plays this movement, as it's named in the refusal. */
    private static List<String> usersOf(String id) {
        List<String> users = new ArrayList<>();
        for (Map<String, Object> im : Store.IMAGES.values()) {
            for (Object c : U.list(U.map(im.get("moves")).get("custom"))) if (U.str(U.map(c), "movement").equals(id)) users.add(U.str(im, "name"));
            for (Map<String, Object> v : Variants.list(im))   // (code review 2026-12-08 #10) a variant's own movements too
                for (Object c : U.list(U.map(v.get("moves")).get("custom"))) if (U.str(U.map(c), "movement").equals(id)) { users.add(U.str(im, "name") + " – " + U.str(v, "name")); break; }
        }
        // (code review 2026-12-02 #22) templates' casts and elements, projects' and videos' elements, scenes' own casts
        // and elements: a template using a deleted movement could no longer be saved
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (Movements.names(t, id)) users.add("template “" + U.str(t, "name") + "”");
        for (Map<String, Object> pr : Store.PROJECTS.values()) if (Movements.names(pr.get("elements"), id)) users.add("project “" + U.str(pr, "name") + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (Movements.names(r.get("elements"), id)) users.add("video “" + U.str(r, "title") + "”");
            else for (Map<String, Object> c : U.maps(r.get("clips"))) if (Movements.names(c.get("cast"), id) || Movements.names(c.get("elements"), id)) { users.add("a scene of “" + U.str(r, "title") + "”"); break; }
        }
        return users;
    }
}
