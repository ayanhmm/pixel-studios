package pixelstudios.addons.audiobridge.dao;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.config.Config;
import pixelstudios.store.StoreFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The beats kept for each sound, one file per sound in {@code user-data/audio-bridge/beats/<sound id>.json}: the add-on's
 * own data, never the sound's record, so a sound without this add-on is exactly as it was.
 */
public final class BeatStore {
    private BeatStore() {}

    public static Path dir() { return Config.ud().resolve("audio-bridge").resolve("beats"); }

    private static Path file(String audio) { return dir().resolve(audio + ".json"); }

    /** A sound id that can name a file (letters, digits, dashes and underscores). */
    public static boolean safeId(String id) { return id != null && id.matches("[A-Za-z0-9_-]{1,80}"); }

    /** The beats kept for a sound, or null. */
    public static synchronized Map<String, Object> read(String audio) {
        if (!safeId(audio) || !Files.isRegularFile(file(audio))) return null;
        Map<String, Object> m = StoreFiles.readJson(file(audio), null);
        return m == null || !(m.get(AudioBridgeKeys.BEATS) instanceof java.util.List) ? null : m;
    }

    public static synchronized void write(String audio, Map<String, Object> beats) {
        StoreFiles.writeJson(file(audio), beats);
    }

    public static synchronized void delete(String audio) throws IOException {
        if (!safeId(audio)) return;
        Files.deleteIfExists(file(audio));
        StoreFiles.forget(file(audio));
    }

    /** The sounds whose beats are kept (listed afresh each time: a handful of names). */
    public static synchronized Set<String> ids() {
        Set<String> out = new TreeSet<>();
        if (Files.isDirectory(dir())) try (Stream<Path> s = Files.list(dir())) {
            s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5)).filter(BeatStore::safeId).forEach(out::add);
        } catch (IOException ignored) {
            // none listed: the files stay, and are read when asked for
        }
        return out;
    }
}
