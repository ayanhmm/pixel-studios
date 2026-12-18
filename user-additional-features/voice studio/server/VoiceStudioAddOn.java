package pixelstudios.addons.voicestudio;

import pixelstudios.addons.voicestudio.api.EqualiserService;
import pixelstudios.addons.voicestudio.api.VoiceService;
import pixelstudios.addons.voicestudio.service.EqualiserServiceImpl;
import pixelstudios.addons.voicestudio.service.MusicBedServiceImpl;
import pixelstudios.addons.voicestudio.service.SfxrServiceImpl;
import pixelstudios.addons.voicestudio.service.SoundRecipeServiceImpl;
import pixelstudios.addons.voicestudio.service.VoicePresetServiceImpl;
import pixelstudios.addons.voicestudio.service.VoiceServiceImpl;
import pixelstudios.addons.voicestudio.web.VoiceStudioRoutes;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The voice studio as an add-on (2026-12-03): its routes, its start-up tidy, its uploads, voice cards' effects, and
 *  (2026-12-18) a video's equaliser and auto-ducking. */
public final class VoiceStudioAddOn implements AddOns.Server, AddOns.VoiceEffects, AddOns.Equaliser {
    private final VoiceService voice = new VoiceServiceImpl();
    private final EqualiserService eq = new EqualiserServiceImpl();
    private final VoiceStudioRoutes routes = new VoiceStudioRoutes(voice, new VoicePresetServiceImpl(), new MusicBedServiceImpl(), new SoundRecipeServiceImpl(), new SfxrServiceImpl(), eq);

    public VoiceStudioAddOn() {}

    @Override public Response route(Request q) { return routes.route(q); }

    @Override public void start() { voice.tidy(); }   // its unsaved takes and previews from before yesterday

    @Override public boolean isUpload(String method, List<String> parts) {
        return method.equals("POST") && parts.size() == 2 && parts.get(0).equals("voice-studio") && parts.get(1).equals("piece");   // a take
    }

    @Override public Path apply(Path wav, Map<String, Object> fx) throws IOException, InterruptedException { return voice.applyEffects(wav, fx); }

    @Override public String filters(String id) { return eq.filters(id); }   // (2026-12-18) a video's equaliser, on its final mix

    @Override public String ducking() { return eq.ducking(); }   // (2026-12-18) auto-ducking: the music lowered under the voice
}
