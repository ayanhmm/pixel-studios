package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.RecipeFormat;
import pixelstudios.addons.voicestudio.api.SoundRecipeService;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.synth.RecipeSynth;
import pixelstudios.addons.voicestudio.synth.SoundStarters;
import pixelstudios.addons.voicestudio.validation.RecipeValidator;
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

/** Sound effects from recipes: the ready ones, a preview, and one kept in Catalog → Audios. */
public final class SoundRecipeServiceImpl implements SoundRecipeService {
    @Override public Response starters() { return Response.ok(catalog()); }

    @Override public Response preview(Map<String, Object> body) throws IOException {
        Map<String, Object> r = RecipeValidator.recipe(Util.map(body.get(Keys.RECIPE)));
        Path out = RecipeSynth.render(r);
        return Response.ok(Util.obj(Keys.URL, StudioFiles.url(out), Keys.DURATION, Probe.duration(out), Keys.RECIPE, r));
    }

    @Override public Response save(Map<String, Object> body) throws IOException {
        String name = Util.str(body, Keys.NAME).strip();
        String badName = SoundNameValidator.error(name);
        if (badName != null) return Response.err(400, badName);
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        Map<String, Object> r = RecipeValidator.recipe(Util.map(body.get(Keys.RECIPE)));
        List<Object> all = MadeSounds.tags(List.of("sound effect", "made from a recipe", "sfx"), tags);
        Path out = RecipeSynth.render(r);
        return MadeSounds.keep(out, name, "effect", all, "Made in the voice studio from a recipe of " + ((List<?>) r.get(Keys.LAYERS)).size() + " layers", Keys.RECIPE, r);
    }

    private static Map<String, Object> catalog() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> s : SoundStarters.STARTERS) out.add(Util.obj(Keys.ID, s.get(Keys.ID), Keys.NAME, s.get(Keys.NAME), VoiceStudioKeys.ABOUT, s.get(VoiceStudioKeys.ABOUT), Keys.RECIPE, RecipeValidator.recipe(Util.map(s.get(Keys.RECIPE)))));
        return Util.obj(VoiceStudioKeys.STARTERS, out, VoiceStudioKeys.SOURCES, new ArrayList<Object>(RecipeFormat.SOURCES), VoiceStudioKeys.FILTERS, new ArrayList<Object>(RecipeFormat.FILTERS),
                VoiceStudioKeys.LIMITS, Util.obj(Keys.LENGTH, List.of(0.1, 10), Keys.LAYERS, RecipeFormat.MAX_LAYERS));
    }
}
