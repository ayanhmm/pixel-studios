package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.catalog.api.CardLibraryService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** The routes every library of cards in folders shares. */
final class CardLibraryRoutes {
    private CardLibraryRoutes() {}

    /** The shared routes (see catalog.CardLibrary), under /&lt;api&gt; with its folders at /&lt;foldersKey&gt;; null when it
     *  isn't one of them. */
    static Response route(Request q, String api, String foldersKey, CardLibraryService library) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals(api)) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 2 && p.get(1).equals("samples") && q.method().equals("GET")) return library.samples();
        if (p.size() >= 2 && p.get(1).equals(foldersKey) && q.method().equals("POST")) return library.folders(p.size() > 2 ? p.get(2) : "", body);
        String id = p.size() == 2 ? p.get(1) : Util.str(body, Keys.ID);
        if ((p.size() == 1 || p.size() == 2) && q.method().equals("POST")) return library.save(id, body);
        if (p.size() == 2 && q.method().equals("DELETE")) return library.delete(id);
        return null;
    }
}
