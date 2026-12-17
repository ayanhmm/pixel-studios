package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.validation.ChatValidator;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.addons.autopilot.validation.ScriptCleaner;
import pixelstudios.addons.autopilot.validation.SettingsValidator;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: the checks of settings, providers, keys, chat names and scripts. */
final class AutopilotValidatorsTest {
    private AutopilotValidatorsTest() {}

    static void run() {
        settings();
        providers();
        eq(ChatValidator.title("  Plans "), "Plans");
        eq(refused(() -> ChatValidator.title("  ")), "A name of 1 to 80 characters.");
        eq(refused(() -> ChatValidator.title("x".repeat(81))), "A name of 1 to 80 characters.");
        Map<String, Object> s = ScriptCleaner.clean(Util.obj("title", " Fox ", "youtube_tags", List.of("a", " b"), "project", "p-none", "other", "x"));
        eq(s.get("title"), "Fox");
        eq(s.get("youtube_tags"), "a, b");
        eq(s.get("project"), "");
        eq(s.get("project_unknown"), "p-none");
        check(!s.containsKey("other"), "unknown fields are dropped", s);
    }

    private static String settingsError(Object... body) {
        return refused(() -> SettingsValidator.apply(new LinkedHashMap<>(), Util.obj(body), name -> name.equals("known")));
    }

    private static void settings() {
        eq(settingsError("paid", "maybe"), "paid must be allowed, ask or never");
        eq(settingsError("max_steps", 0L), "max_steps must be 1–200.");
        eq(settingsError("caps", Util.obj("day_money", -1L)), "Caps can't be below 0 (0 = no cap).");
        eq(settingsError("permissions", Util.obj("tool:unknown", "ask")), "No permission group or tool tool:unknown");
        eq(settingsError("permissions", Util.obj("reading", "perhaps")), "reading must be allowed, ask or never");
        eq(settingsError("rules", "x".repeat(20_001)), "The rules are too long (over 20,000 characters).");
        Map<String, Object> s = new LinkedHashMap<>();
        eq(SettingsValidator.apply(s, Util.obj("permissions", Util.obj("tool:known", "never", "reading", "ask"), "currency", " rupees ", "rules", "Be brief."), name -> name.equals("known")), "Be brief.");
        eq(Util.map(s.get("permissions")).get("tool:known"), "never");
        eq(s.get("currency"), "rup…");
        eq(SettingsValidator.apply(s, Util.obj("jobs", Util.obj("talking", List.of("a/m", "a/m", "bad"))), name -> false), null);
        eq(Util.list(Util.map(s.get("jobs")).get("talking")), List.of("a/m"));
        // (2026-12-17, owner) accuracy when picking Catalog items: 0 to 100, review not above use, a formula that reads
        eq(settingsError("catalog_accuracy", Util.obj("use_at", 101L)), "use_at must be a number from 0 to 100.");
        eq(settingsError("catalog_accuracy", Util.obj("use_at", 40L, "review_at", 60L)), "“Review from” can't be above “Use from”.");
        check(settingsError("catalog_accuracy", Util.obj("formula", "avg +")) != null, "a formula that doesn't read");
        SettingsValidator.apply(s, Util.obj("catalog_accuracy", Util.obj("on", true, "use_at", 75L, "review_at", 40.5, "formula", " min ")), name -> false);
        eq(s.get("catalog_accuracy"), Util.obj("on", true, "use_at", 75L, "review_at", 40.5, "formula", "min"));
    }

    private static void providers() {
        eq(refused(() -> ProviderValidator.fields(Util.obj("name", ""))), "Give it a name (up to 60 characters).");
        eq(refused(() -> ProviderValidator.fields(Util.obj("name", "x", "style", "other"))), "API style must be openai, anthropic or gemini.");
        eq(refused(() -> ProviderValidator.fields(Util.obj("name", "x", "style", "openai", "url", "http://far.example"))), "The address must start with https:// (http:// only for this Mac).");
        ProviderValidator.Fields f = ProviderValidator.fields(Util.obj("name", " P ", "style", "openai", "url", "https://far.example/v1/", "plan", "gold",
                "models", List.of(Util.obj("id", "m"), Util.obj("id", "m"))));
        eq(f.name(), "P");
        eq(f.url(), "https://far.example/v1");
        eq(f.plan(), "free + paid");
        eq(f.models().size(), 1);
        eq(refused(() -> ProviderValidator.key("this is not a key")), "That doesn't look like a key.");
        eq(refused(() -> ProviderValidator.key("sk-abc")), null);
        eq(refused(() -> ProviderValidator.testModel(Util.obj("id", "p", "url", "https://far.example"), "")), "Add a model first (Models tab).");
    }

    /** The message it was refused with, or null. */
    private static String refused(Runnable r) {
        try { r.run(); return null; } catch (IllegalArgumentException e) { return e.getMessage(); }
    }
}
