"""The model's own calls: IndexTTS 2.5 through mlx-indextts, in the least memory that works on an 8 GB Mac.
A recording is listened to once (its voice print and its feeling), then a line is said in two halves: words to sound
codes, then codes to sound. Kept apart from serve.py and engine.py, so tests replace this file with a stand-in.
It runs in the model's own folder: weights/index, weights/campplus, weights/w2v-bert and code/ are there."""
import gc
import hashlib
import io
import os
import random
import shutil
import sys
from pathlib import Path

FOLDER = Path(os.environ.get("PS_FOLDER") or Path.cwd())
SECONDS = 15                # how much of a recording the model listens to
HEARD_KEPT = 24             # recordings remembered: a voice card's and the last lines' feelings
DISK_LEFT = 1_200_000_000   # below this the Mac can't swap, so nothing is started
GAP = 0.25                  # seconds between the parts of a long line


def load():
    """Nothing heavy yet: each half loads what it needs (about a second) and lets it go."""
    return {"heard": {}, "tts": None}


def unload(m):
    m["heard"].clear()
    m["tts"] = None
    _free()


def _free():
    gc.collect()
    if "mlx.core" in sys.modules:
        sys.modules["mlx.core"].clear_cache()


def _paths():
    for p in (str(FOLDER / "code"), str(Path(__file__).resolve().parent / "shims")):
        if p not in sys.path:
            sys.path.insert(0, p)


def _room():
    if shutil.disk_usage(FOLDER).free < DISK_LEFT:
        raise RuntimeError("the disk is nearly full (this model needs at least 1.2 GB free while it works). Free some space, then try again.")


# ------------------------------------------------------------ listening to a recording
def _wave(data):
    import soundfile as sf
    x, sr = sf.read(io.BytesIO(data), dtype="float32", always_2d=True)
    return x.mean(axis=1)[:sr * SECONDS], sr


def _hear(m, recordings):
    """Listens to the recordings it doesn't know yet, and remembers what the model needs of each."""
    for k in recordings:
        if k in m["heard"]:
            m["heard"][k] = m["heard"].pop(k)   # used now: the last to be forgotten
    new = {k: d for k, d in recordings.items() if k not in m["heard"]}
    if not new:
        return
    _paths()
    import torch
    import torchaudio
    from mlx_indextts.indextts.s2mel.modules.campplus.DTDNN import CAMPPlus
    from transformers import AutoFeatureExtractor, Wav2Vec2BertModel
    torch.set_grad_enabled(False)
    torch.set_num_threads(4)
    w = FOLDER / "weights"
    ear = Wav2Vec2BertModel.from_pretrained(w / "w2v-bert", dtype=torch.float32).eval()
    extract = AutoFeatureExtractor.from_pretrained(w / "w2v-bert")
    st = torch.load(w / "index" / "wav2vec2bert_stats.pt", weights_only=True)
    who = CAMPPlus(feat_dim=80, embedding_size=192)
    who.load_state_dict(torch.load(w / "campplus" / "campplus_cn_common.bin", map_location="cpu", weights_only=True))
    who.eval()
    for key, data in new.items():
        x, sr = _wave(data)
        if len(x) < sr * 0.5:
            raise ValueError("A recording is too short to copy: give at least half a second of speech.")
        a = torchaudio.functional.resample(torch.from_numpy(x)[None], sr, 16000)
        i = extract(a, sampling_rate=16000, return_tensors="pt")
        h = ear(input_features=i["input_features"], attention_mask=i["attention_mask"], output_hidden_states=True).hidden_states
        feeling = (h[17] - st["mean"]) / torch.sqrt(st["var"])
        b = torchaudio.compliance.kaldi.fbank(a)
        style = who((b - b.mean(0, keepdim=True))[None])
        while len(m["heard"]) >= HEARD_KEPT:
            m["heard"].pop(next(iter(m["heard"])))
        m["heard"][key] = {"x": x, "sr": sr, "feeling": feeling.numpy().copy(), "style": style.numpy().copy()}
    del ear, extract, who, h, i
    _free()


# ------------------------------------------------------------ saying a line
def _tts(m):
    """The whole speaking model, its recordings answered from what was heard."""
    if m["tts"] is not None:
        return m["tts"]
    _paths()
    import mlx.core as mx
    import numpy as np
    import torch
    import torchaudio
    from mlx_indextts import japanese_v25
    from mlx_indextts.generate_v25 import IndexTTSv25
    japanese_v25.JapaneseG2PProcessor._create_tagger = lambda self, *a, **k: None   # English only: no Japanese dictionary
    torch.set_grad_enabled(False)
    t = IndexTTSv25(str(FOLDER / "weights" / "index"), device="cpu", memory_limit_gb=3.5)
    mx.set_cache_limit(256 << 20)

    def reference(key, *_):
        k = str(key)
        if k not in t._reference_cache:
            z = m["heard"][k]
            mel = t.mel_fn(torchaudio.functional.resample(torch.from_numpy(z["x"])[None], z["sr"], t.sample_rate))
            c = t.s2mel_mlx.length_regulator(mx.array(z["feeling"]), ylens=mx.array([mel.shape[2]], dtype=mx.int32), n_quantizers=3, f0=None)[0]
            mx.eval(c)
            t._reference_cache[k] = {"audio_path": k, "spk_cond_emb": torch.from_numpy(z["feeling"]), "ref_mel": mel,
                                     "style": torch.from_numpy(z["style"]), "prompt_condition": torch.from_numpy(np.array(c.astype(mx.float32)))}
        return t._reference_cache[k]
    t._process_reference_audio = reference
    return t


def generate(m, parts, voice, feeling, strength, seed, keep):
    """The line's parts in the voice of one recording, with the feeling of another (None: the voice's own), as a WAV file.
    keep: the speaking model stays loaded between lines; else its first half is let go before the second, and all of it after."""
    _room()
    import numpy as np
    key = lambda d: hashlib.sha256(d).hexdigest()
    recordings = {key(voice): voice}
    if feeling is not None:
        recordings[key(feeling)] = feeling
    _hear(m, recordings)
    t = _tts(m)
    import mlx.core as mx
    import soundfile as sf
    import torch
    done = False
    try:
        who = t._process_reference_audio(key(voice))
        feat = t._mlx_reference_features(who)
        said = []
        for n, text in enumerate(parts):   # words to sound codes
            mx.random.seed(seed + n)
            torch.manual_seed(seed + n)
            random.seed(seed + n)
            pr = t.text_frontend.prepare(text, language="en", text_normalization=True, max_text_tokens_per_segment=120,
                                         text_position_capacity=t.gpt.text_pos_embedding.emb.weight.shape[0])
            em, _ = t._emotion_vector(text=text, speaker_reference=who, speaker_features=feat, emotion_reference_audio=key(feeling) if feeling is not None else None,
                                      emotion=None, use_emo_text=False, emo_text=None, emo_alpha=strength, use_random=False)
            c = t.gpt.prepare_conditioning_latents(feat["style"], em, batch_size=1)
            mx.eval(c)
            for ids in pr.token_ids:
                tokens = mx.array([ids], dtype=mx.int32)
                codes = t._generate_semantic_codes(c, tokens, pr.language_id, max_mel_tokens=700, temperature=0.8, top_p=0.8, top_k=30, repetition_penalty=10.0)
                said.append((seed + n, tokens, codes, c))
        if not keep:
            t.gpt = None
            _free()
        out = []
        for s, tokens, codes, c in said:   # sound codes to sound
            _room()
            mx.random.seed(s)
            y = t._synthesize_segment(text_tokens=tokens, codes=codes, conditioning=c, prompt_condition=feat["prompt_condition"], ref_mel=feat["ref_mel"],
                                      style=feat["style"], diffusion_steps=25, cfg_rate=0.7, duration_factor=1.0)
            out += [np.asarray(y, dtype=np.float32).reshape(-1), np.zeros(int(t.sample_rate * GAP), np.float32)]
            mx.clear_cache()
        f = io.BytesIO()
        sf.write(f, np.concatenate(out[:-1]), t.sample_rate, format="WAV", subtype="PCM_16")
        done = True
        return f.getvalue()
    finally:
        if keep and done:
            m["tts"] = t
            while len(t._reference_cache) > HEARD_KEPT:
                t._reference_cache.pop(next(iter(t._reference_cache)))
        else:
            m["tts"] = None
            del t
            _free()
