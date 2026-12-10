package pixelstudios.instructions.service;

import pixelstudios.http.Resp;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.instructions.api.InstructionService;
import pixelstudios.store.Store;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;

/** The lists, with the Markdown file each is copied to. */
public final class InstructionServiceImpl implements InstructionService {
    @Override public Resp instructions(String pid) {
        if (!pid.isEmpty()) {
            if (!Store.PROJECTS.containsKey(pid)) return Resp.err(404, "No such project.");
            List<Object> mine = new ArrayList<>();
            for (Object o : Instructions.list()) if (U.str(U.map(o), "project").equals(pid)) mine.add(o);
            return Resp.ok(U.obj("instructions", mine, "enabled_text", Instructions.projectText(pid), "file", UserData.relative(Instructions.projectTextPath(pid)), "owner_file", UserData.relative(Instructions.textPath())));
        }
        return Resp.ok(U.obj("instructions", Instructions.list(), "topics", Instructions.topics(), "enabled_text", Instructions.enabledText(), "file", UserData.relative(Instructions.textPath())));
    }

    @Override public Resp styles() { return Resp.ok(U.obj("styles", Styles.list(), "headers", Styles.headers(), "file", UserData.relative(Styles.textPath()))); }

    @Override public Resp guides() { return Resp.ok(U.obj("guides", Guides.list(), "topics", Guides.topics(), "file", UserData.relative(Guides.textPath()))); }
}
