package pixelstudios.web.catalog;

import testsupport.helpers.Ctx;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.stream.IntStream;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: variants (the picture's own variants; what scenes do with them is in VariantsInScenes). */
final class VariantsTests {
    private VariantsTests() {}

    static J index(Ctx ctx) { return Text.json(ctx.data.resolve("media/image-index.json")); }

    /**
     * 2026-12-03 (owner): an image's variants: named versions of one picture, each a file; a rigged image's keep its
     * parts; the default can be named and changed; a variant may have its own movements; cards and scenes pick them
     * (scenes also switch at moments); video JSON names them; Recently deleted keeps a deleted one.
     */
    static void variants(Ctx ctx) {
        J hero = ok("/api/images/code", J.obj("name", "TEST var hero", "svg", Fixtures.RIGGED, "tags", J.arr("character")));
        String hid = hero.str("id"), variants = "/api/images/" + hid + "/variants";
        String armour = Fixtures.RIGGED.replace("#e3ad78", "#888888");
        String lacking = Fixtures.RIGGED.replace("<g id=\"ps-leg-l\" data-pivot=\"89 252\"><rect x=\"79\" y=\"248\" width=\"20\" height=\"130\"/></g>", "");
        Http.Res d = Http.call("POST", variants, J.obj("name", "Armour", "svg", lacking));
        check(d.status() == 400 && d.error().contains("leg-l"), d);   // a rigged picture's variant keeps its parts
        Path png = ctx.tmp().resolve("var.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=40x40", "-frames:v", "1", png);
        d = Calls.upload(variants + "/upload?name=Photo", Text.bytes(png), "p.png");
        check(d.status() == 400 && d.error().contains("SVG"), d);
        J im = ok(variants, J.obj("name", "Armour", "svg", armour));
        J av = im.get("variants").get(0);
        String avId = av.str("id");
        check(av.str("name").equals("Armour") && av.get("rig").is(hero.get("rig")) && av.str("url").endsWith(".svg") && im.str("variant_id").startsWith("v-") && !av.has("missing"), im);
        check(Calls.post(variants, J.obj("name", "armour", "svg", armour)) == 400);   // names are its own (any case)
        check(Calls.post(variants + "/default", J.obj("name", "Armour")) == 400);
        im = ok(variants + "/default", J.obj("name", "Royal"));   // the default named
        check(im.str("variant_name").equals("Royal"), im);
        // (2026-12-03) each variant's own description and tags, for agents (the default's too); they go with it when it becomes the default
        check(Calls.post(variants + "/" + avId, J.obj("description", "x".repeat(1001))) == 400);
        check(Calls.post(variants + "/" + avId, J.obj("tags", IntStream.range(0, 13).mapToObj(k -> "t" + k).toList())) == 400);
        ok(variants + "/" + avId, J.obj("description", "Steel armour, a red plume", "tags", "Armour, war"));
        im = ok(variants + "/default", J.obj("description", "Gold crown, silk robes", "tags", J.arr("royal")));
        check(im.str("variant_description").equals("Gold crown, silk robes") && im.get("variant_tags").is(J.arr("royal")) && im.get("variants").get(0).get("tags").is(J.arr("armour", "war")), im);
        J idx = index(ctx);
        J ie = idx.get("images").byId(hid);
        check(ie.str("variant_description").equals("Gold crown, silk robes") && ie.get("variants").get(0).str("description").equals("Steel armour, a red plume")
                && ie.get("variants").get(0).get("tags").is(J.arr("armour", "war")), ie);
        // its own movements (only that variant); null: the picture's again
        check(Calls.post(variants + "/" + avId, J.obj("moves", J.obj("moves", J.obj("talk", J.obj("speed", 9))))) == 400);
        im = ok(variants + "/" + avId, J.obj("moves", J.obj("moves", J.obj("blink", J.obj("on", false)))));
        check(im.get("variants").get(0).get("moves").is(J.obj("moves", J.obj("blink", J.obj("on", false)))), im.get("variants").get(0));
        // the default changed: drawings, names and ids change places; its own movements become the picture's
        String wasFile = im.str("file"), wasId = im.str("variant_id");
        im = ok(variants + "/" + avId + "/default");
        check(im.str("variant_id").equals(avId) && im.str("variant_name").equals("Armour") && im.get("file").is(av.str("file"))
                && im.get("moves").is(J.obj("moves", J.obj("blink", J.obj("on", false)))), im);
        J old = im.get("variants").get(0);
        check(old.str("id").equals(wasId) && old.str("name").equals("Royal") && old.str("file").equals(wasFile) && !old.has("moves"), old);
        check(im.str("variant_description").equals("Steel armour, a red plume") && im.get("variant_tags").is(J.arr("armour", "war"))
                && old.str("description").equals("Gold crown, silk robes") && old.get("tags").is(J.arr("royal")), im, old);
        idx = index(ctx);
        eq(idx.get("images").byId(hid).get("variants").strs("name"), J.arr("Royal"));
        VariantsInScenes.run(hid, avId, wasId);
    }
}
