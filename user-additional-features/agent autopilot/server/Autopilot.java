package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's routes (/api/autopilot/…), 2026-12-08. The owner's providers and keys (Connections → AI agents), the
 * jobs, permissions and caps (the Auto-pilot page's side panel), usage, and the chats. Keys go in and never come out.
 */
final class Autopilot {
    private Autopilot() {}

    static final List<String> STYLES = List.of("openai", "anthropic", "gemini");
    static final List<String> PLANS = List.of("free", "free + paid", "paid", "local");

    /** The providers offered in Connections → AI agents, from the add-on's settings.txt (outside addresses live there, never in code):
     *  {@code aiagent = Name | api style | address | plan | where to get a key}. */
    static List<Object> presets() {
        List<Object> out = new ArrayList<>();
        Path f = AddOns.folder("agent-autopilot").resolve("settings.txt");
        if (!Files.isRegularFile(f)) return out;
        try {
            for (String raw : Files.readAllLines(f)) {
                String line = raw.strip();
                if (!line.startsWith("aiagent")) continue;
                int eq = line.indexOf('=');
                if (eq < 0 || !line.substring(0, eq).strip().equals("aiagent")) continue;
                String[] p = line.substring(eq + 1).split("\\|", -1);
                for (int i = 0; i < p.length; i++) p[i] = p[i].strip();
                if (p.length < 4 || !STYLES.contains(p[1]) || !p[2].matches("https?://.+")) continue;
                out.add(U.obj("id", U.slug(p[0], "provider"), "name", p[0], "style", p[1], "url", p[2], "plan", PLANS.contains(p[3]) ? p[3] : "free + paid", "keys_at", p.length > 4 ? p[4] : ""));
            }
        } catch (IOException e) { System.err.println("Auto-pilot presets: " + e.getMessage()); }
        return out;
    }

    /** A provider as the page sees it: no key, only whether one is saved. */
    static Map<String, Object> providerOut(Map<String, Object> p) {
        Map<String, Object> o = new LinkedHashMap<>(p);
        o.put("has_key", ApData.hasKey(U.str(p, "id")));
        o.put("key_count", ApData.keyCount(U.str(p, "id")));   // how many, never the keys
        o.put("local", ApData.local(p));
        return o;
    }

    static Map<String, Object> state() {
        Map<String, Object> s = ApData.settings();
        List<Object> providers = new ArrayList<>();
        for (Map<String, Object> p : ApData.providers()) providers.add(providerOut(p));
        List<Object> tools = new ArrayList<>();
        for (ApTools.Tool t : ApToolOffering.tools()) tools.add(U.obj("name", t.name(), "group", t.group(), "description", t.description(), "mode", ApToolOffering.mode(s, t)));
        // (2026-12-09) every group, and whether its folder (user-accessible-functionalities/…) is installed
        List<Object> groups = new ArrayList<>();
        java.util.Set<String> have = ApToolOffering.installed();
        for (ApTools.Group g : ApTools.GROUPS) groups.add(U.obj("id", g.id(), "name", g.name(), "default", g.mode(), "what", g.what(), "installed", have.contains(g.id())));
        List<Object> jobs = new ArrayList<>();
        ApData.JOB_NAMES.forEach((k, v) -> jobs.add(U.obj("id", k, "name", v)));
        List<Object> models = new ArrayList<>();
        for (ApRouter.Pick p : ApRouter.allPicks()) models.add(U.obj("pm", p.pm(), "label", ApRouter.label(p), "paid", p.paid(), "local", ApData.local(p.provider()),
                "vision", U.truthy(p.model(), "vision"), "tools", !p.model().containsKey("tools") || U.truthy(p.model(), "tools"), "ready", ApData.local(p.provider()) || ApData.hasKey(U.str(p.provider(), "id"))));
        return U.obj("settings", s, "providers", providers, "presets", presets(), "tools", tools, "groups", groups, "jobs", jobs, "hidden_page", ApPageRunner.status(), "models", models,
                "chats", ApChat.list(), "running", ApChat.running, "page_jobs", ApPageJobs.waitingJobs(),
                "today", U.obj("tokens", ApData.tokensToday(), "cost", ApData.spentToday()), "data", ApData.dir().toString(), "rules", ApData.rules());
    }

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("autopilot")) return null;
        try {
            // asking a provider (its model list, a Test) waits on the network: outside the lock, so chats keep going
            if (p.size() == 4 && p.get(1).equals("providers") && q.method().equals("POST") && List.of("models", "test").contains(p.get(3))) {
                Map<String, Object> prov;
                synchronized (ApData.LOCK) { prov = ApData.provider(p.get(2)); }
                if (prov == null) return Api.Resp.err(404, "No provider " + p.get(2));
                if (p.get(3).equals("test")) return Api.Resp.ok(test(prov, U.str(q.body(), "model")));
                try { return Api.Resp.ok(U.obj("models", ApLlm.models(U.str(prov, "style"), U.str(prov, "url"), ApData.key(U.str(prov, "id"))))); }
                catch (ApLlm.Fail f) { return Api.Resp.err(502, "The provider said: " + ApRouter.reason(f) + (f.getMessage() == null ? "" : " — " + U.cut(f.getMessage(), 200))); }
            }
            synchronized (ApData.LOCK) { return routeLocked(q, p); }
        } catch (IllegalArgumentException e) { return Api.Resp.err(400, e.getMessage()); }
        catch (IllegalStateException e) { return Api.Resp.err(409, e.getMessage()); }
        catch (IOException e) { return Api.Resp.err(500, e.getMessage()); }
    }

    private static Api.Resp routeLocked(Api.Req q, List<String> p) throws IOException {
        String m = q.method();
        Map<String, Object> b = q.body();
        if (p.size() == 1 && m.equals("GET")) return Api.Resp.ok(state());
        String what = p.get(1);
        if (what.equals("providers")) return providers(q, p, b);
        if (what.equals("settings") && p.size() == 2 && m.equals("POST")) { saveSettings(b); return Api.Resp.ok(state()); }
        if (what.equals("usage") && p.size() == 2 && m.equals("GET")) return Api.Resp.ok(U.obj("today", ApData.usageToday(), "outlook", ApRouter.outlook(), "days", U.map(ApData.read("usage.json").get("days")), "currency", U.str(ApData.settings(), "currency")));
        if (what.equals("jobs") && p.size() == 2 && m.equals("GET")) { if ("1".equals(q.query().get("runner"))) ApPageRunner.polled(); return Api.Resp.ok(U.obj("jobs", ApPageJobs.waitingJobs())); }
        if (what.equals("chats")) return chats(q, p, b);
        return Api.Resp.err(404, "No route " + m + " /api/" + String.join("/", p));
    }

    // ------------------------------------------------------------ providers
    private static Api.Resp providers(Api.Req q, List<String> p, Map<String, Object> b) {
        String m = q.method();
        if (p.size() == 2 && m.equals("POST")) return Api.Resp.ok(U.obj("provider", providerOut(saveProvider(b)), "state", state()));
        if (p.size() < 3) return Api.Resp.err(404, "No such route");
        Map<String, Object> prov = ApData.provider(p.get(2));
        if (prov == null) return Api.Resp.err(404, "No provider " + p.get(2));
        String id = U.str(prov, "id");
        if (p.size() == 3 && m.equals("DELETE")) {
            List<Map<String, Object>> list = ApData.providers();
            list.removeIf(x -> U.str(x, "id").equals(id));
            ApData.saveProviders(list);
            ApData.setKey(id, "");
            return Api.Resp.ok(state());
        }
        if (p.size() == 4 && p.get(3).equals("key") && m.equals("POST")) {   // the key: in, never out
            if (b.containsKey("remove")) {   // one of several keys, by its number (1 = the first)
                ApData.removeKey(id, (int) U.num(b, "remove") - 1);
                return Api.Resp.ok(U.obj("has_key", ApData.hasKey(id), "key_count", ApData.keyCount(id)));
            }
            String key = U.str(b, "key");
            if (key.length() > 400 || key.matches(".*\\s.*\\s.*")) throw new IllegalArgumentException("That doesn't look like a key.");
            if (U.truthy(b, "add")) ApData.addKey(id, key); else ApData.setKey(id, key);
            return Api.Resp.ok(U.obj("has_key", ApData.hasKey(id), "key_count", ApData.keyCount(id)));
        }
        return Api.Resp.err(404, "No such route");
    }

    static Map<String, Object> saveProvider(Map<String, Object> b) {
        String name = U.str(b, "name").strip(), style = U.str(b, "style"), url = U.str(b, "url").strip().replaceAll("/+$", ""), plan = U.str(b, "plan");
        if (name.isEmpty() || name.length() > 60) throw new IllegalArgumentException("Give it a name (up to 60 characters).");
        if (!STYLES.contains(style)) throw new IllegalArgumentException("API style must be openai, anthropic or gemini.");
        if (!PLANS.contains(plan)) plan = "free + paid";
        Map<String, Object> probe = U.obj("url", url);
        if (!url.matches("https?://[^\\s]+") || (!ApData.loopback(url) && !url.startsWith("https://"))) throw new IllegalArgumentException("The address must start with https:// (http:// only for this Mac).");
        if (ApData.local(probe)) plan = "local";
        List<Object> models = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Map<String, Object> x : U.maps(b.get("models"))) {
            String mid = U.str(x, "id").strip();
            if (mid.isEmpty() || mid.length() > 200 || !seen.add(mid)) continue;
            Map<String, Object> mo = U.obj("id", mid, "label", U.cut(U.str(x, "label").strip(), 60), "vision", U.truthy(x, "vision"), "tools", !x.containsKey("tools") || U.truthy(x, "tools"),
                    "disabled", U.truthy(x, "disabled"), "paid", U.truthy(x, "paid"));
            for (String k : List.of("context", "rpd", "price_in", "price_out")) { double v = U.num(x, k); if (v < 0 || v > 1e9) throw new IllegalArgumentException(k + " must be 0 or more."); if (v > 0) mo.put(k, k.startsWith("price") ? v : (Object) (long) v); }
            models.add(mo);
            if (models.size() >= 1000) break;   // (2026-12-09) FreeLLMAPI lists 326; "Add all" kept only 200
        }
        List<Map<String, Object>> list = ApData.providers();
        String id = U.str(b, "id");
        Map<String, Object> prov = null;
        for (Map<String, Object> x : list) if (U.str(x, "id").equals(id)) prov = x;
        if (prov == null) {
            String base = U.slug(name, "provider");
            id = base;
            for (int n = 2; ApData.provider(id) != null; n++) id = base + "-" + n;
            prov = U.obj("id", id, "added", U.stamp());
            list.add(prov);
        }
        prov.put("name", name); prov.put("style", style); prov.put("url", url); prov.put("plan", plan);
        prov.put("preset", U.str(b, "preset")); prov.put("keys_at", U.cut(U.str(b, "keys_at"), 300));
        prov.put("disabled", U.truthy(b, "disabled"));
        prov.put("models", models);
        if (b.containsKey("last_test")) prov.put("last_test", b.get("last_test"));
        ApData.saveProviders(list);
        if (!U.str(b, "key").isBlank()) { if (U.truthy(b, "add_key")) ApData.addKey(id, U.str(b, "key")); else ApData.setKey(id, U.str(b, "key")); }
        return prov;
    }

    /** ▶ Test: a tiny request ("Reply with OK"), kept as last_test {at, ok, ms, model, preview, error}. */
    static Map<String, Object> test(Map<String, Object> prov, String model) {
        String id = U.str(prov, "id");
        if (model.isBlank()) for (Map<String, Object> x : U.maps(prov.get("models"))) if (!U.truthy(x, "disabled")) { model = U.str(x, "id"); break; }
        if (model.isBlank()) throw new IllegalArgumentException("Add a model first (Models tab).");
        if (!ApData.local(prov) && !ApData.hasKey(id)) throw new IllegalArgumentException("Paste its key first.");
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            ApLlm.Answer a = ApRouter.callWithKeys(prov, model,
                    new ApLlm.Ask("", List.of(U.obj("role", "user", "text", "Reply with the word OK and nothing else.")), List.of(), 256), 60);
            ApRouter.learn(id + "/" + model, a.headers());
            res = U.obj("at", U.stamp(), "ok", true, "ms", System.currentTimeMillis() - t0, "model", model, "preview", U.cut(a.text(), 120), "tokens", a.tokensIn() + a.tokensOut());
        } catch (ApLlm.Fail f) {
            res = U.obj("at", U.stamp(), "ok", false, "ms", System.currentTimeMillis() - t0, "model", model, "status", (long) f.status, "error", ApRouter.reason(f) + (f.getMessage() == null ? "" : ": " + U.cut(f.getMessage(), 240)));
        }
        synchronized (ApData.LOCK) {
            List<Map<String, Object>> list = ApData.providers();
            for (Map<String, Object> x : list) if (U.str(x, "id").equals(id)) x.put("last_test", res);
            ApData.saveProviders(list);
        }
        return res;
    }

    // ------------------------------------------------------------ settings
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

    // ------------------------------------------------------------ chats
    private static Api.Resp chats(Api.Req q, List<String> p, Map<String, Object> b) throws IOException {
        String m = q.method();
        if (p.size() == 2 && m.equals("GET")) return Api.Resp.ok(U.obj("chats", ApChat.list(U.cut(String.valueOf(q.query().getOrDefault("q", "")), 200))));
        if (p.size() == 2 && m.equals("POST")) { ApChat.start(); return Api.Resp.ok(ApChat.out(ApOwnerActions.create(U.str(b, "text")), 0)); }
        Map<String, Object> c = ApChat.chat(p.get(2));
        if (c == null) return Api.Resp.err(404, "No chat " + p.get(2));
        ApChat.start();
        if (p.size() == 3 && m.equals("GET")) return Api.Resp.ok(ApChat.out(c, (long) parse(q.query().get("since"))));
        if (p.size() == 3 && m.equals("DELETE")) {
            if (U.str(c, "state").equals("working")) throw new IllegalStateException("Stop it first.");
            ApPageJobs.delete(c);
            return Api.Resp.ok(U.obj("chats", ApChat.list()));
        }
        if (p.size() == 4) switch (p.get(3)) {
            case "message" -> { ApOwnerActions.send(c, U.str(b, "text")); return Api.Resp.ok(ApChat.out(c, (long) U.num(b, "since"))); }
            case "stop" -> { ApOwnerActions.stop(c); return Api.Resp.ok(ApChat.out(c, (long) U.num(b, "since"))); }
            case "continue" -> { ApOwnerActions.cont(c); return Api.Resp.ok(ApChat.out(c, (long) U.num(b, "since"))); }
            case "answer" -> { ApOwnerActions.answer(c, U.str(b, "approval"), U.str(b, "how"), b.get("args"), U.str(b, "reason")); return Api.Resp.ok(ApChat.out(c, (long) U.num(b, "since"))); }
            case "pin" -> { c.put("pinned", U.truthy(b, "pinned")); ApChat.save(c); return Api.Resp.ok(U.obj("chats", ApChat.list())); }   // (2026-12-09) pinned: top of the list, can't be deleted
            case "rename" -> {
                String t = U.str(b, "title").strip();
                if (t.isEmpty() || t.length() > 80) throw new IllegalArgumentException("A name of 1 to 80 characters.");
                c.put("title", t); ApChat.save(c);
                return Api.Resp.ok(ApChat.out(c, (long) U.num(b, "since")));
            }
            case "revert" -> {
                if (U.str(c, "state").equals("working")) throw new IllegalStateException("Stop it first.");
                return Api.Resp.ok(U.obj("report", ApPageJobs.revert(c), "chat", ApChat.out(c, (long) U.num(b, "since"))));
            }
            default -> { /* below */ }
        }
        if (p.size() == 5 && p.get(3).equals("jobs") && m.equals("POST")) return Api.Resp.ok(U.obj("job", ApPageJobs.pageJob(c, p.get(4), b)));
        return Api.Resp.err(404, "No such route");
    }

    private static double parse(String s) { try { return s == null ? 0 : Double.parseDouble(s); } catch (NumberFormatException e) { return 0; } }
}
