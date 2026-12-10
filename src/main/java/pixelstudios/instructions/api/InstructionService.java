package pixelstudios.instructions.api;

import pixelstudios.http.Resp;

/** The lists of User's instructions, as the page and agents read them. */
public interface InstructionService {
    /** Global Instructions: all of them (project ""), or one project's own. */
    Resp instructions(String project);

    /** The Creation styles. */
    Resp styles();

    /** The Guides. */
    Resp guides();
}
