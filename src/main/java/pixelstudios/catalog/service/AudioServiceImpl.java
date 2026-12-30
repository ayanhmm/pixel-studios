package pixelstudios.catalog.service;

import pixelstudios.catalog.Unlink;
import pixelstudios.lipsync.MouthCache;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.AudioRhythm;
import pixelstudios.catalog.SoundTriggers;
import pixelstudios.catalog.api.AudioService;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.catalog.validation.SoundSuggestValidator;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/** The Catalog's sounds: their files and what is kept about them. */
public final class AudioServiceImpl implements AudioService {
    @Override public Response upload(Path upload, String filename, Map<String, String> query) throws IOException {
        Path name = Path.of(filename).getFileName();
        String ext = FileTypes.ext(name);
        if (upload == null || !FileTypes.AUDIO_EXT.contains(ext)) return Response.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
        String title = query.getOrDefault(Keys.NAME, "").strip();
        if (title.isEmpty()) title = Util.stem(name.toString());
        String bad = MediaDetails.editError(MediaDetails.sentWith(query));
        if (bad != null) return Response.err(400, bad);
        String kind = List.of("voice", "effect").contains(query.getOrDefault(Keys.KIND, "")) ? query.get(Keys.KIND) : "music";
        Path dst = MediaStore.freeFile(Library.audioDir().resolve("files"), title, ext);
        Files.move(upload, dst, StandardCopyOption.REPLACE_EXISTING);
        double d = Probe.duration(dst);
        if (d <= 0) { Files.deleteIfExists(dst); return Response.err(400, "That file couldn't be read as audio."); }
        Map<String, Object> a = Util.obj(Keys.ID, Util.newId("aud"), Keys.NAME, title, Keys.KIND, kind, Keys.FILE, UserData.relative(dst), Keys.DURATION, d,
                Keys.CREATED, Util.stamp(), Keys.NOTE, "");
        List<Object> tg = MediaDetails.tags(List.of(query.getOrDefault(Keys.TAGS, "").split(",")).stream().map(String::strip).filter(x -> !x.isEmpty()).map(x -> (Object) x).toList());
        if (tg != null && !tg.isEmpty()) a.put(Keys.TAGS, tg);   // (2026-12-02) e.g. "uploaded voice"
        MediaDetails.applyEdit(a, MediaDetails.sentWith(query), false);
        Store.putAudio(Util.str(a, Keys.ID), a);
        MediaStore.saveAudio(a);
        return Response.ok(Library.audioOut(a));
    }

    @Override public Response edit(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> a = Store.AUDIO.get(id);
        if (a == null) return missing();
        String bad = MediaDetails.editError(body);
        if (bad != null) return Response.err(400, bad);
        List<Object> triggers = body.containsKey(CatalogKeys.TRIGGERS) ? SoundTriggers.triggers(body.get(CatalogKeys.TRIGGERS)) : null;
        if (body.containsKey(CatalogKeys.TRIGGERS) && triggers == null) return Response.err(400, SoundTriggers.ERROR);
        if (body.containsKey(Keys.RHYTHM) && (bad = AudioRhythm.error(body.get(Keys.RHYTHM))) != null) return Response.err(400, bad);   // (2026-12-30) its rhythm, when known
        MediaDetails.applyEdit(a, body, true);
        AudioRhythm.apply(a, body);
        if (triggers != null) { if (triggers.isEmpty()) a.remove(CatalogKeys.TRIGGERS); else a.put(CatalogKeys.TRIGGERS, triggers); }   // (2026-12-11) none: the built-in ones
        if (List.of("music", "voice", "effect").contains(Util.str(body, Keys.KIND))) a.put(Keys.KIND, Util.str(body, Keys.KIND));
        if (body.containsKey(Keys.NOTE)) a.put(Keys.NOTE, Util.str(body, Keys.NOTE).strip());
        MediaStore.saveAudio(a);
        return Response.ok(Library.audioOut(a));
    }

    @Override public Response suggest(Map<String, Object> body) {
        String bad = SoundSuggestValidator.error(body);
        if (bad != null) return Response.err(400, bad);
        return Response.ok(Util.obj(CatalogKeys.SUGGESTIONS, SoundTriggers.dictionary().suggest(Util.list(body.get(Keys.WORDS)), Util.list(body.get(Keys.SFX)), Store.AUDIO.values())));
    }

    @Override public Response delete(String id, boolean force) throws IOException {
        Map<String, Object> a = Store.AUDIO.get(id);
        if (a == null) return missing();
        // (code review 2026-12-08 #10) not while a template, scene, project, video, picture or movement uses it (their
        // saves would be refused after). A scene's own voice isn't counted: a missing voice is shown and made again.
        List<String> users = MediaStore.usesOf(Util.str(a, Keys.ID), "", true);
        if (!users.isEmpty() && !force) return Response.err(409, MediaStore.inUseAsk(users, "sound"));   // (2026-12-24, owner) warn, and on "delete anyway" take it off them
        if (!users.isEmpty()) Unlink.everywhere(Util.str(a, Keys.ID), "");
        Path file = Bin.ud(Util.str(a, Keys.FILE));
        // (lip sync, the owner's review) its saved mouth shapes go with it, and come back if it's restored
        MediaDetails.toBin(Store::removeAudio, "audio", a, Library.audioDir().resolve(Util.str(a, Keys.ID) + ".json"), file, file == null ? null : MouthCache.fileFor(file));
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response unanswered(String id) { return Store.AUDIO.get(id) == null ? missing() : null; }

    private static Response missing() { return Response.err(404, "No such audio."); }
}
