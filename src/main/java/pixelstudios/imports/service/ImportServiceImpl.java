package pixelstudios.imports.service;

import pixelstudios.http.Internal;
import pixelstudios.http.Resp;
import pixelstudios.projects.validation.ProjectValidator;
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
        ImportDocValidator.Pasted pasted = ImportDocValidator.video(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        String mode = U.truthy(body, "mode") ? U.str(body, "mode") : "update";
        if (!List.of("update", "append").contains(mode)) return Resp.err(400, "mode must be update or append");
        ImportRun.Run run = new ImportRun.Run(reel, pasted.doc(), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply")), mode, Boolean.TRUE.equals(body.get("remove_extra")));
        run.go();
        Map<String, Object> out = U.obj("ok", true, "applied", run.apply, "summary", run.summary, "issues", run.issues);
        if (run.apply) out.put("reel", Model.reelOut(reel));
        return Resp.ok(out);
    }

    @Override public Resp newVideo(Map<String, Object> body) {
        Map<String, Object> project = Store.PROJECTS.get(U.str(body, "project_id"));
        if (project == null) return Resp.err(400, "Pick the project it goes in (project_id).");
        ImportDocValidator.Pasted pasted = ImportDocValidator.video(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        Map<String, Object> vd = pasted.doc();
        if (ProjectImport.FORMAT.equals(vd.get("format"))) return Resp.err(400, "That's a whole project, not a video: use New project → Import from JSON.");
        Map<String, Object> choices = U.map(body.get("choices"));
        String pid = U.str(project, "id");
        if (!Boolean.TRUE.equals(body.get("apply"))) {   // check it in a stand-in video of this project that's never kept
            Map<String, Object> stub = U.obj("id", "new-video", "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", pid);
            ImportRun.Run r = new ImportRun.Run(stub, vd, choices, false, "append", false);
            r.go();
            Map<String, Object> sum = new LinkedHashMap<>(r.summary);
            sum.put("video", U.truthy(vd, "title") ? U.str(vd, "title") : "Untitled video");
            return Resp.ok(U.obj("ok", true, "applied", false, "summary", sum, "issues", r.issues));
        }
        try {
            String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= ProjectValidator.MAX_TITLE ? U.str(vd, "title").strip() : "Untitled video";
            String stage = "script".equals(vd.get("stage")) ? "script" : "making";
            Resp nr = Internal.call("POST", U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), "reels");
            if (nr == null || nr.status() != 200) return nr == null ? Resp.err(500, "The video couldn't be made.") : nr;
            Map<String, Object> reel = Store.REELS.get(U.str(U.map(nr.body()), "id"));
            ImportRun.Run r = new ImportRun.Run(reel, vd, choices, true, "append", false);
            r.go();
            List<Object> left = new ArrayList<>();
            for (Object o : r.issues) if (U.str(U.map(o), "id").startsWith("apply:")) left.add(o);
            return Resp.ok(U.obj("ok", true, "applied", true, "summary", r.summary, "issues", left, "reel", Model.reelOut(reel)));
        } catch (IOException e) { return Resp.err(500, "The video couldn't be made: " + e.getMessage()); }
    }

    @Override public Resp newProject(Map<String, Object> body) {
        ImportDocValidator.Pasted pasted = ImportDocValidator.project(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        try { return new ProjectImport.Run(pasted.doc(), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply"))).go(); }
        catch (IOException e) { return Resp.err(500, "The project couldn't be made: " + e.getMessage()); }
    }
}
