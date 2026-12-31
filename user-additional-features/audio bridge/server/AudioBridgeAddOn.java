package pixelstudios.addons.audiobridge;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.dao.BeatStore;
import pixelstudios.addons.audiobridge.service.BeatJobs;
import pixelstudios.addons.audiobridge.service.Setting;
import pixelstudios.addons.audiobridge.web.AudioBridgeRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Audio bridge add-on (2026-12-30, owner): finds a song's beats ({@link pixelstudios.addons.audiobridge.beats}), keeps
 * them per sound, and lets a video's scenes be cut to them. What it saves on a video is ordinary (scene lengths, the
 * video's music, named moments): a studio without this add-on plays and builds the video exactly the same.
 */
public final class AudioBridgeAddOn implements AddOns.Server {
    private final BeatJobs jobs = new BeatJobs();
    private final AudioBridgeRoutes routes = new AudioBridgeRoutes(jobs);

    public AudioBridgeAddOn() {}

    @Override public Response route(Request q) throws IOException { return routes.route(q); }

    /** The sounds whose beats are kept, so a Library card can say "beats found" without asking. */
    @Override public Map<String, Object> config() { return Map.of(AudioBridgeKeys.WITH_BEATS, List.copyOf(BeatStore.ids())); }

    /** The kept beats go into a full backup, and come back with it. */
    @Override public List<Path> backupDirs() { return List.of(BeatStore.dir()); }

    /** Which song a video is cut to: kept on the video by the studio (import, export, duplicate, backup). */
    @Override public Set<String> videoFields() { return Set.of(AudioBridgeKeys.VIDEO_FIELD); }

    @Override public String videoFieldError(String field, Object v) { return Setting.error(v); }

    /** (2026-12-30) In a video document the song goes by its name when no other sound has it, so a copy in another studio finds its own. */
    @Override public Object videoFieldOut(String field, Object v, Map<String, Object> reel) {
        if (!(v instanceof Map<?, ?> m)) return v;
        Map<String, Object> out = new java.util.LinkedHashMap<>(pixelstudios.util.Util.map(m));
        out.remove(AudioBridgeKeys.WAS);   // by scene id: a copy's scenes have their own
        String id = pixelstudios.util.Util.str(out, AudioBridgeKeys.AUDIO);
        Map<String, Object> a = pixelstudios.store.Store.AUDIO.get(id);
        String name = a == null ? "" : pixelstudios.util.Util.str(a, pixelstudios.util.Keys.NAME);
        if (!name.isBlank() && pixelstudios.store.Store.AUDIO.values().stream().filter(x -> pixelstudios.util.Util.str(x, pixelstudios.util.Keys.NAME).equalsIgnoreCase(name)).count() == 1) out.put(AudioBridgeKeys.AUDIO, name);
        return out;
    }

    /** And back: the song by its id or its one name; a song this studio doesn't have leaves the cut out (the scenes keep their lengths). */
    @Override public Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        if (!(v instanceof Map<?, ?> m)) return v;
        Map<String, Object> in = new java.util.LinkedHashMap<>(pixelstudios.util.Util.map(m));
        String ref = pixelstudios.util.Util.str(in, AudioBridgeKeys.AUDIO).strip();
        String id = pixelstudios.store.Store.AUDIO.containsKey(ref) ? ref : null;
        if (id == null) {
            List<String> hits = pixelstudios.store.Store.AUDIO.values().stream().filter(x -> pixelstudios.util.Util.str(x, pixelstudios.util.Keys.NAME).equalsIgnoreCase(ref)).map(x -> pixelstudios.util.Util.str(x, pixelstudios.util.Keys.ID)).toList();
            if (hits.size() == 1) id = hits.get(0);
        }
        if (id == null) { problems.add("audio_bridge: no sound “" + ref + "” in Catalog → Audios, so the video isn't marked as cut to it (its scenes keep their lengths)"); return null; }
        in.put(AudioBridgeKeys.AUDIO, id);
        return in;
    }
}
