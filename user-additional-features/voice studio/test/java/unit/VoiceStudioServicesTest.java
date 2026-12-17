package addontests.voicestudio.unit;

import pixelstudios.addons.voicestudio.service.MusicBedServiceImpl;
import pixelstudios.addons.voicestudio.service.SfxrServiceImpl;
import pixelstudios.addons.voicestudio.service.SoundRecipeServiceImpl;
import pixelstudios.addons.voicestudio.service.VoicePresetServiceImpl;
import pixelstudios.addons.voicestudio.service.VoiceServiceImpl;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.eq;

/** Unit tests: the voice studio's services, where no sound has to be made. */
public final class VoiceStudioServicesTest {
    private VoiceStudioServicesTest() {}

    private static Map<String, Object> ok(Response r) {
        eq((long) r.status(), 200L);
        return Util.map(r.body());
    }

    public static void run() {
        VoicePresetServiceImpl voices = new VoicePresetServiceImpl();
        String id = Util.str(Util.map(ok(voices.save(Util.obj("name", "Unit voice"))).get("voice")), "id");
        eq((long) voices.save(Util.obj("name", "unit VOICE")).status(), 409L);
        eq((long) voices.save(Util.obj("id", "vv-none", "name", "x")).status(), 404L);
        eq((long) Util.list(ok(voices.list()).get("voices")).size(), 1L);
        eq((long) Util.list(ok(voices.remove(id)).get("voices")).size(), 0L);
        eq((long) voices.remove(id).status(), 404L);

        MusicBedServiceImpl beds = new MusicBedServiceImpl();
        eq((long) Util.list(ok(beds.moods()).get("moods")).size(), 5L);
        eq(ok(beds.readTune(Util.obj("abc", "X:1\nK:C\nCDEF|"))).get("notes"), 4);

        eq((long) Util.list(ok(new SoundRecipeServiceImpl().starters()).get("starters")).size(), 8L);

        SfxrServiceImpl sfxr = new SfxrServiceImpl();
        eq((long) Util.list(ok(sfxr.presets()).get("presets")).size(), 7L);
        eq(ok(sfxr.make(Util.obj("preset", "coin", "seed", 3L))).get("params"), ok(sfxr.make(Util.obj("preset", "coin", "seed", 3L))).get("params"));

        try {
            eq((long) new VoiceServiceImpl().addPiece(null).status(), 400L);
            eq((long) new VoiceServiceImpl().save(Util.obj("name", "", "tags", List.of())).status(), 400L);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
