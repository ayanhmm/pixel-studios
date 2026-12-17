package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The owner's own named voices. Each answers {voices}. */
public interface VoicePresetService {
    Response list();

    /** {id?, name, clean?, voice?}: a new one, or one renamed or changed (what isn't sent stays). */
    Response save(Map<String, Object> body);

    /** One taken away, into Recently deleted. */
    Response remove(String id);
}
