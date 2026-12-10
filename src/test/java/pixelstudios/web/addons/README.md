# Tests: what every add-on shares (src/test/java/pixelstudios/web/addons)

Tests of what all add-ons share, and the helpers their tests use.

- `AddonStartTests.java`: groups `addon_start_scripts`
- `AddonsGroups.java`: registers this folder's groups
- `AddonsTests.java`: groups `addons`
- `AudioChecks.java`: Making test sounds, and looking inside the sounds and pictures the studio makes
- `NoAddonsChecks.java`: Part of the addons group: a studio without any add-on (their folder absent): the same build, another add-ons folder
- `SideStudio.java`: A second studio beside the one under test (its own add-ons folder, data and port)
- `Support.java`: Small helpers the add-on groups share
