"""Ensaia PC separation engine: 7 stems in FLAC.

    python engine.py <input audio> <output folder>

Steps (all on the GPU):
  1. BS-Roformer           mix      -> vocals + instrumental
  2. Mel-Roformer karaoke  vocals   -> lead vocal + backing vocals
  3. HT-Demucs 6 stems     instrumental -> drums, bass, guitar, piano, other
     (its own "vocals" output is residue and is folded into "other")

Prints lines "PROGRESS <0..1> <stage>" so a caller can show progress.
"""
from __future__ import annotations

import shutil
import sys
import tempfile
import time
from pathlib import Path

import numpy as np
import soundfile as sf

MODELS = Path(__file__).resolve().parent.parent / ".tools" / "sep-models"
VOCALS_MODEL = "model_bs_roformer_ep_317_sdr_12.9755.ckpt"
KARAOKE_MODEL = "mel_band_roformer_karaoke_aufr33_viperx_sdr_10.1956.ckpt"
DEMUCS_MODEL = "htdemucs_6s.yaml"

STEMS = ("vocals", "backing", "drums", "bass", "guitar", "piano", "other")


T0 = time.time()


def progress(f: float, stage: str) -> None:
    print(f"PROGRESS {f:.3f} {stage} t={time.time() - T0:.1f}", flush=True)


def find(files: list[str], folder: Path, tag: str) -> Path:
    import re

    # Output names keep the input's name, so only the last "(Tag)" belongs to this step.
    for f in files:
        tags = re.findall(r"\(([^)]+)\)", Path(f).name)
        if tags and tags[-1].lower() == tag.lower():
            p = Path(f)
            return p if p.is_absolute() else folder / p
    raise RuntimeError(f"saida '{tag}' nao encontrada em {files}")


def decode(src: Path, dst: Path) -> None:
    """Any audio/video file -> 44.1 kHz stereo float WAV (PyAV bundles the decoders)."""
    import av

    chunks = []
    with av.open(str(src)) as c:
        res = av.AudioResampler(format="flt", layout="stereo", rate=44100)
        for frame in c.decode(audio=0):
            for f in res.resample(frame):
                chunks.append(f.to_ndarray().reshape(-1, 2))
        for f in res.resample(None):
            chunks.append(f.to_ndarray().reshape(-1, 2))
    sf.write(dst, np.concatenate(chunks), 44100, subtype="FLOAT")


def stub_diffq() -> None:
    """diffq only serves quantized Demucs models (not used here) and has no Python 3.14 build."""
    import types

    if "diffq" in sys.modules:
        return
    try:
        import diffq  # noqa: F401
    except ImportError:
        m = types.ModuleType("diffq")

        class _Unavailable:
            def __init__(self, *a, **k):
                raise RuntimeError("diffq nao instalado")

        m.DiffQuantizer = m.UniformQuantizer = _Unavailable
        m.restore_quantized_state = _Unavailable
        sys.modules["diffq"] = m


def main(src: Path, out: Path) -> None:
    stub_diffq()
    from audio_separator.separator import Separator

    out.mkdir(parents=True, exist_ok=True)
    work = Path(tempfile.mkdtemp(prefix="stemlab-"))
    started = time.time()
    try:
        # Intermediate files are float WAV written by soundfile, so ffmpeg is not needed.
        Separator.check_ffmpeg_installed = lambda self: None
        sep = Separator(output_dir=str(work), output_format="WAV", model_file_dir=str(MODELS),
                        log_level=30, use_soundfile=True, normalization_threshold=1.0, use_autocast=True,
                        mdxc_params={"segment_size": 256, "override_model_segment_size": False,
                                     "batch_size": 1, "overlap": 2, "pitch_shift": 0})

        progress(0.01, "Lendo áudio")
        mix = work / "mix.wav"
        decode(src, mix)

        progress(0.02, "Separando a voz")
        sep.load_model(model_filename=VOCALS_MODEL)
        r = sep.separate(str(mix))
        vocals, inst = find(r, work, "Vocals"), find(r, work, "Instrumental")

        progress(0.40, "Separando os backing vocals")
        sep.load_model(model_filename=KARAOKE_MODEL)
        r = sep.separate(str(vocals))
        lead, backing = find(r, work, "Vocals"), find(r, work, "Instrumental")

        progress(0.65, "Separando os instrumentos")
        sep.load_model(model_filename=DEMUCS_MODEL)
        r = sep.separate(str(inst))
        parts = {k: find(r, work, t) for k, t in
                 (("drums", "Drums"), ("bass", "Bass"), ("guitar", "Guitar"), ("piano", "Piano"),
                  ("other", "Other"), ("residue", "Vocals"))}

        progress(0.95, "Salvando as faixas")
        other, sr = sf.read(parts["other"], dtype="float32")
        residue, _ = sf.read(parts["residue"], dtype="float32")
        n = min(len(other), len(residue))
        other = other[:n] + residue[:n]
        sf.write(out / "other.flac", np.clip(other, -1, 1), sr, subtype="PCM_24")
        for name, path in (("vocals", lead), ("backing", backing), ("drums", parts["drums"]),
                           ("bass", parts["bass"]), ("guitar", parts["guitar"]), ("piano", parts["piano"])):
            data, sr = sf.read(path, dtype="float32")
            sf.write(out / f"{name}.flac", np.clip(data, -1, 1), sr, subtype="PCM_24")
        progress(1.0, f"Pronto em {time.time() - started:.1f} s")
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
