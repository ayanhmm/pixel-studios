package pixelstudios.web;

import pixelstudios.catalog.api.VariantAddService;
import pixelstudios.catalog.api.VariantEditService;
import pixelstudios.catalog.api.VariantService;
import pixelstudios.http.Response;
import pixelstudios.http.Request;
import java.util.List;
import java.io.IOException;

/** A picture's variants: the routes. */
public final class VariantRoutes {
    private VariantRoutes() {}

    private static VariantService variants;
    private static VariantAddService additions;
    private static VariantEditService edits;

    /** app.Main calls this before anything runs. */
    public static void use(VariantService variants, VariantAddService additions, VariantEditService edits) {
        VariantRoutes.variants = variants;
        VariantRoutes.additions = additions;
        VariantRoutes.edits = edits;
    }

    public static Response route(Request q) throws IOException {
        List<String> p = q.parts();
        if (p.size() < 3 || !p.get(0).equals("images") || !p.get(2).equals("variants")) return null;
        String image = p.get(1);
        Response refused = variants.pictureRefusal(image);
        if (refused != null) return refused;
        if (p.size() == 3 && q.method().equals("POST")) return additions.draw(image, q.body());   // drawn on the desk (or pasted SVG code)
        if (p.size() == 4 && p.get(3).equals("upload") && q.method().equals("POST")) return additions.upload(image, q.upload(), q.filename(), q.query());   // a file from the Mac
        if (p.size() < 4) return null;
        String vid = p.get(3);
        refused = variants.variantRefusal(image, vid);
        if (refused != null) return refused;
        if (p.size() == 5 && p.get(4).equals("default") && q.method().equals("POST")) return variants.makeDefault(image, vid);
        if (p.size() == 5 && p.get(4).equals("upload") && q.method().equals("POST")) return additions.replace(image, vid, q.upload(), q.filename());   // cropped or resized
        if (p.size() != 4) return null;
        if (q.method().equals("DELETE")) return variants.delete(image, vid);
        if (!q.method().equals("POST")) return null;
        return edits.edit(image, vid, q.body());
    }
}
