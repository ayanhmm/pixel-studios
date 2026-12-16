package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ProviderService;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.addons.autopilot.llm.ApLlm;
import pixelstudios.addons.autopilot.llm.ApRouter;
import pixelstudios.addons.autopilot.llm.ApRouterNotes;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.http.Resp;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** Saving, removing and trying the owner's AI providers. */
public final class ProviderServiceImpl implements ProviderService {
    @Override public Resp save(Map<String, Object> body) {
        return Resp.ok(U.obj(AutopilotKeys.PROVIDER, AutopilotServiceImpl.providerOut(saveProvider(body)), Keys.STATE, AutopilotServiceImpl.stateMap()));
    }

    @Override public boolean has(String id) { return ApData.provider(id) != null; }

    @Override public Resp delete(String id) {
        List<Map<String, Object>> list = ApData.providers();
        list.removeIf(x -> U.str(x, Keys.ID).equals(id));
        ApData.saveProviders(list);
        ApData.setKey(id, "");
        return Resp.ok(AutopilotServiceImpl.stateMap());
    }

    /** The key: in, never out. */
    @Override public Resp key(String id, Map<String, Object> b) {
        if (b.containsKey(AutopilotKeys.REMOVE)) {   // one of several keys, by its number (1 = the first)
            ApData.removeKey(id, (int) U.num(b, AutopilotKeys.REMOVE) - 1);
        } else {
            String key = U.str(b, Keys.KEY);
            ProviderValidator.key(key);
            if (U.truthy(b, Keys.ADD)) ApData.addKey(id, key); else ApData.setKey(id, key);
        }
        return Resp.ok(U.obj(AutopilotKeys.HAS_KEY, ApData.hasKey(id), AutopilotKeys.KEY_COUNT, ApData.keyCount(id)));
    }

    static Map<String, Object> saveProvider(Map<String, Object> b) {
        ProviderValidator.Fields given = ProviderValidator.fields(b);
        List<Map<String, Object>> list = ApData.providers();
        String id = U.str(b, Keys.ID);
        Map<String, Object> prov = null;
        for (Map<String, Object> x : list) if (U.str(x, Keys.ID).equals(id)) prov = x;
        if (prov == null) {
            String base = U.slug(given.name(), "provider");
            id = base;
            for (int n = 2; ApData.provider(id) != null; n++) id = base + "-" + n;
            prov = U.obj(Keys.ID, id, Keys.ADDED, U.stamp());
            list.add(prov);
        }
        prov.put(Keys.NAME, given.name()); prov.put(Keys.STYLE, given.style()); prov.put(Keys.URL, given.url()); prov.put(Keys.PLAN, given.plan()); prov.put(AutopilotKeys.MEMORY, given.memory());
        prov.put(Keys.PRESET, U.str(b, Keys.PRESET)); prov.put(AutopilotKeys.KEYS_AT, U.cut(U.str(b, AutopilotKeys.KEYS_AT), 300));
        prov.put(AutopilotKeys.DISABLED, U.truthy(b, AutopilotKeys.DISABLED));
        prov.put(Keys.MODELS, given.models());
        if (b.containsKey(Keys.LAST_TEST)) prov.put(Keys.LAST_TEST, b.get(Keys.LAST_TEST));
        ApData.saveProviders(list);
        if (!U.str(b, Keys.KEY).isBlank()) { if (U.truthy(b, AutopilotKeys.ADD_KEY)) ApData.addKey(id, U.str(b, Keys.KEY)); else ApData.setKey(id, U.str(b, Keys.KEY)); }
        return prov;
    }

    /** Asking a provider (its model list, a Test) waits on the network: outside the lock, so chats keep going. */
    @Override public Resp ask(String providerId, String what, Map<String, Object> body) {
        Map<String, Object> prov;
        synchronized (ApData.LOCK) { prov = ApData.provider(providerId); }
        if (prov == null) return Resp.err(404, "No provider " + providerId);
        if (what.equals("test")) return Resp.ok(test(prov, U.str(body, Keys.MODEL)));
        try { return Resp.ok(U.obj(Keys.MODELS, ApLlm.models(U.str(prov, Keys.STYLE), U.str(prov, Keys.URL), ApData.key(U.str(prov, Keys.ID))))); }
        catch (ApLlm.Fail f) { return Resp.err(502, "The provider said: " + ApRouterNotes.reason(f) + (f.getMessage() == null ? "" : " — " + U.cut(f.getMessage(), 200))); }
    }

    /** ▶ Test: a tiny request ("Reply with OK"), kept as last_test {at, ok, ms, model, preview, error}. */
    static Map<String, Object> test(Map<String, Object> prov, String asked) {
        String id = U.str(prov, Keys.ID);
        String model = ProviderValidator.testModel(prov, asked);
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
}
