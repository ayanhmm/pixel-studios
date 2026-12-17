package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.catalog.api.CardLibraryService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.instructions.api.InstructionService;
import java.util.List;

/** User's instructions: Global Instructions, Creation style and Guides. */
public final class InstructionRoutes {
    private InstructionRoutes() {}

    /** The three lists, and the cards of each. */
    private static InstructionService service;
    private static CardLibraryService instructionCards, styleCards, guideCards;

    /** app.Main calls this before anything runs. */
    public static void use(InstructionService service, CardLibraryService instructionCards, CardLibraryService styleCards, CardLibraryService guideCards) {
        InstructionRoutes.service = service;
        InstructionRoutes.instructionCards = instructionCards;
        InstructionRoutes.styleCards = styleCards;
        InstructionRoutes.guideCards = guideCards;
    }

    static Response instructions(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("instructions")) return null;
        if (p.size() == 1 && q.method().equals("GET"))
            return service.instructions(q.query().getOrDefault(Keys.PROJECT, ""));   // ?project=<id>: that project's own, as an agent reads them
        return CardLibraryRoutes.route(q, "instructions", "topics", instructionCards);
    }

    static Response styles(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("styles")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.styles();
        return CardLibraryRoutes.route(q, "styles", "headers", styleCards);
    }

    static Response guides(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("guides")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.guides();
        return CardLibraryRoutes.route(q, "guides", "topics", guideCards);
    }
}
