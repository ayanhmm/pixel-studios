package pixelstudios.addons.autopilot;

import pixelstudios.util.U;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Saving Auto-pilot's settings. */
public final class ApSettings {
    private ApSettings() {}

    static void saveSettings(Map<String, Object> b) {
        Map<String, Object> s = ApData.read("settings.json");
        if (b.containsKey("jobs")) {
            Map<String, Object> jobs = new LinkedHashMap<>();
            for (String j : ApData.JOBS) {
                List<Object> l = new ArrayList<>();
                for (Object o : U.list(U.map(b.get("jobs")).get(j))) { String pm = String.valueOf(o); if (pm.matches("[^/\\s]{1,60}/\\S{1,200}") && !l.contains(pm) && l.size() < 20) l.add(pm); }
                jobs.put(j, l);
            }
            s.put("jobs", jobs);
        }
        if (b.containsKey("permissions")) {
            Map<String, Object> perm = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(b.get("permissions")).entrySet()) {
                String k = e.getKey(), v = String.valueOf(e.getValue());
                boolean known = ApTools.GROUP_DEFAULTS.containsKey(k) || (k.startsWith("tool:") && ApToolOffering.tool(k.substring(5)) != null);
                if (!known) throw new IllegalArgumentException("No permission group or tool " + k);
                if (k.startsWith("tool:") && v.isEmpty()) continue;   // "" = as its group
                if (!List.of("allowed", "ask", "never").contains(v)) throw new IllegalArgumentException(k + " must be allowed, ask or never");
                perm.put(k, v);
            }
            s.put("permissions", perm);
        }
        if (b.containsKey("caps")) {
            Map<String, Object> caps = new LinkedHashMap<>();
            for (String c : List.of("chat_tokens", "day_tokens", "chat_money", "day_money")) {
                double v = U.num(U.map(b.get("caps")), c);
                if (v < 0) throw new IllegalArgumentException("Caps can't be below 0 (0 = no cap).");
                caps.put(c, c.endsWith("tokens") ? (Object) (long) v : v);
            }
            s.put("caps", caps);
        }
        if (b.containsKey("paid")) { if (!List.of("allowed", "ask", "never").contains(U.str(b, "paid"))) throw new IllegalArgumentException("paid must be allowed, ask or never"); s.put("paid", U.str(b, "paid")); }
        if (b.containsKey("currency")) s.put("currency", U.cut(U.str(b, "currency").strip(), 4));
        if (b.containsKey("paused")) s.put("paused", U.truthy(b, "paused"));
        if (b.containsKey("auto_rank")) s.put("auto_rank", U.truthy(b, "auto_rank"));   // (2026-12-09) a job's models ordered by how often each recently worked
        if (b.containsKey("hidden_page")) s.put("hidden_page", U.truthy(b, "hidden_page"));   // (2026-12-09) the studio's own hidden page for builds
        for (String k : List.of("max_steps", "max_switches")) if (b.containsKey(k)) {
            long v = (long) U.num(b, k);
            if (v < 1 || v > 200) throw new IllegalArgumentException(k + " must be 1–200.");
            s.put(k, v);
        }
        if (b.containsKey("prompts")) {   // saved prompts (2026-12-09): /name in the chat, {field} for fill-ins
            List<Object> out = new ArrayList<>();
            java.util.Set<String> names = new java.util.HashSet<>();
            for (Map<String, Object> x : U.maps(b.get("prompts"))) {
                String name = U.str(x, "name").strip().toLowerCase(java.util.Locale.ROOT), text = U.str(x, "text").strip();
                if (!name.matches("[a-z0-9][a-z0-9-]{0,29}")) throw new IllegalArgumentException("A prompt's name: up to 30 small letters, digits or -, like short-video (“" + U.cut(name, 40) + "”).");
                if (!names.add(name)) throw new IllegalArgumentException("Two prompts are called " + name + ".");
                if (text.isEmpty() || text.length() > 4000) throw new IllegalArgumentException("The prompt " + name + " needs a text of 1 to 4,000 characters.");
                out.add(U.obj("name", name, "text", text));
            }
            if (out.size() > 100) throw new IllegalArgumentException("At most 100 saved prompts.");
            s.put("prompts", out);
        }
        if (b.containsKey("rules")) {   // rules for every chat (rules.md)
            String r = U.str(b, "rules");
            if (r.length() > 20_000) throw new IllegalArgumentException("The rules are too long (over 20,000 characters).");
            ApData.saveRules(r);
        }
        ApData.write("settings.json", s, false);
    }
}
