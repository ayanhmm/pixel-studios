"""Downloads the three models once, each from one exact revision, and only the files needed (safetensors and settings,
no code and no pickled files).   Run:  .venv/bin/python setup.py      Remove:  delete the weights folder (and .venv)."""
from pathlib import Path
from huggingface_hub import snapshot_download

DOWNLOADS = [
    # (repository, exact revision, files, folder)
    ("SPRINGLab/Indic-Mio", "25feace00ca76c71c40b1e8d921fd3c2943c545e",
     ["config.json", "generation_config.json", "model.safetensors", "added_tokens.json", "chat_template.jinja", "merges.txt",
      "special_tokens_map.json", "tokenizer.json", "tokenizer_config.json", "vocab.json"], "indic-mio"),
    ("Aratako/MioCodec-25Hz-24kHz", "3a737f0de2c6324cb2fe40c1fbd1056c7add423d", ["config.yaml", "model.safetensors"], "miocodec"),
    # Microsoft's WavLM Base+ in safetensors (the conversion offered as pull request 2; main has only a pickled .bin)
    ("microsoft/wavlm-base-plus", "98fd61b9c652129c839c0a25a05987d8f59256a4", ["config.json", "model.safetensors"], "wavlm-base-plus"),
]

if __name__ == "__main__":
    root = Path(__file__).resolve().parent / "weights"
    missing = []
    for repo, rev, files, folder in DOWNLOADS:
        snapshot_download(repo, revision=rev, allow_patterns=files, local_dir=root / folder)
        missing += [f"{folder}/{f}" for f in files if not (root / folder / f).is_file()]
    print("Missing: " + ", ".join(missing) if missing else f"Done: {root}")
