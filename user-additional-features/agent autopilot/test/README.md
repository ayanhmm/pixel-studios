# Tests: agent autopilot (user-additional-features/agent autopilot/test)

The tests of one add-on.

- `Ap.java`: Talking to Auto-pilot's chats, and writing what the stand-in model answers
- `AutopilotBuild.java`: Part of the autopilot group: the drafted video made and built, a delete denied, then everything reverted
- `AutopilotCatalog.java`: Part of the autopilot group: 3D props, accuracy scores, covers, picture details, fixing casts
- `AutopilotGroups.java`: registers this folder's groups
- `AutopilotLimits.java`: Part of the autopilot group: approval cards, money caps, rate limits, pinned chats, removing a provider
- `AutopilotMaking.java`: Part of the autopilot group: writing a video (the route tools are in AutopilotRouteTools, building in AutopilotBuild)
- `AutopilotMissingGroupTests.java`: groups `autopilot_missing_group`
- `AutopilotRouteTools.java`: Part of the autopilot group, 4b the route tools: a drawing, a template, a movement, a watermark given that picture (sent as an upload), an idea
- `AutopilotRules.java`: Part of the autopilot group: caps, rules, saved prompts, drafts that are written again, reviews
- `AutopilotTests.java`: groups `autopilot`
- `FakeLlm.java`: A stand-in AI provider answering in the OpenAI, Anthropic and Gemini shapes
