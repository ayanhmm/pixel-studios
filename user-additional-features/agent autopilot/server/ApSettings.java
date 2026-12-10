package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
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
        if (b.containsKey(Keys.JOBS)) {
            Map<String, Object> jobs = new LinkedHashMap<>();
            for (String j : ApData.JOBS) {
                List<Object> l = new ArrayList<>();
                for (Object o : U.list(U.map(b.get(Keys.JOBS)).get(j))) { String pm = String.valueOf(o); if (pm.matches("[^/\\s]{1,60}/\\S{1,200}") && !l.contains(pm) && l.size() < 20) l.add(pm); }
                jobs.put(j, l);
            }
            s.put(Keys.JOBS, jobs);
        }
        if (b.containsKey(AutopilotKeys.PERMISSIONS)) {
            Map<String, Object> perm = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(b.get(AutopilotKeys.PERMISSIONS)).entrySet()) {
                String k = e.getKey(), v = String.valueOf(e.getValue());
                boolean known = ApTools.GROUP_DEFAULTS.containsKey(k) || (k.startsWith("tool:") && ApToolOffering.tool(k.substring(5)) != null);
                if (!known) throw new IllegalArgumentException("No permission group or tool " + k);
                if (k.startsWith("tool:") && v.isEmpty()) continue;   // "" = as its group
                if (!List.of("allowed", "ask", "never").contains(v)) throw new IllegalArgumentException(k + " must be allowed, ask or never");
                perm.put(k, v);
            }
            s.put(AutopilotKeys.PERMISSIONS, perm);
        }
        if (b.containsKey(Keys.CAPS)) {
            Map<String, Object> caps = new LinkedHashMap<>();
            for (String c : List.of("chat_tokens", "day_tokens", "chat_money", "day_money")) {
                double v = U.num(U.map(b.get(Keys.CAPS)), c);
                if (v < 0) throw new IllegalArgumentException("Caps can't be below 0 (0 = no cap).");
                caps.put(c, c.endsWith("tokens") ? (Object) (long) v : v);
            }
            s.put(Keys.CAPS, caps);
        }
        if (b.containsKey(AutopilotKeys.PAID)) { if (!List.of("allowed", "ask", "never").contains(U.str(b, AutopilotKeys.PAID))) throw new IllegalArgumentException("paid must be allowed, ask or never"); s.put(AutopilotKeys.PAID, U.str(b, AutopilotKeys.PAID)); }
        if (b.containsKey(AutopilotKeys.CURRENCY)) s.put(AutopilotKeys.CURRENCY, U.cut(U.str(b, AutopilotKeys.CURRENCY).strip(), 4));
        if (b.containsKey(AutopilotKeys.PAUSED)) s.put(AutopilotKeys.PAUSED, U.truthy(b, AutopilotKeys.PAUSED));
        if (b.containsKey(AutopilotKeys.AUTO_RANK)) s.put(AutopilotKeys.AUTO_RANK, U.truthy(b, AutopilotKeys.AUTO_RANK));   // (2026-12-09) a job's models ordered by how often each recently worked
        if (b.containsKey(AutopilotKeys.HIDDEN_PAGE)) s.put(AutopilotKeys.HIDDEN_PAGE, U.truthy(b, AutopilotKeys.HIDDEN_PAGE));   // (2026-12-09) the studio's own hidden page for builds
        for (String k : List.of("max_steps", "max_switches")) if (b.containsKey(k)) {
            long v = (long) U.num(b, k);
            if (v < 1 || v > 200) throw new IllegalArgumentException(k + " must be 1–200.");
            s.put(k, v);
        }
        if (b.containsKey(Keys.PROMPTS)) {   // saved prompts (2026-12-09): /name in the chat, {field} for fill-ins
            List<Object> out = new ArrayList<>();
            java.util.Set<String> names = new java.util.HashSet<>();
            for (Map<String, Object> x : U.maps(b.get(Keys.PROMPTS))) {
                String name = U.str(x, Keys.NAME).strip().toLowerCase(java.util.Locale.ROOT), text = U.str(x, Keys.TEXT).strip();
                if (!name.matches("[a-z0-9][a-z0-9-]{0,29}")) throw new IllegalArgumentException("A prompt's name: up to 30 small letters, digits or -, like short-video (“" + U.cut(name, 40) + "”).");
                if (!names.add(name)) throw new IllegalArgumentException("Two prompts are called " + name + ".");
                if (text.isEmpty() || text.length() > 4000) throw new IllegalArgumentException("The prompt " + name + " needs a text of 1 to 4,000 characters.");
                out.add(U.obj(Keys.NAME, name, Keys.TEXT, text));
            }
            if (out.size() > 100) throw new IllegalArgumentException("At most 100 saved prompts.");
            s.put(Keys.PROMPTS, out);
        }
        if (b.containsKey(AutopilotKeys.RULES)) {   // rules for every chat (rules.md)
            String r = U.str(b, AutopilotKeys.RULES);
            if (r.length() > 20_000) throw new IllegalArgumentException("The rules are too long (over 20,000 characters).");
            ApData.saveRules(r);
        }
        ApData.write("settings.json", s, false);
    }
}
