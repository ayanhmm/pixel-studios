package pixelstudios.addons.onlinemodels;

import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * Cloudflare Workers AI (2027-01-01), as developers.cloudflare.com/workers-ai describes it: pictures from FLUX.1 [schnell] with
 * POST /accounts/{account}/ai/run/@cf/black-forest-labs/flux-1-schnell, a Bearer token, {prompt, steps} → {result: {image}}.
 * The account id is a field he types when connecting (it is in the address, so it isn't secret).
 */
final class CloudflareAsk {
    private CloudflareAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != pixelstudios.ai.ModelRole.IMAGE) return Answer.no(400, q.name() + " can't do that.");
        String account = q.field("account");
        if (!account.matches("[0-9a-f]{32}")) return Answer.no(400, "Cloudflare needs your account id: open the card's Settings and paste it (32 letters and numbers).");
        Map<String, Object> ask = q.ask();
        String prompt = Util.str(ask, Keys.PROMPT);
        if (prompt.length() > 2048) prompt = prompt.substring(0, 2048);
        try {
            Net.Res r = Calls.postJson(q.address() + "/accounts/" + account + "/ai/run/" + q.model(), Map.of("Authorization", "Bearer " + q.key()),
                    Util.obj(Keys.PROMPT, prompt, "steps", 4), q.timeout());
            if (r.status() != 200) return q.refused(r);
            String image = Util.str(Util.map(Calls.json(r).get("result")), Keys.IMAGE);
            return image.isEmpty() ? Answer.no(502, "Cloudflare answered without a picture.") : Answer.json(Util.obj(Keys.IMAGES, List.of(image)));
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Cloudflare answered in a way the studio can't read.");
        }
    }
}
