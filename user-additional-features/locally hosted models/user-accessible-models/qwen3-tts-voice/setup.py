"""Downloads the model once, from one exact revision, and only the files it needs (safetensors and settings, no code).
Run it in the model's own folder (the add-on's guide has the command); it downloads into weights/ there.      Remove:  delete the weights folder (and .venv)."""
from pathlib import Path
from huggingface_hub import snapshot_download

REPO = "PowerBeef02/Qwen3-TTS-12Hz-1.7B-VoiceDesign-4bit"
REVISION = "62f2646e55499e3d5bc73abec274342718220ffe"
FILES = ["config.json", "generation_config.json", "merges.txt", "vocab.json", "tokenizer_config.json", "preprocessor_config.json",
         "model.safetensors", "model.safetensors.index.json",
         "speech_tokenizer/config.json", "speech_tokenizer/configuration.json", "speech_tokenizer/preprocessor_config.json",
         "speech_tokenizer/model.safetensors"]   # not marking/: mlx-audio doesn't use the watermark model

if __name__ == "__main__":
    dest = Path.cwd() / "weights"
    snapshot_download(REPO, revision=REVISION, allow_patterns=FILES, local_dir=dest)
    missing = [f for f in FILES if not (dest / f).is_file()]
    print("Missing: " + ", ".join(missing) if missing else f"Done: {dest}")
