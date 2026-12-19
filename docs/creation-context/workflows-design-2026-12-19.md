# Auto-pilot workflows: design note (2026-12-19)

The owner's ask (2026-12-19): the Auto-pilot page gets two sections, **Agent Chat** (the page as it was) and **Workflows**,
where several chats are chained into a workflow that can be saved, edited and run. This note fixes the data format, the
node types, the screens and the tools before the code. It is part of the agent autopilot add-on and is **off until the
owner turns it on** (Site Settings → Auto-pilot → Workflows), like every big feature (rules.md).

## What the pattern is called

Splitting one big agent task into stages, each with its own agent, its own instructions and tools, and a checked
hand-off between them, is usually called a **multi-agent pipeline** (or *staged workflow*). Related names: *prompt
chaining* (each model call feeds the next), *orchestrator–worker* (one agent plans, workers do the parts), and a
*DAG of agents* when steps can branch and run side by side. Tools such as LangGraph, CrewAI and n8n's AI agents use these
names. Here a workflow is a small graph of **steps**; each step is one Auto-pilot chat.

## Data

Kept in the add-on's own data folder (`user-data/autopilot/`, or the test data's `autopilot/`), next to the chats:

- `workflows/wf-<6>.json`: one workflow.
- `workflows/deleted/`: deleted workflows (kept, like deleted chats).
- `workflows/runs/run-<6>.json`: one run.
- The starter workflow ("Make a video") ships inside the add-on (`resources/workflows/make-a-video.json`): it is read-only
  and is shown as a card with **Copy to edit**.

### A workflow

```json
{
  "id": "wf-1a2b3c", "name": "Make a video", "description": "…", "tags": ["video"],
  "created": "…", "updated": "…",
  "inputs": [{"name": "topic", "type": "text", "required": true, "description": "What the video is about"}],
  "nodes": [
    {"id": "n1", "kind": "start", "name": "Start", "x": 40, "y": 120},
    {"id": "n2", "kind": "step", "name": "Find", "x": 260, "y": 120,
     "instruction": "Find the pictures, places and sounds the story needs in the Catalog.",
     "groups": ["reading", "guides", "pictures"],
     "models": ["openrouter/some-model"],
     "guides": ["gd-1a2b"],
     "inputs": [{"from": "n1", "field": "topic"}],
     "output": [{"name": "picture_ids", "type": "list", "required": true, "description": "Catalog picture ids (img-…)"}],
     "pause_before": false, "max_steps": 30},
    {"id": "n5", "kind": "condition", "name": "Passed?", "x": 900, "y": 120,
     "from": "n4", "field": "passed", "op": "is", "value": "true"}
  ],
  "links": [
    {"from": "n1", "to": "n2"},
    {"from": "n5", "to": "n3", "when": "no", "back": true, "max": 2}
  ]
}
```

- **Node kinds**
  - `start`: exactly one. Its output is the run's inputs (the workflow's `inputs`, filled when Run is pressed).
  - `step`: one Auto-pilot chat. `instruction` is what it must do; `groups` the tool groups it may use (and only those);
    `models` its preferred models ("provider/model", tried first, then the usual order); `guides` the owner's guides
    (`gd-…`) given to it in full; `inputs` what it carries in; `output` its output schema; `pause_before` makes the run
    wait for the owner's OK before it starts; `max_steps` its own step limit (default: the Auto-pilot setting).
  - `condition`: decides the path. It reads one field of an earlier step's output (`from`, `field`) and compares it
    (`op`: `is`, `is_not`, `contains`, `more_than`, `less_than`, `is_empty`, `not_empty`) with `value`. Its links are
    marked `when: "yes"` or `when: "no"`.
- **Links** go from one node to the next. A node with **several outgoing links** starts all of them at once (parallel
  steps). A node with **several incoming links** waits until every one of them has finished or was skipped (a join).
  The branch a condition didn't take is **skipped**, and so is anything that only that branch leads to.
- **Send back**: a link with `back: true` goes to an earlier node (Review → Write). Taking it starts that node again,
  with everything after it, at most `max` times (1–5); one more is a gate that stops the run. Any other loop is an alert.
- **Inputs from any earlier step**: `{from, field}` names a node and one field of its output (`field: "*"` = the whole
  output). The step gets it as `<node name>.<field>`. `from` must be a node that always runs before it; a node that only
  runs before it on a second pass (Write reading Review's notes) is allowed with `optional: true`.
- **Output schema**: fields `{name, type, required, description}`; `type` is `text`, `number`, `yes/no`
  (`boolean`), `list` or `id` (a studio id such as `img-…`, `r-…`). A step hands its output over with the
  `finish_step` tool; the output is checked against the schema, and once accepted it is **locked**: later steps read it
  and can't change it (the ids it names are final).

### A run

```json
{
  "id": "run-4d5e6f", "workflow": "wf-1a2b3c", "name": "Make a video", "snapshot": { "…the workflow as it was…" },
  "state": "running", "status": "Write is working", "inputs": {"topic": "…"},
  "nodes": {"n2": {"state": "done", "chat": "ch-7a8b9c", "output": {"picture_ids": ["img-…"]}, "tries": 1,
                   "started": "…", "ended": "…"}},
  "back": {"n5>n3": 1},
  "gate": "", "log": [{"at": "…", "node": "n2", "text": "Find finished"}],
  "started": "…", "ended": ""
}
```

- Run states: `running`, `waiting` (a step waits for the owner's OK, or a step's chat asks a question), `done`,
  `stopped` (the owner pressed Stop, or a step stopped), `failed` (a gate).
- Node states: `pending`, `approval` (waits for OK), `working`, `done`, `skipped`, `failed`, `stopped`.
- The run keeps a **snapshot** of the workflow, so editing the workflow never changes a run that already happened.
- Old data: nothing existing changes. Chats that belong to a run carry four more fields (`wf_run`, `wf_node`,
  `wf_groups`, `wf_models`) and a `wf_output` once they hand over; chats without them work as before.

## Gates (a step starts only when the one before has valid output)

1. A step finishes only through `finish_step` with output that matches its schema (required fields there, right types).
   A wrong output is refused with the reason, and the model fixes it in the same chat.
2. A step chat that ends without handing over is reminded once; if it ends again without output, the step **fails** and
   the run stops at that gate (the run's history says which gate).
3. A step chat that fails or is stopped stops the run. Continue on that step (in the Chats tab, or the chat itself) picks
   the run up again when the step hands over.
4. A send-back past its limit stops the run (failed, with the gate).
5. A run never starts while the workflow has a **must fix** alert.

## Safety defaults (the owner kept them)

- Each step can only use the tools of the groups it was given (plus `finish_step`); it can't load others. The owner's
  permissions still apply on top (a group set to Never stays off; Ask me still asks in that step's chat).
- A step that may build or delete (its groups include `building` or `deleting`) pauses the run for the owner's OK
  before it starts. The owner can turn the pause off per step, except that a new step with those groups gets it on.

## Alerts (what's wrong with a workflow, like a video's warnings)

Shown on each card (a badge with the count) and in the editor's Alerts panel; each names the node and says how to fix it.
**Must fix** (Run refuses): no start or more than one; a link to a node that doesn't exist; a step without an
instruction; a step with no tool groups; a required input from a node that doesn't always run before it; an input field
the source doesn't output; a condition without a source, a field or a yes link; a loop that isn't a send-back; a
send-back without a limit; two outputs or nodes with the same name. **Should fix**: a node nothing leads to; a condition
without a no link (the run ends there when it's false); a step with
no output schema; a group that isn't installed or is set to Never; a model that isn't set up; a guide that doesn't exist;
an output nobody uses; a step that builds or deletes without a pause.

## Screens

- `/autopilot` → the pinned tab row **Agent Chat | Workflows** (Agent Chat is the page as it was).
- `/autopilot/workflows` → the cards page, like the Library: search, Filters (tags, has alerts), Sort (updated, name,
  last run), Contents (description, tags, steps, last run, alerts), and **＋ New workflow** (Create): a pop-up for
  name, description and tags that makes an empty workflow (a start node) and opens its editor. Each card has Open,
  Run, Edit, Copy and Delete, and its own address.
- `/autopilot/workflows/<id>` (and `/diagram`, `/chats`) → the editor, with pinned tabs like the video editor:
  - **Diagram**: the graph on the left (drag nodes, drag from a node's dot to another node to link, click a link to
    mark it yes/no or send-back, Delete removes, ⌘C/⌘V copy and paste nodes with their links between them, ⌘D
    duplicates, Fit, Arrange), the selected node's settings on the right (name, instruction, tool groups, models,
    guides, inputs, output schema, pause, step limit), the Alerts panel, Save, Run.
  - **Chats**: like the Agent Chat page. A run picker (run history: each run's state, which gate stopped it, its
    steps and outputs), then a list: **Combined** (every step's messages and actions in one timeline, marked by step)
    and each step's own chat (what it said and did, and its output; **Open chat** opens it in Agent Chat, with its
    Stop, Continue and approval cards). A step waiting for OK shows an OK button; a live run has Stop.
- Off: the Workflows tab is still there and says how to turn the feature on. Without the add-on, the Auto-pilot page
  is the contact-admin box, as before.

## Auto-pilot's tools for workflows

A new tool group **Workflows** (`workflows`, Allowed by default) in its own folder
(`user-accessible-functionalities/workflows/`): `list_workflows`, `read_workflow`, `create_workflow`,
`update_workflow` (whole nodes and links; the answer carries its alerts, so there's no separate alerts tool),
`run_workflow` (always asks the owner first), `list_workflow_runs`, `workflow_run_status`, `stop_workflow_run`. The
owner's OK on a waiting step has no tool.
Each is one route under `/api/autopilot/workflows`, so the page and Auto-pilot are checked the same way.

## How a step runs

The runner (`chat/AutopilotWorkflowRunner`) starts a step as a new Auto-pilot chat with the step's brief as its first
message: the instruction, each input (locked), the output schema and how to hand it over, and the attached guides. The
chat runs like any other (models, approvals, page jobs, Stop and Continue), on a small pool of workers for steps (two at
a time by default, so parallel steps really run side by side; the Agent Chat queue is untouched). When the chat ends,
the runner reads its output and starts whatever comes next.

## Not in this PR

Scheduling runs (a run starts only when the owner, or Auto-pilot with the owner's yes, presses Run); steps that are
not chats (a plain studio action without a model); workflow-level money caps beyond the existing per-chat and per-day caps.
