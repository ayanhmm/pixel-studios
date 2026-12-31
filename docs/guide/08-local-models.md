# Local models

## Local models: tools and models on your own Mac

Tools and models that run on your own Mac (voices, word timing, a scene renderer, picture makers, scorers, background removers) are an add-on, **locally hosted models**, in `user-additional-features/locally hosted models/`. While it's installed, this chapter is its own guide (`user-additional-features/locally hosted models/guide/08-local-models.md`): roles, the folder each model lives in, `pixel-host.json`, testing, and step-by-step setups for the hosts that come with it.

Without it, Connections → Locally hosted stays where it is and says **"Locally hosted models cannot connect. Ask the administrator."**; the two tabs for it in ＋ Create say who to ask. Making a voice, timing a voice's words, rendering a scene, and getting, scoring or cutting out pictures with a model on this Mac stop with the same message. Everything else works as usual: online sites, uploaded and recorded voices, and words spread evenly when nothing times them.

Your model folders (`user-data/models/`) and their cards (`user-data/connections/local-models/`) stay as they are, and work again, with nothing to set up, as soon as the folder is back (then `./run.sh`).
