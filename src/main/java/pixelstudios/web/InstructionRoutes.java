package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.catalog.api.CardLibraryService;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.instructions.api.InstructionService;
import java.util.List;

/** User's instructions: Global Instructions, Creation style and Guides. */
public final class InstructionRoutes {
    private InstructionRoutes() {}

    /** Set by app.Main: the three lists, and the cards of each. */
    public static InstructionService service;
    public static CardLibraryService instructionCards, styleCards, guideCards;

    static Resp instructions(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("instructions")) return null;
        if (p.size() == 1 && q.method().equals("GET"))
            return service.instructions(q.query().getOrDefault(Keys.PROJECT, ""));   // ?project=<id>: that project's own, as an agent reads them
        return CardLibraryRoutes.route(q, "instructions", "topics", instructionCards);
    }

    static Resp styles(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("styles")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.styles();
        return CardLibraryRoutes.route(q, "styles", "headers", styleCards);
    }

    static Resp guides(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("guides")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.guides();
        return CardLibraryRoutes.route(q, "guides", "topics", guideCards);
    }
}
