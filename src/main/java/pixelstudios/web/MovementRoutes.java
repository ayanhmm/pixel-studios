package pixelstudios.web;

import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Variants;
import pixelstudios.util.U;
import pixelstudios.store.TemplateData;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.Store;
import pixelstudios.store.Bin;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** The movements: the routes. */
public final class MovementRoutes {
    private MovementRoutes() {}

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("movements")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 1 && q.method().equals("GET")) return Resp.ok(U.obj("movements", Movements.list()));
        if (p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            boolean isBuiltin = Movements.builtins().stream().anyMatch(b -> U.str(b, "id").equals(id));
            if (isBuiltin) {   // a built-in one: only its ways for kinds of picture (variants) can be set
                for (String k : body.keySet()) if (!List.of("id", "variants").contains(k)) return Resp.err(400, "Built-in movements can't be changed, only given ways for kinds of picture (variants): duplicate it (send from) to change the rest.");
                String badV = Movements.variantsError(body.get("variants"));
                if (badV != null) return Resp.err(400, badV);
                List<Object> vs = Movements.cleanVariants(body.get("variants"));
                if (vs.isEmpty()) { Movements.MINE.remove(id); Bin.put("movement", "Ways of “" + U.str(Movements.get(id), "name") + "”", List.of(Movements.dir().resolve(id + ".json")), U.obj("id", id)); StoreChanges.touch(Movements.dir().resolve(id + ".json")); }   // into Recently deleted (2026-12-02)
                else { Map<String, Object> ov = U.obj("id", id, "overlay", true, "variants", vs, "updated", U.stamp()); Movements.MINE.put(id, ov); StoreFiles.writeJson(Movements.dir().resolve(id + ".json"), ov); }
                return Resp.ok(Movements.typed(Movements.get(id)));
            }
            Map<String, Object> mine = id.isEmpty() ? null : Movements.MINE.get(id);
            if (!id.isEmpty() && (mine == null || Movements.overlay(mine))) return Resp.err(400, "No such movement.");
            Map<String, Object> from = mine == null && U.truthy(body, "from") ? Movements.get(U.str(body, "from")) : null;
            if (mine == null && U.truthy(body, "from") && from == null) return Resp.err(400, "No movement to start from: " + U.str(body, "from"));
            if (from != null && U.truthy(from, "action")) return Resp.err(400, "“" + U.str(from, "name") + "” is drawn by the studio itself: it can't be copied. Make a new movement from parts instead.");
            Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("mv"), "created", U.stamp());
            String name = body.containsKey("name") ? U.str(body, "name").strip() : from != null ? U.str(from, "name") + " (mine)" : U.str(m, "name");
            if (name.isEmpty() || name.length() > 40) return Resp.err(400, "Give the movement a name of at most 40 characters.");
            for (Map<String, Object> o : Movements.MINE.values()) if (!U.str(o, "id").equals(U.str(m, "id")) && U.str(o, "name").equalsIgnoreCase(name)) return Resp.err(400, "There's already a movement called “" + name + "”.");
            for (Map<String, Object> o : Movements.builtins()) if (U.str(o, "name").equalsIgnoreCase(name)) return Resp.err(400, "“" + name + "” is a built-in movement's name: pick another.");
            m.put("name", name);
            String type = body.containsKey("type") ? U.str(body, "type") : mine != null ? Movements.typeOf(mine) : from != null ? Movements.typeOf(from) : "rigged-2d";
            if (!Movements.TYPES.contains(type)) return Resp.err(400, "type is one of " + Movements.TYPES + " (what the movement is for)");
            if (mine != null && !type.equals(Movements.typeOf(mine))) return Resp.err(400, "A movement's type can't change: make a new one.");
            m.put("type", type);
            String desc = body.containsKey("description") ? U.str(body, "description").strip() : from != null ? U.str(from, "description") : U.str(m, "description");
            if (desc.length() > 300) return Resp.err(400, "The description is at most 300 characters.");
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
            if (!Movements.WHEN.contains(when)) return Resp.err(400, "when is always, talking or still");
            m.put("when", when);
            // plays once (2026-12-01): each step one cycle, from when it starts (else over and over)
            Object once = body.containsKey("once") ? body.get("once") : from != null ? from.get("once") : m.get("once");
            if (once != null && !(once instanceof Boolean)) return Resp.err(400, "once is true or false");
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
        if (p.size() == 2 && q.method().equals("DELETE")) {
            String id = p.get(1);
            if (Movements.builtins().stream().anyMatch(b -> U.str(b, "id").equals(id))) return Resp.err(400, "Built-in movements can't be removed.");
            Map<String, Object> gone = Movements.MINE.get(id);
            if (gone == null) return Resp.err(404, "No such movement.");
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
            if (!users.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
            Movements.MINE.remove(id);
            Bin.put("movement", U.str(gone, "name"), List.of(Movements.dir().resolve(id + ".json")), U.obj("id", id));
            StoreChanges.touch(Movements.dir().resolve(id + ".json"));
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
