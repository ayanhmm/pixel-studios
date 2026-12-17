package addontests.drawingdesk;

import pixelstudios.web.addons.Support;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the addons group: the drawing desk's ready-made shapes. */
public final class DrawingDeskChecks {
    private DrawingDeskChecks() {}

    private static List<String> cats(Map<String, JsonValue> byFile, String f) { return byFile.get(f).get("categories").map(c -> c.str("name")); }

    private static JsonValue piece(String pack, String category, String shape) { return JsonValue.obj("pack", pack, "category", category, "shape", shape); }

    /** Its ready-made shapes: packs in its folder (user-readymade-shapes/<pack>.json), read each time the desk opens. */
    public static void readyShapes() {
        JsonValue pk = Support.get("/api/drawing-desk/packs").json();
        check(!pk.truthy("problems"), pk.get("problems"));
        Map<String, JsonValue> byFile = Support.by(pk.get("packs"), "file");   // named <pack>.json, though (2026-12-16) each is a folder with one file per shape
        check(byFile.keySet().containsAll(Set.of("characters.json", "backgrounds.json", "objects.json", "animals.json")), byFile.keySet());
        check(cats(byFile, "backgrounds.json").contains("Skies") && cats(byFile, "backgrounds.json").contains("Ground and water") && cats(byFile, "characters.json").contains("Expressions"),
                cats(byFile, "backgrounds.json"), cats(byFile, "characters.json"));
        check(byFile.get("animals.json").get("for").is(List.of("character", "object")) && byFile.get("backgrounds.json").get("for").is(List.of("scene")));
        JsonValue sh = byFile.get("characters.json").get("categories").get(0).get("shapes").get(0);
        check(sh.str("svg").startsWith("<svg") && sh.str("svg").contains("data-desk-layer"), sh);
        int shapes = 0, described = 0;
        for (JsonValue p : pk.get("packs")) for (JsonValue c : p.get("categories")) for (JsonValue s : c.get("shapes")) { shapes++; if (!s.str("description").isBlank()) described++; }
        check(shapes >= 160 && described == shapes, shapes, described);   // (2026-12-16, owner) every shipped shape says what it is
        check(byFile.get("characters.json").str("folder").equals("characters")
                && Files.isRegularFile(TestEnvironment.ROOT.resolve("user-additional-features/drawing desk/user-readymade-shapes/characters/hair/bun.json")), "a pack is a folder, one file per shape");
        // (2026-12-09, owner: "add index files with each pack") an index per pack, kept beside it, not itself a pack; shapes by
        // name; a character put together from pieces on the rig, jointed, recoloured, face under the hair
        JsonValue ix = Support.get("/api/drawing-desk/packs/index").json().get("packs");   // every pack, names only: one short answer
        check(Set.copyOf(ix.map(p -> p.str("pack") + ".json")).equals(byFile.keySet()) && Support.asciiLength(ix) < 12000, ix.strs("pack"));
        check(ix.find(p -> p.str("pack").equals("characters")).get("categories").find(c -> c.str("name").equals("Hair")).get("shapes").contains("Bun"));
        JsonValue one = Support.get("/api/drawing-desk/packs/index?pack=characters").json();   // one pack: layers and colours
        JsonValue hair = one.get("categories").find(c -> c.str("name").equals("Hair"));
        check(hair.get("shapes").any(s -> s.str("name").equals("Bun") && s.truthy("layers") && s.truthy("colors")), hair);
        check(Support.status("/api/drawing-desk/packs/index?pack=nope") == 404);
        check(Files.isRegularFile(TestEnvironment.ROOT.resolve("user-additional-features/drawing desk/user-readymade-shapes/characters.index.json")));
        check(!Support.get("/api/drawing-desk/packs").json().get("packs").strs("file").contains("characters.index.json"), "an index isn't a pack");
        JsonValue got = Support.get("/api/drawing-desk/shapes?pack=characters&category=Hair&names=" + Text.quote("Bun|Nope")).json();
        check(got.get("shapes").strs("name").equals(List.of("Bun")) && got.get("missing").is(List.of("Nope")) && got.get("shapes").get(0).str("svg").contains("<svg")
                && got.get("shapes").get(0).str("description").contains("bun"), got);
        Http.Res bad = Support.get("/api/drawing-desk/shapes?pack=characters&category=Hair&names=Nope");
        check(bad.status() == 404 && bad.json().toString().contains("Ponytail"), "a wrong name gets the real names");
        // (2026-12-16) the ready-made shapes are a search source: the studio's search finds one by its description
        JsonValue found = Support.get("/api/search?source=readymades&q=" + Text.quote("hair bun")).json();
        JsonValue first = found.get("results").get(0);
        check(first.str("source").equals("readymades") && first.str("name").equals("Bun") && first.get("ref").str("get").startsWith("/api/drawing-desk/shapes?"), found);
        check(Support.get(first.get("ref").str("get")).json().get("shapes").strs("name").equals(List.of("Bun")), "the ref fetches the shape");
        compose();
        MouthShapesChecks.run();   // (2026-12-16) the nine lip-sync mouth shapes
    }

    private static void compose() {
        String[][] wanted = {{"Hair", "Bun"}, {"Faces", "Round"}, {"Eyes", "Shiny"}, {"Mouths (closed)", "Smile"}, {"Mouths (open, talking)", "Open"}, {"Bodies", "Kurta"},
                {"Arms (both)", "Long sleeves"}, {"Legs (both)", "Trousers"}, {"Held items (right hand)", "Book"}};
        JsonValue pcs = JsonValue.arr();
        for (String[] w : wanted) pcs.add(piece("characters", w[0], w[1]));
        pcs.get(0).put("colors", JsonValue.obj("#b9b9b9", "#b8b8b8"));
        JsonValue cm = Support.post("/api/drawing-desk/compose", JsonValue.obj("kind", "character", "name", "x", "jointed", true, "save", false, "pieces", pcs)).json();
        String svg = cm.str("svg");
        for (String part : List.of("ps-head", "ps-eyes", "ps-mouth-closed", "ps-mouth-open", "ps-arm-l", "ps-forearm-l", "ps-arm-r", "ps-forearm-r", "ps-held", "ps-leg-l", "ps-shin-l", "ps-leg-r", "ps-shin-r"))
            check(svg.contains("id=\"" + part + "\""), part);
        check(svg.contains("#b8b8b8") && svg.indexOf("fill=\"#e3ad78\"") >= 0 && svg.indexOf("fill=\"#e3ad78\"") < svg.indexOf("#b8b8b8"), "recoloured, the face under the hair");
        int arm = svg.indexOf("id=\"ps-forearm-r\""), held = svg.indexOf("id=\"ps-held\""), head = svg.indexOf("id=\"ps-head\"");
        check(arm >= 0 && arm < held && held < head, "the held item rides on the forearm");
        eq(Support.status("POST", "/api/drawing-desk/compose", JsonValue.obj("kind", "character", "pieces", JsonValue.arr(piece("characters", "Hair", "Nope")))), 400);
        Http.Res half = Support.post("/api/drawing-desk/compose", JsonValue.obj("kind", "character", "pieces", JsonValue.arr(pcs.get(0), pcs.get(1), piece("characters", "Hair", "Nope"))));
        check(half.status() == 400 && half.json().toString().contains("Nothing saved"), "a wrong piece isn't left out quietly");
        Http.Res sc = Support.post("/api/drawing-desk/compose", JsonValue.obj("kind", "scene", "name", "AP compose place",
                "pieces", JsonValue.arr(piece("backgrounds", "Skies", "Day sky"), piece("backgrounds", "Ground and water", "Grass"))));
        check(sc.status() == 200 && sc.json().str("id").startsWith("img-") && sc.json().get("tags").contains("place"), sc);
        Http.call("DELETE", "/api/images/" + sc.json().str("id"));
    }
}
