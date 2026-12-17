package pixelstudios.store;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;

/**
 * The general settings (user-data/settings/settings.json), typed, with {@link Store#DEFAULT_SETTINGS} filling in what
 * the file doesn't say. Read afresh each time: the file can change while the studio runs.
 */
public record StudioSettings(List<Object> watchFolders, long ffmpegThreads, boolean acceptUnknownSource, long autosaveSeconds) {
    public static StudioSettings load() {
        var s = StoreLoader.loadSettings();
        return new StudioSettings(Util.list(s.get(Keys.WATCH_FOLDERS)), (long) Util.num(s, Keys.FFMPEG_THREADS),
                Util.truthy(s.getOrDefault(Keys.ACCEPT_UNKNOWN_SOURCE, true)), (long) Util.num(s, Keys.AUTOSAVE));
    }
}
