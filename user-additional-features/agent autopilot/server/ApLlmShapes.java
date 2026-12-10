package pixelstudios.addons.autopilot;

import pixelstudios.util.U;
import pixelstudios.util.Json;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Asking a model in each provider's own shape: OpenAI, Anthropic, Gemini. */
public final class ApLlmShapes {
    private ApLlmShapes() {}

    /** Anthropic's API version header (2026-10-21: no temperature, adaptive thinking by default). */
    static final String ANTHROPIC_VERSION = "2026-10-21";
    static ApLlm.Answer openai(String base, String key, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        List<Object> msgs = new ArrayList<>();
        if (!ask.system().isBlank()) msgs.add(U.obj("role", "system", "content", ask.system()));
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, "role");
            if (role.equals("tool")) { msgs.add(U.obj("role", "tool", "tool_call_id", U.str(m, "call_id"), "content", U.str(m, "text"))); continue; }
            if (role.equals("assistant")) {
                Map<String, Object> a = U.obj("role", "assistant", "content", U.str(m, "text").isEmpty() ? null : U.str(m, "text"));
                List<Object> calls = new ArrayList<>();
                for (Map<String, Object> c : U.maps(m.get("calls")))
                    calls.add(U.obj("id", U.str(c, "id"), "type", "function", "function", U.obj("name", U.str(c, "name"), "arguments", Json.write(U.map(c.get("args"))))));
                if (!calls.isEmpty()) a.put("tool_calls", calls);
                if (a.get("content") == null && calls.isEmpty()) a.put("content", "");
                msgs.add(a);
                continue;
            }
            List<Map<String, Object>> imgs = U.maps(m.get("images"));
            if (imgs.isEmpty()) { msgs.add(U.obj("role", "user", "content", U.str(m, "text"))); continue; }
            List<Object> parts = new ArrayList<>(List.of(U.obj("type", "text", "text", U.str(m, "text"))));
            for (Map<String, Object> i : imgs) parts.add(U.obj("type", "image_url", "image_url", U.obj("url", "data:" + U.str(i, "mime") + ";base64," + U.str(i, "b64"))));
            msgs.add(U.obj("role", "user", "content", parts));
        }
        Map<String, Object> body = U.obj("model", model, "messages", msgs, "max_tokens", (long) ask.maxTokens());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(U.obj("type", "function", "function", U.obj("name", U.str(t, "name"), "description", U.str(t, "description"), "parameters", t.get("schema"))));
            body.put("tools", tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        if (!key.isBlank()) h.put("Authorization", "Bearer " + key);
        ApLlm.Res r = ApLlm.post(ApLlm.trim(base) + "/chat/completions", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> msg = U.map(U.map(U.list(d.get("choices")).isEmpty() ? null : U.list(d.get("choices")).get(0)).get("message"));
        if (msg.isEmpty()) throw new ApLlm.Fail("provider", r.status(), "The answer had no message: " + U.cut(r.text(), 300), 0, r.headers());
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> c : U.maps(msg.get("tool_calls"))) {
            Map<String, Object> f = U.map(c.get("function"));
            calls.add(U.obj("id", U.str(c, "id").isEmpty() ? U.newId("call") : U.str(c, "id"), "name", U.str(f, "name"), "args", ApLlm.args(f.get("arguments"))));
        }
        Map<String, Object> usage = U.map(d.get("usage"));
        return new ApLlm.Answer(U.str(msg, "content"), calls, (long) U.num(usage, "prompt_tokens"), (long) U.num(usage, "completion_tokens"), null, r.headers());
    }
    static ApLlm.Answer anthropic(String base, String key, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        List<Map<String, Object>> msgs = new ArrayList<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, "role");
            Map<String, Object> block;
            List<Object> content = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                content.add(U.obj("type", "tool_result", "tool_use_id", U.str(m, "call_id"), "content", U.str(m, "text")));
            } else if (role.equals("assistant")) {
                List<Object> raw = U.list(m.get("raw"));
                if (!raw.isEmpty() && U.str(m, "raw_style").equals("anthropic") && U.str(m, "raw_model").equals(model)) content.addAll(raw);   // its own blocks, thinking included, unchanged
                else {
                    if (!U.str(m, "text").isEmpty()) content.add(U.obj("type", "text", "text", U.str(m, "text")));
                    for (Map<String, Object> c : U.maps(m.get("calls"))) content.add(U.obj("type", "tool_use", "id", U.str(c, "id"), "name", U.str(c, "name"), "input", U.map(c.get("args"))));
                }
                if (content.isEmpty()) content.add(U.obj("type", "text", "text", "…"));
            } else {
                for (Map<String, Object> i : U.maps(m.get("images"))) content.add(U.obj("type", "image", "source", U.obj("type", "base64", "media_type", U.str(i, "mime"), "data", U.str(i, "b64"))));
                content.add(U.obj("type", "text", "text", U.str(m, "text").isEmpty() ? "…" : U.str(m, "text")));
            }
            Map<String, Object> last = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
            if (last != null && U.str(last, "role").equals(role)) { U.list(last.get("content")).addAll(content); continue; }   // tool results of one turn go back in one message
            block = U.obj("role", role, "content", content);
            msgs.add(block);
        }
        Map<String, Object> body = U.obj("model", model, "max_tokens", (long) ask.maxTokens(), "messages", msgs, "cache_control", U.obj("type", "ephemeral"));
        if (!ask.system().isBlank()) body.put("system", ask.system());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(U.obj("name", U.str(t, "name"), "description", U.str(t, "description"), "input_schema", t.get("schema")));
            body.put("tools", tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-api-key", key);
        h.put("anthropic-version", ANTHROPIC_VERSION);
        ApLlm.Res r = ApLlm.post(ApLlm.trim(base) + "/messages", h, body, timeout);
        Map<String, Object> d = r.json();
        if (U.str(d, "stop_reason").equals("refusal")) throw new ApLlm.Fail("refused", r.status(), "The model declined this request.", 0, r.headers());
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> b : U.maps(d.get("content"))) {
            if (U.str(b, "type").equals("text")) { if (text.length() > 0) text.append("\n"); text.append(U.str(b, "text")); }
            if (U.str(b, "type").equals("tool_use")) calls.add(U.obj("id", U.str(b, "id"), "name", U.str(b, "name"), "args", U.map(b.get("input"))));
        }
        Map<String, Object> usage = U.map(d.get("usage"));
        long in = (long) (U.num(usage, "input_tokens") + U.num(usage, "cache_read_input_tokens") + U.num(usage, "cache_creation_input_tokens"));
        return new ApLlm.Answer(text.toString(), calls, in, (long) U.num(usage, "output_tokens"), U.list(d.get("content")), r.headers());
    }
    static ApLlm.Answer gemini(String base, String key, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, String> callNames = new LinkedHashMap<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, "role");
            List<Object> parts = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                parts.add(U.obj("functionResponse", U.obj("name", callNames.getOrDefault(U.str(m, "call_id"), U.str(m, "name")), "response", U.obj("result", U.str(m, "text")))));
            } else if (role.equals("assistant")) {
                role = "model";
                List<Object> raw = U.list(m.get("raw"));
                if (!raw.isEmpty() && U.str(m, "raw_style").equals("gemini") && U.str(m, "raw_model").equals(model)) parts.addAll(raw);   // its own parts (thought signatures kept)
                else {
                    if (!U.str(m, "text").isEmpty()) parts.add(U.obj("text", U.str(m, "text")));
                    // (2026-12-09, found testing: a chat that moved to a Gemini model mid-way was refused, "Function call is missing a
                    // thought_signature") calls another model made carry the placeholder signature Google documents for them
                    boolean first = true;
                    for (Map<String, Object> c : U.maps(m.get("calls"))) {
                        Map<String, Object> part = U.obj("functionCall", U.obj("name", U.str(c, "name"), "args", U.map(c.get("args"))));
                        if (first) part.put("thoughtSignature", "skip_thought_signature_validator");
                        first = false;
                        parts.add(part);
                    }
                }
                for (Map<String, Object> c : U.maps(m.get("calls"))) callNames.put(U.str(c, "id"), U.str(c, "name"));
                if (parts.isEmpty()) parts.add(U.obj("text", "…"));
            } else {
                for (Map<String, Object> i : U.maps(m.get("images"))) parts.add(U.obj("inlineData", U.obj("mimeType", U.str(i, "mime"), "data", U.str(i, "b64"))));
                parts.add(U.obj("text", U.str(m, "text").isEmpty() ? "…" : U.str(m, "text")));
            }
            Map<String, Object> last = contents.isEmpty() ? null : contents.get(contents.size() - 1);
            if (last != null && U.str(last, "role").equals(role)) { U.list(last.get("parts")).addAll(parts); continue; }
            contents.add(U.obj("role", role, "parts", parts));
        }
        Map<String, Object> body = U.obj("contents", contents, "generationConfig", U.obj("maxOutputTokens", (long) ask.maxTokens()));
        if (!ask.system().isBlank()) body.put("systemInstruction", U.obj("parts", List.of(U.obj("text", ask.system()))));
        if (!ask.tools().isEmpty()) {
            List<Object> fns = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) fns.add(U.obj("name", U.str(t, "name"), "description", U.str(t, "description"), "parameters", t.get("schema")));
            body.put("tools", List.of(U.obj("functionDeclarations", fns)));
        }
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-goog-api-key", key);
        ApLlm.Res r = ApLlm.post(ApLlm.trim(base) + "/models/" + model + ":generateContent", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> cand = U.map(U.list(d.get("candidates")).isEmpty() ? null : U.list(d.get("candidates")).get(0));
        if (cand.isEmpty()) throw new ApLlm.Fail(U.str(U.map(d.get("promptFeedback")), "blockReason").isEmpty() ? "provider" : "refused", r.status(), "No answer: " + U.cut(r.text(), 300), 0, r.headers());
        List<Object> parts = U.list(U.map(cand.get("content")).get("parts"));
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> p : U.maps(parts)) {
            if (p.get("text") instanceof String s && !U.truthy(p, "thought")) { if (text.length() > 0) text.append("\n"); text.append(s); }
            Map<String, Object> fc = U.map(p.get("functionCall"));
            if (!fc.isEmpty()) calls.add(U.obj("id", U.newId("call"), "name", U.str(fc, "name"), "args", U.map(fc.get("args"))));
        }
        Map<String, Object> usage = U.map(d.get("usageMetadata"));
        return new ApLlm.Answer(text.toString(), calls, (long) U.num(usage, "promptTokenCount"), (long) (U.num(usage, "candidatesTokenCount") + U.num(usage, "thoughtsTokenCount")), parts, r.headers());
    }
}
