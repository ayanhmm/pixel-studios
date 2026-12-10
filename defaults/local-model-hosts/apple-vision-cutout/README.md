# apple-vision-cutout

A model run on this Mac: the studio starts `serve` and talks to it over localhost (`pixel-host.json` describes it).

- `build.sh`: Builds bin/cutout from cutout.swift
- `cutout.swift`: Cuts the subject out of a picture with Apple Vision (built into macOS 14+, runs on the Neural Engine)
- `serve.py`: Pixel Studios host for Apple Vision background removal: cuts the subject out of a picture
