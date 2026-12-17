package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;

import static testsupport.helpers.Check.check;

/** Test group: variants_migrate. */
final class VariantsMigrateTests {
    private VariantsMigrateTests() {}

    /**
     * 2026-12-03: a picture without its background made before (a hidden picture of its own, {parent}) becomes its
     * picture's variant on start; a card that used it uses the picture with that variant.
     */
    static void variantsMigrate(TestContext ctx) {
        SecondStudio s = new SecondStudio(ctx, "variants", "variants server");
        JsonValue made = JsonValue.obj();
        s.run(() -> {
            Api.Other a = s.call("POST", "/api/images/code", JsonValue.obj("name", "Old lamp", "svg", Fixtures.RIGGED.replace("ps-", "x-"), "tags", JsonValue.arr("thing")));
            Api.Other b = s.call("POST", "/api/images/code", JsonValue.obj("name", "Old lamp", "svg", Fixtures.RIGGED.replace("ps-", "y-"), "tags", JsonValue.arr("thing")));
            Api.Other pr = s.call("POST", "/api/projects", JsonValue.obj("name", "Mig", "topic", "t", "site", "kling", "format", "vertical"));
            Api.Other c = s.call("POST", "/api/projects/" + pr.json().str("id") + "/images", JsonValue.obj("kind", "thing", "name", "Lamp", "notes", ""));
            Api.Other used = s.call("POST", "/api/projects/" + pr.json().str("id") + "/images/" + c.json().str("id") + "/image?from_image=" + b.json().str("id"));
            check(a.status() == 200 && b.status() == 200 && pr.status() == 200 && c.status() == 200 && used.status() == 200, a, b, pr, c);
            made.put("parent", a.json().str("id")).put("cut", b.json().str("id")).put("project", pr.json().str("id")).put("card", c.json().str("id"));
        });
        Path lib = s.filesNamed(made.str("cut") + ".json").get(0);   // made into an old cut-out of the first, as before 2026-12-03
        JsonValue rec = Text.json(lib).with("hidden", true, "parent", made.str("parent"), "cutout_by", "stand-in", "transparent", true, "source", "background removal: Stand-in");
        Text.write(lib, rec.toString());
        s.run(() -> {
            JsonValue s2 = s.call("GET", "/api/state").json();
            JsonValue imgs = s2.get("images");
            check(!imgs.strs("id").contains(made.str("cut")) && !Files.exists(lib), "the old cut-out is still a picture of its own");
            JsonValue v = imgs.byId(made.str("parent")).get("variants").get(0);
            check(v.str("name").equals("No background") && v.str("was").equals(made.str("cut")) && v.str("cutout_by").equals("stand-in") && v.get("file").is(rec.get("file")), v);
            JsonValue card = s2.get("projects").byId(made.str("project")).get("images").byId(made.str("card"));
            check(card.str("library").equals(made.str("parent")) && card.get("variant").is(v.str("id")), card);
        });
    }
}
