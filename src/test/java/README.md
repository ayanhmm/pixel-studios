# The tests' code

Java with no libraries. `tests/run.sh` builds and runs it.

## Folders

- `pixelstudios/web/<area>/`: the API tests, by what they test. Each folder has one `<Area>Groups.java` that registers
  its groups by name. They talk to a running test studio over HTTP; all groups share it and run in the order
  `testsupport/runner/Order.java` lists, so some use what earlier ones made.
- `pixelstudios/<package>/…/…Test.java`: unit tests, laid out like `src/main/java`. They call the classes directly and
  need no studio; the `unit` group (`testsupport/unit/UnitGroups.java`) runs them.
- `testsupport/runner/`: starts the test studio and runs the groups; `runner/map/` decides which groups a change needs.
- `testsupport/helpers/`: what several areas share, and the stand-ins for outside sites.

An add-on's tests are in its own folder: `user-additional-features/<add-on>/test/`.

## To add a group

Write a `static void name(Ctx ctx)` method in a class of its area, register it in that area's `...Groups.java`, add the
name to `testsupport/runner/Order.java`, then run `tests/run.sh --make-map`.

## To add a unit test

Write `pixelstudios/<package>/<Class>Test.java` with a `public static void run()`, and call it from `UnitGroups`.
