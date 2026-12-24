# Checks for a real Windows machine

GitHub runs these on Windows (2026-12-24); they do nothing on a Mac.

- `start-check.ps1`: starts the studio with `run.bat` from a folder with spaces and brackets in its name, and looks at what it answers (`.github/workflows/windows.yml`).
- `model-check.ps1 <model>`: sets one local model up as the guide says and asks it for one real result (`.github/workflows/windows-models.yml`). It downloads the model's programs and packages.
