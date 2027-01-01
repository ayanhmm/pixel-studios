"""A stand-in for an expressive voice host's model.py (no real model): the host's own serve.py and engine.py run around
it. Each call is written to calls.jsonl beside it, with how many calls were running at once; a line takes 0.4 s."""
import io, json, math, struct, threading, time, wave
from pathlib import Path

LOG = Path(__file__).resolve().parent / "calls.jsonl"
RUNNING = [0]
GUARD = threading.Lock()


def load():
    with open(LOG, "a") as f: f.write(json.dumps({"call": "load"}) + "\n")
    return {"loaded": True}


def unload(m):
    with open(LOG, "a") as f: f.write(json.dumps({"call": "unload"}) + "\n")


def generate(m, parts=None, voice=None, feeling=None, **kw):
    if parts is not None: kw.update(parts=parts, voice=len(voice), feeling=len(feeling or b""))   # IndexTTS: a line in parts and its recordings
    with GUARD: RUNNING[0] += 1; at_once = RUNNING[0]
    time.sleep(0.4)
    with GUARD: RUNNING[0] -= 1
    if "sample_b64" in kw: kw["sample_b64"] = len(kw["sample_b64"])
    if isinstance(kw.get("sample"), bytes): kw["sample"] = len(kw["sample"])   # the decoded WAV a sample-copying host sends
    with open(LOG, "a") as f: f.write(json.dumps({"call": "generate", "at_once": at_once, **kw}, sort_keys=True) + "\n")
    buf = io.BytesIO(); w = wave.open(buf, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(24000)
    w.writeframes(b"".join(struct.pack("<h", int(6000 * math.sin(i / 7))) for i in range(12000))); w.close()
    return buf.getvalue()
