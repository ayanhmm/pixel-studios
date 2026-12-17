package pixelstudios.instructions.service;

import pixelstudios.instructions.api.InstructionKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.instructions.api.InstructionService;
import pixelstudios.store.Store;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;

/** The lists, with the Markdown file each is copied to. */
public final class InstructionServiceImpl implements InstructionService {
    @Override public Response instructions(String pid) {
        if (!pid.isEmpty()) {
            if (!Store.PROJECTS.containsKey(pid)) return Response.err(404, "No such project.");
            List<Object> mine = new ArrayList<>();
            for (Object o : Instructions.list()) if (Util.str(Util.map(o), Keys.PROJECT).equals(pid)) mine.add(o);
            return Response.ok(Util.obj(Keys.INSTRUCTIONS, mine, InstructionKeys.ENABLED_TEXT, Instructions.projectText(pid), Keys.FILE, UserData.relative(Instructions.projectTextPath(pid)), InstructionKeys.OWNER_FILE, UserData.relative(Instructions.textPath())));
        }
        return Response.ok(Util.obj(Keys.INSTRUCTIONS, Instructions.list(), InstructionKeys.TOPICS, Instructions.topics(), InstructionKeys.ENABLED_TEXT, Instructions.enabledText(), Keys.FILE, UserData.relative(Instructions.textPath())));
    }

    @Override public Response styles() { return Response.ok(Util.obj(Keys.STYLES, Styles.list(), InstructionKeys.HEADERS, Styles.headers(), Keys.FILE, UserData.relative(Styles.textPath()))); }

    @Override public Response guides() { return Response.ok(Util.obj(Keys.GUIDES, Guides.list(), InstructionKeys.TOPICS, Guides.topics(), Keys.FILE, UserData.relative(Guides.textPath()))); }
}
