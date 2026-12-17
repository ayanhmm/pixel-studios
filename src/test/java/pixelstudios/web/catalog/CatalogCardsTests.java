package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Path;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: catalog_cards. Add from catalog: a card made from a Catalog picture or video, filled in from it. */
final class CatalogCardsTests {
    private CatalogCardsTests() {}

    /**
     * POST …/images {from_image} and …/videos {from_video}: the card takes the item's name, description (as notes) and kind
     * (from its tags), links its picture or video, keeps anything sent with it, and on an existing card fills only blanks.
     */
    static void catalogCards(TestContext ctx) {
        Path pic = ctx.tmp().resolve("cc.jpg");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=blue:s=200x150", "-frames:v", "1", pic);
        JsonValue town = Api.okRaw("/api/images/upload?name=Old%20town&tags=place,night", pic);
        ok("/api/images/" + town.str("id"), JsonValue.obj("description", "Narrow lanes lit by lanterns."));
        JsonValue plain = Api.okRaw("/api/images/upload?name=Mystery", pic);   // no tags, no description
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST cc p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        String rid = newReel(pr.str("id"), "TEST cc v").str("id"), base = "/api/reels/" + rid + "/images";

        // everything from the picture: name, description as notes, kind from its tags, picture linked
        JsonValue a = ok(base, JsonValue.obj("from_image", town.str("id")));
        check(a.str("name").equals("Old town") && a.str("kind").equals("place") && a.str("notes").equals("Narrow lanes lit by lanterns.")
                && a.str("library").equals(town.str("id")) && !a.str("file").isEmpty(), a);
        // what is sent with it stays
        JsonValue b = ok(base, JsonValue.obj("from_image", town.str("id"), "name", "Market", "kind", "thing", "notes", "mine"));
        check(b.str("name").equals("Market") && b.str("kind").equals("thing") && b.str("notes").equals("mine") && !b.str("file").isEmpty(), b);
        // blanks the Catalog doesn't know stay blank; no tag to go by: a thing (or the kind sent)
        JsonValue c = ok(base, JsonValue.obj("from_image", plain.str("id")));
        check(c.str("kind").equals("thing") && c.str("notes").isEmpty() && c.str("name").equals("Mystery"), c);
        check(ok(base, JsonValue.obj("from_image", plain.str("id"), "kind", "character")).str("kind").equals("character"));
        // an existing card: only blanks are filled, a picture it has is kept
        JsonValue own = ok(base, JsonValue.obj("kind", "place", "name", "Square", "notes", ""));
        JsonValue filled = ok(base, JsonValue.obj("id", own.str("id"), "from_image", town.str("id")));
        check(filled.str("name").equals("Square") && filled.str("notes").equals("Narrow lanes lit by lanterns.") && filled.str("library").equals(town.str("id")), filled);
        String file = filled.str("image");
        JsonValue again = ok(base, JsonValue.obj("id", own.str("id"), "from_image", plain.str("id"), "notes", "typed"));
        check(again.str("image").equals(file) && again.str("notes").equals("typed") && again.str("library").equals(town.str("id")), again);
        // refused: no such picture, a variant it doesn't have; nothing is added
        int before = reel(rid).get("images").size();
        check(Http.call("POST", base, JsonValue.obj("from_image", "img-nope")).status() == 400);
        Http.Res v = Http.call("POST", base, JsonValue.obj("from_image", town.str("id"), "variant", "Nope"));
        check(v.status() == 400 && reel(rid).get("images").size() == before, v);
        // it works on a project's cards too, and Undo's delete takes the card off
        JsonValue pc = ok("/api/projects/" + pr.str("id") + "/images", JsonValue.obj("from_image", town.str("id")));
        check(pc.str("library").equals(town.str("id")) && pc.str("name").equals("Old town"), pc);
        ok("DELETE", "/api/projects/" + pr.str("id") + "/images/" + pc.str("id"), null);

        // video cards
        JsonValue vid = Api.okRaw("/api/videos/upload?name=Waves&quality=360", ctx.wide);
        ok("/api/videos/" + vid.str("id"), JsonValue.obj("description", "Waves at dusk."));
        String vbase = "/api/reels/" + rid + "/videos";
        JsonValue vc = ok(vbase, JsonValue.obj("from_video", vid.str("id")));
        check(vc.str("name").equals("Waves") && vc.str("notes").equals("Waves at dusk.") && vc.str("video").equals(vid.str("id")), vc);
        JsonValue named = ok(vbase, JsonValue.obj("from_video", vid.str("id"), "name", "Sea", "notes", "mine"));
        check(named.str("name").equals("Sea") && named.str("notes").equals("mine"), named);
        JsonValue empty = ok(vbase, JsonValue.obj("name", "Blank card"));
        JsonValue got = ok(vbase, JsonValue.obj("id", empty.str("id"), "from_video", vid.str("id")));
        check(got.str("name").equals("Blank card") && got.str("notes").equals("Waves at dusk.") && got.str("video").equals(vid.str("id")), got);
        check(Http.call("POST", vbase, JsonValue.obj("from_video", "vid-nope")).status() == 400);
        check(state().get("reels").byId(rid).get("videos").size() == 3);
    }
}
