package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ProviderService;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.llm.AutopilotRouterNotes;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.connections.UsageNotes;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Saving, removing and trying the owner's AI providers. */
public final class ProviderServiceImpl implements ProviderService {
    @Override public Response save(Map<String, Object> body) {
        return Response.ok(Util.obj(AutopilotKeys.PROVIDER, AutopilotServiceImpl.providerOut(saveProvider(body)), Keys.STATE, AutopilotServiceImpl.stateMap()));
    }

    @Override public boolean has(String id) { return AutopilotData.provider(id) != null; }

    @Override public Response delete(String id) {
        List<Map<String, Object>> list = AutopilotData.providers();
        list.removeIf(x -> Util.str(x, Keys.ID).equals(id));
        AutopilotData.saveProviders(list);
        AutopilotData.setKey(id, "");
        return Response.ok(AutopilotServiceImpl.stateMap());
    }

    /** The key: in, never out. */
    @Override public Response key(String id, Map<String, Object> b) {
        if (b.containsKey(AutopilotKeys.REMOVE)) {   // one of several keys, by its number (1 = the first)
            AutopilotData.removeKey(id, (int) Util.num(b, AutopilotKeys.REMOVE) - 1);
        } else {
            String key = Util.str(b, Keys.KEY);
            ProviderValidator.key(key);
            if (Util.truthy(b, Keys.ADD)) AutopilotData.addKey(id, key); else AutopilotData.setKey(id, key);
        }
        return Response.ok(Util.obj(AutopilotKeys.HAS_KEY, AutopilotData.hasKey(id), AutopilotKeys.KEY_COUNT, AutopilotData.keyCount(id)));
    }

    @Override public Response notes(String id, Map<String, Object> b) {
        String bad = UsageNotes.error(b);
        if (bad != null) return Response.err(400, bad);
        List<Map<String, Object>> list = AutopilotData.providers();
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> x : list) if (Util.str(x, Keys.ID).equals(id)) {
            UsageNotes.keep(x, b, AutopilotServiceImpl.builtInNotes(x));
            UsageNotes.addOut(out, x.get(ConnectionKeys.USAGE_NOTES), AutopilotServiceImpl.builtInNotes(x));
        }
        AutopilotData.saveProviders(list);
        return Response.ok(out);
    }

    static Map<String, Object> saveProvider(Map<String, Object> b) {
        if (b.containsKey(ConnectionKeys.USAGE_NOTES) && UsageNotes.error(b) != null) throw new IllegalArgumentException(UsageNotes.error(b));
        ProviderValidator.Fields given = ProviderValidator.fields(b);
        List<Map<String, Object>> list = AutopilotData.providers();
        String id = Util.str(b, Keys.ID);
        Map<String, Object> prov = null;
        for (Map<String, Object> x : list) if (Util.str(x, Keys.ID).equals(id)) prov = x;
        if (prov == null) {
            String base = Util.slug(given.name(), "provider");
            id = base;
            for (int n = 2; AutopilotData.provider(id) != null; n++) id = base + "-" + n;
            prov = Util.obj(Keys.ID, id, Keys.ADDED, Util.stamp());
            list.add(prov);
        }
        prov.put(Keys.NAME, given.name()); prov.put(Keys.STYLE, given.style()); prov.put(Keys.URL, given.url()); prov.put(Keys.PLAN, given.plan()); prov.put(AutopilotKeys.MEMORY, given.memory());
        prov.put(Keys.PRESET, Util.str(b, Keys.PRESET)); prov.put(AutopilotKeys.KEYS_AT, Util.cut(Util.str(b, AutopilotKeys.KEYS_AT), 300));
        prov.put(AutopilotKeys.DISABLED, Util.truthy(b, AutopilotKeys.DISABLED));
        prov.put(Keys.MODELS, given.models());
        if (b.containsKey(ConnectionKeys.USAGE_NOTES)) UsageNotes.keep(prov, b, AutopilotServiceImpl.builtInNotes(prov));
        if (b.containsKey(Keys.LAST_TEST)) prov.put(Keys.LAST_TEST, b.get(Keys.LAST_TEST));
        AutopilotData.saveProviders(list);
        if (!Util.str(b, Keys.KEY).isBlank()) { if (Util.truthy(b, AutopilotKeys.ADD_KEY)) AutopilotData.addKey(id, Util.str(b, Keys.KEY)); else AutopilotData.setKey(id, Util.str(b, Keys.KEY)); }
        return prov;
    }

    /** Asking a provider (its model list, a Test) waits on the network: outside the lock, so chats keep going. */
    @Override public Response ask(String providerId, String what, Map<String, Object> body) {
        Map<String, Object> prov;
        synchronized (AutopilotData.LOCK) { prov = AutopilotData.provider(providerId); }
        if (prov == null) return Response.err(404, "No provider " + providerId);
        if (what.equals("test")) return Response.ok(test(prov, Util.str(body, Keys.MODEL)));
        try { return Response.ok(Util.obj(Keys.MODELS, AutopilotLlm.models(Util.str(prov, Keys.STYLE), Util.str(prov, Keys.URL), AutopilotData.key(Util.str(prov, Keys.ID))))); }
        catch (AutopilotLlm.Fail f) { return Response.err(502, "The provider said: " + AutopilotRouterNotes.reason(f) + (f.getMessage() == null ? "" : " — " + Util.cut(f.getMessage(), 200))); }
    }

    /** ▶ Test: a tiny request ("Reply with OK"), kept as last_test {at, ok, ms, model, preview, error}. */
    static Map<String, Object> test(Map<String, Object> prov, String asked) {
        String id = Util.str(prov, Keys.ID);
        String model = ProviderValidator.testModel(prov, asked);
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            AutopilotLlm.Answer a = AutopilotRouter.callWithKeys(prov, model,
                    new AutopilotLlm.Ask("", List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, "Reply with the word OK and nothing else.")), List.of(), 256), 60);
            AutopilotRouterNotes.learn(id + "/" + model, a.headers());
            res = Util.obj(Keys.AT, Util.stamp(), Keys.OK, true, Keys.MS, System.currentTimeMillis() - t0, Keys.MODEL, model, Keys.PREVIEW, Util.cut(a.text(), 120), AutopilotKeys.TOKENS, a.tokensIn() + a.tokensOut());
        } catch (AutopilotLlm.Fail f) {
            res = Util.obj(Keys.AT, Util.stamp(), Keys.OK, false, Keys.MS, System.currentTimeMillis() - t0, Keys.MODEL, model, Keys.STATUS, (long) f.status, Keys.ERROR, AutopilotRouterNotes.reason(f) + (f.getMessage() == null ? "" : ": " + Util.cut(f.getMessage(), 240)));
        }
        synchronized (AutopilotData.LOCK) {
            List<Map<String, Object>> list = AutopilotData.providers();
            for (Map<String, Object> x : list) if (Util.str(x, Keys.ID).equals(id)) x.put(Keys.LAST_TEST, res);
            AutopilotData.saveProviders(list);
        }
        return res;
    }
}
