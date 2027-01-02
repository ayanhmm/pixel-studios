package pixelstudios.addons.covermaker.service;

import pixelstudios.addons.covermaker.api.CoverTemplateService;
import pixelstudios.addons.covermaker.dao.CoverTemplateDao;
import pixelstudios.addons.covermaker.validation.LayoutValidator;
import pixelstudios.addons.covermaker.validation.TemplateValidator;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The cover templates: the built-in ones, and the owner's own as read from their files. */
public final class CoverTemplateServiceImpl implements CoverTemplateService {
    private final Map<String, Map<String, Object>> mine = new LinkedHashMap<>();

    @Override public void load() { synchronized (Store.LOCK) { mine.clear(); CoverTemplateDao.readInto(mine); } }

    private List<Object> all() {
        List<Map<String, Object>> own = new ArrayList<>(mine.values());
        own.sort((a, b) -> Util.str(b, Keys.CREATED).compareTo(Util.str(a, Keys.CREATED)));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : own) { Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false); out.add(o); }
        out.addAll(BuiltinCovers.all());
        return out;
    }
    private Map<String, Object> get(String id) {
        for (Map<String, Object> b : BuiltinCovers.all()) if (Util.str(b, Keys.ID).equals(id)) return b;
        return mine.get(id);
    }

    @Override public Response list() {
        synchronized (Store.LOCK) {
            load();   // (read again: one may be back from Recently deleted)
            return Response.ok(Util.obj(Keys.TEMPLATES, all()));
        }
    }

    @Override public Response save(Map<String, Object> body) {
        synchronized (Store.LOCK) {
            String id = Util.str(body, Keys.ID);
            String fields = TemplateValidator.fieldsError(body);
            if (fields != null) return Response.err(400, fields);
            if (BuiltinCovers.has(id)) return Response.err(400, "Built-in cover templates can't be changed: duplicate it (send from) to change it.");
            Map<String, Object> own = id.isEmpty() ? null : mine.get(id);
            if (!id.isEmpty() && own == null) return Response.err(400, "No such cover template.");
            Map<String, Object> from = own == null && Util.truthy(body, Keys.FROM) ? get(Util.str(body, Keys.FROM)) : null;
            if (own == null && Util.truthy(body, Keys.FROM) && from == null) return Response.err(400, "No cover template to start from: " + Util.str(body, Keys.FROM));
            Map<String, Object> m = own != null ? new LinkedHashMap<>(own) : Util.obj(Keys.ID, Util.newId("cv"), Keys.CREATED, Util.stamp());
            String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : from != null ? Util.str(from, Keys.NAME) + " (mine)" : Util.str(m, Keys.NAME);
            String badName = TemplateValidator.nameError(name);
            if (badName != null) return Response.err(400, badName);
            for (Object o : all()) { Map<String, Object> x = Util.map(o); if (!Util.str(x, Keys.ID).equals(Util.str(m, Keys.ID)) && Util.str(x, Keys.NAME).equalsIgnoreCase(name)) return Response.err(400, "There's already a cover template called “" + name + "”."); }
            m.put(Keys.NAME, name);
            String desc = body.containsKey(Keys.DESCRIPTION) ? Util.str(body, Keys.DESCRIPTION).strip() : from != null ? Util.str(from, Keys.DESCRIPTION) : Util.str(m, Keys.DESCRIPTION);
            String badDesc = TemplateValidator.descriptionError(desc);
            if (badDesc != null) return Response.err(400, badDesc);
            m.put(Keys.DESCRIPTION, desc);
            Object layout = body.containsKey(Keys.LAYOUT) ? body.get(Keys.LAYOUT) : from != null ? from.get(Keys.LAYOUT) : m.get(Keys.LAYOUT);
            String bad = LayoutValidator.layoutError(layout);
            if (bad != null) return Response.err(400, bad);
            m.put(Keys.LAYOUT, Util.clean(Util.map(layout)));
            Object size = body.containsKey(Keys.SIZE) ? body.get(Keys.SIZE) : from != null ? from.get(Keys.SIZE) : m.get(Keys.SIZE);
            if (size != null) { String badZ = LayoutValidator.sizeError(size); if (badZ != null) return Response.err(400, badZ); m.put(Keys.SIZE, Util.clean(Util.map(size))); } else m.remove(Keys.SIZE);
            m.put(Keys.UPDATED, Util.stamp());
            mine.put(Util.str(m, Keys.ID), m);
            CoverTemplateDao.write(m);
            Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false);
            return Response.ok(o);
        }
    }

    @Override public Response remove(String id) {
        synchronized (Store.LOCK) {
            if (BuiltinCovers.has(id)) return Response.err(400, "Built-in cover templates can't be removed.");
            Map<String, Object> gone = mine.get(id);
            if (gone == null) return Response.err(404, "No such cover template.");
            mine.remove(id);
            CoverTemplateDao.delete(id, Util.str(gone, Keys.NAME));
            return Response.ok(Util.obj(Keys.OK, true));
        }
    }
}
