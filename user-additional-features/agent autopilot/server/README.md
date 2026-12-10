# Agent autopilot: server

The server part of the Agent autopilot add-on.

- `AgentAutopilotAddOn.java`: The agent autopilot add-on: the agents' guide, and the script inbox agents hand scripts into
- `AgentGuide.java`: The agent files joined into one guide (GET /api/docs/agents)
- `AgentScripts.java`: The script inbox: AI agents write video scripts here for the owner to review, change and turn into videos
- `ApChat.java`: Auto-pilot's chats
- `ApData.java`: Auto-pilot's own files
- `ApLlm.java`: Auto-pilot: one LLM call in the three API styles the providers speak
- `ApLlmShapes.java`: Asking a model in each provider's own shape: OpenAI, Anthropic, Gemini
- `ApPageRunner.java`: Some of what Auto-pilot asks for is done by a studio page, not the server: building a video (scenes are made by the page
- `ApRouter.java`: Auto-pilot's model choice
- `ApRouterNotes.java`: What was learnt about each model: limits, rests, what it can't do
- `ApSettings.java`: Saving Auto-pilot's settings
- `ApTools.java`: Auto-pilot's tools: a small, fixed list, not "call any route"
- `Autopilot.java`: Auto-pilot's routes (/api/autopilot/…), 2026-12-08
