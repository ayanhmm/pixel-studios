# Auto-pilot: what happens in a chat

The chats and their one worker: the owner's message, the model, the tools it calls, approvals, caps, and the jobs a studio page does.

## Classes

- `ApChat`: the chats, the queue and the worker thread, and each chat's log.
- `ApChatCtx`: the running chat as its tools see it (model calls counted against its caps).
- `ApOwnerActions`: start, send, stop, continue, answer an approval.
- `ApTurn`: one turn (model, tools, model) and keeping long chats small.
- `ApPrompt`: the standing instructions sent to the model.
- `ApWriteDocument`: writing a video document and checking it.
- `ApSpending`: paid models, caps and costs.
- `ApPageJobs`: builds the open page does, Revert, deleting a chat.
- `ApPageRunner`: the hidden Chrome page the studio opens when a job waits and no tab takes it.

## Depends on

`tools`, `llm`, `dao`, `api`; the studio's `config`, `http`, `instructions`, `util`.

## Used by

`service`, `AgentAutopilotAddOn`, and the tool groups `looking at pictures` and `reading the studio`.

## Tests

`test/AutopilotTests.java` and the other groups there, against a running studio.

A chat file (`chats/<id>.json`) is described at the top of `ApChat`.
