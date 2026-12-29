package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** The second half of the variants group: cards and scenes pick them, video JSON names them, deleting and restoring. */
final class VariantsInScenes {
    private VariantsInScenes() {}

    /** hid: the picture; avId: its "Armour" variant (the default now); wasId: "Royal". */
    static void run(String hid, String avId, String wasId) {
        // a card shows a variant (its picture a copy of it); a bad one is refused, naming the ones it has
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "TEST var p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        JsonValue r = newReel(pr.str("id"), "TEST var v", java.util.List.of("a", "b"));
        String rid = r.str("id");
        JsonValue card = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "Hero", "notes", ""));
        String cardId = card.str("id"), picture = "/api/reels/" + rid + "/images/" + cardId + "/image?from_image=" + hid;
        Http.Res d = Http.call("POST", picture + "&variant=Nope");
        check(d.status() == 400 && d.error().contains("Royal"), d);
        JsonValue cc = ok(picture + "&variant=royal");
        check(cc.str("variant").equals(wasId) && cc.str("library").equals(hid), cc);
        // a scene: shows one, and changes to another at a moment
        String cid = r.get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        JsonValue good = JsonValue.obj("characters", JsonValue.arr(cardId), "variants", JsonValue.obj("characters.0", JsonValue.obj("use", avId, "switch", JsonValue.arr(JsonValue.obj("to", wasId, "when", "word:first", "offset", 0.5)))));
        ok(clip, JsonValue.obj("images", good));
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("characters.0", JsonValue.obj("use", "v-nope")), JsonValue.obj("characters.5", JsonValue.obj("use", avId)),
                JsonValue.obj("characters.0", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", avId, "when", "soon")))), JsonValue.obj("characters.0", JsonValue.obj("use", avId, "colour", 1)),
                JsonValue.obj("place", JsonValue.obj("use", avId))))
            refused(clip, cardId, bad);
        // (2026-12-03) a change's style and length; the whole scene's changes by name; a change is a moment others follow
        JsonValue styled = JsonValue.obj("characters", JsonValue.arr(cardId), "variants", JsonValue.obj(
                "characters.0", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", avId, "when", "word:first", "style", "fade", "duration", 1.2))),
                "all", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", "Night", "when", "end", "offset", -2, "style", "flash")))));
        ok(clip, JsonValue.obj("images", styled));
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("characters.0", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", avId, "when", "start", "style", "wipe")))),
                JsonValue.obj("characters.0", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", avId, "when", "start", "duration", 9)))),
                JsonValue.obj("all", JsonValue.obj("use", "Night")), JsonValue.obj("all", JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", "", "when", "start"))))))
            refused(clip, cardId, bad);
        JsonValue audio = state().get("audio");
        String aud = audio.truthy() ? audio.get(0).str("id") : null;
        if (aud != null) {   // a sound pinned to a variant change
            ok(clip, JsonValue.obj("sfx", JsonValue.arr(JsonValue.obj("audio", aud, "when", "variant:characters.0.0"), JsonValue.obj("audio", aud, "when", "variant:all.0", "offset", 0.1))));
            check(Calls.post(clip, JsonValue.obj("sfx", JsonValue.arr(JsonValue.obj("audio", aud, "when", "variant:hat.0")))) == 400);
            ok(clip, JsonValue.obj("sfx", JsonValue.arr()));
        }
        JsonValue exp2 = get("/api/reels/" + rid + "/export").get("scenes").get(0).get("images").get("variants");
        check(exp2.get("all").is(JsonValue.obj("switch", JsonValue.arr(JsonValue.obj("to", "Night", "when", "end", "offset", -2, "style", "flash"))))
                && exp2.get("characters.0").get("switch").get(0).str("style").equals("fade"), exp2);
        ok(clip, JsonValue.obj("images", good));
        videoJson(rid, r, cid, wasId);
        deleting(pr, rid, hid, avId, wasId);
    }

    private static void refused(String clip, String cardId, JsonValue bad) {
        Http.Res d = Http.call("POST", clip, JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(cardId), "variants", bad)));
        check(d.status() == 400 && d.error().contains("variant"), bad, d);
    }

    /** Video JSON: by name, out and in; an unknown name is an issue with its variants to choose from. */
    private static void videoJson(String rid, JsonValue r, String cid, String wasId) {
        JsonValue exp = get("/api/reels/" + rid + "/export");
        check(exp.get("images").get(0).str("variant").equals("Royal") && exp.get("scenes").get(0).get("images").get("variants").is(
                JsonValue.obj("characters.0", JsonValue.obj("use", "Armour", "switch", JsonValue.arr(JsonValue.obj("to", "Royal", "when", "word:first", "offset", 0.5))))),
                exp.get("images"), exp.get("scenes").get(0).get("images"));
        JsonValue doc = JsonValue.obj("scenes", JsonValue.arr(JsonValue.obj("id", cid, "images", JsonValue.obj("characters", JsonValue.arr("Hero"), "variants", JsonValue.obj("characters.0", "Royal"))),
                JsonValue.obj("id", r.get("clips").get(1).str("id"), "images", JsonValue.obj("characters", JsonValue.arr("Hero"), "variants", JsonValue.obj("characters.0", "Nightgown")))));
        JsonValue chk = ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc));
        JsonValue iss = JsonValue.obj();
        for (JsonValue i : chk.get("issues")) iss.put(i.str("id"), i);
        String k = iss.keys().stream().filter(key -> key.contains("variants") && iss.get(key).str("problem").contains("Nightgown")).findFirst()
                .orElseThrow(() -> new AssertionError("no issue about Nightgown: " + iss));
        check(iss.get(k).str("chosen").equals("default") && iss.get(k).get("choices").any(c -> c.get("value").is("use:" + wasId)), iss.get(k));   // (Armour is the default now)
        ok("/api/reels/" + rid + "/import", JsonValue.obj("doc", doc, "apply", true, "choices", JsonValue.obj(k, "use:" + wasId)));
        JsonValue rr = reel(rid);
        JsonValue want = JsonValue.obj("characters.0", JsonValue.obj("use", wasId));
        check(rr.get("clips").get(0).get("images").get("variants").is(want) && rr.get("clips").get(1).get("images").get("variants").is(want), rr.get("clips").map(c -> c.opt("images")));
    }

    /** Deleted: into Recently deleted, back again; the default can't be deleted. */
    private static void deleting(JsonValue pr, String rid, String hid, String avId, String wasId) {
        check(Calls.deleteStatus("/api/images/" + hid + "/variants/" + avId) == 400);
        Http.Res d = Http.call("DELETE", "/api/images/" + hid + "/variants/" + wasId);
        check(d.status() == 400 && d.error().contains("TEST var v"), d);   // the video's scenes use it (code review #10)
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/images/" + hid + "/variants/" + wasId);
        check(!Calls.image(hid).has("variants"));
        JsonValue item = Calls.binItem(x -> x.str("kind").equals("variant") && x.get("meta").get("image").is(hid) && x.get("meta").get("variant").str("id").equals(wasId));
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.str("id"))));
        JsonValue back = Calls.image(hid).get("variants").get(0);
        check(back.str("id").equals(wasId) && back.str("name").equals("Royal") && Calls.getStatus("/" + back.str("url")) == 200, back);
        // a picture's variants go with it into Recently deleted
        Api.delete("/api/projects/" + pr.str("id"));
        Api.delete("/api/images/" + hid);
        JsonValue gone = Calls.binItem(x -> x.str("kind").equals("image") && x.get("meta").opt("id").is(hid));
        String[] parts = back.str("file").split("/");
        check(gone.get("files").any(f -> f.str().endsWith(parts[parts.length - 1])), gone.get("files"));
    }
}
