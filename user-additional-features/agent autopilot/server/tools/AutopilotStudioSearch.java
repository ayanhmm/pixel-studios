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
 * few lines instead of a whole list.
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
