# Publishing: what a platform folder gets and gives

The contract between publishing and a platform folder (Instagram, YouTube).

## Classes

- `Channel`: what a platform folder must give to be posted to.
- `PlatformAnswers`: reads a platform's answer, or says what went wrong.
- `PublishingHost`: the publishing services a platform folder may call: sign-in reports and account linking.

## Depends on

`api`, and the studio's `addons`, `util`.

## Used by

`service`, `web`, the root package (which fills `PublishingHost`), and the platform folders.

## Tests

`publishing/test/java/unit/` (`PublishingValidatorsTest` reads answers).
