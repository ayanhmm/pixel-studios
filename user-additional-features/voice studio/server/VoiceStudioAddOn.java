package pixelstudios.addons.voicestudio;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.voicestudio.voices.MyVoices;
import pixelstudios.addons.AddOns;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The voice studio as an add-on (2026-12-03): its routes, its start-up tidy, its uploads, and voice cards' effects. */
public final class VoiceStudioAddOn implements AddOns.Server, AddOns.VoiceEffects {
    public VoiceStudioAddOn() {}

    @Override public Resp route(Req q) { return VoiceStudio.route(q); }

    @Override public void start() { VoiceStudio.tidy(); }   // its unsaved takes and previews from before yesterday

    @Override public boolean isUpload(String method, List<String> parts) {
        return method.equals("POST") && parts.size() == 2 && parts.get(0).equals("voice-studio") && parts.get(1).equals("piece");   // a take
    }

    @Override public Path apply(Path wav, Map<String, Object> fx) throws IOException, InterruptedException { return MyVoices.applyEffects(wav, fx); }
}
