package pixelstudios.addons.covermaker.web;

import pixelstudios.addons.covermaker.api.CoverTemplateService;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.util.List;

/** GET /cover-maker/templates; POST /cover-maker/templates {id?, from?, name, layout}; DELETE /cover-maker/templates/&lt;id&gt;
 *  (into Recently deleted). */
public final class CoverTemplateRoutes {
    private final CoverTemplateService templates;

    public CoverTemplateRoutes(CoverTemplateService templates) { this.templates = templates; }

    public Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() < 2 || !p.get(0).equals("cover-maker") || !p.get(1).equals("templates")) return null;
        if (p.size() == 2 && q.method().equals("GET")) return templates.list();
        if (p.size() == 2 && q.method().equals("POST")) return templates.save(q.body());
        if (p.size() == 3 && q.method().equals("DELETE")) return templates.remove(p.get(2));
        return null;
    }
}
