package pixelstudios.addons.explainerblocks.service;

import pixelstudios.addons.explainerblocks.validation.ExplainerCheck;
import pixelstudios.catalog.Story;
import pixelstudios.store.Records;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A video's explainers as a video document writes them (scenes by number, comic pictures by name), and back. */
public final class ExplainerDocument {
    private ExplainerDocument() {}

    public static Object out(Object v, Map<String, Object> reel) {
        if (!(v instanceof Map<?, ?> m)) return v;
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        Map<String, Object> out = new LinkedHashMap<>();
        for (int k = 0; k < clips.size(); k++) {
            Object items = m.get(Util.str(clips.get(k), Keys.ID));
            if (!(items instanceof List<?> l) || l.isEmpty()) continue;
            List<Object> copy = new ArrayList<>();
            for (Object o : l) { Map<String, Object> it = Json.copy(Util.map(o)); for (Map<String, Object> p : panels(it)) if (p.get("picture") != null) { Map<String, Object> x = Story.item(reel, Util.str(p, "picture")); if (x != null) p.put("picture", Util.str(x, Keys.NAME)); else p.remove("picture"); } copy.add(it); }
            out.put(String.valueOf(k + 1), copy);
        }
        return out.isEmpty() ? null : out;
    }

    /** Back from a document: scene numbers (or this video's scene ids) to ids, picture names to the video's or its project's
     *  cards. A scene that isn't there, or a block that's wrong, is left out with a note. */
    public static Object in(Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m)) { problems.add("explainers is {scene number: [blocks]}: left out"); return null; }
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String key = String.valueOf(e.getKey()).strip(), id = null;
            if (key.matches("\\d{1,4}") && Integer.parseInt(key) >= 1 && Integer.parseInt(key) <= sceneIds.size()) id = sceneIds.get(Integer.parseInt(key) - 1);
            else if (clips.stream().anyMatch(c -> Util.str(c, Keys.ID).equals(key)) || sceneIds.contains(key)) id = key;
            if (id == null) { problems.add("explainers: scene " + key + " isn't one of this video's scenes: its blocks are left out"); continue; }
            if (!(e.getValue() instanceof List<?> l)) { problems.add("explainers: scene " + key + " is a list of blocks: left out"); continue; }
            List<Object> kept = new ArrayList<>();
            int n = 0;
            for (Object o : l) {
                n++;
                if (kept.size() >= ExplainerCheck.MAX_A_SCENE) { problems.add("explainers: scene " + key + ": only the first " + ExplainerCheck.MAX_A_SCENE + " blocks are kept"); break; }
                Map<String, Object> it = Json.copy(Util.map(o));
                for (Map<String, Object> p : panels(it)) {
                    if (p.get("picture") == null) continue;
                    String id2 = pic(reel, String.valueOf(p.get("picture")));
                    if (id2 != null) p.put("picture", id2);
                    else if (checking) p.put("picture", "pending");
                    else { problems.add("explainers: scene " + key + ": no picture called “" + p.get("picture") + "”: that panel has none"); p.remove("picture"); }
                }
                String bad = ExplainerCheck.itemError(it);
                if (bad != null) { problems.add("explainers: scene " + key + ", block " + n + ": " + bad + ": left out"); continue; }
                kept.add(it);
            }
            if (!kept.isEmpty()) out.put(id, kept);
        }
        return out.isEmpty() ? null : out;
    }

    static List<Map<String, Object>> panels(Map<String, Object> it) {
        return "comic-panels".equals(it.get("block")) ? Util.maps(Util.map(it.get("data")).get("panels")) : List.of();
    }
    static String pic(Map<String, Object> reel, String ref) {
        String r = ref.strip();
        if (Story.item(reel, r) != null) return r;
        for (Map<String, Object> owner : List.of(reel, Records.project(reel))) for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.NAME).equalsIgnoreCase(r)) return Util.str(x, Keys.ID);
        return null;
    }
}
