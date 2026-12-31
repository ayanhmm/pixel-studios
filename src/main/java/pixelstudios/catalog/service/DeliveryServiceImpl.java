package pixelstudios.catalog.service;

import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.catalog.api.DeliveryService;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Listing, saving and deleting dialogue deliveries. */
public final class DeliveryServiceImpl implements DeliveryService {
    private static final List<String> FIELDS = List.of("id", "name", "description", "tags", "speed", "pitch", "volume", "reverb", "pause");

    @Override public Response list() { return Response.ok(Util.obj(Keys.DELIVERIES, Deliveries.list())); }

    @Override public Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID);
        for (String k : body.keySet()) if (!FIELDS.contains(k)) return Response.err(400, "A dialogue delivery has name, description, tags, speed, pitch, volume, reverb and pause.");
        Map<String, Object> mine = id.isEmpty() ? null : Deliveries.MINE.get(id);
        if (!id.isEmpty() && mine == null) return Response.err(400, builtin(id) ? "The studio's own deliveries can't be changed: make a copy with a name of its own." : "No such dialogue delivery.");
        Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : Util.obj(Keys.ID, Util.newId("dl"), Keys.CREATED, Util.stamp());
        String was = Util.str(m, Keys.NAME), name = body.containsKey(Keys.NAME) ? Deliveries.nameOf(body.get(Keys.NAME)) : was;
        String bad = name.isEmpty() ? "Give the delivery a name." : Deliveries.nameError(name);
        if (bad == null) bad = Deliveries.valuesError(body, name);
        if (bad != null) return Response.err(400, bad);
        if (!name.equals(was)) {
            if (Deliveries.byName().containsKey(name)) return Response.err(400, "There's already a delivery called “" + name + "”.");
            // scenes pick it by its name: a new name would leave them with none
            if (mine != null) { List<String> users = users(was); if (!users.isEmpty()) return Response.err(400, "Its name can't change while it's used by " + shown(users) + "."); }
        }
        m.put(Keys.NAME, name);
        if (body.containsKey(Keys.TAGS)) { List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS)); if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR); m.put(Keys.TAGS, tags); }
        m.putAll(Deliveries.cleanValues(body));
        Map<String, Object> neutral = Util.map(Deliveries.byName().get(Keys.NEUTRAL));
        for (String k : Deliveries.SOUND) m.putIfAbsent(k, neutral.get(k));
        m.putIfAbsent(Keys.DESCRIPTION, "");
        m.putIfAbsent(Keys.TAGS, new ArrayList<>());
        m.put(Keys.UPDATED, Util.stamp());
        Deliveries.putMine(Util.str(m, Keys.ID), m);
        StoreFiles.writeJson(Deliveries.dir().resolve(Util.str(m, Keys.ID) + ".json"), m);
        Map<String, Object> o = new LinkedHashMap<>(m);
        o.put(Keys.BUILTIN, false);
        return Response.ok(o);
    }

    @Override public Response delete(String id) {
        if (builtin(id)) return Response.err(400, "The studio's own deliveries can't be removed.");
        Map<String, Object> gone = Deliveries.MINE.get(id);
        if (gone == null) return Response.err(404, "No such dialogue delivery.");
        List<String> users = users(Util.str(gone, Keys.NAME));
        if (!users.isEmpty()) return Response.err(400, "It's used by " + shown(users) + ". Take it off them first.");
        Deliveries.removeMine(id);
        Bin.put(Keys.DELIVERY, Util.str(gone, Keys.NAME), List.of(Deliveries.dir().resolve(id + ".json")), Util.obj(Keys.ID, id));
        StoreChanges.touch(Deliveries.dir().resolve(id + ".json"));
        return Response.ok(Util.obj(Keys.OK, true));
    }

    private static boolean builtin(String id) { return Deliveries.byName().values().stream().map(Util::map).anyMatch(b -> Util.truthy(b, Keys.BUILTIN) && Util.str(b, Keys.ID).equals(id)); }

    /** The projects that chose it, the videos that chose it or say a line with it, and the voice samples with a variant of it. */
    private static List<String> users(String name) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Util.map(p.get(Keys.EMOTIONS)).containsKey(name)) out.add("project “" + Util.str(p, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values())
            if (Util.map(r.get(Keys.EMOTIONS)).containsKey(name) || Util.maps(r.get(Keys.CLIPS)).stream().anyMatch(c -> Deliveries.pickedBy(c).contains(name))) out.add("video “" + Util.str(r, Keys.TITLE) + "”");
        out.addAll(VoiceSamples.withDelivery(name));   // (2026-12-31) a voice sample's variant said this way
        return out;
    }

    private static String shown(List<String> users) { return String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : ""); }
}
