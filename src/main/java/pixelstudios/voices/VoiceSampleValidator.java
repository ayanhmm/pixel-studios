package pixelstudios.voices;

import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Whether a voice sample can be saved as sent: each check says why not, or null. */
final class VoiceSampleValidator {
    private VoiceSampleValidator() {}

    private static final List<String> FIELDS = List.of("id", "name", "description", "tags", "language", "said", "sample_ok", "audio", "from", "to", "variants");
    private static final List<String> VARIANT = List.of("id", "delivery", "said", "audio", "from", "to");

    /** was: the sample as it is, or null for a new one. */
    static String error(Map<String, Object> b, Map<String, Object> was) {
        for (String k : b.keySet()) if (!FIELDS.contains(k)) return "A voice sample has " + String.join(", ", FIELDS) + ".";
        String name = b.containsKey(Keys.NAME) || was == null ? Util.str(b, Keys.NAME).strip() : Util.str(was, Keys.NAME);
        if (name.isEmpty() || name.length() > VoiceSamples.MAX_NAME) return "Give the voice sample a name of 1 to " + VoiceSamples.MAX_NAME + " characters.";
        if (tooLong(b, Keys.DESCRIPTION, VoiceSamples.MAX_WORDS)) return "The description is text of at most " + VoiceSamples.MAX_WORDS + " characters.";
        if (tooLong(b, Keys.LANGUAGE, 20)) return "The language is one of the studio's, like en or hi.";
        if (tooLong(b, VoiceSampleSaving.SAID, VoiceSamples.MAX_SAID)) return "The words it says are at most " + VoiceSamples.MAX_SAID + " characters.";
        if (was == null && !Util.truthy(b, Keys.AUDIO)) return "Choose the recording: a sound from the Library.";
        boolean allowed = b.containsKey(Keys.SAMPLE_OK) ? b.get(Keys.SAMPLE_OK) == Boolean.TRUE : was != null && Util.truthy(was, Keys.SAMPLE_OK);
        if (!allowed) return "Tick that it is your own voice, or that you have permission to use it.";
        String bad = cutError(b);
        return bad != null ? bad : variantsError(b.get(Keys.VARIANTS), was);
    }

    private static String variantsError(Object sent, Map<String, Object> was) {
        if (sent == null) return null;
        if (!(sent instanceof List<?> l) || l.size() > VoiceSamples.MAX_VARIANTS) return "variants is a list of at most " + VoiceSamples.MAX_VARIANTS + " {delivery, audio, from, to, said}.";
        Set<String> seen = new HashSet<>();
        for (Object o : l) {
            Map<String, Object> v = Util.map(o);
            for (String k : v.keySet()) if (!VARIANT.contains(k)) return "A variant has " + String.join(", ", VARIANT) + ".";
            Map<String, Object> old = find(was, Util.str(v, Keys.ID));
            if (!Util.str(v, Keys.ID).isEmpty() && old == null) return "No such variant: " + Util.str(v, Keys.ID);
            String delivery = v.containsKey(Keys.DELIVERY) || old == null ? Deliveries.nameOf(v.get(Keys.DELIVERY)) : Util.str(old, Keys.DELIVERY);
            if (delivery.isEmpty()) return "Choose the dialogue delivery each variant is said in.";
            if (!Deliveries.byName().containsKey(delivery)) return "“" + delivery + "” isn't one of the dialogue deliveries.";
            if (!seen.add(delivery)) return "There are two variants for “" + delivery + "”: keep one.";
            if (old == null && !Util.truthy(v, Keys.AUDIO)) return "Choose the recording for “" + delivery + "”.";
            if (tooLong(v, VoiceSampleSaving.SAID, VoiceSamples.MAX_SAID)) return "The words it says are at most " + VoiceSamples.MAX_SAID + " characters.";
            String bad = cutError(v);
            if (bad != null) return bad;
        }
        return null;
    }

    static Map<String, Object> find(Map<String, Object> sample, String variant) {
        if (sample != null && !variant.isEmpty()) for (Map<String, Object> v : VoiceSamples.variants(sample)) if (Util.str(v, Keys.ID).equals(variant)) return v;
        return null;
    }

    private static boolean tooLong(Map<String, Object> b, String key, int most) { return b.get(key) != null && !(b.get(key) instanceof String s && s.length() <= most); }

    /** The part of the sound that is kept, {from, to} in seconds. */
    private static String cutError(Map<String, Object> x) {
        for (String k : List.of(Keys.FROM, Keys.TO)) if (x.get(k) != null && !(x.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() < 86_400)) return k + " is a moment in the sound, in seconds.";
        return null;
    }
}
