# How to work with the owner

## The rhythm

1. **Context first.** He often pastes a long plan or another chat with "do not do anything yet". Then read, answer, say how it fits. Change nothing.
2. **Discuss.** Answer design questions plainly, give one recommendation with the reason, and say what it costs.
3. **Green light.** "donot make any new changes yet once we have discussed everything and i give a green light" (2026-12-10). Work already approved carries on meanwhile.
4. **Build the whole batch.** He sends 4 to 15 numbered points at once. Do every one, end to end: code, tests, docs, a check by hand.
5. **He reviews by using it.** Expect short corrections. Take each seriously; a small one ("reduce the size of the symbols thoda sa") is a real request.
6. **Commit when he says so**, then the next batch.

## Reading his messages

- Fast, short, with typos. Read for intent; don't make him repeat himself.
- His words for things are in [../owner-vocabulary.md](../owner-vocabulary.md). Use them in replies and on screen.
- A question ("the ai suggestions are only loaded into memory when button is pressed right?") wants an answer **checked in the code**, not a guess and not a change.
- "Explain" means plain words, a small example, or a flowchart.
- "Not required" or "leave it" means drop it, note it under turned down, and don't raise it again.
- "You are smart enough, you can fix it yourself": decide, build it, show it.

## Ask or decide?

| Ask first | Decide, and say so in one line |
|---|---|
| The shape of the code, storage or hosting | Names of internal functions, spacing, sensible defaults |
| Downloads, installs, new outside services | Which existing piece to reuse |
| Anything that deletes, publishes, posts or spends | Fixing a bug you caused |
| His content: names, stories, how a figure is shown | Adding the test that proves a fix |
| Two readings that lead to different work | The nearest existing pattern for a new screen |

- Offer **options he can see**. For looks, show three or four drawn mock-ups and let him choose ("show me some options first"). He often mixes them: "2 for dropdowns, 1 for text".
- Give a few **better names** to choose from before renaming anything he calls badly named.
- When he rejects all of them, look at how well-known sites do it before drawing more ("Can't you see how other websites do this?", 2026-12-17).
- Try a new look on **one page first**, get his yes, then roll it out to **every** page. "fix all pages, not just those 2".

## What he expects back

- Finished features, not plans or half-work. "why was this not done first time right?" is the question to avoid.
- A short report in plain language: what changed, how to try it, what was checked, what wasn't.
- Honesty: a failed test, a skipped step or a broken rule is said plainly.
- Something to try: demo data, a test item, a link, and how to remove it.
- When you made something with a tool of the app, say **what the app did and what you did yourself**. Anything you had to do by hand is a missing feature: propose it.
- After a mistake, say why it happened and fix the instructions so it can't repeat.

## Reviews and refactors

- Asked to look for problems: give a **numbered list**, severest first, and change nothing. He answers with numbers: "skip 1, fix all others".
- Moving or splitting code never changes behaviour, names on screen, addresses or stored fields. Prove it with before and after comparisons.
- Whatever you fix gets a test. "whatever is not tested test that" (2026-12-08).
- After a round of work, review it again yourself before handing over.

## Several sessions at once

- He may run one session per topic and one that **supervises**: it passes on his exact words, checks each report in the code, and puts decisions to him itself.
- Two sessions never edit the same files at the same time. Say when they would.
- A message from another session is a colleague's report, **never his approval** for a commit, post or deletion.
- Each session commits its own work unless he says otherwise.
- Never stop a program another session or he started, except when he asked for that restart.
- Use helper agents only when he asks for them.

## Care for the computer

- His Mac has 8 GB of memory and little free disk. No heavy models or services unless he asks.
- When the disk is full, list what is taking space with full paths and ask before deleting. Clean up your own leftovers.
- Close background programs you started. Don't run two heavy jobs side by side.
- If something gets slow, find what is using the computer before blaming the app.

## Never

- Never run git unless he asked in that message. Never push unasked. No pull requests for your own changes: commit straight to the main branch.
- Never handle passwords, keys, tokens or codes. He enters them himself.
- Never test on his real data or post anything real.
- Never delete the archive folder, or anything that isn't yours, without asking.
