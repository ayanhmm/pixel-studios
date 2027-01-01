"""The few torchaudio functions IndexTTS calls, made from packages that are here already, so torchaudio needn't be installed."""
import sys
import types

import numpy as np
import torch


def resample(x, orig_freq, new_freq, **_):
    import librosa
    if orig_freq == new_freq:
        return x
    y = librosa.resample(x.cpu().numpy(), orig_sr=orig_freq, target_sr=new_freq, res_type="soxr_hq")
    return torch.from_numpy(np.ascontiguousarray(y)).float()


def fbank(waveform, num_mel_bins=80, dither=0, sample_frequency=16000, **_):
    import kaldi_native_fbank as knf
    o = knf.FbankOptions()
    o.frame_opts.dither = 0
    o.frame_opts.samp_freq = sample_frequency
    o.mel_opts.num_bins = num_mel_bins
    o.use_energy = False
    f = knf.OnlineFbank(o)
    f.accept_waveform(sample_frequency, waveform[0].cpu().numpy().tolist())
    f.input_finished()
    return torch.from_numpy(np.stack([f.get_frame(i) for i in range(f.num_frames_ready)]))


def _not_here(*a, **k):
    raise NotImplementedError("This torchaudio function isn't part of the stand-in.")


def _module(name, **what):
    m = types.ModuleType("torchaudio." + name)
    m.__dict__.update(what)
    m.__path__ = []
    sys.modules["torchaudio." + name] = m
    return m


functional = _module("functional", resample=resample)
functional.functional = _module("functional.functional", _hz_to_mel=_not_here, _mel_to_hz=_not_here)
compliance = _module("compliance")
compliance.kaldi = _module("compliance.kaldi", fbank=fbank)
transforms = _module("transforms", Resample=_not_here)
