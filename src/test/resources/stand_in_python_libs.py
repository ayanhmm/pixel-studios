"""Stand-ins for the libraries the older local model hosts import (no real models, no downloads), so their own serve.py
can start in a test and show what it would ask of each library. Run:  python3 stand_in_python_libs.py <host folder>
It writes the stand-in packages into <host folder>/libs (put that on PYTHONPATH) and the small files each host checks for
into <host folder>/model and <host folder>/models. Every call worth checking is written to <host folder>/calls.jsonl."""
import sys
from pathlib import Path

import numpy as np

HOST = Path(sys.argv[1]).resolve()
LIBS = HOST / "libs"
LOG = '''
import json
from pathlib import Path
LOG = Path(%r) / "calls.jsonl"
def log(call, **kw):
    with open(LOG, "a") as f: f.write(json.dumps({"call": call, **kw}, sort_keys=True, default=str) + "\\n")
''' % str(HOST)

FILES = {
    "standin_log.py": LOG,
    "onnxruntime/__init__.py": '''
from standin_log import log
import numpy as np
class SessionOptions:
    def __init__(self):
        self.enable_cpu_mem_arena = True
        self.enable_mem_pattern = True
        self.intra_op_num_threads = 0
        self.inter_op_num_threads = 0
class _Input:
    def __init__(self, name): self.name = name
class InferenceSession:
    def __init__(self, path, opts=None, providers=None):
        o = opts or SessionOptions()
        log("session", path=Path_name(path), arena=o.enable_cpu_mem_arena, pattern=o.enable_mem_pattern, threads=o.intra_op_num_threads)
    def get_inputs(self): return [_Input("input_ids"), _Input("attention_mask")]
    def run(self, names, feeds):
        ids = feeds["input_ids"]
        log("run", texts=int(ids.shape[0]))
        return [np.ones((ids.shape[0], ids.shape[1], 4), dtype=np.float32)]
def Path_name(p): return str(p).replace("\\\\", "/").split("/")[-1]
''',
    "tokenizers/__init__.py": '''
class _Enc:
    def __init__(self): self.ids, self.attention_mask = [0, 5, 2], [1, 1, 1]
class Tokenizer:
    @staticmethod
    def from_file(p): return Tokenizer()
    def enable_truncation(self, max_length): pass
    def enable_padding(self, pad_id, pad_token): pass
    def encode_batch(self, texts): return [_Enc() for _ in texts]
''',
    "soundfile.py": '''
def write(buf, data, rate, format=None): buf.write(b"RIFF" + bytes(40))
''',
    "kokoro_onnx/__init__.py": '''
from standin_log import log
import numpy as np
class Kokoro:
    def __init__(self, model_path, voices_path):
        log("kokoro", model=str(model_path).replace("\\\\", "/").split("/")[-1])
    @classmethod
    def from_session(cls, session, voices_path):
        log("from_session")
        k = cls.__new__(cls)
        return k
    def get_voices(self): return ["af_heart", "hf_alpha"]
    def create(self, text, voice, speed, lang):
        log("create", voice=voice, lang=lang)
        return np.zeros(240, dtype=np.float32), 24000
''',
    "rembg/__init__.py": '''
from standin_log import log
def new_session(name, sess_opts=None):
    log("new_session", model=name, low=None if sess_opts is None else [sess_opts.enable_cpu_mem_arena, sess_opts.intra_op_num_threads])
    return object()
def remove(picture, session=None): raise RuntimeError("not in this test")
''',
    "PIL/__init__.py": "",
    "PIL/Image.py": "def open(*a, **k): raise RuntimeError('not in this test')\n",
    "PIL/ImageOps.py": "def exif_transpose(p): return p\n",
    "torch/__init__.py": '''
from standin_log import log
import contextlib
def set_num_threads(n): log("threads", n=n)
def no_grad(): return contextlib.nullcontext()
def load(*a, **k): raise RuntimeError("not in this test")
''',
    "kokoro/__init__.py": '''
from standin_log import log
class KModel:
    def __init__(self, **kw): log("kmodel")
    def eval(self): return self
''',
    "misaki/__init__.py": "",
    "misaki/en.py": "class G2P:\n    def __init__(self, **kw): pass\n",
    "misaki/espeak.py": "class EspeakFallback:\n    def __init__(self, **kw): pass\nclass EspeakG2P:\n    def __init__(self, **kw): pass\n",
    "phonemizer/__init__.py": "",
    "phonemizer/backend/__init__.py": "",
    "phonemizer/backend/espeak/__init__.py": "",
    "phonemizer/backend/espeak/wrapper.py": "class EspeakWrapper:\n    @staticmethod\n    def set_data_path(p): pass\n",
    "espeakng_loader.py": "import tempfile\ndef get_data_path(): return tempfile.gettempdir()\n",
}

for name, text in FILES.items():
    p = LIBS / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text.lstrip("\n"), encoding="utf-8")

for folder in ("model", "models", "model/voices"):
    (HOST / folder).mkdir(parents=True, exist_ok=True)
for f in ("model/kokoro-v1.0.int8.onnx", "models/model_quantized.onnx", "models/tokenizer.json", "model/config.json",
          "model/kokoro_hindi_final.pth", "model/voices/hi_meera.pt"):
    (HOST / f).write_bytes(b"stand-in")
(HOST / "model" / "hinglish_lexicon.py").write_text("HINDI_LEX = {}\n", encoding="utf-8")
with open(HOST / "model" / "voices-v1.0.bin", "wb") as f:   # Kokoro's voices file is a NumPy .npz: one array per voice
    np.savez(f, af_heart=np.zeros(2, dtype=np.float32), hf_alpha=np.zeros(2, dtype=np.float32))
print("stand-in libraries ready")
