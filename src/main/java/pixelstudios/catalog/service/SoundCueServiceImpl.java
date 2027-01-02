package pixelstudios.catalog.service;

import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.SoundCues;
import pixelstudios.catalog.SoundTriggers;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.catalog.api.SoundCueService;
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

/**
 * (2027-01-02) Listing, saving and deleting sound cues. The studio's can't be changed: a copy of one (with CatalogKeys.REPLACES: its
 * id) stands in for it until the copy is deleted. Each cue is listed with the Library's sound effects it fits.
 */
public final class SoundCueServiceImpl implements SoundCueService {
    @Override public Response list() {
        synchronized (Store.LOCK) {
            List<Object> out = new ArrayList<>();
            SoundTriggers d = SoundTriggers.dictionary();
            for (Map<String, Object> c : SoundCues.inUse()) {
                Map<String, Object> o = new LinkedHashMap<>(c);
                List<Object> fits = new ArrayList<>();
                for (Map<String, Object> a : Store.AUDIO.values())
                    if ("effect".equals(Util.str(a, Keys.KIND)) && !Util.truthy(a, Keys.HIDDEN) && d.fits(a, Util.str(c, Keys.ID))) fits.add(Util.obj(Keys.ID, Util.str(a, Keys.ID), Keys.NAME, Util.str(a, Keys.NAME)));
                o.put(CatalogKeys.FITS, fits);
                out.add(o);
            }
            return Response.ok(Util.obj(CatalogKeys.CUES, out));
        }
    }

    @Override public Response save(Map<String, Object> body) {
        synchronized (Store.LOCK) {
            String id = Util.str(body, Keys.ID);
            for (String k : body.keySet()) if (!SoundCues.FIELDS.contains(k)) return Response.err(400, "A sound cue has a name, description, tags, level and the words said in English and Hindi, not " + k + ".");
            Map<String, Object> mine = id.isEmpty() ? null : SoundCues.MINE.get(id);
            if (!id.isEmpty() && mine == null) return Response.err(400, SoundCues.builtin(id) != null ? "The studio's own sound cues can't be changed: make a copy, which takes its place." : "There's no sound cue " + id + ".");
            if (mine == null && SoundCues.MINE.size() >= SoundCues.MAX_MINE) return Response.err(400, "You can keep at most " + SoundCues.MAX_MINE + " sound cues of your own: delete one first.");
            String replaces = mine != null ? Util.str(mine, CatalogKeys.REPLACES) : Util.str(body, CatalogKeys.REPLACES);
            if (!replaces.isEmpty() && SoundCues.builtin(replaces) == null) return Response.err(400, "There's no built-in sound cue " + replaces + " to stand in for.");
            if (mine == null && !replaces.isEmpty() && SoundCues.MINE.values().stream().anyMatch(m -> Util.str(m, CatalogKeys.REPLACES).equals(replaces)))
                return Response.err(400, "You have a copy of that sound cue already: change that one.");
            Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : Util.obj(Keys.ID, Util.newId("cue"), Keys.CREATED, Util.stamp());
            for (String k : List.of(Keys.NAME, Keys.DESCRIPTION, Keys.VOLUME)) if (body.containsKey(k)) m.put(k, body.get(k) instanceof String s ? s.strip() : body.get(k));
            if (body.containsKey(Keys.TAGS)) { List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS)); if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR); m.put(Keys.TAGS, tags); }
            for (String k : List.of(CatalogKeys.MATCH, CatalogKeys.EN, CatalogKeys.HI)) if (body.containsKey(k)) {
                List<Object> w = SoundTriggers.triggers(body.get(k));
                if (w == null) return Response.err(400, SoundTriggers.ERROR);
                m.put(k, w);
            }
            if (!replaces.isEmpty()) m.put(CatalogKeys.REPLACES, replaces);
            m.putIfAbsent(Keys.DESCRIPTION, "");
            m.putIfAbsent(Keys.TAGS, new ArrayList<>());
            for (String k : List.of(CatalogKeys.MATCH, CatalogKeys.EN, CatalogKeys.HI)) m.putIfAbsent(k, new ArrayList<>());
            String bad = SoundCues.error(m);
            if (bad != null) return Response.err(400, bad);
            m.put(Keys.UPDATED, Util.stamp());
            SoundCues.putMine(Util.str(m, Keys.ID), m);
            StoreFiles.writeJson(SoundCues.dir().resolve(Util.str(m, Keys.ID) + ".json"), m);
            Map<String, Object> o = new LinkedHashMap<>(m);
            o.put(Keys.BUILTIN, false);
            return Response.ok(o);
        }
    }

    @Override public Response delete(String id) {
        synchronized (Store.LOCK) {
            if (SoundCues.builtin(id) != null && !SoundCues.MINE.containsKey(id)) return Response.err(400, "The studio's own sound cues can't be removed.");
            Map<String, Object> gone = SoundCues.MINE.get(id);
            if (gone == null) return Response.err(404, "There's no sound cue " + id + ".");
            SoundCues.removeMine(id);
            Bin.put(SoundCues.BIN_KIND, Util.str(gone, Keys.NAME), List.of(SoundCues.dir().resolve(id + ".json")), Util.obj(Keys.ID, id));
            StoreChanges.touch(SoundCues.dir().resolve(id + ".json"));
            return Response.ok(Util.obj(Keys.OK, true));
        }
    }
}
