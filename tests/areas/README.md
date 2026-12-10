# Test groups by area

Each folder has one `<Area>Groups.java` that registers its groups by name, and the classes that hold them.

To add a group: write a `static void name(Ctx ctx)` method in a class of its area, register it in that area's
`...Groups.java`, add the name to `../runner/Order.java` where it should run, then `tests/run.sh --make-map`.

All groups share one studio and run in that order, so some use what earlier ones made.
