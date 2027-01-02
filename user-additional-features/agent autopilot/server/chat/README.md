# Auto-pilot: what happens in a chat

The chats and their one worker: the owner's message, the model, the tools it calls, approvals, caps, and the jobs a studio page does.

## Classes

- `AutopilotChat`: the chats, the queue and the worker thread, and each chat's log.
- `AutopilotChatContext`: the running chat as its tools see it (model calls counted against its caps).
- `AutopilotOwnerActions`: start, send, stop, continue, answer an approval.
- `AutopilotTurn`: one turn (model, tools, model) and keeping long chats small. A tool's answer is kept in the chat's log up to 20,000 characters (`LOG_DETAIL`; it was 1,500), so a review can be read back later.
- `AutopilotPrompt`: the standing instructions sent to the model (2027-01-02: their words are `parts.instructions` in `resources/configs/autopilot/words.json`; the owner's rules and the chat's summary are added here).
- `AutopilotWriteDocument`: writing a video document and checking it.
- `AutopilotSpending`: paid models, caps and costs.
- `AutopilotPageJobs`: builds the open page does, Revert, deleting a chat.
- `AutopilotTurnUndo`: (2026-12-17) undoing one owner message's work: each message is a turn; a video is kept before its first change in a turn, what a turn made carries its number, and Undo puts the videos back and moves what it made to Recently deleted.
- `AutopilotWorkingVideo`: (2026-12-19) the video a chat works on: "The video we are working on" in the instructions and in every summary, reading the video again before the closing message, and "I couldn't review it" (with why) when a compile wasn't reviewed.
- `AutopilotPageRunner`: the hidden Chrome page the studio opens when a job waits and no tab takes it.
- `AutopilotDebug`: (2026-12-21) a chat's or a workflow run's digest for the debugging tools: failed tool steps, tools that kept failing, the longest quiet gaps, what it waits on, its last lines and a one-line verdict. Read-only.
- `AutopilotWorkflowRunner`: (2026-12-19) a workflow's run: which steps start next (side by side up to the setting), conditions, send-backs and their limits, gates, Stop and the owner's OK. A run file is described at its top.
- `AutopilotWorkflowSteps`: (2026-12-19) a step's own chat: its instruction, inputs and output fields in its first message, only its tools, `finish_step` checked against its output, one nudge.
- `AutopilotFreshReader`: (2026-12-27) a step with fresh eyes: its short instructions instead of the studio's, `next_line` (one line an answer, after it said what it expects), and its reading put with its output.

## Depends on

`tools`, `llm`, `dao`, `api`; the studio's `config`, `http`, `instructions`, `util`.

## Used by

`service`, `AgentAutopilotAddOn`, and the tool groups `looking at pictures` and `reading the studio`.

## Tests

`test/AutopilotTests.java` and the other groups there, against a running studio.

A chat file (`chats/<id>.json`) is described at the top of `AutopilotChat`.
