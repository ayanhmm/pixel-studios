package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/**
 * One call that uses the provider's memory when the provider is set to "explicit" (2026-12-16, owner): the chat's standing
 * instructions and tools are saved once as a Gemini cached content, kept as a record in the chat, and later calls send only
 * the handle plus the history. Our own history stays the source of truth: a record that is missing, expired, out of date
 * (instructions or tools changed, another key) or dead on the provider's side only means the full request is sent.
 */
final class ApRemembered {
    private ApRemembered() {}

    private static boolean explicit(ApRouter.Pick p, Map<String, Object> mem) {
        return mem != null && ApMemory.mode(p.provider(), p.model()).equals("explicit");
    }

    /** The key the copy is made with and used with (a copy belongs to its key's project): the first in turn. */
    private static String key(String prov) {
        List<Integer> order = ApData.keyOrder(prov);
        return order.size() <= 1 ? ApData.key(prov) : ApData.keyList(prov).get(order.get(0));
    }

    private static String fp(ApRouter.Pick p, ApLlm.Ask ask) {
        return ApMemory.fingerprint(U.str(p.model(), Keys.ID) + "|" + key(U.str(p.provider(), Keys.ID)), ask);
    }

    /** The live record this call would use, or null (also when the provider isn't in explicit mode or refused a copy). */
    static Map<String, Object> record(ApRouter.Pick p, String job, ApLlm.Ask ask, Map<String, Object> mem) {
        return explicit(p, mem) ? ApMemory.live(mem, p.pm(), job, fp(p, ask)) : null;
    }

    static ApLlm.Answer call(ApRouter.Pick p, String job, ApLlm.Ask ask, Map<String, Object> mem, int timeout) throws ApLlm.Fail {
        Map<String, Object> pv = p.provider();
        String model = U.str(p.model(), Keys.ID), prov = U.str(pv, Keys.ID), url = U.str(pv, Keys.URL);
        if (!explicit(p, mem) || ApMemory.denied(mem, p.pm(), job)) return ApRouter.callWithKeys(pv, model, ask, timeout);
        ApMemory.Values cfg = ApMemory.config();
        String key = key(prov), fp = fp(p, ask);
        Map<String, Object> rec = ApMemory.live(mem, p.pm(), job, fp);
        String handle;
        if (rec != null) handle = U.str(rec, "handle");
        else {
            try {
                ApGeminiCache.Made made = ApGeminiCache.create(url, key, model, ask, cfg.ttlSeconds());
                ApMemory.remember(mem, p.pm(), job, made.name(), made.expires(), fp);
                handle = made.name();
            } catch (ApLlm.Fail f0) {
                ApLlm.Fail f = ApLlm.clean(f0, key);
                if (List.of("stopped", "limit", "auth", "network", "provider").contains(f.kind)) throw f;
                ApMemory.deny(mem, p.pm(), job, cfg.deniedSeconds());   // not offered for this model or plan, or the block is too small: don't ask again for a while
                return ApRouter.callWithKeys(pv, model, ask, timeout);
            }
        }
        try {
            return ApLlm.call(U.str(pv, Keys.STYLE), url, key, model, ask.withCached(handle), timeout);
        } catch (ApLlm.Fail f) {
            if (ApGeminiCache.gone(f)) { ApMemory.drop(mem, p.pm(), job); return ApRouter.callWithKeys(pv, model, ask, timeout); }   // a dead handle: the full request, unnoticed
            if ((f.kind.equals("limit") || f.kind.equals("auth")) && ApData.keyOrder(prov).size() > 1) return ApRouter.callWithKeys(pv, model, ask, timeout);   // the next key
            throw f;
        }
    }
}
