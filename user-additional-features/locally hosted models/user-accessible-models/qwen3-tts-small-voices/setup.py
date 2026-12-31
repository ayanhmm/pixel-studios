"""Downloads the model once, from one exact revision, and only the files it needs (safetensors and settings, no code).
Run it in the model's own folder (the add-on's guide has the command); it downloads into weights/ there.      Remove:  delete the weights folder (and .venv)."""
import sys
from pathlib import Path
from huggingface_hub import snapshot_download

REPO = "mlx-community/Qwen3-TTS-12Hz-0.6B-CustomVoice-8bit"
REVISION = "049ef77fe8816b536193c0c25f9a214d17921282"
FILES = ["config.json", "generation_config.json", "merges.txt", "vocab.json", "tokenizer_config.json", "preprocessor_config.json",
         "model.safetensors", "model.safetensors.index.json",
         "speech_tokenizer/config.json", "speech_tokenizer/configuration.json", "speech_tokenizer/preprocessor_config.json",
         "speech_tokenizer/model.safetensors"]   # not marking/: mlx-audio doesn't use the watermark model

if __name__ == "__main__":
    dest = Path.cwd() / "weights"
    snapshot_download(REPO, revision=REVISION, allow_patterns=FILES, local_dir=dest)
    missing = [f for f in FILES if not (dest / f).is_file()]
    if missing:
        print("Missing: " + ", ".join(missing), file=sys.stderr)
        sys.exit(1)
    print(f"Done: {dest}")
