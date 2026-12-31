"""The model's own calls (onnxruntime, numpy, tokenizers), kept apart so the host can be tested without the model.
Nothing in the model's own folder (PS_FOLDER) is changed."""
import gc
import os
from pathlib import Path

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
WEIGHTS = HERE / "model" / "model_q4.onnx"
FILES = [WEIGHTS, HERE / "model" / "model_q4.onnx_data", HERE / "model" / "tokenizer.json"]
MAX_TOKENS = 512
PREFIX = "task: sentence similarity | query: "   # the model's own prefix for texts compared with each other

def _session(path, low):
    """An onnxruntime session on the processor. Low memory: no memory arena, no memory pattern, one thread."""
    import onnxruntime as ort
    opts = ort.SessionOptions()
    if low:
        opts.enable_cpu_mem_arena = False
        opts.enable_mem_pattern = False
        opts.intra_op_num_threads = 1
    else:
        opts.intra_op_num_threads = 2    # keep the computer usable while it works
    return ort.InferenceSession(str(path), opts, providers=["CPUExecutionProvider"])


def missing():
    """The downloaded files that are not there (checked without loading anything)."""
    return [str(f.relative_to(HERE)) for f in FILES if not f.is_file()]


def unload(m):
    m.clear()
    gc.collect()


def load(low=False):
    from tokenizers import Tokenizer
    tok = Tokenizer.from_file(str(HERE / "model" / "tokenizer.json"))
    tok.enable_truncation(max_length=MAX_TOKENS)
    pad = tok.token_to_id("<pad>")
    tok.enable_padding(pad_id=0 if pad is None else pad, pad_token="<pad>")
    sess = _session(WEIGHTS, low)   # reads model_q4.onnx_data beside it
    return {"tok": tok, "sess": sess, "inputs": {i.name for i in sess.get_inputs()}, "outputs": [o.name for o in sess.get_outputs()]}


def embed(m, texts):
    import numpy as np
    enc = m["tok"].encode_batch([PREFIX + t for t in texts])
    feeds = {"input_ids": np.array([e.ids for e in enc], dtype=np.int64)}
    if "attention_mask" in m["inputs"]:
        feeds["attention_mask"] = np.array([e.attention_mask for e in enc], dtype=np.int64)
    out = dict(zip(m["outputs"], m["sess"].run(None, feeds)))
    v = np.asarray(out["sentence_embedding"], dtype=np.float32)
    v /= np.maximum(np.linalg.norm(v, axis=1, keepdims=True), 1e-9)
    return v.tolist()
