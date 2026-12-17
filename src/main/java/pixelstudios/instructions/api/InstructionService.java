package pixelstudios.instructions.api;

import pixelstudios.http.Response;

/** The lists of User's instructions, as the page and agents read them. */
public interface InstructionService {
    /** Global Instructions: all of them (project ""), or one project's own. */
    Response instructions(String project);

    /** The Creation styles. */
    Response styles();

    /** The Guides. */
    Response guides();
}
