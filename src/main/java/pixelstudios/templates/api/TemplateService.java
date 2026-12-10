package pixelstudios.templates.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** The owner's scene templates and blocks: saving, tagging and removing them. */
public interface TemplateService {
    /** Reads the saved templates and blocks, if that isn't done yet. */
    void load();

    /** {id: a template or block, tags: [..]} */
    Resp tag(Map<String, Object> body) throws IOException;

    /** {id?, from, name, note?, values?} */
    Resp saveBlock(Map<String, Object> body) throws IOException;

    /** A block of the owner's, into Recently deleted. */
    Resp deleteBlock(String id) throws IOException;

    /** {id?, from?, name, note?, slots, settings?} */
    Resp saveTemplate(Map<String, Object> body) throws IOException;

    /** A template of the owner's, into Recently deleted. */
    Resp deleteTemplate(String id) throws IOException;
}
