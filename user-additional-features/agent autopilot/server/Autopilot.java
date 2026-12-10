package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.autopilot.chat.ApOwnerActions;
import pixelstudios.addons.autopilot.chat.ApPageJobs;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import pixelstudios.addons.AddOns;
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
                out.add(U.obj(Keys.ID, U.slug(p[0], "provider"), Keys.NAME, p[0], Keys.STYLE, p[1], Keys.URL, p[2], Keys.PLAN, PLANS.contains(p[3]) ? p[3] : "free + paid", AutopilotKeys.KEYS_AT, p.length > 4 ? p[4] : ""));
            }
        } catch (IOException e) { System.err.println("Auto-pilot presets: " + e.getMessage()); }
        return out;
    }

    /** A provider as the page sees it: no key, only whether one is saved. */
    static Map<String, Object> providerOut(Map<String, Object> p) {
        Map<String, Object> o = new LinkedHashMap<>(p);
        o.put(AutopilotKeys.HAS_KEY, ApData.hasKey(U.str(p, Keys.ID)));
        o.put(AutopilotKeys.KEY_COUNT, ApData.keyCount(U.str(p, Keys.ID)));   // how many, never the keys
        o.put(Keys.LOCAL, ApData.local(p));
        return o;
    }

    static Map<String, Object> state() {
        Map<String, Object> s = ApData.settings();
        List<Object> providers = new ArrayList<>();
        for (Map<String, Object> p : ApData.providers()) providers.add(providerOut(p));
        List<Object> tools = new ArrayList<>();
        for (ApTools.Tool t : ApToolOffering.tools()) tools.add(U.obj(Keys.NAME, t.name(), Keys.GROUP, t.group(), Keys.DESCRIPTION, t.description(), Keys.MODE, ApToolOffering.mode(s, t)));
        // (2026-12-09) every group, and whether its folder (user-accessible-functionalities/…) is installed
        List<Object> groups = new ArrayList<>();
        java.util.Set<String> have = ApToolOffering.installed();
        for (ApTools.Group g : ApTools.GROUPS) groups.add(U.obj(Keys.ID, g.id(), Keys.NAME, g.name(), Keys.DEFAULT, g.mode(), Keys.WHAT, g.what(), AutopilotKeys.INSTALLED, have.contains(g.id())));
        List<Object> jobs = new ArrayList<>();
        ApData.JOB_NAMES.forEach((k, v) -> jobs.add(U.obj(Keys.ID, k, Keys.NAME, v)));
        List<Object> models = new ArrayList<>();
        for (ApRouter.Pick p : ApRouter.allPicks()) models.add(U.obj(AutopilotKeys.PM, p.pm(), Keys.LABEL, ApRouter.label(p), AutopilotKeys.PAID, p.paid(), Keys.LOCAL, ApData.local(p.provider()),
                AutopilotKeys.VISION, U.truthy(p.model(), AutopilotKeys.VISION), AutopilotKeys.TOOLS, !p.model().containsKey(AutopilotKeys.TOOLS) || U.truthy(p.model(), AutopilotKeys.TOOLS), AutopilotKeys.READY, ApData.local(p.provider()) || ApData.hasKey(U.str(p.provider(), Keys.ID))));
        return U.obj(Keys.SETTINGS, s, AutopilotKeys.PROVIDERS, providers, Keys.PRESETS, presets(), AutopilotKeys.TOOLS, tools, AutopilotKeys.GROUPS, groups, Keys.JOBS, jobs, AutopilotKeys.HIDDEN_PAGE, ApPageRunner.status(), Keys.MODELS, models,
                AutopilotKeys.CHATS, ApChat.list(), AutopilotKeys.RUNNING, ApChat.running, AutopilotKeys.PAGE_JOBS, ApPageJobs.waitingJobs(),
                AutopilotKeys.TODAY, U.obj(AutopilotKeys.TOKENS, ApData.tokensToday(), AutopilotKeys.COST, ApData.spentToday()), Keys.DATA, ApData.dir().toString(), AutopilotKeys.RULES, ApData.rules());
    }

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("autopilot")) return null;
        try {
            // asking a provider (its model list, a Test) waits on the network: outside the lock, so chats keep going
            if (p.size() == 4 && p.get(1).equals("providers") && q.method().equals("POST") && List.of("models", "test").contains(p.get(3))) {
                Map<String, Object> prov;
                synchronized (ApData.LOCK) { prov = ApData.provider(p.get(2)); }
                if (prov == null) return Resp.err(404, "No provider " + p.get(2));
                if (p.get(3).equals("test")) return Resp.ok(test(prov, U.str(q.body(), Keys.MODEL)));
                try { return Resp.ok(U.obj(Keys.MODELS, ApLlm.models(U.str(prov, Keys.STYLE), U.str(prov, Keys.URL), ApData.key(U.str(prov, Keys.ID))))); }
                catch (ApLlm.Fail f) { return Resp.err(502, "The provider said: " + ApRouterNotes.reason(f) + (f.getMessage() == null ? "" : " — " + U.cut(f.getMessage(), 200))); }
            }
            synchronized (ApData.LOCK) { return routeLocked(q, p); }
        } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); }
        catch (IllegalStateException e) { return Resp.err(409, e.getMessage()); }
        catch (IOException e) { return Resp.err(500, e.getMessage()); }
    }

    private static Resp routeLocked(Req q, List<String> p) throws IOException {
        String m = q.method();
        Map<String, Object> b = q.body();
        if (p.size() == 1 && m.equals("GET")) return Resp.ok(state());
        String what = p.get(1);
        if (what.equals("providers")) return providers(q, p, b);
        if (what.equals("settings") && p.size() == 2 && m.equals("POST")) { ApSettings.saveSettings(b); return Resp.ok(state()); }
        if (what.equals("usage") && p.size() == 2 && m.equals("GET")) return Resp.ok(U.obj(AutopilotKeys.TODAY, ApData.usageToday(), AutopilotKeys.OUTLOOK, ApRouterNotes.outlook(), AutopilotKeys.DAYS, U.map(ApData.read("usage.json").get(AutopilotKeys.DAYS)), AutopilotKeys.CURRENCY, U.str(ApData.settings(), AutopilotKeys.CURRENCY)));
        if (what.equals("jobs") && p.size() == 2 && m.equals("GET")) { if ("1".equals(q.query().get(AutopilotKeys.RUNNER))) ApPageRunner.polled(); return Resp.ok(U.obj(Keys.JOBS, ApPageJobs.waitingJobs())); }
        if (what.equals("chats")) return chats(q, p, b);
        return Resp.err(404, "No route " + m + " /api/" + String.join("/", p));
    }

    // ------------------------------------------------------------ providers
    private static Resp providers(Req q, List<String> p, Map<String, Object> b) {
        String m = q.method();
        if (p.size() == 2 && m.equals("POST")) return Resp.ok(U.obj(AutopilotKeys.PROVIDER, providerOut(saveProvider(b)), Keys.STATE, state()));
        if (p.size() < 3) return Resp.err(404, "No such route");
        Map<String, Object> prov = ApData.provider(p.get(2));
        if (prov == null) return Resp.err(404, "No provider " + p.get(2));
        String id = U.str(prov, Keys.ID);
        if (p.size() == 3 && m.equals("DELETE")) {
            List<Map<String, Object>> list = ApData.providers();
            list.removeIf(x -> U.str(x, Keys.ID).equals(id));
            ApData.saveProviders(list);
            ApData.setKey(id, "");
            return Resp.ok(state());
        }
        if (p.size() == 4 && p.get(3).equals("key") && m.equals("POST")) {   // the key: in, never out
            if (b.containsKey(AutopilotKeys.REMOVE)) {   // one of several keys, by its number (1 = the first)
                ApData.removeKey(id, (int) U.num(b, AutopilotKeys.REMOVE) - 1);
                return Resp.ok(U.obj(AutopilotKeys.HAS_KEY, ApData.hasKey(id), AutopilotKeys.KEY_COUNT, ApData.keyCount(id)));
            }
            String key = U.str(b, Keys.KEY);
            if (key.length() > 400 || key.matches(".*\\s.*\\s.*")) throw new IllegalArgumentException("That doesn't look like a key.");
            if (U.truthy(b, Keys.ADD)) ApData.addKey(id, key); else ApData.setKey(id, key);
            return Resp.ok(U.obj(AutopilotKeys.HAS_KEY, ApData.hasKey(id), AutopilotKeys.KEY_COUNT, ApData.keyCount(id)));
        }
        return Resp.err(404, "No such route");
    }

    static Map<String, Object> saveProvider(Map<String, Object> b) {
        String name = U.str(b, Keys.NAME).strip(), style = U.str(b, Keys.STYLE), url = U.str(b, Keys.URL).strip().replaceAll("/+$", ""), plan = U.str(b, Keys.PLAN);
        if (name.isEmpty() || name.length() > 60) throw new IllegalArgumentException("Give it a name (up to 60 characters).");
        if (!STYLES.contains(style)) throw new IllegalArgumentException("API style must be openai, anthropic or gemini.");
        if (!PLANS.contains(plan)) plan = "free + paid";
        Map<String, Object> probe = U.obj(Keys.URL, url);
        if (!url.matches("https?://[^\\s]+") || (!ApData.loopback(url) && !url.startsWith("https://"))) throw new IllegalArgumentException("The address must start with https:// (http:// only for this Mac).");
        if (ApData.local(probe)) plan = "local";
        List<Object> models = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Map<String, Object> x : U.maps(b.get(Keys.MODELS))) {
            String mid = U.str(x, Keys.ID).strip();
            if (mid.isEmpty() || mid.length() > 200 || !seen.add(mid)) continue;
            Map<String, Object> mo = U.obj(Keys.ID, mid, Keys.LABEL, U.cut(U.str(x, Keys.LABEL).strip(), 60), AutopilotKeys.VISION, U.truthy(x, AutopilotKeys.VISION), AutopilotKeys.TOOLS, !x.containsKey(AutopilotKeys.TOOLS) || U.truthy(x, AutopilotKeys.TOOLS),
                    AutopilotKeys.DISABLED, U.truthy(x, AutopilotKeys.DISABLED), AutopilotKeys.PAID, U.truthy(x, AutopilotKeys.PAID));
            for (String k : List.of("context", "rpd", "price_in", "price_out")) { double v = U.num(x, k); if (v < 0 || v > 1e9) throw new IllegalArgumentException(k + " must be 0 or more."); if (v > 0) mo.put(k, k.startsWith("price") ? v : (Object) (long) v); }
            models.add(mo);
            if (models.size() >= 1000) break;   // (2026-12-09) FreeLLMAPI lists 326; "Add all" kept only 200
        }
        List<Map<String, Object>> list = ApData.providers();
        String id = U.str(b, Keys.ID);
        Map<String, Object> prov = null;
        for (Map<String, Object> x : list) if (U.str(x, Keys.ID).equals(id)) prov = x;
        if (prov == null) {
            String base = U.slug(name, "provider");
            id = base;
            for (int n = 2; ApData.provider(id) != null; n++) id = base + "-" + n;
            prov = U.obj(Keys.ID, id, Keys.ADDED, U.stamp());
            list.add(prov);
        }
        prov.put(Keys.NAME, name); prov.put(Keys.STYLE, style); prov.put(Keys.URL, url); prov.put(Keys.PLAN, plan);
        prov.put(Keys.PRESET, U.str(b, Keys.PRESET)); prov.put(AutopilotKeys.KEYS_AT, U.cut(U.str(b, AutopilotKeys.KEYS_AT), 300));
        prov.put(AutopilotKeys.DISABLED, U.truthy(b, AutopilotKeys.DISABLED));
        prov.put(Keys.MODELS, models);
        if (b.containsKey(Keys.LAST_TEST)) prov.put(Keys.LAST_TEST, b.get(Keys.LAST_TEST));
        ApData.saveProviders(list);
        if (!U.str(b, Keys.KEY).isBlank()) { if (U.truthy(b, AutopilotKeys.ADD_KEY)) ApData.addKey(id, U.str(b, Keys.KEY)); else ApData.setKey(id, U.str(b, Keys.KEY)); }
        return prov;
    }

    /** ▶ Test: a tiny request ("Reply with OK"), kept as last_test {at, ok, ms, model, preview, error}. */
    static Map<String, Object> test(Map<String, Object> prov, String model) {
        String id = U.str(prov, Keys.ID);
        if (model.isBlank()) for (Map<String, Object> x : U.maps(prov.get(Keys.MODELS))) if (!U.truthy(x, AutopilotKeys.DISABLED)) { model = U.str(x, Keys.ID); break; }
        if (model.isBlank()) throw new IllegalArgumentException("Add a model first (Models tab).");
        if (!ApData.local(prov) && !ApData.hasKey(id)) throw new IllegalArgumentException("Paste its key first.");
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            ApLlm.Answer a = ApRouter.callWithKeys(prov, model,
                    new ApLlm.Ask("", List.of(U.obj(Keys.ROLE, "user", Keys.TEXT, "Reply with the word OK and nothing else.")), List.of(), 256), 60);
            ApRouterNotes.learn(id + "/" + model, a.headers());
            res = U.obj(Keys.AT, U.stamp(), Keys.OK, true, Keys.MS, System.currentTimeMillis() - t0, Keys.MODEL, model, Keys.PREVIEW, U.cut(a.text(), 120), AutopilotKeys.TOKENS, a.tokensIn() + a.tokensOut());
        } catch (ApLlm.Fail f) {
            res = U.obj(Keys.AT, U.stamp(), Keys.OK, false, Keys.MS, System.currentTimeMillis() - t0, Keys.MODEL, model, Keys.STATUS, (long) f.status, Keys.ERROR, ApRouterNotes.reason(f) + (f.getMessage() == null ? "" : ": " + U.cut(f.getMessage(), 240)));
        }
        synchronized (ApData.LOCK) {
            List<Map<String, Object>> list = ApData.providers();
            for (Map<String, Object> x : list) if (U.str(x, Keys.ID).equals(id)) x.put(Keys.LAST_TEST, res);
            ApData.saveProviders(list);
        }
        return res;
    }

    // ------------------------------------------------------------ settings

    // ------------------------------------------------------------ chats
    private static Resp chats(Req q, List<String> p, Map<String, Object> b) throws IOException {
        String m = q.method();
        if (p.size() == 2 && m.equals("GET")) return Resp.ok(U.obj(AutopilotKeys.CHATS, ApChat.list(U.cut(String.valueOf(q.query().getOrDefault(Keys.Q, "")), 200))));
        if (p.size() == 2 && m.equals("POST")) { ApChat.start(); return Resp.ok(ApChat.out(ApOwnerActions.create(U.str(b, Keys.TEXT)), 0)); }
        Map<String, Object> c = ApChat.chat(p.get(2));
        if (c == null) return Resp.err(404, "No chat " + p.get(2));
        ApChat.start();
        if (p.size() == 3 && m.equals("GET")) return Resp.ok(ApChat.out(c, (long) parse(q.query().get(Keys.SINCE))));
        if (p.size() == 3 && m.equals("DELETE")) {
            if (U.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
            ApPageJobs.delete(c);
            return Resp.ok(U.obj(AutopilotKeys.CHATS, ApChat.list()));
        }
        if (p.size() == 4) switch (p.get(3)) {
            case "message" -> { ApOwnerActions.send(c, U.str(b, Keys.TEXT)); return Resp.ok(ApChat.out(c, (long) U.num(b, Keys.SINCE))); }
            case "stop" -> { ApOwnerActions.stop(c); return Resp.ok(ApChat.out(c, (long) U.num(b, Keys.SINCE))); }
            case "continue" -> { ApOwnerActions.cont(c); return Resp.ok(ApChat.out(c, (long) U.num(b, Keys.SINCE))); }
            case "answer" -> { ApOwnerActions.answer(c, U.str(b, AutopilotKeys.APPROVAL), U.str(b, AutopilotKeys.HOW), b.get(AutopilotKeys.ARGS), U.str(b, AutopilotKeys.REASON)); return Resp.ok(ApChat.out(c, (long) U.num(b, Keys.SINCE))); }
            case "pin" -> { c.put(Keys.PINNED, U.truthy(b, Keys.PINNED)); ApChat.save(c); return Resp.ok(U.obj(AutopilotKeys.CHATS, ApChat.list())); }   // (2026-12-09) pinned: top of the list, can't be deleted
            case "rename" -> {
                String t = U.str(b, Keys.TITLE).strip();
                if (t.isEmpty() || t.length() > 80) throw new IllegalArgumentException("A name of 1 to 80 characters.");
                c.put(Keys.TITLE, t); ApChat.save(c);
                return Resp.ok(ApChat.out(c, (long) U.num(b, Keys.SINCE)));
            }
            case "revert" -> {
                if (U.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
                return Resp.ok(U.obj(AutopilotKeys.REPORT, ApPageJobs.revert(c), AutopilotKeys.CHAT, ApChat.out(c, (long) U.num(b, Keys.SINCE))));
            }
            default -> { /* below */ }
        }
        if (p.size() == 5 && p.get(3).equals("jobs") && m.equals("POST")) return Resp.ok(U.obj(AutopilotKeys.JOB, ApPageJobs.pageJob(c, p.get(4), b)));
        return Resp.err(404, "No such route");
    }

    private static double parse(String s) { try { return s == null ? 0 : Double.parseDouble(s); } catch (NumberFormatException e) { return 0; } }
}
