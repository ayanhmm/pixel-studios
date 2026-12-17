package pixelstudios.http;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * One request. body = parsed JSON (or empty), raw = the bytes, upload = a streamed file for clip uploads,
 * query = the ?a=b part, defer = the page's "wait for Save" edits (header X-Defer: 1).
 */
public record Request(String method, List<String> parts, Map<String, Object> body, byte[] raw, Path upload, String filename,
                  Map<String, String> query, boolean defer) {
    public Request(String method, List<String> parts, Map<String, Object> body, byte[] raw, Path upload, String filename) {
        this(method, parts, body, raw, upload, filename, Map.of(), false);
    }
    public boolean is(String m, String... p) { return method.equals(m) && parts.equals(List.of(p)); }
}
