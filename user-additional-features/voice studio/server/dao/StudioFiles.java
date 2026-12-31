package pixelstudios.addons.voicestudio.dao;

import pixelstudios.catalog.VoiceSamples;
import pixelstudios.config.Config;
import pixelstudios.store.Store;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.voices.VoiceEffects;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** The studio's working folder: takes and previews, and the kept takes of saved voices. */
public final class StudioFiles {
    private StudioFiles() {}

    public static Path dir() { return VoiceEffects.dir(); }   // (in the studio's core: the scene's Upload uses it too)
    /** The takes of saved voices (never cleared: the studio opens a saved voice again with them). */
    public static Path keptDir() { return dir().resolve("kept"); }

    /** A file of the studio's data as the page asks for it. */
    public static String url(Path f) { return "user-data/" + UserData.relative(f); }

    /** Where a new take goes (the folder made if need be). */
    public static Path newPiece() throws IOException {
        Files.createDirectories(dir());
        return dir().resolve("piece-" + Util.hex(6) + ".wav");
    }

    /** A made sound written into a new render file. */
    public static Path writeRender(byte[] wav) throws IOException {
        Files.createDirectories(dir());
        Path out = dir().resolve("render-" + Util.hex(6) + ".wav");
        Files.write(out, wav);
        return out;
    }

    /** The file a plan's piece names: a studio piece, or a Catalog audio. */
    public static Path pieceFile(Map<String, Object> x) {
        if (Util.truthy(x, Keys.PIECE)) {
            String id = Util.str(x, Keys.PIECE);
            if (!id.matches("(piece|kept)-[0-9a-f]{12}")) throw new IllegalArgumentException("No such piece: " + id);
            Path f = (id.startsWith("kept-") ? keptDir() : dir()).resolve(id + ".wav");
            if (!Files.isRegularFile(f)) throw new IllegalArgumentException("A take is gone (the studio keeps them a day): record it again.");
            return f;
        }
        String named = Util.str(x, Keys.AUDIO);
        if (VoiceSamples.names(named)) {   // (2026-12-31) a tuning heard on a voice sample
            Map<String, Object> s;
            synchronized (Store.LOCK) { s = VoiceSamples.get(named); }
            Path f = s == null ? null : VoiceSamples.recording(s, "");
            if (f == null) throw new IllegalArgumentException("There's no voice sample '" + named + "' in the Catalog.");
            return f;
        }
        Map<String, Object> a;
        synchronized (Store.LOCK) { a = Store.AUDIO.get(Util.str(x, Keys.AUDIO)); }
        if (a == null) throw new IllegalArgumentException("There's no audio '" + Util.str(x, Keys.AUDIO) + "' in Catalog → Audios.");
        return Config.ud().resolve(Util.str(a, Keys.FILE));
    }

    /** The studio's working files older than a day: takes and previews nobody saved. */
    public static void clearOld() {
        Path d = dir();
        if (!Files.isDirectory(d)) return;
        long cut = System.currentTimeMillis() - 24L * 3600 * 1000;
        try (var s = Files.list(d)) {
            s.filter(f -> f.getFileName().toString().matches("(piece|render)-[0-9a-f]+\\.wav")).forEach(f -> {
                try { if (Files.getLastModifiedTime(f).toMillis() < cut) Files.deleteIfExists(f); } catch (IOException ignored) { /* next time */ }
            });
        } catch (IOException ignored) { /* nothing to tidy */ }
    }
}
