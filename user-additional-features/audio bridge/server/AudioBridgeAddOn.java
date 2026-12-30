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
}
