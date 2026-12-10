package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** The owner's own named voices. Each answers {voices}. */
public interface VoicePresetService {
    Resp list();

    /** {id?, name, clean?, voice?}: a new one, or one renamed or changed (what isn't sent stays). */
    Resp save(Map<String, Object> body);

    /** One taken away, into Recently deleted. */
    Resp remove(String id);
}
