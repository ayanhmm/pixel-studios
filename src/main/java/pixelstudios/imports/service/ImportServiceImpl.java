package pixelstudios.imports.service;

import pixelstudios.videos.validation.VideoTextValidator;
import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Internal;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.videos.Model;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import pixelstudios.imports.ImportExport;
import pixelstudios.imports.ImportRun;
import pixelstudios.imports.ProjectImport;
import pixelstudios.imports.api.ImportService;
import pixelstudios.imports.validation.ImportDocValidator;

/** Carries out each request of {@link ImportService}. */
public final class ImportServiceImpl implements ImportService {
    @Override public Resp export(Map<String, Object> reel) {
        return Resp.ok(ImportExport.export(reel));
    }

    @Override public Resp intoVideo(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        ImportDocValidator.Pasted pasted = ImportDocValidator.video(body.get(Keys.DOC));
        if (pasted.error() != null) return pasted.error();
        String mode = U.truthy(body, Keys.MODE) ? U.str(body, Keys.MODE) : "update";
        if (!List.of("update", "append").contains(mode)) return Resp.err(400, "mode must be update or append");
        ImportRun.Run run = new ImportRun.Run(reel, pasted.doc(), U.map(body.get(Keys.CHOICES)), Boolean.TRUE.equals(body.get(Keys.APPLY)), mode, Boolean.TRUE.equals(body.get(Keys.REMOVE_EXTRA)));
        run.go();
        Map<String, Object> out = U.obj(Keys.OK, true, ImportKeys.APPLIED, run.apply, Keys.SUMMARY, run.summary, Keys.ISSUES, run.issues);
        if (run.apply) out.put(Keys.REEL, Model.reelOut(reel));
        return Resp.ok(out);
    }

    @Override public Resp newVideo(Map<String, Object> body) {
        Map<String, Object> project = Store.PROJECTS.get(U.str(body, Keys.PROJECT_ID));
        if (project == null) return Resp.err(400, "Pick the project it goes in (project_id).");
        ImportDocValidator.Pasted pasted = ImportDocValidator.video(body.get(Keys.DOC));
        if (pasted.error() != null) return pasted.error();
        Map<String, Object> vd = pasted.doc();
        if (ProjectImport.FORMAT.equals(vd.get(Keys.FORMAT))) return Resp.err(400, "That's a whole project, not a video: use New project → Import from JSON.");
        Map<String, Object> choices = U.map(body.get(Keys.CHOICES));
        String pid = U.str(project, Keys.ID);
        if (!Boolean.TRUE.equals(body.get(Keys.APPLY))) {   // check it in a stand-in video of this project that's never kept
            Map<String, Object> stub = U.obj(Keys.ID, "new-video", Keys.TITLE, "", Keys.CLIPS, new ArrayList<Object>(), Keys.IMAGES, new ArrayList<Object>(), Keys.PROJECT, pid);
            ImportRun.Run r = new ImportRun.Run(stub, vd, choices, false, "append", false);
            r.go();
            Map<String, Object> sum = new LinkedHashMap<>(r.summary);
            sum.put(Keys.VIDEO, U.truthy(vd, Keys.TITLE) ? U.str(vd, Keys.TITLE) : "Untitled video");
            return Resp.ok(U.obj(Keys.OK, true, ImportKeys.APPLIED, false, Keys.SUMMARY, sum, Keys.ISSUES, r.issues));
        }
        try {
            String title = U.truthy(vd, Keys.TITLE) && U.str(vd, Keys.TITLE).length() <= VideoTextValidator.MAX_TITLE ? U.str(vd, Keys.TITLE).strip() : "Untitled video";
            String stage = "script".equals(vd.get(Keys.STAGE)) ? "script" : "making";
            Resp nr = Internal.call("POST", U.obj(Keys.PROJECT_ID, pid, Keys.TITLE, title, Keys.STAGE, stage, Keys.PROMPTS, new ArrayList<Object>()), "reels");
            if (nr == null || nr.status() != 200) return nr == null ? Resp.err(500, "The video couldn't be made.") : nr;
            Map<String, Object> reel = Store.REELS.get(U.str(U.map(nr.body()), Keys.ID));
            ImportRun.Run r = new ImportRun.Run(reel, vd, choices, true, "append", false);
            r.go();
            List<Object> left = new ArrayList<>();
            for (Object o : r.issues) if (U.str(U.map(o), Keys.ID).startsWith("apply:")) left.add(o);
            return Resp.ok(U.obj(Keys.OK, true, ImportKeys.APPLIED, true, Keys.SUMMARY, r.summary, Keys.ISSUES, left, Keys.REEL, Model.reelOut(reel)));
        } catch (IOException e) { return Resp.err(500, "The video couldn't be made: " + e.getMessage()); }
    }

    @Override public Resp newProject(Map<String, Object> body) {
        ImportDocValidator.Pasted pasted = ImportDocValidator.project(body.get(Keys.DOC));
        if (pasted.error() != null) return pasted.error();
        try { return new ProjectImport.Run(pasted.doc(), U.map(body.get(Keys.CHOICES)), Boolean.TRUE.equals(body.get(Keys.APPLY))).go(); }
        catch (IOException e) { return Resp.err(500, "The project couldn't be made: " + e.getMessage()); }
    }
}
