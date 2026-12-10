package addontests.voicestudio.unit;

import pixelstudios.addons.voicestudio.service.MusicBedServiceImpl;
import pixelstudios.addons.voicestudio.service.SfxrServiceImpl;
import pixelstudios.addons.voicestudio.service.SoundRecipeServiceImpl;
import pixelstudios.addons.voicestudio.service.VoicePresetServiceImpl;
import pixelstudios.addons.voicestudio.service.VoiceServiceImpl;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.eq;

/** Unit tests: the voice studio's services, where no sound has to be made. */
public final class VoiceStudioServicesTest {
    private VoiceStudioServicesTest() {}

    private static Map<String, Object> ok(Resp r) {
        eq((long) r.status(), 200L);
        return U.map(r.body());
    }

    public static void run() {
        VoicePresetServiceImpl voices = new VoicePresetServiceImpl();
        String id = U.str(U.map(ok(voices.save(U.obj("name", "Unit voice"))).get("voice")), "id");
        eq((long) voices.save(U.obj("name", "unit VOICE")).status(), 409L);
        eq((long) voices.save(U.obj("id", "vv-none", "name", "x")).status(), 404L);
        eq((long) U.list(ok(voices.list()).get("voices")).size(), 1L);
        eq((long) U.list(ok(voices.remove(id)).get("voices")).size(), 0L);
        eq((long) voices.remove(id).status(), 404L);

        MusicBedServiceImpl beds = new MusicBedServiceImpl();
        eq((long) U.list(ok(beds.moods()).get("moods")).size(), 5L);
        eq(ok(beds.readTune(U.obj("abc", "X:1\nK:C\nCDEF|"))).get("notes"), 4);

        eq((long) U.list(ok(new SoundRecipeServiceImpl().starters()).get("starters")).size(), 8L);

        SfxrServiceImpl sfxr = new SfxrServiceImpl();
        eq((long) U.list(ok(sfxr.presets()).get("presets")).size(), 7L);
        eq(ok(sfxr.make(U.obj("preset", "coin", "seed", 3L))).get("params"), ok(sfxr.make(U.obj("preset", "coin", "seed", 3L))).get("params"));

        try {
            eq((long) new VoiceServiceImpl().addPiece(null).status(), 400L);
            eq((long) new VoiceServiceImpl().save(U.obj("name", "", "tags", List.of())).status(), 400L);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
