package pixelstudios.web.backup;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: backup. */
final class BackupTests {
    private BackupTests() {}

    /** What the backup was made of, to compare with what comes back. */
    private record Made(String pid, JsonValue reel, String voiceId, JsonValue catalog) {}

    private static String under(String url) { return url.substring("user-data/".length()); }

    private static int jsonFiles(Path dir) {
        String[] n = dir.toFile().list((d, name) -> name.endsWith(".json"));
        return n == null ? 0 : n.length;
    }

    private static void write(Path f, String text) { Text.write(f, text); }

    private static void delete(Path f) {
        try {
            Files.delete(f);
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + f + ": " + e);
        }
    }

    /** Back up projects (videos, pictures, extras, sealed sign-ins) as one zip, and bring them back without replacing anything. */
    static void backup(TestContext ctx) {
        Path data = ctx.data;
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Backup Test", "site", "kling"));
        String pid = p.str("id");
        JsonValue r = newReel(pid, "Kept safe", List.of("a fox"));
        String rid = r.str("id");
        importAndWait(r, 0, ctx.tall);
        // (code review 2026-12-08 #1) a voice and a sound effect: Catalog entries the backup must carry
        Path wav = TempDirs.make("ps-bk-").resolve("v.wav");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=300:duration=1", wav);
        String cid0 = r.get("clips").get(0).str("id");
        Http.Res vo = Http.raw("POST", "/api/reels/" + rid + "/clips/" + cid0 + "/voice/upload", Text.bytes(wav), Map.of("X-Filename", "v.wav"));
        eq(vo.status(), 200, vo);
        String voiceId = vo.json().get("clip").get("voice").str("audio");
        Http.Res fxRes = Http.raw("POST", "/api/audio/upload?kind=effect&name=TEST%20backup%20sound", Text.bytes(wav), Map.of("X-Filename", "fx.wav"));
        eq(fxRes.status(), 200, fxRes);
        JsonValue fx = fxRes.json();
        ok("/api/reels/" + rid + "/clips/" + cid0, JsonValue.obj("sfx", JsonValue.arr(JsonValue.obj("audio", fx.get("id"), "when", "start"))));
        JsonValue catalog = JsonValue.obj();
        for (JsonValue a : state().get("audio"))
            if (a.str("id").equals(voiceId) || a.str("id").equals(fx.str("id"))) catalog.put(a.str("id"), a);
        eq(catalog.size(), 2, catalog);
        // obviously fake sign-ins, only in this throwaway folder
        Map<Path, String> fakes = new LinkedHashMap<>();
        fakes.put(data.resolve("accounts/instagram/ig-abc123.json"),
                JsonValue.obj("_v", 1, "id", "ig-abc123", "name", "Fake", "ig_user_id", "111", "access_token", "test-not-real").toString());
        fakes.put(data.resolve("accounts/youtube/yt-def456.json"),
                JsonValue.obj("_v", 1, "id", "yt-def456", "refresh_token", "test-not-real-refresh", "access_token", "test-not-real").toString());
        Path client = data.resolve("youtube-client.json");
        if (!Files.exists(client))
            fakes.put(client, JsonValue.obj("_v", 1, "client_id", "test-not-real.apps.googleusercontent.com", "client_secret", "test-not-real").toString());
        fakes.forEach(BackupTests::write);
        try {
            roundTrip(ctx, new Made(pid, r, voiceId, catalog), fakes);
            outsideRefused(data);
            damagedProject(data);
        } finally {
            for (Path f : fakes.keySet())
                if (Files.exists(f)) delete(f);
        }
    }

    private static void roundTrip(TestContext ctx, Made m, Map<Path, String> fakes) {
        Path data = ctx.data;
        String pid = m.pid(), rid = m.reel().str("id"), folder = m.reel().str("folder");
        List<JsonValue> catalog = m.catalog().values();
        int nIg = jsonFiles(data.resolve("accounts/instagram"));
        int nYt = jsonFiles(data.resolve("accounts/youtube"));
        for (JsonValue body : List.of(JsonValue.obj("projects", JsonValue.arr(pid), "connections", true), JsonValue.obj("projects", JsonValue.arr(pid), "connections", true, "passphrase", "short"),
                JsonValue.obj("projects", JsonValue.arr("no-such-project")), JsonValue.obj())) {
            Http.Res d = Http.call("POST", "/api/backup/export", body);
            eq(d.status(), 400, body, d);
        }
        JsonValue d = ok("/api/backup/export", JsonValue.obj("projects", JsonValue.arr(pid), "connections", true, "passphrase", "correct horse 123"));
        check(d.str("name").startsWith("Pixel Studios backup ") && d.str("name").endsWith(".zip") && d.str("file").equals("work/exports/" + d.str("name")), d);
        check(d.num("projects") == 1 && d.num("videos") == 1 && d.num("connections") == nIg + nYt && d.num("size") > 1000, d);
        byte[] zipBytes = Text.bytes(data.resolve(d.str("file")));
        check(!new String(zipBytes, StandardCharsets.ISO_8859_1).contains("test-not-real"), "a sign-in left the studio unsealed");
        ZipFiles z = ZipFiles.open(zipBytes);
        List<String> names = z.names();
        JsonValue man = JsonValue.parse(z.text("backup.json"));
        check(!z.text("backup.json").contains("test-not-real"));
        check(man.str("app").equals("Pixel Studios") && man.num("_v") == 1 && man.get("projects").is(List.of(pid)) && man.get("videos").is(List.of(rid)), man);
        check(man.get("connections").isTrue() && man.get("connections_count").is(JsonValue.obj("instagram", nIg, "youtube", nYt, "google_app", true)), man);
        check(man.get("connections_crypto").num("iterations") == 210000 && man.get("connections_crypto").str("cipher").equals("AES-256-GCM"));
        check(names.contains("connections.enc") && names.contains("work/projects/" + pid + ".json") && names.contains("work/reels/" + folder + "/reel.json"));
        check(names.stream().anyMatch(n -> n.endsWith(".mp4") && n.startsWith("downloads/kling/" + folder + "/")), names);
        check(names.stream().noneMatch(n -> n.startsWith("accounts/") || n.equals("youtube-client.json")), names);
        check(names.stream().noneMatch(n -> n.endsWith(".tmp")));
        for (JsonValue a : catalog) {   // the voice and the sound: entry and file
            check(names.contains("media/audio/" + a.str("id") + ".json") && names.contains(under(a.str("url"))), a, names);
            check(man.get("catalog_users").get(a.str("id")).contains(pid), man.get("catalog_users"));
        }
        JsonValue lite = ok("/api/backup/export", JsonValue.obj("projects", JsonValue.arr(pid), "media", false));   // only the JSON and scripts
        check(!lite.str("name").equals(d.str("name")) && lite.num("connections") == 0, lite);
        ZipFiles lz = ZipFiles.open(data.resolve(lite.str("file")));
        check(lz.names().stream().noneMatch(n -> n.endsWith(".mp4")) && !lz.names().contains("connections.enc"));
        check(lz.names().contains("work/reels/" + folder + "/reel.json") && JsonValue.parse(lz.text("backup.json")).get("media").isFalse());

        // everything goes: the video, the project, its voice and sound, the sign-ins
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/projects/" + pid);
        for (JsonValue a : catalog) {
            testsupport.helpers.Api.delete("/api/audio/" + a.str("id"));
            check(!Files.exists(data.resolve(under(a.str("url")))));
        }
        for (Path f : fakes.keySet()) delete(f);
        check(!state().get("projects").any(x -> x.str("id").equals(pid)));
        eq(Http.raw("POST", "/api/backup/inspect", "not a zip".getBytes(StandardCharsets.UTF_8), Map.of("X-Filename", "x.zip")).status(), 400);
        Http.Res res = Http.raw("POST", "/api/backup/inspect", zipBytes, Map.of("X-Filename", "backup.zip"));
        eq(res.status(), 200, res);
        JsonValue ins = res.json();
        check(ins.get("projects").is(JsonValue.arr(JsonValue.obj("id", pid, "name", "Backup Test", "exists", false, "videos", 1, "new_videos", 1)))
                && ins.str("scope").equals("projects") && ins.num("videos") == 1, ins);
        check(ins.get("connections").isTrue() && ins.get("connections_count").num("instagram") == nIg
                && Files.exists(data.resolve("work/exports/.incoming/" + ins.str("token") + ".zip")));
        Http.Res e = Http.call("POST", "/api/backup/import", JsonValue.obj("token", ins.get("token"), "connections", true, "passphrase", "wrong horse 123"));
        check(e.status() == 400 && e.error().equals("That passphrase doesn't open the sign-ins."), e);
        check(!state().get("projects").any(x -> x.str("id").equals(pid)), "a wrong passphrase must change nothing");
        eq(Http.call("POST", "/api/backup/import", JsonValue.obj("token", "0123456789abcdef")).status(), 400);
        restored(data, m, fakes, ins);
    }

    private static void restored(Path data, Made m, Map<Path, String> fakes, JsonValue ins) {
        String pid = m.pid(), rid = m.reel().str("id");
        JsonValue request = JsonValue.obj("token", ins.get("token"), "connections", true, "passphrase", "correct horse 123");
        JsonValue got = ok("/api/backup/import", request);
        check(got.get("added").num("projects") == 1 && got.get("added").num("videos") == 1 && got.get("added").num("connections") == fakes.size(), got);
        JsonValue s = state();
        check(s.get("projects").any(x -> x.str("id").equals(pid) && x.str("name").equals("Backup Test")));
        JsonValue back = s.get("reels").byId(rid);
        check(back.str("title").equals("Kept safe") && back.get("clips").get(0).str("status").equals("ready") && Files.exists(data.resolve(back.get("clips").get(0).str("original"))), back);
        fakes.forEach((f, b) -> {
            check(Arrays.equals(Text.bytes(f), b.getBytes(StandardCharsets.UTF_8)), f);
            try {
                eq(Files.getPosixFilePermissions(f).stream().map(Enum::name).sorted().toList(),
                        Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE).stream().map(Enum::name).sorted().toList(), f);
            } catch (IOException x) {
                throw new AssertionError("no permissions of " + f + ": " + x);
            }
        });
        check(s.get("accounts").get("instagram").any(a -> a.str("id").equals("ig-abc123")));
        eq(got.get("added").num("catalog"), 2, got);
        JsonValue backAudio = JsonValue.obj();
        for (JsonValue a : s.get("audio")) backAudio.put(a.str("id"), a);
        for (JsonValue a : m.catalog().values())   // the voice and the sound are back in the Catalog, with their files
            check(backAudio.has(a.str("id")) && Files.exists(data.resolve(under(backAudio.get(a.str("id")).str("url")))), a);
        eq(back.get("clips").get(0).get("voice").str("audio"), m.voiceId());
        JsonValue again = ok("/api/backup/import", request);
        check(again.get("added").values().stream().allMatch(v -> v.is(0)), again);
        List<List<String>> kinds = again.get("skipped").map(x -> List.of(x.str("kind"), x.str("id")));
        check(kinds.contains(List.of("project", pid)) && kinds.contains(List.of("video", rid)) && kinds.contains(List.of("account", "ig-abc123")), again);
    }

    /** a zip with a file outside the studio's folders is refused whole */
    private static void outsideRefused(Path data) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("backup.json", JsonValue.obj("_v", 1, "app", "Pixel Studios", "projects", JsonValue.arr(), "videos", JsonValue.arr(), "files", JsonValue.obj("../evil.txt", "extra")).toString());
        files.put("../evil.txt", "nope");
        Http.Res ins2 = Http.raw("POST", "/api/backup/inspect", ZipFiles.make(files), Map.of("X-Filename", "bad.zip"));
        eq(ins2.status(), 200, ins2);
        Http.Res e = Http.call("POST", "/api/backup/import", JsonValue.obj("token", ins2.json().get("token")));
        check(e.status() == 400 && !Files.exists(data.getParent().resolve("evil.txt")), e);
    }

    /** (review 2026-12-11 #9) a backup whose project file is damaged: the others come back, that one is named as unreadable, nothing crashes */
    private static void damagedProject(Path data) {
        String bad = ok("/api/projects", JsonValue.obj("name", "Damaged in backup", "site", "kling", "folder", "Damage test")).str("id");
        String fine = ok("/api/projects", JsonValue.obj("name", "Fine in backup", "site", "kling")).str("id");
        String badReel = testsupport.helpers.Api.newReel(bad, "Video of the damaged one").str("id");
        JsonValue d = ok("/api/backup/export", JsonValue.obj("projects", JsonValue.arr(bad, fine), "media", false));
        ZipFiles z = ZipFiles.open(data.resolve(d.str("file")));
        Map<String, String> files = new LinkedHashMap<>();
        for (String n : z.names()) files.put(n, n.equals("work/projects/" + bad + ".json") ? "{ not json" : z.text(n));
        testsupport.helpers.Api.delete("/api/reels/" + badReel);
        testsupport.helpers.Api.delete("/api/projects/" + bad);
        testsupport.helpers.Api.delete("/api/projects/" + fine);
        Http.Res ins = Http.raw("POST", "/api/backup/inspect", ZipFiles.make(files), Map.of("X-Filename", "damaged.zip"));
        eq(ins.status(), 200, ins);
        JsonValue got = ok("/api/backup/import", JsonValue.obj("token", ins.json().get("token")));
        check(got.get("added").num("projects") == 1 && got.get("added").num("videos") == 0 && got.get("unreadable").size() == 1 && got.get("unreadable").get(0).str("id").equals(bad), got);
        JsonValue s = state();
        check(s.get("projects").any(x -> x.str("id").equals(fine)) && !s.get("projects").any(x -> x.str("id").equals(bad)), s.get("projects"));
        // (review 2026-12-15) its video is left out too (not loaded without its project), and what the import wrote for it is
        // removed, so a good copy of the backup can still bring it back
        check(!s.get("reels").any(x -> x.str("id").equals(badReel)) && !Files.exists(data.resolve("work/projects/" + bad + ".json")), s.get("reels"));
        check(data.resolve("work/reels").toFile().list((dir, name) -> name.contains("video-of-the-damaged-one")).length == 0, "its video's folder");
        testsupport.helpers.Api.delete("/api/projects/" + fine);
    }
}
