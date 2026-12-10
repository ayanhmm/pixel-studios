package pixelstudios.instructions.service;

import pixelstudios.instructions.api.InstructionKeys;
import pixelstudios.util.Keys;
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
            for (Object o : Instructions.list()) if (U.str(U.map(o), Keys.PROJECT).equals(pid)) mine.add(o);
            return Resp.ok(U.obj(Keys.INSTRUCTIONS, mine, InstructionKeys.ENABLED_TEXT, Instructions.projectText(pid), Keys.FILE, UserData.relative(Instructions.projectTextPath(pid)), InstructionKeys.OWNER_FILE, UserData.relative(Instructions.textPath())));
        }
        return Resp.ok(U.obj(Keys.INSTRUCTIONS, Instructions.list(), InstructionKeys.TOPICS, Instructions.topics(), InstructionKeys.ENABLED_TEXT, Instructions.enabledText(), Keys.FILE, UserData.relative(Instructions.textPath())));
    }

    @Override public Resp styles() { return Resp.ok(U.obj(Keys.STYLES, Styles.list(), InstructionKeys.HEADERS, Styles.headers(), Keys.FILE, UserData.relative(Styles.textPath()))); }

    @Override public Resp guides() { return Resp.ok(U.obj(Keys.GUIDES, Guides.list(), InstructionKeys.TOPICS, Guides.topics(), Keys.FILE, UserData.relative(Guides.textPath()))); }
}
