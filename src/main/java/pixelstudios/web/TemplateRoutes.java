package pixelstudios.web;

import pixelstudios.templates.api.TemplateService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The template routes. */
public final class TemplateRoutes {
    private static TemplateService service;

    /** app.Main calls this before anything runs. */
    public static void use(TemplateService service) {
        TemplateRoutes.service = service;
    }

    // ------------------------------------------------------------ routes
    /** POST /templates/blocks {id?, from, name, note?, values?}; DELETE /templates/blocks/&lt;id&gt;;
     *  POST /templates {id?, from?, name, note?, slots, settings?}; DELETE /templates/&lt;id&gt;. */
    public static Response route(Request q) throws IOException {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("templates")) return null;
        service.load();
        Map<String, Object> body = q.body();
        if (p.size() == 2 && p.get(1).equals("tags") && q.method().equals("POST")) return service.tag(body);
        boolean blocks = p.size() >= 2 && p.get(1).equals("blocks");
        if (blocks && p.size() == 2 && q.method().equals("POST")) return service.saveBlock(body);
        if (blocks && p.size() == 3 && q.method().equals("DELETE")) return service.deleteBlock(p.get(2));
        if (!blocks && p.size() == 1 && q.method().equals("POST")) return service.saveTemplate(body);
        if (!blocks && p.size() == 2 && q.method().equals("DELETE")) return service.deleteTemplate(p.get(1));
        return null;
    }
}
