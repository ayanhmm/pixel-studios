package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.AutopilotWords;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.util.Keys;
import pixelstudios.instructions.Instructions;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Auto-pilot: auto-pilot's standing instructions to the model, and how big a request is. */
final class AutopilotPrompt {
    private AutopilotPrompt() {}

    // ------------------------------------------------------------ the loop
    /** (2027-01-02) The instructions every chat starts with: words, in this add-on's resources/configs/autopilot/words.json
     *  (parts.instructions, one line each), read at start. */
    static String intro() { return AutopilotWords.part("instructions"); }

    /**
     * The standing instructions in a fixed order: the rules, the owner's instructions and rules, the guide index (the tools follow
     * in the request, then the history). (2026-12-16, owner: model memory) What can change between steps comes last, so a provider
     * that remembers an unchanged start of the request (or a saved copy of it) can use everything before it: the date (once a
     * day), the list of tools that can still be loaded (always the whole list: what is loaded shows in the tools themselves, so
     * loading changes nothing here), and the summary (it changes only when the chat is shortened, which changes the history too).
     */
    static String system(Map<String, Object> c) {
        // (2026-12-27) a step with fresh eyes: only its own task, output and guides
        if (AutopilotFreshReader.fresh(c)) return AutopilotFreshReader.INTRO + AutopilotWorkflowSteps.system(c) + "\nToday is " + java.time.LocalDate.now() + ".\n";
        StringBuilder s = new StringBuilder(intro());
        try {
            Path ui = Instructions.textPath();
            if (Files.isRegularFile(ui)) s.append("\n# The owner's instructions (user-instructions.md)\n\n").append(Util.cut(Files.readString(ui), 40_000)).append("\n");
        } catch (IOException | RuntimeException e) { s.append("\n(The owner's instructions couldn't be read.)\n"); }
        String rules = AutopilotData.rules();
        if (!rules.isBlank()) s.append("\n# The owner's rules for Auto-pilot (rules.md: in every chat)\n\n").append(Util.cut(rules, 20_000)).append("\n");
        String index = AutopilotResources.guideIndex();   // (2026-12-09, owner) the index only: read a guide when the task needs it
        if (!index.isBlank()) s.append("\n# The owner's guides (index)\n\nHow-tos and skills the owner wrote. Read one with read_guide <id> when the task matches its \"when\" (for example a Story writing guide before writing a short); "
                + "the writing model can ask for them itself. Don't read guides the task doesn't need.\n\n").append(Util.cut(index, 20_000));
        s.append(AutopilotWorkflowSteps.system(c));   // (2026-12-19) a workflow's step: its task, output and guides
        s.append("\nToday is ").append(java.time.LocalDate.now()).append(".\n");
        String more = AutopilotWorkflowSteps.groups(c) != null ? "" : AutopilotToolOffering.moreTools(AutopilotData.settings());   // a step can't load more tools
        if (!more.isBlank()) s.append("\n# More tools\n\nYou start with tools for reading the studio and guides, looking at pictures, writing and checking video documents, and creating videos and projects. "
                + "When the task needs more, call load_tools with the groups it needs (one call, all of them; they stay for this chat, and their tools are added to your list from your next step), then use them. The groups:\n").append(more);
        // (2026-12-19) the video the chat works on, named even before the chat is first shortened (the summary keeps the same line)
        String working = AutopilotWorkingVideo.line(c), summary = Util.str(c, Keys.SUMMARY);
        if (!summary.isBlank() && !working.isBlank() && !summary.contains(working)) summary = AutopilotWorkingVideo.keepIn(c, summary);
        else if (summary.isBlank() && !working.isBlank()) summary = "- " + working;
        if (!summary.isBlank()) s.append("\n# Earlier in this chat (summary)\n\n").append(summary).append("\n");
        return s.toString();
    }

    static long estimate(String system, List<Map<String, Object>> msgs, List<Map<String, Object>> tools) {
        long chars = system.length() + Json.write(tools).length();
        for (Map<String, Object> m : msgs) chars += Util.str(m, Keys.TEXT).length() + Json.write(m.get(AutopilotKeys.CALLS) == null ? "" : m.get(AutopilotKeys.CALLS)).length() + 20;
        return chars / 4 + 50;
    }
}
