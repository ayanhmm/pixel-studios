package pixelstudios.addons.autopilot.tools;

import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Searching the studio for Auto-pilot (2026-12-16, owner: "when we later have to share the above with the agent auto pilot,
 * we can simply ask him to search the index rather than sending the entire index in the prompts"): the reading group's
 * search_studio tool and the writing model's need_search ask the studio's one search ({@code GET /search}), never the
 * semantic search add-on itself, so both work with or without it (by words then). One line per result, so a model reads a
 * few lines instead of a whole list. best (2026-12-21) puts several searches for one thing together.
 */
public final class AutopilotStudioSearch {
    private AutopilotStudioSearch() {}

    /** search_studio: {query, sources?, tags?, by?, limit?, video_id?} or {sources_list: true}. */
    public static AutopilotTools.Out run(Map<String, Object> a) throws IOException {
        if (Util.truthy(a, "sources_list")) {
            Response r = AutopilotTools.api("GET", null, "search", "sources");
            if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
            Map<String, Object> b = Util.map(r.body());
            StringBuilder out = new StringBuilder(Util.str(b, Keys.NOTE)).append('\n');
            for (Map<String, Object> s : Util.maps(b.get("sources")))
                out.append("- ").append(Util.str(s, Keys.ID)).append(Util.truthy(s, "indexed") ? " (by meaning)" : " (by words)").append(": ").append(Util.str(s, "label"))
                        .append(" — ").append(Util.str(s, "about")).append('\n');
            return AutopilotTools.Out.ok(out.toString().strip());
        }
        String query = Util.str(a, Keys.QUERY).strip();
        List<String> tags = strings(a.get(Keys.TAGS));
        if (query.isEmpty() && tags.isEmpty()) return AutopilotTools.Out.err("Give query (what you're looking for, in plain words), or tags.");
        Map<String, String> q = new LinkedHashMap<>();
        q.put(Keys.Q, query);
        List<String> sources = strings(a.get("sources"));
        if (!sources.isEmpty()) q.put(Keys.SOURCE, String.join(",", sources));
        if (!tags.isEmpty()) q.put(Keys.TAGS, String.join(",", tags));
        if (!Util.str(a, Keys.BY).isBlank()) q.put(Keys.BY, Util.str(a, Keys.BY).strip());
        if (a.get("limit") instanceof Number n) q.put("limit", String.valueOf(n.intValue()));
        Response r = AutopilotTools.api("GET", null, q, "search");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r) + (r.status() == 400 ? " (search_studio with sources_list: true lists the sources)" : ""));
        return AutopilotTools.Out.ok(lines(Util.map(r.body()), sources, Util.str(a, Keys.VIDEO_ID).strip()));
    }

    /** One search for the writing model's need_search: the result lines, or why it failed. */
    public static String find(String query, String source, int limit) throws IOException {
        Map<String, String> q = new LinkedHashMap<>(Map.of(Keys.Q, query.strip(), "limit", String.valueOf(limit)));
        if (!source.isBlank()) q.put(Keys.SOURCE, source.strip());
        Response r = AutopilotTools.api("GET", null, q, "search");
        return r.status() == 200 ? lines(Util.map(r.body()), source.isBlank() ? List.of() : List.of(source.strip()), "") : "That search didn't work: " + AutopilotTools.bad(r);
    }

    /**
     * pick_best_match and the writing model's need_search with several descriptions (2026-12-21, owner: "now since we have
     * semantic search, it can search anything it wants. It can define multiple items for a card and pick the best one"):
     * one search per description in one source, then the items put together, those found by more descriptions and closer
     * first, so the model compares a few candidates for one card instead of taking the first hit of one search.
     */
    public static String best(List<String> descriptions, String source, List<String> tags, String videoId, int keep) throws IOException {
        List<String> ds = new ArrayList<>();
        for (String d : descriptions) if (d != null && !d.isBlank() && ds.size() < MAX_DESCRIPTIONS) ds.add(Util.cut(d.strip(), 160));
        if (ds.isEmpty()) return "Give descriptions: 2 to 4 ways to say what you need (its name, how it looks or sounds, what it does, the mood).";
        String src = source.isBlank() ? "images" : source.split(",")[0].strip();   // one source: results are matched to it
        Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
        Map<String, List<Integer>> foundBy = new LinkedHashMap<>();
        Map<String, Double> bestScore = new LinkedHashMap<>();
        String by = "", note = "";
        for (int i = 0; i < ds.size(); i++) {
            Map<String, String> q = new LinkedHashMap<>(Map.of(Keys.Q, ds.get(i), Keys.SOURCE, src, "limit", "15"));
            if (!tags.isEmpty()) q.put(Keys.TAGS, String.join(",", tags));
            Response r = AutopilotTools.api("GET", null, q, "search");
            if (r.status() != 200) return "That search didn't work: " + AutopilotTools.bad(r) + (r.status() == 400 ? " (search_studio with sources_list: true lists the sources)" : "");
            Map<String, Object> found = Util.map(r.body());
            if (note.isEmpty()) note = Util.str(found, Keys.NOTE);
            for (Map<String, Object> x : Util.maps(found.get(Keys.RESULTS))) {
                if (!Util.str(x, Keys.SOURCE).equals(src)) continue;
                String id = Util.str(x, Keys.ID);
                if (by.isEmpty()) by = Util.str(x, Keys.BY);
                byId.putIfAbsent(id, x);
                if (Util.truthy(x, "close")) byId.get(id).put("close", true);
                List<Integer> f = foundBy.computeIfAbsent(id, z -> new ArrayList<>());
                if (!f.contains(i + 1)) f.add(i + 1);
                double sc = x.get(Keys.SCORE) instanceof Number n ? n.doubleValue() : 0;
                bestScore.merge(id, sc, Math::max);
            }
        }
        StringBuilder out = new StringBuilder();
        if (!note.isBlank()) out.append(note).append('\n');
        out.append("Searched ").append(src).append(by.isEmpty() ? "" : " by " + by).append(" with ").append(ds.size()).append(ds.size() == 1 ? " description" : " descriptions")
                .append(" (").append(String.join(" | ", ds.stream().map(d -> "\u201c" + d + "\u201d").toList())).append(").\n");
        if (byId.isEmpty()) return out + "Nothing found. Try other words, or make it new.";
        List<String> ids = new ArrayList<>(byId.keySet());
        ids.sort((a, b) -> foundBy.get(a).size() != foundBy.get(b).size() ? foundBy.get(b).size() - foundBy.get(a).size() : Double.compare(bestScore.get(b), bestScore.get(a)));
        int n = 0;
        for (String id : ids) {
            if (n++ >= Math.max(1, Math.min(keep, 10))) break;
            Map<String, Object> x = byId.get(id);
            out.append(n).append(". ").append(id).append(": ").append(Util.str(x, Keys.NAME)).append(" (").append(Util.str(x, Keys.TYPE)).append("; found by ")
                    .append(foundBy.get(id).size()).append(" of ").append(ds.size()).append("; best ").append(Math.round(bestScore.get(id) * 1000) / 1000.0)
                    .append(Util.truthy(x, "close") ? "; close" : "").append(')');
            if (!Util.str(x, Keys.TEXT).isBlank()) out.append(" \u2014 ").append(Util.cut(Util.str(x, Keys.TEXT), 200));
            if (src.equals("images") && !videoId.isBlank()) {
                String card = AutopilotCardIds.cardHint(id, Util.str(x, Keys.NAME), videoId);
                if (!card.isEmpty()) out.append(" [card: ").append(card).append(']');
            }
            out.append('\n');
        }
        out.append(src.equals("images") ? "Pick one: look at the top two or three (look_at_picture) and use the one that fits what's asked best; "
                : "Pick one: compare the top ones by what they say and use the one that fits best; ")
                .append("found by more descriptions and marked close is the better sign. If none fits, make it new.");
        if ("words".equals(by)) out.append(" (This source isn't in the semantic index, so it went by words: names and tags work best here.)");
        return out.toString().strip();
    }

    static final int MAX_DESCRIPTIONS = 5;

    private static String lines(Map<String, Object> found, List<String> sources, String videoId) {
        List<Map<String, Object>> results = Util.maps(found.get(Keys.RESULTS));
        StringBuilder out = new StringBuilder();
        if (!Util.str(found, Keys.NOTE).isBlank()) out.append(Util.str(found, Keys.NOTE)).append('\n');
        if (results.isEmpty()) return out + "Nothing found" + (sources.isEmpty() ? "" : " in " + String.join(", ", sources))
                + ". Try other words, fewer words, or another source.";
        long close = results.stream().filter(x -> Util.truthy(x, "close")).count();
        if (close > 0) out.append(close).append(" marked close: close enough to use as it is, rather than make a near copy.\n");
        for (Map<String, Object> x : results) {
            out.append("- [").append(Util.str(x, Keys.SOURCE)).append("] ").append(Util.str(x, Keys.ID)).append(": ").append(Util.str(x, Keys.NAME))
                    .append(" (").append(Util.str(x, Keys.TYPE)).append("; ").append(Util.str(x, Keys.BY)).append(' ').append(x.get(Keys.SCORE))
                    .append(Util.truthy(x, "close") ? "; close" : "").append(')');
            if (!Util.str(x, Keys.TEXT).isBlank()) out.append(" — ").append(Util.str(x, Keys.TEXT));
            if (Util.str(x, Keys.SOURCE).equals("images") && !videoId.isBlank()) {   // (2026-12-17) its card id, or the exact call that makes it one
                String card = AutopilotCardIds.cardHint(Util.str(x, Keys.ID), Util.str(x, Keys.NAME), videoId);
                if (!card.isEmpty()) out.append(" [card: ").append(card).append(']');
            }
            out.append('\n');
        }
        return out.toString().strip();
    }

    private static List<String> strings(Object o) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) if (x != null && !String.valueOf(x).isBlank()) out.add(String.valueOf(x).strip());
        } else if (o instanceof String s) {
            for (String x : s.split(",")) if (!x.isBlank()) out.add(x.strip());
        }
        return out;
    }
}
