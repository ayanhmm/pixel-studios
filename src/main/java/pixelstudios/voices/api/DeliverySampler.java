package pixelstudios.voices.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Speaks a short line with a dialogue delivery, to hear it before it is used. */
public interface DeliverySampler {
    Response speak(Map<String, Object> body);
}
