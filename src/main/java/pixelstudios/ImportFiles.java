package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Fetching pictures and audio; a whole new video. */
final class ImportFiles {
    // ------------------------------------------------------------ a whole new video (New video → Import from JSON)

    /** POST /reels/import {project_id, doc, apply?, choices?}: a new video in a project from one video document (the
     *  video format), checked against that project first (every problem an issue with a fix), then made with its
     *  scenes. {stage: "script"} in the document parks it as a script. */
    static Api.Resp videoRoute(Api.Req q) {
        if (!q.is("POST", "reels", "import")) return null;
        Map<String, Object> body = q.body();
        Map<String, Object> project = Store.PROJECTS.get(U.str(body, "project_id"));
        if (project == null) return Api.Resp.err(400, "Pick the project it goes in (project_id).");
        Import.Pasted pasted = Import.pasted(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        Map<String, Object> vd = pasted.doc();
        if (ProjectImport.FORMAT.equals(vd.get("format"))) return Api.Resp.err(400, "That's a whole project, not a video: use New project → Import from JSON.");
        Map<String, Object> choices = U.map(body.get("choices"));
        String pid = U.str(project, "id");
        if (!Boolean.TRUE.equals(body.get("apply"))) {   // check it in a stand-in video of this project that's never kept
            Map<String, Object> stub = U.obj("id", "new-video", "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", pid);
            ImportRun.Run r = new ImportRun.Run(stub, vd, choices, false, "append", false);
            r.go();
            Map<String, Object> sum = new LinkedHashMap<>(r.summary);
            sum.put("video", U.truthy(vd, "title") ? U.str(vd, "title") : "Untitled video");
            return Api.Resp.ok(U.obj("ok", true, "applied", false, "summary", sum, "issues", r.issues));
        }
        try {
            String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= ProjectChecks.MAX_TITLE ? U.str(vd, "title").strip() : "Untitled video";
            String stage = "script".equals(vd.get("stage")) ? "script" : "making";
            Api.Resp nr = ApiState.call("POST", U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), "reels");
            if (nr == null || nr.status() != 200) return nr == null ? Api.Resp.err(500, "The video couldn't be made.") : nr;
            Map<String, Object> reel = Store.REELS.get(U.str(U.map(nr.body()), "id"));
            ImportRun.Run r = new ImportRun.Run(reel, vd, choices, true, "append", false);
            r.go();
            List<Object> left = new ArrayList<>();
            for (Object o : r.issues) if (U.str(U.map(o), "id").startsWith("apply:")) left.add(o);
            return Api.Resp.ok(U.obj("ok", true, "applied", true, "summary", r.summary, "issues", left, "reel", Model.reelOut(reel)));
        } catch (IOException e) { return Api.Resp.err(500, "The video couldn't be made: " + e.getMessage()); }
    }
}
