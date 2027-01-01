# Stand-in websites

Small local servers that behave the way the real sites' documents describe, so no test goes outside.

## Classes

- `StandIn`: what they share.
- `FakeInstagram`, `FakeGoogle`: Instagram, and Google sign-in with YouTube.
- `FakeOpenverse`, `FakeCommons`, `FakeLottie`: Openverse, Wikimedia Commons, LottieFiles.
- `FakeCremaD`: Hugging Face's dataset search over CREMA-D, which can be asleep.
- `FakeGemini`: Google Gemini's voices, with a limit that can be reached.
- `FakeOnline` (2027-01-01): an online model the owner adds himself, in both request formats (works like OpenAI, and the studio's own), with a key it checks and an address that sends requests elsewhere.
- `Mock`: records what Instagram and Google saw, and lets a test make them misbehave.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.helpers`, `testsupport.runner`, `web.basics`, `web.catalog`, `web.publishing`. The add-ons' tests (`addontests.*`, in `user-additional-features/<name>/test/`).

## Tests

No tests of its own.
