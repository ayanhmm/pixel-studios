package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The checks of a settings request. */
public final class SettingsValidator {
    private SettingsValidator() {}

    /**
     * Puts what the request changes into {@code s} (settings.json as saved), throwing IllegalArgumentException at the
     * first thing that is wrong. Nothing is written here.
     *
     * @param toolExists whether there is a tool of this name (for a "tool:name" permission)
     * @return the new rules for every chat, or null when the request doesn't change them
     */
    /** (2026-12-17, owner) Accuracy scores when Auto-pilot picks Catalog items: {on, use_at, review_at (0–100, review_at
     *  at most use_at), formula}; what isn't sent stays as it was. */
    static Map<String, Object> catalogAccuracy(Map<String, Object> was, Map<String, Object> b) {
        Map<String, Object> c = new java.util.LinkedHashMap<>(was);
        if (b.containsKey(Keys.ON)) c.put(Keys.ON, Util.truthy(b, Keys.ON));
        for (String k : List.of(AutopilotKeys.USE_AT, AutopilotKeys.REVIEW_AT)) if (b.containsKey(k)) {
            if (!(b.get(k) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 100) throw new IllegalArgumentException(k + " must be a number from 0 to 100.");
            c.put(k, n.doubleValue() == Math.rint(n.doubleValue()) ? (Object) (long) n.doubleValue() : (Object) n.doubleValue());
        }
        if (b.containsKey("formula")) {
            String f = Util.str(b, "formula").strip(), bad = pixelstudios.catalog.Accuracy.check(f);
            if (bad != null) throw new IllegalArgumentException(bad);
            c.put("formula", f);
        }
        if (Util.num(c, AutopilotKeys.REVIEW_AT) > Util.num(c, AutopilotKeys.USE_AT)) throw new IllegalArgumentException("“Review from” can't be above “Use from”.");
        return c;
    }

    public static String apply(Map<String, Object> s, Map<String, Object> b, Predicate<String> toolExists) {
        if (b.containsKey(Keys.JOBS)) s.put(Keys.JOBS, jobs(Util.map(b.get(Keys.JOBS))));
        if (b.containsKey(AutopilotKeys.PERMISSIONS)) s.put(AutopilotKeys.PERMISSIONS, permissions(Util.map(b.get(AutopilotKeys.PERMISSIONS)), toolExists));
        if (b.containsKey(Keys.CAPS)) s.put(Keys.CAPS, caps(Util.map(b.get(Keys.CAPS))));
        if (b.containsKey(AutopilotKeys.PAID)) { if (!List.of("allowed", "ask", "never").contains(Util.str(b, AutopilotKeys.PAID))) throw new IllegalArgumentException("paid must be allowed, ask or never"); s.put(AutopilotKeys.PAID, Util.str(b, AutopilotKeys.PAID)); }
        if (b.containsKey(AutopilotKeys.CURRENCY)) s.put(AutopilotKeys.CURRENCY, Util.cut(Util.str(b, AutopilotKeys.CURRENCY).strip(), 4));
        if (b.containsKey(AutopilotKeys.PAUSED)) s.put(AutopilotKeys.PAUSED, Util.truthy(b, AutopilotKeys.PAUSED));
        if (b.containsKey(AutopilotKeys.AUTO_RANK)) s.put(AutopilotKeys.AUTO_RANK, Util.truthy(b, AutopilotKeys.AUTO_RANK));   // (2026-12-09) a job's models ordered by how often each recently worked
        if (b.containsKey(AutopilotKeys.HIDDEN_PAGE)) s.put(AutopilotKeys.HIDDEN_PAGE, Util.truthy(b, AutopilotKeys.HIDDEN_PAGE));   // (2026-12-09) the studio's own hidden page for builds
        for (String k : List.of("max_steps", "max_switches")) if (b.containsKey(k)) {
            long v = (long) Util.num(b, k);
            if (v < 1 || v > 200) throw new IllegalArgumentException(k + " must be 1–200.");
            s.put(k, v);
        }
        if (b.containsKey(AutopilotKeys.REVIEW_ROUNDS)) {   // (2026-12-14) how often Auto-pilot reviews a compiled video for one message
            long v = (long) Util.num(b, AutopilotKeys.REVIEW_ROUNDS);
            if (v < 0 || v > 3) throw new IllegalArgumentException("review_rounds must be 0–3.");
            s.put(AutopilotKeys.REVIEW_ROUNDS, v);
        }
        if (b.containsKey(AutopilotKeys.WORKFLOWS)) s.put(AutopilotKeys.WORKFLOWS, Util.truthy(b, AutopilotKeys.WORKFLOWS));   // (2026-12-19) Workflows: off until the owner turns them on
        if (b.containsKey(AutopilotKeys.STEPS_AT_ONCE)) {   // (2026-12-19) how many workflow steps may work at the same time
            long v = (long) Util.num(b, AutopilotKeys.STEPS_AT_ONCE);
            if (v < 1 || v > 4) throw new IllegalArgumentException(AutopilotKeys.STEPS_AT_ONCE + " must be 1–4.");
            s.put(AutopilotKeys.STEPS_AT_ONCE, v);
        }
        if (b.containsKey(AutopilotKeys.CATALOG_ACCURACY)) s.put(AutopilotKeys.CATALOG_ACCURACY, catalogAccuracy(Util.map(s.get(AutopilotKeys.CATALOG_ACCURACY)), Util.map(b.get(AutopilotKeys.CATALOG_ACCURACY))));
        if (b.containsKey(AutopilotKeys.WRITER_GUIDES)) {   // (2026-12-17, owner) guides always given to the writing model: the owner's own, by id
            List<Object> l = new ArrayList<>();
            for (Object o : Util.list(b.get(AutopilotKeys.WRITER_GUIDES))) {
                String g = String.valueOf(o).strip();
                if (!g.matches("gd-[a-z0-9]{4,12}")) throw new IllegalArgumentException("writer_guides: give guide ids (gd-…), not “" + Util.cut(g, 40) + "”.");
                if (!l.contains(g)) l.add(g);
            }
            if (l.size() > 5) throw new IllegalArgumentException("writer_guides: at most 5 guides.");
            s.put(AutopilotKeys.WRITER_GUIDES, l);
        }
        if (b.containsKey(Keys.PROMPTS)) s.put(Keys.PROMPTS, prompts(Util.maps(b.get(Keys.PROMPTS))));   // saved prompts (2026-12-09): /name in the chat, {field} for fill-ins
        if (!b.containsKey(AutopilotKeys.RULES)) return null;
        String r = Util.str(b, AutopilotKeys.RULES);   // rules for every chat (rules.md)
        if (r.length() > 20_000) throw new IllegalArgumentException("The rules are too long (over 20,000 characters).");
        return r;
    }

    /** Each job's models: "provider/model" texts, once each, at most 20; anything else is left out. */
    private static Map<String, Object> jobs(Map<String, Object> in) {
        Map<String, Object> jobs = new LinkedHashMap<>();
        for (String j : AutopilotData.JOBS) {
            List<Object> l = new ArrayList<>();
            for (Object o : Util.list(in.get(j))) { String pm = String.valueOf(o); if (pm.matches("[^/\\s]{1,60}/\\S{1,200}") && !l.contains(pm) && l.size() < 20) l.add(pm); }
            jobs.put(j, l);
        }
        return jobs;
    }

    private static Map<String, Object> permissions(Map<String, Object> in, Predicate<String> toolExists) {
        Map<String, Object> perm = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : in.entrySet()) {
            String k = e.getKey(), v = String.valueOf(e.getValue());
            boolean known = ToolGroup.DEFAULTS.containsKey(k) || (k.startsWith("tool:") && toolExists.test(k.substring(5)));
            if (!known) throw new IllegalArgumentException("No permission group or tool " + k);
            if (k.startsWith("tool:") && v.isEmpty()) continue;   // "" = as its group
            if (!List.of("allowed", "ask", "never").contains(v)) throw new IllegalArgumentException(k + " must be allowed, ask or never");
            perm.put(k, v);
        }
        return perm;
    }

    private static Map<String, Object> caps(Map<String, Object> in) {
        Map<String, Object> caps = new LinkedHashMap<>();
        for (String c : List.of("chat_tokens", "day_tokens", "chat_money", "day_money")) {
            double v = Util.num(in, c);
            if (v < 0) throw new IllegalArgumentException("Caps can't be below 0 (0 = no cap).");
            caps.put(c, c.endsWith("tokens") ? (Object) (long) v : v);
        }
        return caps;
    }

    private static List<Object> prompts(List<Map<String, Object>> in) {
        List<Object> out = new ArrayList<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Map<String, Object> x : in) {
            String name = Util.str(x, Keys.NAME).strip().toLowerCase(java.util.Locale.ROOT), text = Util.str(x, Keys.TEXT).strip();
            if (!name.matches("[a-z0-9][a-z0-9-]{0,29}")) throw new IllegalArgumentException("A prompt's name: up to 30 small letters, digits or -, like short-video (“" + Util.cut(name, 40) + "”).");
            if (!names.add(name)) throw new IllegalArgumentException("Two prompts are called " + name + ".");
            if (text.isEmpty() || text.length() > 4000) throw new IllegalArgumentException("The prompt " + name + " needs a text of 1 to 4,000 characters.");
            out.add(Util.obj(Keys.NAME, name, Keys.TEXT, text));
        }
        if (out.size() > 100) throw new IllegalArgumentException("At most 100 saved prompts.");
        return out;
    }
}
