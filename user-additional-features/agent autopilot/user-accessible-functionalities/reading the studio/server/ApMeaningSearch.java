package pixelstudios.addons.autopilot.reading;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.http.Resp;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * search_catalog by meaning (2026-12-13, Ayan): asks the studio's one Catalog search (GET /catalog/search?by=meaning),
 * never the semantic search add-on itself, so Auto-pilot works with or without it. When that search could only go by
 * words (no add-on, no embedder, the embedder didn't answer), the word search Auto-pilot always had answers instead.
 */
final class ApMeaningSearch {
    private ApMeaningSearch() {}

    /** The answer found by meaning, or null when the studio searched by words. */
    static ApTools.Out search(String query, String kind) throws IOException {
        if (query.isBlank()) return null;
        String k = kind.equals("image") ? "images" : kind;
        if (!k.isBlank() && !List.of("images", "audio", "videos").contains(k)) return null;
        Map<String, String> q = new LinkedHashMap<>(Map.of(Keys.Q, query, Keys.BY, "meaning", "limit", "25"));
        if (!k.isBlank()) q.put(Keys.KIND, k);
        Resp r = ApTools.api("GET", null, q, "catalog", "search");
        if (r.status() != 200) return null;
        Map<String, Object> found = U.map(r.body());
        if (!"meaning".equals(U.str(found, Keys.BY))) return null;
        Map<String, Object> st = U.map(ApTools.api("GET", null, "state").body());
        Map<String, Object> out = new LinkedHashMap<>();
        int close = 0;
        for (Map<String, Object> hit : U.maps(found.get(Keys.RESULTS))) {
            Map<String, Object> x = null;
            for (Map<String, Object> y : U.maps(st.get(U.str(hit, Keys.KIND)))) if (U.str(y, Keys.ID).equals(U.str(hit, Keys.ID))) { x = y; break; }
            if (x == null) continue;
            Map<String, Object> h = new LinkedHashMap<>(U.obj(Keys.ID, U.str(x, Keys.ID), Keys.NAME, U.str(x, Keys.NAME), Keys.TYPE, U.str(hit, Keys.TYPE), "match", hit.get(Keys.SCORE)));
            if (U.truthy(hit, "close")) { h.put("close", true); close++; }
            if (!U.str(x, Keys.DESCRIPTION).isBlank()) h.put(Keys.DESCRIPTION, U.cut(U.str(x, Keys.DESCRIPTION), 200));
            if (!U.list(x.get(Keys.TAGS)).isEmpty()) h.put(Keys.TAGS, x.get(Keys.TAGS));
            if (!U.list(x.get(Keys.RIG)).isEmpty()) h.put(AutopilotKeys.MOVABLE_PARTS, x.get(Keys.RIG));
            if (U.truthy(x, Keys.MODEL)) h.put("3d", true);
            if (x.get(Keys.DURATION) != null) h.put(Keys.DURATION, x.get(Keys.DURATION));
            List<Object> vs = new ArrayList<>();
            for (Map<String, Object> v : U.maps(x.get(Keys.VARIANTS))) vs.add(U.str(v, Keys.NAME));
            if (!vs.isEmpty()) h.put(Keys.VARIANTS, vs);
            U.list(out.computeIfAbsent(U.str(hit, Keys.KIND), z -> new ArrayList<>())).add(h);
        }
        if (out.isEmpty()) return ApTools.Out.ok("Nothing in the Catalog comes close in meaning to “" + query + "”" + (k.isBlank() ? "" : " (" + k + ")")
                + ". The Catalog holds pictures, sounds and videos only: projects and their videos are in studio_overview and open_project. Try other words, or make it new.");
        String head = "Found by meaning, closest first (match: 0 to 1). " + (close > 0
                ? close + " marked close: close enough to use as it is, so use one rather than make a near copy (look at a picture first)."
                : "None is a close match: if none fits what's asked, make it new.") + "\n";
        return ApTools.Out.ok(head + ApTools.part(ApTools.json(out), Map.of()));
    }
}
