# rembg-cutout

A background remover that runs on Windows, a Mac or Linux (2026-12-24): what Windows uses in place of `apple-vision-cutout`, with the same endpoints. The studio starts `serve.py` and talks to it over localhost (`pixel-host.json` describes it).

- `serve.py`: Pixel Studios host for rembg (role: cutout)
- `requirements.txt`: the packages for its `.venv` (Python 3.12 or newer)
