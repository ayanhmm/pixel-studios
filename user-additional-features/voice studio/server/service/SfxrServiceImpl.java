package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.SfxrFormat;
import pixelstudios.addons.voicestudio.api.SfxrService;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.synth.SfxrPresets;
import pixelstudios.addons.voicestudio.synth.SfxrSynth;
import pixelstudios.addons.voicestudio.validation.SfxrValidator;
import pixelstudios.addons.voicestudio.validation.SoundNameValidator;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Sounds written as sfxr text: the kinds offered, a random one drawn, a preview, and one kept in Catalog → Audios. */
public final class SfxrServiceImpl implements SfxrService {
    @Override public Response presets() {
        List<Object> pre = new ArrayList<>(), pars = new ArrayList<>();
        for (String id : SfxrFormat.PRESETS) pre.add(Util.obj(Keys.ID, id, Keys.NAME, SfxrFormat.PRESET_INFO.get(id)[0], VoiceStudioKeys.ABOUT, SfxrFormat.PRESET_INFO.get(id)[1]));
        pars.add(Util.obj(Keys.NAME, "wave_type", Keys.MIN, 0, Keys.MAX, 3, Keys.NEUTRAL, 0));
        for (SfxrFormat.Param x : SfxrFormat.PARAMS) pars.add(Util.obj(Keys.NAME, x.name(), Keys.MIN, x.min(), Keys.MAX, x.max(), Keys.NEUTRAL, x.neutral()));
        return Response.ok(Util.obj(Keys.PRESETS, pre, Keys.PARAMETERS, pars));
    }

    @Override public Response make(Map<String, Object> body) {
        String id = SfxrValidator.preset(Util.str(body, Keys.PRESET));
        Long asked = SfxrValidator.seed(body.get(VoiceStudioKeys.SEED));
        long seed = asked == null ? new Random().nextInt(Integer.MAX_VALUE) : asked;
        return Response.ok(Util.obj(Keys.PARAMS, SfxrValidator.params(SfxrPresets.generate(id, new Random(seed))), VoiceStudioKeys.SEED, seed));
    }

    @Override public Response preview(Map<String, Object> body) throws IOException {
        Map<String, Object> pr = SfxrValidator.params(Util.map(body.get(Keys.PARAMS)));
        Path out = SfxrSynth.render(pr);
        return Response.ok(Util.obj(Keys.URL, StudioFiles.url(out), Keys.DURATION, Probe.duration(out), Keys.PARAMS, pr));
    }

    @Override public Response save(Map<String, Object> body) throws IOException {
        String name = Util.str(body, Keys.NAME).strip();
        String badName = SoundNameValidator.error(name);
        if (badName != null) return Response.err(400, badName);
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        Map<String, Object> pr = SfxrValidator.params(Util.map(body.get(Keys.PARAMS)));
        List<Object> all = MadeSounds.tags(List.of("sound effect", "sfxr", "sfx"), tags);
        Path out = SfxrSynth.render(pr);
        return MadeSounds.keep(out, name, "effect", all, "Made in the voice studio from sfxr text (a retro sound effect)", VoiceStudioKeys.SFXR, pr);
    }
}
