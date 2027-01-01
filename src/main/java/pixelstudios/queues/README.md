# The waiting lines of work

(2026-12-29) Work that waits its turn, one line per connection: for now, getting card pictures (painting them with a model on this Mac, or searching an online library), asked from a video's page (Get missing pictures) or by an agent. Videos, voices and scenes keep their own way (the build line in `videos`), and share the one turn on this Mac.

- Each line is a folder under `user-data/work/queues/` (`store.dao.QueueDao`): a small file per job, and the line's `queue.json` (paused or not, how long its jobs took). A job's file stays until it has finished, so one the studio was stopped in the middle of goes first in its line again on the next start.
- Everything done on this Mac goes one job at a time across all its lines, and takes its turn with the rest of the work here (`util.MacTurn`): voices, then scenes and video builds, then background removal, then painting. A picture being painted is finished, never cut off; then waiting, more urgent work goes first.
- Each online line has a worker of its own, so online lines run at the same time; one line asks its site one job after another, so a site's limit on searches is kept (and its "too many searches" waits, in `ai.GenerateRun`).
- A line can be paused (kept across a restart): it starts nothing new, the job under way finishes. A job can be moved to the front, skipped (one working finishes, and nothing of it is kept) or, when it failed, tried again. One failure doesn't stop the others.
- A thing waits once at most (a job's id names what it makes). What a job does is its kind's own (`queues.api.QueueWork`, registered by `app`): the queues know nothing of cards or pictures, and never hold the studio's lock while a job works.

- (2027-01-01) **Voices** are a job kind too (`voices.VoiceJobs`, kind `scene-voice`): one job per scene, in the line of the connection that speaks it. An online job waits for its connection's next allowed time (`ai.Limits.nextAt`, `QueueWork.startAt`) and never holds the Mac's turn. A refusal for the minute waits and tries again; a daily refusal puts the job back first in line and either waits for the reset (`QueueWork.resumeAt`, shown as `resume_ms`) or pauses the line with the reason (`Outcome.daily`). A line counts what it made since it was last empty (`done`, `asked`). The wait, the reset and the time come from `util.Clock`, which a test can move (`PIXEL_STUDIOS_FAKE_CLOCK=1`, `POST /api/test/clock`).
- Jobs can be held and skipped in bulk (`QueueService.holdWhere`, `skipWhere`): a video's voices are paused, resumed or cancelled together.

## Classes

- `Queues`: the files: adding a job, Move to front, Skip, Try again, pausing, the listing, and putting back a job the last quit stopped.
- `QueueRunner`: the workers: one on this Mac, one per online line, and the wait for the turn on this Mac.
- `QueueServiceImpl`: the lines as `queues.api.QueueService`; `register` and `start` for `app`.

## Depends on

`http`, `store`, `store.dao`, `util`, `queues.api`.

## Used by

`app`, `web` (through `queues.api`), `ai` (its card pictures' work).

## Tests

`src/test/java/pixelstudios/web/connections/` (`VoiceQueueTests`, group `voice_queue`, 2027-01-01): Make all voices with a stand-in Gemini and a made-up clock: the plan, the wait between lines, a minute refusal, the daily limit and its reset, Stop and tell me, a limit changed while lines wait, changed words, a deleted scene, pause and cancel, Compile while voices wait, and a restart in the middle. `src/test/java/pixelstudios/web/catalog/` (`QueueTests`): order and priority, pausing, a restart in the middle of a job, a failure, the same card twice, a deleted card, waiting for approval, and Compile's own pictures, with stand-in models and sites.
