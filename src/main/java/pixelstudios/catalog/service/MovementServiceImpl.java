package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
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
    @Override public Resp list() { return Resp.ok(U.obj(Keys.MOVEMENTS, Movements.list())); }

    @Override public Resp save(Map<String, Object> body) {
        String id = U.str(body, Keys.ID);
        boolean isBuiltin = Movements.builtins().stream().anyMatch(b -> U.str(b, Keys.ID).equals(id));
        return isBuiltin ? saveWays(id, body) : saveMine(id, body);
    }

    /** A built-in one: only its ways for kinds of picture (variants) can be set. */
    private static Resp saveWays(String id, Map<String, Object> body) {
        String bad = MovementValidator.builtinError(body);
        if (bad != null) return Resp.err(400, bad);
        List<Object> vs = Movements.cleanVariants(body.get(Keys.VARIANTS));
        if (vs.isEmpty()) { Movements.MINE.remove(id); Bin.put(Keys.MOVEMENT, "Ways of “" + U.str(Movements.get(id), Keys.NAME) + "”", List.of(Movements.dir().resolve(id + ".json")), U.obj(Keys.ID, id)); StoreChanges.touch(Movements.dir().resolve(id + ".json")); }   // into Recently deleted (2026-12-02)
        else { Map<String, Object> ov = U.obj(Keys.ID, id, CatalogKeys.OVERLAY, true, Keys.VARIANTS, vs, Keys.UPDATED, U.stamp()); Movements.MINE.put(id, ov); StoreFiles.writeJson(Movements.dir().resolve(id + ".json"), ov); }
        return Resp.ok(Movements.typed(Movements.get(id)));
    }

    /** One of the owner's: what isn't sent stays as it was, or comes from the movement it starts from. */
    private static Resp saveMine(String id, Map<String, Object> body) {
        Map<String, Object> mine = id.isEmpty() ? null : Movements.MINE.get(id);
        if (!id.isEmpty() && (mine == null || Movements.overlay(mine))) return Resp.err(400, "No such movement.");
        Map<String, Object> from = mine == null && U.truthy(body, Keys.FROM) ? Movements.get(U.str(body, Keys.FROM)) : null;
        if (mine == null && U.truthy(body, Keys.FROM) && from == null) return Resp.err(400, "No movement to start from: " + U.str(body, Keys.FROM));
        if (from != null && U.truthy(from, Keys.ACTION)) return Resp.err(400, "“" + U.str(from, Keys.NAME) + "” is drawn by the studio itself: it can't be copied. Make a new movement from parts instead.");
        Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj(Keys.ID, U.newId("mv"), Keys.CREATED, U.stamp());
        String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : from != null ? U.str(from, Keys.NAME) + " (mine)" : U.str(m, Keys.NAME);
        String badName = MovementValidator.nameError(name, U.str(m, Keys.ID));
        if (badName != null) return Resp.err(400, badName);
        m.put(Keys.NAME, name);
        String type = body.containsKey(Keys.TYPE) ? U.str(body, Keys.TYPE) : mine != null ? Movements.typeOf(mine) : from != null ? Movements.typeOf(from) : "rigged-2d";
        String badType = MovementValidator.typeError(type, mine);
        if (badType != null) return Resp.err(400, badType);
        m.put(Keys.TYPE, type);
        String desc = body.containsKey(Keys.DESCRIPTION) ? U.str(body, Keys.DESCRIPTION).strip() : from != null ? U.str(from, Keys.DESCRIPTION) : U.str(m, Keys.DESCRIPTION);
        String badDesc = MovementValidator.descriptionError(desc);
        if (badDesc != null) return Resp.err(400, badDesc);
        m.put(Keys.DESCRIPTION, desc);
        Object tagsIn = body.containsKey(Keys.TAGS) ? body.get(Keys.TAGS) : from != null ? from.get(Keys.TAGS) : m.get(Keys.TAGS);
        List<Object> tags = MediaDetails.tags(tagsIn == null ? List.of() : tagsIn);
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        m.put(Keys.TAGS, tags);
        Object steps = body.containsKey(Keys.STEPS) ? body.get(Keys.STEPS) : from != null ? from.get(Keys.STEPS) : m.get(Keys.STEPS);
        String bad = Movements.stepsError(steps);
        if (bad == null) bad = Movements.typeTurnError(steps, type);
        if (bad != null) return Resp.err(400, bad);
        List<Object> clean = new ArrayList<>();
        for (Object o : U.list(steps)) clean.add(U.clean(U.map(o)));
        m.put(Keys.STEPS, clean);
        String when = body.containsKey(Keys.WHEN) ? U.str(body, Keys.WHEN) : from != null ? U.str(from, Keys.WHEN) : U.str(m, Keys.WHEN);
        if (when.isEmpty()) when = "always";
        String badWhen = MovementValidator.whenError(when);
        if (badWhen != null) return Resp.err(400, badWhen);
        m.put(Keys.WHEN, when);
        // plays once (2026-12-01): each step one cycle, from when it starts (else over and over)
        Object once = body.containsKey(Keys.ONCE) ? body.get(Keys.ONCE) : from != null ? from.get(Keys.ONCE) : m.get(Keys.ONCE);
        String badOnce = MovementValidator.onceError(once);
        if (badOnce != null) return Resp.err(400, badOnce);
        if (Boolean.TRUE.equals(once)) m.put(Keys.ONCE, true); else m.remove(Keys.ONCE);
        if (body.containsKey(Keys.VARIANTS)) {
            String badV = Movements.variantsError(body.get(Keys.VARIANTS));
            if (badV != null) return Resp.err(400, badV);
            List<Object> vs = Movements.cleanVariants(body.get(Keys.VARIANTS));
            if (vs.isEmpty()) m.remove(Keys.VARIANTS); else m.put(Keys.VARIANTS, vs);
        } else if (from != null && from.get(Keys.VARIANTS) != null) m.put(Keys.VARIANTS, from.get(Keys.VARIANTS));
        m.put(Keys.UPDATED, U.stamp());
        Movements.MINE.put(U.str(m, Keys.ID), m);
        StoreFiles.writeJson(Movements.dir().resolve(U.str(m, Keys.ID) + ".json"), m);
        Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false);
        return Resp.ok(o);
    }

    @Override public Resp delete(String id) {
        if (Movements.builtins().stream().anyMatch(b -> U.str(b, Keys.ID).equals(id))) return Resp.err(400, "Built-in movements can't be removed.");
        Map<String, Object> gone = Movements.MINE.get(id);
        if (gone == null) return Resp.err(404, "No such movement.");
        List<String> users = usersOf(id);
        if (!users.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
        Movements.MINE.remove(id);
        Bin.put(Keys.MOVEMENT, U.str(gone, Keys.NAME), List.of(Movements.dir().resolve(id + ".json")), U.obj(Keys.ID, id));
        StoreChanges.touch(Movements.dir().resolve(id + ".json"));
        return Resp.ok(U.obj(Keys.OK, true));
    }

    /** Everything that plays this movement, as it's named in the refusal. */
    private static List<String> usersOf(String id) {
        List<String> users = new ArrayList<>();
        for (Map<String, Object> im : Store.IMAGES.values()) {
            for (Object c : U.list(U.map(im.get(Keys.MOVES)).get(Keys.CUSTOM))) if (U.str(U.map(c), Keys.MOVEMENT).equals(id)) users.add(U.str(im, Keys.NAME));
            for (Map<String, Object> v : Variants.list(im))   // (code review 2026-12-08 #10) a variant's own movements too
                for (Object c : U.list(U.map(v.get(Keys.MOVES)).get(Keys.CUSTOM))) if (U.str(U.map(c), Keys.MOVEMENT).equals(id)) { users.add(U.str(im, Keys.NAME) + " – " + U.str(v, Keys.NAME)); break; }
        }
        // (code review 2026-12-02 #22) templates' casts and elements, projects' and videos' elements, scenes' own casts
        // and elements: a template using a deleted movement could no longer be saved
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (Movements.names(t, id)) users.add("template “" + U.str(t, Keys.NAME) + "”");
        for (Map<String, Object> pr : Store.PROJECTS.values()) if (Movements.names(pr.get(Keys.ELEMENTS), id)) users.add("project “" + U.str(pr, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (Movements.names(r.get(Keys.ELEMENTS), id)) users.add("video “" + U.str(r, Keys.TITLE) + "”");
            else for (Map<String, Object> c : U.maps(r.get(Keys.CLIPS))) if (Movements.names(c.get(Keys.CAST), id) || Movements.names(c.get(Keys.ELEMENTS), id)) { users.add("a scene of “" + U.str(r, Keys.TITLE) + "”"); break; }
        }
        return users;
    }
}
