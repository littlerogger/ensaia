"""Ensaia PC separation engine: 7 stems in FLAC.

    python engine.py --serve [--models DIR]          keeps the models loaded and separates many songs
    python engine.py --prepare [--models DIR]        downloads the models (if missing) and exits
    python engine.py <input audio> <output folder>   separates one song and exits

Steps (on the GPU when there is one):
  1. BS-Roformer           mix      -> vocals + instrumental
  2. Mel-Roformer karaoke  vocals   -> lead vocal + backing vocals
  3. HT-Demucs 6 stems     instrumental -> drums, bass, guitar, piano, other
     (its own "vocals" output is residue and is folded into "other")

Output lines, read by the app (stage names are keys the app translates):
  PROGRESS <0..1> <stage>            stage: download, load, decode, vocals, backing, instruments, save
  DOWNLOAD <done bytes> <total bytes> while a model is downloaded (first run only)
  READY                              --serve: models loaded, waiting for songs
  DONE <seconds> / ERROR <message>   --serve: end of each song

In --serve mode each song is one line of JSON on stdin: {"src": "...", "out": "..."}.
"""
from __future__ import annotations

import json
import os
import re
import shutil
import sys
import tempfile
import time
import traceback
from pathlib import Path

import numpy as np
import soundfile as sf

DEV_MODELS = Path(__file__).resolve().parent.parent / ".tools" / "sep-models"
VOCALS_MODEL = "model_bs_roformer_ep_317_sdr_12.9755.ckpt"
KARAOKE_MODEL = "mel_band_roformer_karaoke_aufr33_viperx_sdr_10.1956.ckpt"
DEMUCS_MODEL = "htdemucs_6s.yaml"

STEMS = ("vocals", "backing", "drums", "bass", "guitar", "piano", "other")

# Speed/quality presets, measured on an RTX 3060 with a 4-minute song:
#   max       about 90 s, 7 stems (both voice models overlap their windows twice, Demucs averages 2 shifted passes)
#   balanced  about 55 s, 7 stems (single pass for the lead-voice model and Demucs; backing vocals as in max)
#   fast      about 35 s, 6 stems (no backing-vocals split)
QUALITY = {
    "max": {"vocals_overlap": 2, "backing": True, "shifts": 2},
    "balanced": {"vocals_overlap": 1, "backing": True, "shifts": 1},
    "fast": {"vocals_overlap": 1, "backing": False, "shifts": 1},
}

T0 = time.time()


def say(line: str) -> None:
    print(line, flush=True)


def progress(f: float, stage: str) -> None:
    say(f"PROGRESS {f:.3f} {stage} t={time.time() - T0:.1f}")


def find(files: list[str], folder: Path, tag: str) -> Path:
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


def report_downloads() -> None:
    """audio-separator shows model downloads with tqdm: turn them into DOWNLOAD lines for the app."""
    import audio_separator.separator.separator as mod

    class Bar:
        def __init__(self, total=0, **_):
            self.total, self.done, self.last = total, 0, 0.0

        def update(self, n):
            self.done += n
            now = time.time()
            if now - self.last > 0.5:
                self.last = now
                say(f"DOWNLOAD {self.done} {self.total}")

        def close(self):
            say(f"DOWNLOAD {self.done} {self.total}")

    mod.tqdm = Bar


class Engine:
    """The three models, loaded once and kept in memory between songs."""

    def __init__(self, models: Path):
        stub_diffq()
        report_downloads()
        from audio_separator.separator import Separator

        # Intermediate files are float WAV written by soundfile, so ffmpeg is not needed.
        Separator.check_ffmpeg_installed = lambda self: None
        self.work = Path(tempfile.mkdtemp(prefix="ensaia-"))
        models.mkdir(parents=True, exist_ok=True)

        def make(model: str) -> Separator:
            s = Separator(output_dir=str(self.work), output_format="WAV", model_file_dir=str(models),
                          log_level=30, use_soundfile=True, normalization_threshold=1.0, use_autocast=True,
                          mdxc_params={"segment_size": 256, "override_model_segment_size": False,
                                       "batch_size": 1, "overlap": 2, "pitch_shift": 0})
            s.load_model(model_filename=model)
            return s

        progress(0.0, "load")
        self.vocals = make(VOCALS_MODEL)
        self.karaoke = make(KARAOKE_MODEL)
        self.demucs = make(DEMUCS_MODEL)

    def close(self) -> None:
        shutil.rmtree(self.work, ignore_errors=True)

    def separate(self, src: Path, out: Path, quality: str = "max") -> float:
        q = QUALITY.get(quality, QUALITY["max"])
        self.vocals.model_instance.overlap = q["vocals_overlap"]
        self.demucs.model_instance.shifts = q["shifts"]
        started = time.time()
        out.mkdir(parents=True, exist_ok=True)
        work = self.work
        try:
            progress(0.01, "decode")
            mix = work / "mix.wav"
            decode(src, mix)

            progress(0.02, "vocals")
            r = self.vocals.separate(str(mix))
            vocals, inst = find(r, work, "Vocals"), find(r, work, "Instrumental")

            if q["backing"]:
                progress(0.40, "backing")
                r = self.karaoke.separate(str(vocals))
                lead, backing = find(r, work, "Vocals"), find(r, work, "Instrumental")
            else:
                lead, backing = vocals, None

            progress(0.65, "instruments")
            r = self.demucs.separate(str(inst))
            parts = {k: find(r, work, t) for k, t in
                     (("drums", "Drums"), ("bass", "Bass"), ("guitar", "Guitar"), ("piano", "Piano"),
                      ("other", "Other"), ("residue", "Vocals"))}

            progress(0.95, "save")
            other, sr = sf.read(parts["other"], dtype="float32")
            residue, _ = sf.read(parts["residue"], dtype="float32")
            n = min(len(other), len(residue))
            other = other[:n] + residue[:n]
            # 16-bit is what both players use; 24-bit files were almost 3 times bigger for no audible gain.
            sf.write(out / "other.flac", np.clip(other, -1, 1), sr, subtype="PCM_16")
            for name, path in (("vocals", lead), ("backing", backing), ("drums", parts["drums"]),
                               ("bass", parts["bass"]), ("guitar", parts["guitar"]), ("piano", parts["piano"])):
                if path is None:
                    continue
                data, sr = sf.read(path, dtype="float32")
                sf.write(out / f"{name}.flac", np.clip(data, -1, 1), sr, subtype="PCM_16")
            return time.time() - started
        finally:
            # Keep the folder (the separators write there), drop this song's files.
            for f in work.iterdir():
                if f.is_dir():
                    shutil.rmtree(f, ignore_errors=True)
                else:
                    f.unlink(missing_ok=True)


def serve(engine: Engine) -> None:
    say("READY")
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            job = json.loads(line)
            took = engine.separate(Path(job["src"]), Path(job["out"]), job.get("quality", "max"))
            say(f"DONE {took:.1f}")
        except Exception as e:  # noqa: BLE001 - reported to the app, the engine keeps running
            traceback.print_exc(file=sys.stdout)
            say(f"ERROR {type(e).__name__}: {e}".replace("\n", " "))


def main() -> None:
    args = sys.argv[1:]
    models = Path(os.environ.get("ENSAIA_MODELS") or DEV_MODELS)
    if "--models" in args:
        i = args.index("--models")
        models = Path(args[i + 1])
        del args[i:i + 2]
    engine = Engine(models)
    try:
        if args and args[0] == "--serve":
            serve(engine)
        elif args and args[0] == "--prepare":
            say("READY")
        else:
            took = engine.separate(Path(args[0]), Path(args[1]))
            progress(1.0, f"done {took:.1f}")
    finally:
        engine.close()


if __name__ == "__main__":
    main()
