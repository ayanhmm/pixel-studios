package pixelstudios.addons.covermaker.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The cover templates: the built-in ones and the owner's own. */
public interface CoverTemplateService {
    /** Reads the owner's own from their files. */
    void load();

    /** {templates}: the owner's own, newest first, then the built-in ones (read again first). */
    Response list();

    /** {id?, from?, name, description?, layout, size?}: a new one, or one changed. Answers the template. */
    Response save(Map<String, Object> body);

    /** One of the owner's own, into Recently deleted. */
    Response remove(String id);
}
