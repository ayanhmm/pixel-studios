package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Voyage AI's multimodal embeddings (2027-01-01), as docs.voyageai.com describes it: POST /v1/multimodalembeddings
 * {model, inputs: [{content: [{type: text, text}]}], input_type} → data[].embedding. The Bearer token and the answer's shape
 * are those of Voyage's other endpoints: the multimodal page didn't show them.
 */
final class VoyageAsk {
    private VoyageAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.EMBEDDER) return Answer.no(400, q.name() + " can't do that.");
        List<Object> inputs = new ArrayList<>();
        for (Object t : Util.list(q.ask().get("texts"))) inputs.add(Util.obj("content", List.of(Util.obj(Keys.TYPE, "text", Keys.TEXT, String.valueOf(t)))));
        try {
            Net.Res r = Calls.postJson(q.address() + "/v1/multimodalembeddings", Map.of("Authorization", "Bearer " + q.key()),
                    Util.obj(Keys.MODEL, q.model(), "inputs", inputs, "input_type", "document"), q.timeout());
            if (r.status() != 200) return q.refused(r);
            List<Object> vectors = new ArrayList<>();
            for (Map<String, Object> d : Util.maps(Calls.json(r).get("data"))) vectors.add(d.get("embedding"));
            return vectors.isEmpty() ? Answer.no(502, "Voyage answered without numbers.") : Answer.json(Util.obj("vectors", vectors));
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Voyage answered in a way the studio can't read.");
        }
    }
}
