# The tests' code

All the test code, in plain Java with no libraries. `src/test/run.sh` builds and runs it.

## Classes

No classes directly here. The folders are:

- `pixelstudios/web/<area>/`: API tests, grouped by what they test. Each folder (except `basics/layout`) has an `<Area>Groups` class that registers its groups by name. They talk to a running test studio over HTTP; all groups share it and run in the order `testsupport.runner.Order` lists, so some use what earlier ones made.
- `pixelstudios/<package>/`: unit tests, laid out like `src/main/java`. They call classes directly and need no studio.
- `testsupport/runner/`: starts the test studio and runs the groups; `runner/map/` decides which groups a change needs.
- `testsupport/helpers/`: what several areas share, and stand-ins for outside sites.
- `testsupport/unit/`: runs the unit tests.

## Depends on

The studio's code under `src/main/java`.

## Used by

`src/test/run.sh`.

## Tests

This folder is the tests. An add-on's tests are in its own folder, `user-additional-features/<name>/test/java/`.

## To add a group

Write a `static void name(Ctx ctx)` method in a class of its area, register it in that area's `...Groups.java`, add the name to `testsupport/runner/Order.java`, then push: GitHub's map job puts it in the test map (since 2026-12-16; don't run `src/test/run.sh --make-map` yourself).

## To add a unit test

Write `pixelstudios/<package>/<Class>Test.java` with a `public static void run()`, and call it from `UnitGroups`.
