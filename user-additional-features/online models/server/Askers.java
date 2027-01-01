package pixelstudios.addons.onlinemodels;

import java.util.Map;

/**
 * Which class asks each company (2027-01-01): a definition's "asks" names one. A new company is one class and one line here; its
 * folder in user-accessible-models/ says the rest (name, models, prices, what it does).
 */
final class Askers {
    private Askers() {}

    private static final Map<String, Asker> ALL = Map.ofEntries(
            Map.entry("google", GoogleAsk::ask),
            Map.entry("cloudflare", CloudflareAsk::ask),
            Map.entry("fal", FalAsk::ask),
            Map.entry("sarvam", SarvamAsk::ask),
            Map.entry("elevenlabs", ElevenLabsAsk::ask),
            Map.entry("groq", GroqAsk::ask),
            Map.entry("voyage", VoyageAsk::ask),
            Map.entry("photoroom", PhotoroomAsk::ask),
            Map.entry("sightengine", SightengineAsk::ask),
            Map.entry("vizard", VizardAsk::ask),
            Map.entry("opusclip", OpusClipAsk::ask),
            Map.entry("shotstack", ShotstackAsk::ask),
            Map.entry("creatomate", CreatomateAsk::ask));

    /** The asker a definition names, or null. */
    static Asker of(String id) { return ALL.get(id); }
}
