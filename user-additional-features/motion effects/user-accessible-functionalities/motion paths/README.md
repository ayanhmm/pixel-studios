# Motion paths (a motion effect)

Big text arrives along a curve (Arc, Wave, Loop, Swoop in, Zigzag, Spiral in) over the time set in Flight takes, turning with it (leaning up to 60 degrees and straightening as the curve goes straight up or down, so it never flips) or staying upright, and settles straight; the flight is added to the text's own place and movement. For cast paths it gives the studio a smooth curve through the points (centripetal Catmull-Rom) with the direction at each step, used when the path's Smooth curve is ticked; Turns along the way rotates the member with it (added to any turn it has; headings never take the long way round; a path over and over comes back to its first heading; back and forth, it turns round for the way back). Two points make a straight line it still turns along. Assumes a 9:16 frame, like the studio's things.

Part of the Motion effects add-on (`../..`), id `motion-paths`. Its settings are in `addon.json` → `block_settings`.

- `addon.json`: the effect and its settings.
- `page/`: the effect (see its README).
