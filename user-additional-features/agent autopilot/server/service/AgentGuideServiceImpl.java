package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AgentGuideService;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The agent files joined into one guide (GET /api/docs/agents). */
public final class AgentGuideServiceImpl implements AgentGuideService {
    /** The guide for AI agents as one text (the agent autopilot add-on's files): agents/main.md, then each file it links to, in that order, then any others. */
    @Override public Map<String, Object> text() throws IOException {
        Path dir = AddOns.agentDocs();
        List<String> order = new ArrayList<>(List.of("main.md"));
        String main = Files.exists(dir.resolve("main.md")) ? Files.readString(dir.resolve("main.md")) : "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\]\\(([a-z0-9-]+\\.md)\\)").matcher(main);
        while (m.find()) if (!order.contains(m.group(1))) order.add(m.group(1));
        try (var ds = Files.newDirectoryStream(dir, "*.md")) { List<String> rest = new ArrayList<>(); for (Path f : ds) rest.add(f.getFileName().toString()); rest.sort(null); for (String f : rest) if (!order.contains(f)) order.add(f); }
        catch (IOException e) { /* no folder */ }
        StringBuilder text = new StringBuilder();
        long newest = 0;
        for (String f : order) {
            Path p = dir.resolve(f);
            if (!Files.isRegularFile(p)) continue;
            if (text.length() > 0) text.append("\n\n---\n\n<!-- agents/").append(f).append(" -->\n\n");
            text.append(Files.readString(p).strip());
            newest = Math.max(newest, Files.getLastModifiedTime(p).toMillis());
        }
        return Util.obj(Keys.NAME, "agents/main.md", Keys.FILES, order, Keys.TEXT, text.toString(), Keys.UPDATED, Util.stamp(newest == 0 ? System.currentTimeMillis() : newest));
    }

    @Override public Map<String, Object> steps() { return pixelstudios.addons.autopilot.tools.AutopilotSteps.list(); }

    @Override public Map<String, Object> step(String stage, String video, String project) throws IOException {
        return pixelstudios.addons.autopilot.tools.AutopilotSteps.step(stage, video, project);
    }
}
