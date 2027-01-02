package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.validation.ReadyEqualisers;
import pixelstudios.addons.voicestudio.api.EqualiserService;
import pixelstudios.addons.voicestudio.api.Equalisers;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.EqualiserDao;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.render.EqualiserFilters;
import pixelstudios.addons.voicestudio.validation.EqualiserValidator;
import pixelstudios.addons.voicestudio.validation.SoundNameValidator;
import pixelstudios.addons.voicestudio.validation.Values;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-18, asked by the owner: "a new user-accessible-feature 'equaliser' in the sound studio addon, so that it would
 * improve the audio quality of user's videos as well as the auto-pilot") The equaliser: the ready-made ones and the
 * owner's own (user-data/settings/voice-studio-eq.json), a preview of any audio through one, and a new Catalog audio
 * made with one. The audio it was made from is never changed.
 */
public final class EqualiserServiceImpl implements EqualiserService {
    @Override public Response list() {
        List<Object> all = new ArrayList<>();
        for (Map<String, Object> e : ReadyEqualisers.all().values()) { Map<String, Object> x = new LinkedHashMap<>(e); x.put(VoiceStudioKeys.BUILT_IN, true); all.add(x); }
        synchronized (Store.LOCK) { all.addAll(EqualiserDao.list()); }
        return Response.ok(Util.obj(VoiceStudioKeys.EQUALISERS, all, VoiceStudioKeys.TYPES, new ArrayList<Object>(Equalisers.TYPES),
                VoiceStudioKeys.LIMITS, Util.obj(VoiceStudioKeys.BANDS, Equalisers.MAX_BANDS, VoiceStudioKeys.FREQ, List.of(Equalisers.MIN_FREQ, Equalisers.MAX_FREQ),
                        VoiceStudioKeys.GAIN, List.of(-Equalisers.MAX_GAIN, Equalisers.MAX_GAIN), Keys.Q, List.of(Equalisers.MIN_Q, Equalisers.MAX_Q),
                        VoiceStudioKeys.SLOPE, new ArrayList<Object>(Equalisers.SLOPES), "output", List.of(-Equalisers.MAX_OUTPUT, Equalisers.MAX_OUTPUT),
                        "own", Equalisers.MAX_OWN, "preview", Equalisers.MAX_PREVIEW)));
    }

    @Override public Response keep(Map<String, Object> b) {
        for (String k : b.keySet()) if (!List.of("id", "name", "bands", "gain").contains(k)) return Response.err(400, "An equaliser has id, name, bands and gain, not " + k);
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(EqualiserDao.list());
            String id = Util.str(b, Keys.ID);
            if (ReadyEqualisers.all().containsKey(id)) return Response.err(400, "A ready-made equaliser can't be changed: keep it under a name of your own.");
            Map<String, Object> was = id.isEmpty() ? null : all.stream().filter(e -> Util.str(e, Keys.ID).equals(id)).findFirst().orElse(null);
            if (!id.isEmpty() && was == null) return Response.err(404, "There's no equaliser " + id + ".");
            String name = b.containsKey(Keys.NAME) ? Util.str(b, Keys.NAME).strip() : Util.str(was, Keys.NAME);
            String badName = EqualiserValidator.nameError(name);
            if (badName != null) return Response.err(400, badName);
            boolean taken = all.stream().anyMatch(e -> e != was && Util.str(e, Keys.NAME).equalsIgnoreCase(name))
                    || ReadyEqualisers.all().values().stream().anyMatch(e -> Util.str(e, Keys.NAME).equalsIgnoreCase(name));
            if (taken) return Response.err(409, "There's already an equaliser called “" + name + "”.");
            if (was == null && all.size() >= Equalisers.MAX_OWN) return Response.err(400, "You can keep at most " + Equalisers.MAX_OWN + " equalisers: delete one first.");
            Map<String, Object> eq = EqualiserValidator.eq(Util.obj(VoiceStudioKeys.BANDS, b.containsKey(VoiceStudioKeys.BANDS) ? b.get(VoiceStudioKeys.BANDS) : was == null ? List.of() : was.get(VoiceStudioKeys.BANDS),
                    VoiceStudioKeys.GAIN, b.containsKey(VoiceStudioKeys.GAIN) ? b.get(VoiceStudioKeys.GAIN) : was == null ? 0 : was.get(VoiceStudioKeys.GAIN)));
            Map<String, Object> e = new LinkedHashMap<>();
            e.put(Keys.ID, was == null ? Util.newId("eq") : id);
            e.put(Keys.NAME, name);
            e.putAll(eq);
            if (was == null) all.add(e); else all.set(all.indexOf(was), e);
            EqualiserDao.write(all);
            return Response.ok(Util.obj(VoiceStudioKeys.EQUALISER, e, VoiceStudioKeys.EQUALISERS, all));
        }
    }

    @Override public Response remove(String id) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(EqualiserDao.list());
            if (!all.removeIf(e -> Util.str(e, Keys.ID).equals(id))) return Response.err(404, ReadyEqualisers.all().containsKey(id) ? "A ready-made equaliser can't be deleted." : "There's no equaliser " + id + ".");
            EqualiserDao.write(all);
            return Response.ok(Util.obj(VoiceStudioKeys.EQUALISERS, all));
        }
    }

    @Override public Response preview(Map<String, Object> body) throws IOException, InterruptedException {
        String filters = EqualiserFilters.text(EqualiserFilters.find(body.get(VoiceStudioKeys.EQ)));
        Path in = StudioFiles.pieceFile(Util.truthy(body, Keys.PIECE) ? Util.obj(Keys.PIECE, body.get(Keys.PIECE)) : Util.obj(Keys.AUDIO, Util.str(body, Keys.AUDIO)));
        double from = Values.num(body, "from", 0, 36000, 0), length = Values.num(body, "length", 1, Equalisers.MAX_PREVIEW, Equalisers.MAX_PREVIEW);
        Path out = EqualiserFilters.render(in, filters, from, length);
        return Response.ok(Util.obj(Keys.URL, StudioFiles.url(out), Keys.DURATION, Probe.duration(out), VoiceStudioKeys.FILTERS, filters));
    }

    @Override public Response suggest(Map<String, Object> body) throws IOException, InterruptedException { return EqualiserAdvice.suggest(body); }

    @Override public Response save(Map<String, Object> body) throws IOException, InterruptedException {
        String name = Util.str(body, Keys.NAME).strip();
        String badName = SoundNameValidator.error(name);
        if (badName != null) return Response.err(400, badName);
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        String from = Util.str(body, Keys.AUDIO);
        Map<String, Object> a;
        synchronized (Store.LOCK) { a = Store.AUDIO.get(from); a = a == null ? null : new LinkedHashMap<>(a); }
        if (a == null) return Response.err(400, "There's no audio '" + from + "' in Catalog → Audios.");
        Object spec = body.get(VoiceStudioKeys.EQ);
        Map<String, Object> eq = EqualiserFilters.find(spec);
        String filters = EqualiserFilters.text(eq);
        if (filters.isEmpty()) return Response.err(400, "This equaliser changes nothing: move a band first.");
        Path out = EqualiserFilters.render(StudioFiles.pieceFile(Util.obj(Keys.AUDIO, from)), filters, 0, 0);
        String eqName = spec instanceof String id ? Util.str(EqualiserFilters.byId(id), Keys.NAME) : "your own";
        Map<String, Object> made = Util.obj(Keys.FROM, from, VoiceStudioKeys.EQ, eq);
        if (spec instanceof String id) made.put(Keys.ID, id);
        String kind = Util.str(a, Keys.KIND).isEmpty() ? "music" : Util.str(a, Keys.KIND);
        return MadeSounds.keep(out, name, kind, MadeSounds.tags(List.of("equalised", kind.equals("effect") ? "sfx" : kind), tags),
                "Made in the voice studio: “" + Util.str(a, Keys.NAME) + "” through the " + eqName + " equaliser", VoiceStudioKeys.EQUALISED, made);
    }

    @Override public String filters(String id) { return EqualiserFilters.forId(id); }

    @Override public String ducking() { return EqualiserFilters.DUCKING; }
}
