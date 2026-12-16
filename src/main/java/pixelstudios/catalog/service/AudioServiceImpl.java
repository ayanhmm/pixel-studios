package pixelstudios.catalog.service;

import pixelstudios.lipsync.MouthCache;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.SoundTriggers;
import pixelstudios.catalog.api.AudioService;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.catalog.validation.SoundSuggestValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Probe;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/** The Catalog's sounds: their files and what is kept about them. */
public final class AudioServiceImpl implements AudioService {
    @Override public Resp upload(Path upload, String filename, Map<String, String> query) throws IOException {
        Path name = Path.of(filename).getFileName();
        String ext = FileTypes.ext(name);
        if (upload == null || !FileTypes.AUDIO_EXT.contains(ext)) return Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
        String title = query.getOrDefault(Keys.NAME, "").strip();
        if (title.isEmpty()) title = U.stem(name.toString());
        String kind = List.of("voice", "effect").contains(query.getOrDefault(Keys.KIND, "")) ? query.get(Keys.KIND) : "music";
        Path dst = MediaStore.freeFile(Library.audioDir().resolve("files"), title, ext);
        Files.move(upload, dst, StandardCopyOption.REPLACE_EXISTING);
        double d = Probe.duration(dst);
        if (d <= 0) { Files.deleteIfExists(dst); return Resp.err(400, "That file couldn't be read as audio."); }
        Map<String, Object> a = U.obj(Keys.ID, U.newId("aud"), Keys.NAME, title, Keys.KIND, kind, Keys.FILE, UserData.relative(dst), Keys.DURATION, d,
                Keys.CREATED, U.stamp(), Keys.NOTE, "");
        List<Object> tg = MediaDetails.tags(List.of(query.getOrDefault(Keys.TAGS, "").split(",")).stream().map(String::strip).filter(x -> !x.isEmpty()).map(x -> (Object) x).toList());
        if (tg != null && !tg.isEmpty()) a.put(Keys.TAGS, tg);   // (2026-12-02) e.g. "uploaded voice"
        Store.putAudio(U.str(a, Keys.ID), a);
        MediaStore.saveAudio(a);
        return Resp.ok(Library.audioOut(a));
    }

    @Override public Resp edit(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> a = Store.AUDIO.get(id);
        if (a == null) return missing();
        String bad = MediaDetails.editError(body);
        if (bad != null) return Resp.err(400, bad);
        List<Object> triggers = body.containsKey(CatalogKeys.TRIGGERS) ? SoundTriggers.triggers(body.get(CatalogKeys.TRIGGERS)) : null;
        if (body.containsKey(CatalogKeys.TRIGGERS) && triggers == null) return Resp.err(400, SoundTriggers.ERROR);
        MediaDetails.applyEdit(a, body, true);
        if (triggers != null) { if (triggers.isEmpty()) a.remove(CatalogKeys.TRIGGERS); else a.put(CatalogKeys.TRIGGERS, triggers); }   // (2026-12-11) none: the built-in ones
        if (List.of("music", "voice", "effect").contains(U.str(body, Keys.KIND))) a.put(Keys.KIND, U.str(body, Keys.KIND));
        if (body.containsKey(Keys.NOTE)) a.put(Keys.NOTE, U.str(body, Keys.NOTE).strip());
        MediaStore.saveAudio(a);
        return Resp.ok(Library.audioOut(a));
    }

    @Override public Resp suggest(Map<String, Object> body) {
        String bad = SoundSuggestValidator.error(body);
        if (bad != null) return Resp.err(400, bad);
        return Resp.ok(U.obj(CatalogKeys.SUGGESTIONS, SoundTriggers.dictionary().suggest(U.list(body.get(Keys.WORDS)), U.list(body.get(Keys.SFX)), Store.AUDIO.values())));
    }

    @Override public Resp delete(String id) throws IOException {
        Map<String, Object> a = Store.AUDIO.get(id);
        if (a == null) return missing();
        // (code review 2026-12-08 #10) not while a template, scene, project, video, picture or movement uses it (their
        // saves would be refused after). A scene's own voice isn't counted: a missing voice is shown and made again.
        List<String> users = MediaStore.usesOf(U.str(a, Keys.ID), "", true);
        if (!users.isEmpty()) return Resp.err(400, MediaStore.inUse(users));
        Path file = Bin.ud(U.str(a, Keys.FILE));
        // (lip sync, the owner's review) its saved mouth shapes go with it, and come back if it's restored
        MediaDetails.toBin(Store::removeAudio, "audio", a, Library.audioDir().resolve(U.str(a, Keys.ID) + ".json"), file, file == null ? null : MouthCache.fileFor(file));
        return Resp.ok(U.obj(Keys.OK, true));
    }

    @Override public Resp unanswered(String id) { return Store.AUDIO.get(id) == null ? missing() : null; }

    private static Resp missing() { return Resp.err(404, "No such audio."); }
}
