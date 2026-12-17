package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * One call that uses the provider's memory when the provider is set to "explicit" (2026-12-16, owner): the chat's standing
 * instructions and tools are saved once as a Gemini cached content, kept as a record in the chat, and later calls send only
 * the handle plus the history. Our own history stays the source of truth: a record that is missing, expired, out of date
 * (instructions or tools changed, another key) or dead on the provider's side only means the full request is sent.
 */
final class AutopilotRemembered {
    private AutopilotRemembered() {}

    private static boolean explicit(AutopilotRouter.Pick p, Map<String, Object> mem) {
        return mem != null && AutopilotMemory.mode(p.provider(), p.model()).equals("explicit");
    }

    /** The key the copy is made with and used with (a copy belongs to its key's project): the first in turn. */
    private static String key(String prov) {
        List<Integer> order = AutopilotData.keyOrder(prov);
        return order.size() <= 1 ? AutopilotData.key(prov) : AutopilotData.keyList(prov).get(order.get(0));
    }

    private static String fp(AutopilotRouter.Pick p, AutopilotLlm.Ask ask) {
        return AutopilotMemory.fingerprint(Util.str(p.model(), Keys.ID) + "|" + key(Util.str(p.provider(), Keys.ID)), ask);
    }

    /** The live record this call would use, or null (also when the provider isn't in explicit mode or refused a copy). */
    static Map<String, Object> record(AutopilotRouter.Pick p, String job, AutopilotLlm.Ask ask, Map<String, Object> mem) {
        return explicit(p, mem) ? AutopilotMemory.live(mem, p.pm(), job, fp(p, ask)) : null;
    }

    static AutopilotLlm.Answer call(AutopilotRouter.Pick p, String job, AutopilotLlm.Ask ask, Map<String, Object> mem, int timeout) throws AutopilotLlm.Fail {
        Map<String, Object> pv = p.provider();
        String model = Util.str(p.model(), Keys.ID), prov = Util.str(pv, Keys.ID), url = Util.str(pv, Keys.URL);
        if (!explicit(p, mem) || AutopilotMemory.denied(mem, p.pm(), job)) return AutopilotRouter.callWithKeys(pv, model, ask, timeout);
        AutopilotMemory.Values cfg = AutopilotMemory.config();
        String key = key(prov), fp = fp(p, ask);
        Map<String, Object> rec = AutopilotMemory.live(mem, p.pm(), job, fp);
        String handle;
        if (rec != null) handle = Util.str(rec, "handle");
        else {
            try {
                AutopilotGeminiCache.Made made = AutopilotGeminiCache.create(url, key, model, ask, cfg.ttlSeconds());
                AutopilotMemory.remember(mem, p.pm(), job, made.name(), made.expires(), fp);
                handle = made.name();
            } catch (AutopilotLlm.Fail f0) {
                AutopilotLlm.Fail f = AutopilotLlm.clean(f0, key);
                if (List.of("stopped", "limit", "auth", "network", "provider").contains(f.kind)) throw f;
                AutopilotMemory.deny(mem, p.pm(), job, cfg.deniedSeconds());   // not offered for this model or plan, or the block is too small: don't ask again for a while
                return AutopilotRouter.callWithKeys(pv, model, ask, timeout);
            }
        }
        try {
            return AutopilotLlm.call(Util.str(pv, Keys.STYLE), url, key, model, ask.withCached(handle), timeout);
        } catch (AutopilotLlm.Fail f) {
            if (AutopilotGeminiCache.gone(f)) { AutopilotMemory.drop(mem, p.pm(), job); return AutopilotRouter.callWithKeys(pv, model, ask, timeout); }   // a dead handle: the full request, unnoticed
            if ((f.kind.equals("limit") || f.kind.equals("auth")) && AutopilotData.keyOrder(prov).size() > 1) return AutopilotRouter.callWithKeys(pv, model, ask, timeout);   // the next key
            throw f;
        }
    }
}
