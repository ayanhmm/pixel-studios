package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.util.Json;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Asking a model in each provider's own shape: OpenAI, Anthropic, Gemini. */
final class ApLlmShapes {
    private ApLlmShapes() {}

    /** Anthropic's API version header (2026-10-21: no temperature, adaptive thinking by default). */
    static final String ANTHROPIC_VERSION = "2026-10-21";
    static ApLlm.Answer openai(String base, String key, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        List<Object> msgs = new ArrayList<>();
        if (!ask.system().isBlank()) msgs.add(U.obj(Keys.ROLE, "system", AutopilotKeys.CONTENT, ask.system()));
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, Keys.ROLE);
            if (role.equals("tool")) { msgs.add(U.obj(Keys.ROLE, "tool", AutopilotKeys.TOOL_CALL_ID, U.str(m, AutopilotKeys.CALL_ID), AutopilotKeys.CONTENT, U.str(m, Keys.TEXT))); continue; }
            if (role.equals("assistant")) {
                Map<String, Object> a = U.obj(Keys.ROLE, "assistant", AutopilotKeys.CONTENT, U.str(m, Keys.TEXT).isEmpty() ? null : U.str(m, Keys.TEXT));
                List<Object> calls = new ArrayList<>();
                for (Map<String, Object> c : U.maps(m.get(AutopilotKeys.CALLS)))
                    calls.add(U.obj(Keys.ID, U.str(c, Keys.ID), Keys.TYPE, "function", AutopilotKeys.FUNCTION, U.obj(Keys.NAME, U.str(c, Keys.NAME), AutopilotKeys.ARGUMENTS, Json.write(U.map(c.get(AutopilotKeys.ARGS))))));
                if (!calls.isEmpty()) a.put(AutopilotKeys.TOOL_CALLS, calls);
                if (a.get(AutopilotKeys.CONTENT) == null && calls.isEmpty()) a.put(AutopilotKeys.CONTENT, "");
                msgs.add(a);
                continue;
            }
            List<Map<String, Object>> imgs = U.maps(m.get(Keys.IMAGES));
            if (imgs.isEmpty()) { msgs.add(U.obj(Keys.ROLE, "user", AutopilotKeys.CONTENT, U.str(m, Keys.TEXT))); continue; }
            List<Object> parts = new ArrayList<>(List.of(U.obj(Keys.TYPE, "text", Keys.TEXT, U.str(m, Keys.TEXT))));
            for (Map<String, Object> i : imgs) parts.add(U.obj(Keys.TYPE, "image_url", AutopilotKeys.IMAGE_URL, U.obj(Keys.URL, "data:" + U.str(i, Keys.MIME) + ";base64," + U.str(i, AutopilotKeys.B64))));
            msgs.add(U.obj(Keys.ROLE, "user", AutopilotKeys.CONTENT, parts));
        }
        Map<String, Object> body = U.obj(Keys.MODEL, model, AutopilotKeys.MESSAGES, msgs, AutopilotKeys.MAX_TOKENS, (long) ask.maxTokens());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(U.obj(Keys.TYPE, "function", AutopilotKeys.FUNCTION, U.obj(Keys.NAME, U.str(t, Keys.NAME), Keys.DESCRIPTION, U.str(t, Keys.DESCRIPTION), Keys.PARAMETERS, t.get(AutopilotKeys.SCHEMA))));
            body.put(AutopilotKeys.TOOLS, tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        if (!key.isBlank()) h.put(Keys.AUTHORIZATION, "Bearer " + key);
        ApLlm.Res r = ApLlm.post(ApLlm.trim(base) + "/chat/completions", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> msg = U.map(U.map(U.list(d.get(Keys.CHOICES)).isEmpty() ? null : U.list(d.get(Keys.CHOICES)).get(0)).get(Keys.MESSAGE));
        if (msg.isEmpty()) throw new ApLlm.Fail("provider", r.status(), "The answer had no message: " + U.cut(r.text(), 300), 0, r.headers());
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> c : U.maps(msg.get(AutopilotKeys.TOOL_CALLS))) {
            Map<String, Object> f = U.map(c.get(AutopilotKeys.FUNCTION));
            calls.add(U.obj(Keys.ID, U.str(c, Keys.ID).isEmpty() ? U.newId("call") : U.str(c, Keys.ID), Keys.NAME, U.str(f, Keys.NAME), AutopilotKeys.ARGS, ApLlm.args(f.get(AutopilotKeys.ARGUMENTS))));
        }
        Map<String, Object> usage = U.map(d.get(AutopilotKeys.USAGE));
        return new ApLlm.Answer(U.str(msg, AutopilotKeys.CONTENT), calls, (long) U.num(usage, AutopilotKeys.PROMPT_TOKENS), (long) U.num(usage, AutopilotKeys.COMPLETION_TOKENS), null, r.headers());
    }
    static ApLlm.Answer anthropic(String base, String key, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        List<Map<String, Object>> msgs = new ArrayList<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, Keys.ROLE);
            Map<String, Object> block;
            List<Object> content = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                content.add(U.obj(Keys.TYPE, "tool_result", AutopilotKeys.TOOL_USE_ID, U.str(m, AutopilotKeys.CALL_ID), AutopilotKeys.CONTENT, U.str(m, Keys.TEXT)));
            } else if (role.equals("assistant")) {
                List<Object> raw = U.list(m.get(AutopilotKeys.RAW));
                if (!raw.isEmpty() && U.str(m, AutopilotKeys.RAW_STYLE).equals("anthropic") && U.str(m, AutopilotKeys.RAW_MODEL).equals(model)) content.addAll(raw);   // its own blocks, thinking included, unchanged
                else {
                    if (!U.str(m, Keys.TEXT).isEmpty()) content.add(U.obj(Keys.TYPE, "text", Keys.TEXT, U.str(m, Keys.TEXT)));
                    for (Map<String, Object> c : U.maps(m.get(AutopilotKeys.CALLS))) content.add(U.obj(Keys.TYPE, "tool_use", Keys.ID, U.str(c, Keys.ID), Keys.NAME, U.str(c, Keys.NAME), AutopilotKeys.INPUT, U.map(c.get(AutopilotKeys.ARGS))));
                }
                if (content.isEmpty()) content.add(U.obj(Keys.TYPE, "text", Keys.TEXT, "…"));
            } else {
                for (Map<String, Object> i : U.maps(m.get(Keys.IMAGES))) content.add(U.obj(Keys.TYPE, "image", Keys.SOURCE, U.obj(Keys.TYPE, "base64", AutopilotKeys.MEDIA_TYPE, U.str(i, Keys.MIME), Keys.DATA, U.str(i, AutopilotKeys.B64))));
                content.add(U.obj(Keys.TYPE, "text", Keys.TEXT, U.str(m, Keys.TEXT).isEmpty() ? "…" : U.str(m, Keys.TEXT)));
            }
            Map<String, Object> last = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
            if (last != null && U.str(last, Keys.ROLE).equals(role)) { U.list(last.get(AutopilotKeys.CONTENT)).addAll(content); continue; }   // tool results of one turn go back in one message
            block = U.obj(Keys.ROLE, role, AutopilotKeys.CONTENT, content);
            msgs.add(block);
        }
        Map<String, Object> body = U.obj(Keys.MODEL, model, AutopilotKeys.MAX_TOKENS, (long) ask.maxTokens(), AutopilotKeys.MESSAGES, msgs, AutopilotKeys.CACHE_CONTROL, U.obj(Keys.TYPE, "ephemeral"));
        if (!ask.system().isBlank()) body.put(AutopilotKeys.SYSTEM, ask.system());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(U.obj(Keys.NAME, U.str(t, Keys.NAME), Keys.DESCRIPTION, U.str(t, Keys.DESCRIPTION), AutopilotKeys.INPUT_SCHEMA, t.get(AutopilotKeys.SCHEMA)));
            body.put(AutopilotKeys.TOOLS, tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-api-key", key);
        h.put("anthropic-version", ANTHROPIC_VERSION);
        ApLlm.Res r = ApLlm.post(ApLlm.trim(base) + "/messages", h, body, timeout);
        Map<String, Object> d = r.json();
        if (U.str(d, AutopilotKeys.STOP_REASON).equals("refusal")) throw new ApLlm.Fail("refused", r.status(), "The model declined this request.", 0, r.headers());
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> b : U.maps(d.get(AutopilotKeys.CONTENT))) {
            if (U.str(b, Keys.TYPE).equals("text")) { if (text.length() > 0) text.append("\n"); text.append(U.str(b, Keys.TEXT)); }
            if (U.str(b, Keys.TYPE).equals("tool_use")) calls.add(U.obj(Keys.ID, U.str(b, Keys.ID), Keys.NAME, U.str(b, Keys.NAME), AutopilotKeys.ARGS, U.map(b.get(AutopilotKeys.INPUT))));
        }
        Map<String, Object> usage = U.map(d.get(AutopilotKeys.USAGE));
        long in = (long) (U.num(usage, AutopilotKeys.INPUT_TOKENS) + U.num(usage, AutopilotKeys.CACHE_READ_INPUT_TOKENS) + U.num(usage, AutopilotKeys.CACHE_CREATION_INPUT_TOKENS));
        return new ApLlm.Answer(text.toString(), calls, in, (long) U.num(usage, AutopilotKeys.OUTPUT_TOKENS), U.list(d.get(AutopilotKeys.CONTENT)), r.headers());
    }
    /** The standing instructions and tools in Gemini's shape (also what a saved copy is made of). */
    static void geminiFixed(Map<String, Object> body, ApLlm.Ask ask) {
        if (!ask.system().isBlank()) body.put(AutopilotKeys.SYSTEM_INSTRUCTION, U.obj(Keys.PARTS, List.of(U.obj(Keys.TEXT, ask.system()))));
        if (!ask.tools().isEmpty()) {
            List<Object> fns = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) fns.add(U.obj(Keys.NAME, U.str(t, Keys.NAME), Keys.DESCRIPTION, U.str(t, Keys.DESCRIPTION), Keys.PARAMETERS, t.get(AutopilotKeys.SCHEMA)));
            body.put(AutopilotKeys.TOOLS, List.of(U.obj(AutopilotKeys.FUNCTION_DECLARATIONS, fns)));
        }
    }
    static ApLlm.Answer gemini(String base, String key, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, String> callNames = new LinkedHashMap<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, Keys.ROLE);
            List<Object> parts = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                parts.add(U.obj(AutopilotKeys.FUNCTION_RESPONSE, U.obj(Keys.NAME, callNames.getOrDefault(U.str(m, AutopilotKeys.CALL_ID), U.str(m, Keys.NAME)), AutopilotKeys.RESPONSE, U.obj(Keys.RESULT, U.str(m, Keys.TEXT)))));
            } else if (role.equals("assistant")) {
                role = "model";
                List<Object> raw = U.list(m.get(AutopilotKeys.RAW));
                if (!raw.isEmpty() && U.str(m, AutopilotKeys.RAW_STYLE).equals("gemini") && U.str(m, AutopilotKeys.RAW_MODEL).equals(model)) parts.addAll(raw);   // its own parts (thought signatures kept)
                else {
                    if (!U.str(m, Keys.TEXT).isEmpty()) parts.add(U.obj(Keys.TEXT, U.str(m, Keys.TEXT)));
                    // (2026-12-09, found testing: a chat that moved to a Gemini model mid-way was refused, "Function call is missing a
                    // thought_signature") calls another model made carry the placeholder signature Google documents for them
                    boolean first = true;
                    for (Map<String, Object> c : U.maps(m.get(AutopilotKeys.CALLS))) {
                        Map<String, Object> part = U.obj(AutopilotKeys.FUNCTION_CALL, U.obj(Keys.NAME, U.str(c, Keys.NAME), AutopilotKeys.ARGS, U.map(c.get(AutopilotKeys.ARGS))));
                        if (first) part.put(AutopilotKeys.THOUGHT_SIGNATURE, "skip_thought_signature_validator");
                        first = false;
                        parts.add(part);
                    }
                }
                for (Map<String, Object> c : U.maps(m.get(AutopilotKeys.CALLS))) callNames.put(U.str(c, Keys.ID), U.str(c, Keys.NAME));
                if (parts.isEmpty()) parts.add(U.obj(Keys.TEXT, "…"));
            } else {
                for (Map<String, Object> i : U.maps(m.get(Keys.IMAGES))) parts.add(U.obj(AutopilotKeys.INLINE_DATA, U.obj(AutopilotKeys.MIME_TYPE, U.str(i, Keys.MIME), Keys.DATA, U.str(i, AutopilotKeys.B64))));
                parts.add(U.obj(Keys.TEXT, U.str(m, Keys.TEXT).isEmpty() ? "…" : U.str(m, Keys.TEXT)));
            }
            Map<String, Object> last = contents.isEmpty() ? null : contents.get(contents.size() - 1);
            if (last != null && U.str(last, Keys.ROLE).equals(role)) { U.list(last.get(Keys.PARTS)).addAll(parts); continue; }
            contents.add(U.obj(Keys.ROLE, role, Keys.PARTS, parts));
        }
        Map<String, Object> body = U.obj(AutopilotKeys.CONTENTS, contents, AutopilotKeys.GENERATION_CONFIG, U.obj(AutopilotKeys.MAX_OUTPUT_TOKENS, (long) ask.maxTokens()));
        // (2026-12-16) with a saved copy (cachedContent) the instructions and tools are in the copy: Google refuses them in the request too
        if (ask.cached() != null) body.put("cachedContent", ask.cached());
        else geminiFixed(body, ask);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-goog-api-key", key);
        ApLlm.Res r = ApLlm.post(ApLlm.trim(base) + "/models/" + model + ":generateContent", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> cand = U.map(U.list(d.get(AutopilotKeys.CANDIDATES)).isEmpty() ? null : U.list(d.get(AutopilotKeys.CANDIDATES)).get(0));
        if (cand.isEmpty()) throw new ApLlm.Fail(U.str(U.map(d.get(AutopilotKeys.PROMPT_FEEDBACK)), AutopilotKeys.BLOCK_REASON).isEmpty() ? "provider" : "refused", r.status(), "No answer: " + U.cut(r.text(), 300), 0, r.headers());
        List<Object> parts = U.list(U.map(cand.get(AutopilotKeys.CONTENT)).get(Keys.PARTS));
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> p : U.maps(parts)) {
            if (p.get(Keys.TEXT) instanceof String s && !U.truthy(p, AutopilotKeys.THOUGHT)) { if (text.length() > 0) text.append("\n"); text.append(s); }
            Map<String, Object> fc = U.map(p.get(AutopilotKeys.FUNCTION_CALL));
            if (!fc.isEmpty()) calls.add(U.obj(Keys.ID, U.newId("call"), Keys.NAME, U.str(fc, Keys.NAME), AutopilotKeys.ARGS, U.map(fc.get(AutopilotKeys.ARGS))));
        }
        Map<String, Object> usage = U.map(d.get(AutopilotKeys.USAGE_METADATA));
        // (2026-12-15, owner: "memory/cache") the part of the prompt Google answered from its cache, so the chat can say how much
        // of each request was not paid for again; carried in the answer's headers under a name of our own
        Map<String, String> hdr = new LinkedHashMap<>(r.headers() == null ? Map.of() : r.headers());
        long cached = (long) U.num(usage, AutopilotKeys.CACHED_CONTENT_TOKEN_COUNT);
        if (cached > 0) hdr.put(AutopilotKeys.CACHED_INPUT_HEADER, String.valueOf(cached));
        return new ApLlm.Answer(text.toString(), calls, (long) U.num(usage, AutopilotKeys.PROMPT_TOKEN_COUNT), (long) (U.num(usage, AutopilotKeys.CANDIDATES_TOKEN_COUNT) + U.num(usage, AutopilotKeys.THOUGHTS_TOKEN_COUNT)), parts, hdr);
    }
}
