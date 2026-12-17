package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Json;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Asking a model in each provider's own shape: OpenAI, Anthropic, Gemini. */
final class AutopilotLlmShapes {
    private AutopilotLlmShapes() {}

    /** Anthropic's API version header (2026-10-21: no temperature, adaptive thinking by default). */
    static final String ANTHROPIC_VERSION = "2026-10-21";
    static AutopilotLlm.Answer openai(String base, String key, String model, AutopilotLlm.Ask ask, int timeout) throws AutopilotLlm.Fail {
        List<Object> msgs = new ArrayList<>();
        if (!ask.system().isBlank()) msgs.add(Util.obj(Keys.ROLE, "system", AutopilotKeys.CONTENT, ask.system()));
        for (Map<String, Object> m : ask.messages()) {
            String role = Util.str(m, Keys.ROLE);
            if (role.equals("tool")) { msgs.add(Util.obj(Keys.ROLE, "tool", AutopilotKeys.TOOL_CALL_ID, Util.str(m, AutopilotKeys.CALL_ID), AutopilotKeys.CONTENT, Util.str(m, Keys.TEXT))); continue; }
            if (role.equals("assistant")) {
                Map<String, Object> a = Util.obj(Keys.ROLE, "assistant", AutopilotKeys.CONTENT, Util.str(m, Keys.TEXT).isEmpty() ? null : Util.str(m, Keys.TEXT));
                List<Object> calls = new ArrayList<>();
                for (Map<String, Object> c : Util.maps(m.get(AutopilotKeys.CALLS)))
                    calls.add(Util.obj(Keys.ID, Util.str(c, Keys.ID), Keys.TYPE, "function", AutopilotKeys.FUNCTION, Util.obj(Keys.NAME, Util.str(c, Keys.NAME), AutopilotKeys.ARGUMENTS, Json.write(Util.map(c.get(AutopilotKeys.ARGS))))));
                if (!calls.isEmpty()) a.put(AutopilotKeys.TOOL_CALLS, calls);
                if (a.get(AutopilotKeys.CONTENT) == null && calls.isEmpty()) a.put(AutopilotKeys.CONTENT, "");
                msgs.add(a);
                continue;
            }
            List<Map<String, Object>> imgs = Util.maps(m.get(Keys.IMAGES));
            if (imgs.isEmpty()) { msgs.add(Util.obj(Keys.ROLE, "user", AutopilotKeys.CONTENT, Util.str(m, Keys.TEXT))); continue; }
            List<Object> parts = new ArrayList<>(List.of(Util.obj(Keys.TYPE, "text", Keys.TEXT, Util.str(m, Keys.TEXT))));
            for (Map<String, Object> i : imgs) parts.add(Util.obj(Keys.TYPE, "image_url", AutopilotKeys.IMAGE_URL, Util.obj(Keys.URL, "data:" + Util.str(i, Keys.MIME) + ";base64," + Util.str(i, AutopilotKeys.B64))));
            msgs.add(Util.obj(Keys.ROLE, "user", AutopilotKeys.CONTENT, parts));
        }
        Map<String, Object> body = Util.obj(Keys.MODEL, model, AutopilotKeys.MESSAGES, msgs, AutopilotKeys.MAX_TOKENS, (long) ask.maxTokens());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(Util.obj(Keys.TYPE, "function", AutopilotKeys.FUNCTION, Util.obj(Keys.NAME, Util.str(t, Keys.NAME), Keys.DESCRIPTION, Util.str(t, Keys.DESCRIPTION), Keys.PARAMETERS, t.get(AutopilotKeys.SCHEMA))));
            body.put(AutopilotKeys.TOOLS, tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        if (!key.isBlank()) h.put(Keys.AUTHORIZATION, "Bearer " + key);
        AutopilotLlm.Res r = AutopilotLlm.post(AutopilotLlm.trim(base) + "/chat/completions", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> msg = Util.map(Util.map(Util.list(d.get(Keys.CHOICES)).isEmpty() ? null : Util.list(d.get(Keys.CHOICES)).get(0)).get(Keys.MESSAGE));
        if (msg.isEmpty()) throw new AutopilotLlm.Fail("provider", r.status(), "The answer had no message: " + Util.cut(r.text(), 300), 0, r.headers());
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(msg.get(AutopilotKeys.TOOL_CALLS))) {
            Map<String, Object> f = Util.map(c.get(AutopilotKeys.FUNCTION));
            calls.add(Util.obj(Keys.ID, Util.str(c, Keys.ID).isEmpty() ? Util.newId("call") : Util.str(c, Keys.ID), Keys.NAME, Util.str(f, Keys.NAME), AutopilotKeys.ARGS, AutopilotLlm.args(f.get(AutopilotKeys.ARGUMENTS))));
        }
        Map<String, Object> usage = Util.map(d.get(AutopilotKeys.USAGE));
        return new AutopilotLlm.Answer(Util.str(msg, AutopilotKeys.CONTENT), calls, (long) Util.num(usage, AutopilotKeys.PROMPT_TOKENS), (long) Util.num(usage, AutopilotKeys.COMPLETION_TOKENS), null, r.headers());
    }
    static AutopilotLlm.Answer anthropic(String base, String key, String model, AutopilotLlm.Ask ask, int timeout) throws AutopilotLlm.Fail {
        List<Map<String, Object>> msgs = new ArrayList<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = Util.str(m, Keys.ROLE);
            Map<String, Object> block;
            List<Object> content = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                content.add(Util.obj(Keys.TYPE, "tool_result", AutopilotKeys.TOOL_USE_ID, Util.str(m, AutopilotKeys.CALL_ID), AutopilotKeys.CONTENT, Util.str(m, Keys.TEXT)));
            } else if (role.equals("assistant")) {
                List<Object> raw = Util.list(m.get(AutopilotKeys.RAW));
                if (!raw.isEmpty() && Util.str(m, AutopilotKeys.RAW_STYLE).equals("anthropic") && Util.str(m, AutopilotKeys.RAW_MODEL).equals(model)) content.addAll(raw);   // its own blocks, thinking included, unchanged
                else {
                    if (!Util.str(m, Keys.TEXT).isEmpty()) content.add(Util.obj(Keys.TYPE, "text", Keys.TEXT, Util.str(m, Keys.TEXT)));
                    for (Map<String, Object> c : Util.maps(m.get(AutopilotKeys.CALLS))) content.add(Util.obj(Keys.TYPE, "tool_use", Keys.ID, Util.str(c, Keys.ID), Keys.NAME, Util.str(c, Keys.NAME), AutopilotKeys.INPUT, Util.map(c.get(AutopilotKeys.ARGS))));
                }
                if (content.isEmpty()) content.add(Util.obj(Keys.TYPE, "text", Keys.TEXT, "…"));
            } else {
                for (Map<String, Object> i : Util.maps(m.get(Keys.IMAGES))) content.add(Util.obj(Keys.TYPE, "image", Keys.SOURCE, Util.obj(Keys.TYPE, "base64", AutopilotKeys.MEDIA_TYPE, Util.str(i, Keys.MIME), Keys.DATA, Util.str(i, AutopilotKeys.B64))));
                content.add(Util.obj(Keys.TYPE, "text", Keys.TEXT, Util.str(m, Keys.TEXT).isEmpty() ? "…" : Util.str(m, Keys.TEXT)));
            }
            Map<String, Object> last = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
            if (last != null && Util.str(last, Keys.ROLE).equals(role)) { Util.list(last.get(AutopilotKeys.CONTENT)).addAll(content); continue; }   // tool results of one turn go back in one message
            block = Util.obj(Keys.ROLE, role, AutopilotKeys.CONTENT, content);
            msgs.add(block);
        }
        Map<String, Object> body = Util.obj(Keys.MODEL, model, AutopilotKeys.MAX_TOKENS, (long) ask.maxTokens(), AutopilotKeys.MESSAGES, msgs, AutopilotKeys.CACHE_CONTROL, Util.obj(Keys.TYPE, "ephemeral"));
        if (!ask.system().isBlank()) body.put(AutopilotKeys.SYSTEM, ask.system());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(Util.obj(Keys.NAME, Util.str(t, Keys.NAME), Keys.DESCRIPTION, Util.str(t, Keys.DESCRIPTION), AutopilotKeys.INPUT_SCHEMA, t.get(AutopilotKeys.SCHEMA)));
            body.put(AutopilotKeys.TOOLS, tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-api-key", key);
        h.put("anthropic-version", ANTHROPIC_VERSION);
        AutopilotLlm.Res r = AutopilotLlm.post(AutopilotLlm.trim(base) + "/messages", h, body, timeout);
        Map<String, Object> d = r.json();
        if (Util.str(d, AutopilotKeys.STOP_REASON).equals("refusal")) throw new AutopilotLlm.Fail("refused", r.status(), "The model declined this request.", 0, r.headers());
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> b : Util.maps(d.get(AutopilotKeys.CONTENT))) {
            if (Util.str(b, Keys.TYPE).equals("text")) { if (text.length() > 0) text.append("\n"); text.append(Util.str(b, Keys.TEXT)); }
            if (Util.str(b, Keys.TYPE).equals("tool_use")) calls.add(Util.obj(Keys.ID, Util.str(b, Keys.ID), Keys.NAME, Util.str(b, Keys.NAME), AutopilotKeys.ARGS, Util.map(b.get(AutopilotKeys.INPUT))));
        }
        Map<String, Object> usage = Util.map(d.get(AutopilotKeys.USAGE));
        long in = (long) (Util.num(usage, AutopilotKeys.INPUT_TOKENS) + Util.num(usage, AutopilotKeys.CACHE_READ_INPUT_TOKENS) + Util.num(usage, AutopilotKeys.CACHE_CREATION_INPUT_TOKENS));
        return new AutopilotLlm.Answer(text.toString(), calls, in, (long) Util.num(usage, AutopilotKeys.OUTPUT_TOKENS), Util.list(d.get(AutopilotKeys.CONTENT)), r.headers());
    }
    /** The standing instructions and tools in Gemini's shape (also what a saved copy is made of). */
    static void geminiFixed(Map<String, Object> body, AutopilotLlm.Ask ask) {
        if (!ask.system().isBlank()) body.put(AutopilotKeys.SYSTEM_INSTRUCTION, Util.obj(Keys.PARTS, List.of(Util.obj(Keys.TEXT, ask.system()))));
        if (!ask.tools().isEmpty()) {
            List<Object> fns = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) fns.add(Util.obj(Keys.NAME, Util.str(t, Keys.NAME), Keys.DESCRIPTION, Util.str(t, Keys.DESCRIPTION), Keys.PARAMETERS, t.get(AutopilotKeys.SCHEMA)));
            body.put(AutopilotKeys.TOOLS, List.of(Util.obj(AutopilotKeys.FUNCTION_DECLARATIONS, fns)));
        }
    }
    static AutopilotLlm.Answer gemini(String base, String key, String model, AutopilotLlm.Ask ask, int timeout) throws AutopilotLlm.Fail {
        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, String> callNames = new LinkedHashMap<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = Util.str(m, Keys.ROLE);
            List<Object> parts = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                parts.add(Util.obj(AutopilotKeys.FUNCTION_RESPONSE, Util.obj(Keys.NAME, callNames.getOrDefault(Util.str(m, AutopilotKeys.CALL_ID), Util.str(m, Keys.NAME)), AutopilotKeys.RESPONSE, Util.obj(Keys.RESULT, Util.str(m, Keys.TEXT)))));
            } else if (role.equals("assistant")) {
                role = "model";
                List<Object> raw = Util.list(m.get(AutopilotKeys.RAW));
                if (!raw.isEmpty() && Util.str(m, AutopilotKeys.RAW_STYLE).equals("gemini") && Util.str(m, AutopilotKeys.RAW_MODEL).equals(model)) parts.addAll(raw);   // its own parts (thought signatures kept)
                else {
                    if (!Util.str(m, Keys.TEXT).isEmpty()) parts.add(Util.obj(Keys.TEXT, Util.str(m, Keys.TEXT)));
                    // (2026-12-09, found testing: a chat that moved to a Gemini model mid-way was refused, "Function call is missing a
                    // thought_signature") calls another model made carry the placeholder signature Google documents for them
                    boolean first = true;
                    for (Map<String, Object> c : Util.maps(m.get(AutopilotKeys.CALLS))) {
                        Map<String, Object> part = Util.obj(AutopilotKeys.FUNCTION_CALL, Util.obj(Keys.NAME, Util.str(c, Keys.NAME), AutopilotKeys.ARGS, Util.map(c.get(AutopilotKeys.ARGS))));
                        if (first) part.put(AutopilotKeys.THOUGHT_SIGNATURE, "skip_thought_signature_validator");
                        first = false;
                        parts.add(part);
                    }
                }
                for (Map<String, Object> c : Util.maps(m.get(AutopilotKeys.CALLS))) callNames.put(Util.str(c, Keys.ID), Util.str(c, Keys.NAME));
                if (parts.isEmpty()) parts.add(Util.obj(Keys.TEXT, "…"));
            } else {
                for (Map<String, Object> i : Util.maps(m.get(Keys.IMAGES))) parts.add(Util.obj(AutopilotKeys.INLINE_DATA, Util.obj(AutopilotKeys.MIME_TYPE, Util.str(i, Keys.MIME), Keys.DATA, Util.str(i, AutopilotKeys.B64))));
                parts.add(Util.obj(Keys.TEXT, Util.str(m, Keys.TEXT).isEmpty() ? "…" : Util.str(m, Keys.TEXT)));
            }
            Map<String, Object> last = contents.isEmpty() ? null : contents.get(contents.size() - 1);
            if (last != null && Util.str(last, Keys.ROLE).equals(role)) { Util.list(last.get(Keys.PARTS)).addAll(parts); continue; }
            contents.add(Util.obj(Keys.ROLE, role, Keys.PARTS, parts));
        }
        Map<String, Object> body = Util.obj(AutopilotKeys.CONTENTS, contents, AutopilotKeys.GENERATION_CONFIG, Util.obj(AutopilotKeys.MAX_OUTPUT_TOKENS, (long) ask.maxTokens()));
        // (2026-12-16) with a saved copy (cachedContent) the instructions and tools are in the copy: Google refuses them in the request too
        if (ask.cached() != null) body.put("cachedContent", ask.cached());
        else geminiFixed(body, ask);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-goog-api-key", key);
        AutopilotLlm.Res r = AutopilotLlm.post(AutopilotLlm.trim(base) + "/models/" + model + ":generateContent", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> cand = Util.map(Util.list(d.get(AutopilotKeys.CANDIDATES)).isEmpty() ? null : Util.list(d.get(AutopilotKeys.CANDIDATES)).get(0));
        if (cand.isEmpty()) throw new AutopilotLlm.Fail(Util.str(Util.map(d.get(AutopilotKeys.PROMPT_FEEDBACK)), AutopilotKeys.BLOCK_REASON).isEmpty() ? "provider" : "refused", r.status(), "No answer: " + Util.cut(r.text(), 300), 0, r.headers());
        List<Object> parts = Util.list(Util.map(cand.get(AutopilotKeys.CONTENT)).get(Keys.PARTS));
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> p : Util.maps(parts)) {
            if (p.get(Keys.TEXT) instanceof String s && !Util.truthy(p, AutopilotKeys.THOUGHT)) { if (text.length() > 0) text.append("\n"); text.append(s); }
            Map<String, Object> fc = Util.map(p.get(AutopilotKeys.FUNCTION_CALL));
            if (!fc.isEmpty()) calls.add(Util.obj(Keys.ID, Util.newId("call"), Keys.NAME, Util.str(fc, Keys.NAME), AutopilotKeys.ARGS, Util.map(fc.get(AutopilotKeys.ARGS))));
        }
        Map<String, Object> usage = Util.map(d.get(AutopilotKeys.USAGE_METADATA));
        // (2026-12-15, owner: "memory/cache") the part of the prompt Google answered from its cache, so the chat can say how much
        // of each request was not paid for again; carried in the answer's headers under a name of our own
        Map<String, String> hdr = new LinkedHashMap<>(r.headers() == null ? Map.of() : r.headers());
        long cached = (long) Util.num(usage, AutopilotKeys.CACHED_CONTENT_TOKEN_COUNT);
        if (cached > 0) hdr.put(AutopilotKeys.CACHED_INPUT_HEADER, String.valueOf(cached));
        return new AutopilotLlm.Answer(text.toString(), calls, (long) Util.num(usage, AutopilotKeys.PROMPT_TOKEN_COUNT), (long) (Util.num(usage, AutopilotKeys.CANDIDATES_TOKEN_COUNT) + Util.num(usage, AutopilotKeys.THOUGHTS_TOKEN_COUNT)), parts, hdr);
    }
}
