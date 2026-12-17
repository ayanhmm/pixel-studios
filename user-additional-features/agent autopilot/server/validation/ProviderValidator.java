package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The checks of a provider, its models and its keys. Each throws IllegalArgumentException with what is wrong. */
public final class ProviderValidator {
    private ProviderValidator() {}

    public static final List<String> STYLES = List.of("openai", "anthropic", "gemini");
    /** How a provider remembers a chat (2026-12-16): none = send everything; prefix = it caches a steady start by itself; explicit = a saved copy (Gemini). "server" (it keeps the chat itself) isn't built. */
    public static final List<String> MEMORY = List.of("none", "prefix", "explicit");
    public static final List<String> PLANS = List.of("free", "free + paid", "paid", "local");

    /** A provider as given, checked and tidied. */
    public record Fields(String name, String style, String url, String plan, String memory, List<Object> models) {}

    public static Fields fields(Map<String, Object> b) {
        String name = Util.str(b, Keys.NAME).strip(), style = Util.str(b, Keys.STYLE), url = Util.str(b, Keys.URL).strip().replaceAll("/+$", ""), plan = Util.str(b, Keys.PLAN);
        if (name.isEmpty() || name.length() > 60) throw new IllegalArgumentException("Give it a name (up to 60 characters).");
        if (!STYLES.contains(style)) throw new IllegalArgumentException("API style must be openai, anthropic or gemini.");
        if (!PLANS.contains(plan)) plan = "free + paid";
        Map<String, Object> probe = Util.obj(Keys.URL, url);
        if (!url.matches("https?://[^\\s]+") || (!AutopilotData.loopback(url) && !url.startsWith("https://"))) throw new IllegalArgumentException("The address must start with https:// (http:// only for this Mac).");
        if (AutopilotData.local(probe)) plan = "local";
        String memory = Util.str(b, AutopilotKeys.MEMORY).isEmpty() ? "none" : Util.str(b, AutopilotKeys.MEMORY);
        if (!MEMORY.contains(memory)) throw new IllegalArgumentException("Memory must be none, prefix or explicit.");
        if (memory.equals("explicit") && !style.equals("gemini")) throw new IllegalArgumentException("A saved copy (explicit) is only built for the gemini style.");
        return new Fields(name, style, url, plan, memory, models(style, Util.maps(b.get(Keys.MODELS))));
    }

    /** The models to keep: each id once, with its settings. */
    private static List<Object> models(String style, List<Map<String, Object>> in) {
        List<Object> models = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Map<String, Object> x : in) {
            String mid = Util.str(x, Keys.ID).strip();
            if (mid.isEmpty() || mid.length() > 200 || !seen.add(mid)) continue;
            Map<String, Object> mo = Util.obj(Keys.ID, mid, Keys.LABEL, Util.cut(Util.str(x, Keys.LABEL).strip(), 60), AutopilotKeys.VISION, Util.truthy(x, AutopilotKeys.VISION), AutopilotKeys.TOOLS, !x.containsKey(AutopilotKeys.TOOLS) || Util.truthy(x, AutopilotKeys.TOOLS),
                    AutopilotKeys.DISABLED, Util.truthy(x, AutopilotKeys.DISABLED), AutopilotKeys.PAID, Util.truthy(x, AutopilotKeys.PAID));
            String mem = Util.str(x, AutopilotKeys.MEMORY);
            if (!mem.isEmpty()) {   // (2026-12-16) a model's own memory mode; empty = its provider's
                if (!MEMORY.contains(mem)) throw new IllegalArgumentException("Memory must be none, prefix or explicit.");
                if (mem.equals("explicit") && !style.equals("gemini")) throw new IllegalArgumentException("A saved copy (explicit) is only built for the gemini style.");
                mo.put(AutopilotKeys.MEMORY, mem);
            }
            for (String k : List.of("context", "rpd", "price_in", "price_out")) { double v = Util.num(x, k); if (v < 0 || v > 1e9) throw new IllegalArgumentException(k + " must be 0 or more."); if (v > 0) mo.put(k, k.startsWith("price") ? v : (Object) (long) v); }
            models.add(mo);
            if (models.size() >= 1000) break;   // (2026-12-09) FreeLLMAPI lists 326; "Add all" kept only 200
        }
        return models;
    }

    /** A key as pasted: not too long, and not a sentence. */
    public static void key(String key) {
        if (key.length() > 400 || key.matches(".*\\s.*\\s.*")) throw new IllegalArgumentException("That doesn't look like a key.");
    }

    /** The model a Test asks: the one named, else the provider's first that isn't switched off. Refused without a model, or without a key when one is needed. */
    public static String testModel(Map<String, Object> prov, String model) {
        if (model.isBlank()) for (Map<String, Object> x : Util.maps(prov.get(Keys.MODELS))) if (!Util.truthy(x, AutopilotKeys.DISABLED)) { model = Util.str(x, Keys.ID); break; }
        if (model.isBlank()) throw new IllegalArgumentException("Add a model first (Models tab).");
        if (!AutopilotData.local(prov) && !AutopilotData.hasKey(Util.str(prov, Keys.ID))) throw new IllegalArgumentException("Paste its key first.");
        return model;
    }
}
