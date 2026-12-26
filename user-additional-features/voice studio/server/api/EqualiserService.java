package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** (2026-12-18) The equaliser. A band or a setting that's wrong is an IllegalArgumentException saying what. */
public interface EqualiserService {
    /** {equalisers (the ready-made ones, then the owner's), types, limits}. */
    Response list();

    /** {id?, name, bands, gain} → {equaliser, equalisers}: one of the owner's, new or changed (what isn't sent stays). */
    Response keep(Map<String, Object> body);

    /** The owner's equaliser with this id, deleted → {equalisers}. */
    Response remove(String id);

    /** {audio | piece, eq (an id or {bands, gain}), from?, length?} → {url, duration, filters}: a preview (at most a minute). */
    Response preview(Map<String, Object> body) throws IOException, InterruptedException;

    /** {video | audio} → {suggested (an equaliser's id, or "off"), name, about, voices, off, tried: [{id, name, off, url?}], before}: every equaliser made for a voice
     *  tried on its voices, the nearest to clear speech first ("off": how many dB away); nothing is changed. */
    Response suggest(Map<String, Object> body) throws IOException, InterruptedException;

    /** {audio, eq, name, tags?} → {audio}: the whole audio through the equaliser, kept in Catalog → Audios as a new one. */
    Response save(Map<String, Object> body) throws IOException, InterruptedException;

    /** The ffmpeg filters of the equaliser with this id, or null (off, flat or not found): a video's or voice card's equaliser. */
    String filters(String id);

    /** (2026-12-18) Auto-ducking: the filter that lowers a video's music under its voice (sidechaincompress: the music first,
     *  the voice second). */
    String ducking();
}
