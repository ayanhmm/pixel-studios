package pixelstudios.imports.validation;

import pixelstudios.http.Resp;
import pixelstudios.imports.Import;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.util.Map;

/** Whether what is sent as a document to import is one: body.doc, which is the document itself or its text as pasted. */
public final class ImportDocValidator {
    private ImportDocValidator() {}

    /** A document as sent: the object (doc), or what's wrong with it (error). */
    public record Pasted(Map<String, Object> doc, Resp error) {}

    /** A video's document. */
    public static Pasted video(Object doc) {
        if (doc instanceof String s) {   // the text as pasted
            if (s.length() > Import.MAX_CHARS) return new Pasted(null, Resp.err(400, "That's too long to be a video (over 2 MB)."));
            try { doc = Json.parse(s); } catch (RuntimeException e) { return new Pasted(null, Resp.err(400, "That isn't JSON: " + e.getMessage())); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return new Pasted(null, Resp.err(400, "doc must be a JSON object: a video (see the format: /video-format.json)"));
        return new Pasted(U.map(dm), null);
    }

    /** A whole project's document. */
    public static Pasted project(Object doc) {
        if (doc instanceof String str) {
            if (str.length() > Import.MAX_CHARS * 4) return new Pasted(null, Resp.err(400, "That's too long to be a project (over 8 MB)."));
            try { doc = Json.parse(str); } catch (RuntimeException e) { return new Pasted(null, Resp.err(400, "That isn't JSON: " + e.getMessage())); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return new Pasted(null, Resp.err(400, "doc must be a JSON object: a project (see the format: /project-format.json)"));
        return new Pasted(U.map(dm), null);
    }
}
