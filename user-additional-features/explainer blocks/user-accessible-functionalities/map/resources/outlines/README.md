# outlines

`World.geojson`: every country's outline (one shape, about 33,000 points, 0.05° fine), listed in the map as **World**. A file of
the same name in `user-data/explainer-blocks/maps/` wins.

Made 2026-12-28 from Wikimedia Commons' `BlankMap-World-Equirectangular.svg` (public domain, after the CIA World Factbook's
map): its drawing units turned into longitude and latitude by known capes, then thinned. Coasts are within about 0.3° (0.5° in
the far north). Borders are as that map has them; some are disputed, so a new map leaves them out.
