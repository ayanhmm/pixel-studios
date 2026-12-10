package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.J;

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
        J pr = ok("/api/projects", J.obj("name", "TEST var p", "topic", "t", "site", "kling", "format", "vertical", "template", "story-card"));
        J r = newReel(pr.str("id"), "TEST var v", java.util.List.of("a", "b"));
        String rid = r.str("id");
        J card = ok("/api/reels/" + rid + "/images", J.obj("kind", "character", "name", "Hero", "notes", ""));
        String cardId = card.str("id"), picture = "/api/reels/" + rid + "/images/" + cardId + "/image?from_image=" + hid;
        Http.Res d = Http.call("POST", picture + "&variant=Nope");
        check(d.status() == 400 && d.error().contains("Royal"), d);
        J cc = ok(picture + "&variant=royal");
        check(cc.str("variant").equals(wasId) && cc.str("library").equals(hid), cc);
        // a scene: shows one, and changes to another at a moment
        String cid = r.get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        J good = J.obj("characters", J.arr(cardId), "variants", J.obj("characters.0", J.obj("use", avId, "switch", J.arr(J.obj("to", wasId, "when", "word:first", "offset", 0.5)))));
        ok(clip, J.obj("images", good));
        for (J bad : J.arr(J.obj("characters.0", J.obj("use", "v-nope")), J.obj("characters.5", J.obj("use", avId)),
                J.obj("characters.0", J.obj("switch", J.arr(J.obj("to", avId, "when", "soon")))), J.obj("characters.0", J.obj("use", avId, "colour", 1)),
                J.obj("place", J.obj("use", avId))))
            refused(clip, cardId, bad);
        // (2026-12-03) a change's style and length; the whole scene's changes by name; a change is a moment others follow
        J styled = J.obj("characters", J.arr(cardId), "variants", J.obj(
                "characters.0", J.obj("switch", J.arr(J.obj("to", avId, "when", "word:first", "style", "fade", "duration", 1.2))),
                "all", J.obj("switch", J.arr(J.obj("to", "Night", "when", "end", "offset", -2, "style", "flash")))));
        ok(clip, J.obj("images", styled));
        for (J bad : J.arr(J.obj("characters.0", J.obj("switch", J.arr(J.obj("to", avId, "when", "start", "style", "wipe")))),
                J.obj("characters.0", J.obj("switch", J.arr(J.obj("to", avId, "when", "start", "duration", 9)))),
                J.obj("all", J.obj("use", "Night")), J.obj("all", J.obj("switch", J.arr(J.obj("to", "", "when", "start"))))))
            refused(clip, cardId, bad);
        J audio = state().get("audio");
        String aud = audio.truthy() ? audio.get(0).str("id") : null;
        if (aud != null) {   // a sound pinned to a variant change
            ok(clip, J.obj("sfx", J.arr(J.obj("audio", aud, "when", "variant:characters.0.0"), J.obj("audio", aud, "when", "variant:all.0", "offset", 0.1))));
            check(Calls.post(clip, J.obj("sfx", J.arr(J.obj("audio", aud, "when", "variant:hat.0")))) == 400);
            ok(clip, J.obj("sfx", J.arr()));
        }
        J exp2 = get("/api/reels/" + rid + "/export").get("scenes").get(0).get("images").get("variants");
        check(exp2.get("all").is(J.obj("switch", J.arr(J.obj("to", "Night", "when", "end", "offset", -2, "style", "flash"))))
                && exp2.get("characters.0").get("switch").get(0).str("style").equals("fade"), exp2);
        ok(clip, J.obj("images", good));
        videoJson(rid, r, cid, wasId);
        deleting(pr, rid, hid, avId, wasId);
    }

    private static void refused(String clip, String cardId, J bad) {
        Http.Res d = Http.call("POST", clip, J.obj("images", J.obj("characters", J.arr(cardId), "variants", bad)));
        check(d.status() == 400 && d.error().contains("variant"), bad, d);
    }

    /** Video JSON: by name, out and in; an unknown name is an issue with its variants to choose from. */
    private static void videoJson(String rid, J r, String cid, String wasId) {
        J exp = get("/api/reels/" + rid + "/export");
        check(exp.get("images").get(0).str("variant").equals("Royal") && exp.get("scenes").get(0).get("images").get("variants").is(
                J.obj("characters.0", J.obj("use", "Armour", "switch", J.arr(J.obj("to", "Royal", "when", "word:first", "offset", 0.5))))),
                exp.get("images"), exp.get("scenes").get(0).get("images"));
        J doc = J.obj("scenes", J.arr(J.obj("id", cid, "images", J.obj("characters", J.arr("Hero"), "variants", J.obj("characters.0", "Royal"))),
                J.obj("id", r.get("clips").get(1).str("id"), "images", J.obj("characters", J.arr("Hero"), "variants", J.obj("characters.0", "Nightgown")))));
        J chk = ok("/api/reels/" + rid + "/import", J.obj("doc", doc));
        J iss = J.obj();
        for (J i : chk.get("issues")) iss.put(i.str("id"), i);
        String k = iss.keys().stream().filter(key -> key.contains("variants") && iss.get(key).str("problem").contains("Nightgown")).findFirst()
                .orElseThrow(() -> new AssertionError("no issue about Nightgown: " + iss));
        check(iss.get(k).str("chosen").equals("default") && iss.get(k).get("choices").any(c -> c.get("value").is("use:" + wasId)), iss.get(k));   // (Armour is the default now)
        ok("/api/reels/" + rid + "/import", J.obj("doc", doc, "apply", true, "choices", J.obj(k, "use:" + wasId)));
        J rr = reel(rid);
        J want = J.obj("characters.0", J.obj("use", wasId));
        check(rr.get("clips").get(0).get("images").get("variants").is(want) && rr.get("clips").get(1).get("images").get("variants").is(want), rr.get("clips").map(c -> c.opt("images")));
    }

    /** Deleted: into Recently deleted, back again; the default can't be deleted. */
    private static void deleting(J pr, String rid, String hid, String avId, String wasId) {
        check(Calls.deleteStatus("/api/images/" + hid + "/variants/" + avId) == 400);
        Http.Res d = Http.call("DELETE", "/api/images/" + hid + "/variants/" + wasId);
        check(d.status() == 400 && d.error().contains("TEST var v"), d);   // the video's scenes use it (code review #10)
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/images/" + hid + "/variants/" + wasId);
        check(!Calls.image(hid).has("variants"));
        J item = Calls.binItem(x -> x.str("kind").equals("variant") && x.get("meta").get("image").is(hid));
        ok("/api/bin/restore", J.obj("ids", J.arr(item.str("id"))));
        J back = Calls.image(hid).get("variants").get(0);
        check(back.str("id").equals(wasId) && back.str("name").equals("Royal") && Calls.getStatus("/" + back.str("url")) == 200, back);
        // a picture's variants go with it into Recently deleted
        Api.delete("/api/projects/" + pr.str("id"));
        Api.delete("/api/images/" + hid);
        J gone = Calls.binItem(x -> x.str("kind").equals("image") && x.get("meta").opt("id").is(hid));
        String[] parts = back.str("file").split("/");
        check(gone.get("files").any(f -> f.str().endsWith(parts[parts.length - 1])), gone.get("files"));
    }
}
