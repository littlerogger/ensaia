"""Ensaia PC separation engine: 7 stems in FLAC.

    python engine.py --serve [options]                         keeps the models loaded and separates many songs
    python engine.py --prepare [options]                       downloads the models (if missing) and exits
    python engine.py <input audio> <output folder> [options]   separates one song and exits

Options: --models DIR, and --quality NAME (a key of QUALITY): the preset whose models are loaded or
downloaded ahead. A model another preset needs is loaded the first time it is used.

Steps (on the GPU when there is one):
  1. BS-Roformer           mix      -> vocals + instrumental
  2. Mel-Roformer karaoke  vocals   -> lead vocal + backing vocals
  3. HT-Demucs 6 stems     instrumental -> drums, bass, guitar, piano, other
     (its own "vocals" output is residue and is folded into "other")
The "turbo" preset runs only step 3, on the full mix, and keeps its vocals.

Output lines, read by the app (stage names are keys the app translates):
  PROGRESS <0..1> <stage>            stage: download, load, decode, vocals, backing, instruments, save
  DOWNLOAD <done bytes> <total bytes> while a model is downloaded (first run only)
  DEVICE <cuda|directml|cpu>         where Demucs runs, once it is loaded
  READY                              --serve: models loaded, waiting for songs
  DONE <seconds> / ERROR <message>   --serve: end of each song

In --serve mode each song is one line of JSON on stdin: {"src": "...", "out": "..."}.
"""
from __future__ import annotations

import json
import os
import queue
import subprocess
import sys
import tempfile
import threading
import time
import traceback
from concurrent.futures import ThreadPoolExecutor
from multiprocessing import shared_memory
from pathlib import Path

import numpy as np
import soundfile as sf

DEV_MODELS = Path(__file__).resolve().parent.parent / ".tools" / "sep-models"
VOCALS_MODEL = "model_bs_roformer_ep_317_sdr_12.9755.ckpt"
KARAOKE_MODEL = "mel_band_roformer_karaoke_aufr33_viperx_sdr_10.1956.ckpt"
DEMUCS_MODEL = "htdemucs_6s.yaml"

RATE = 44100

# Speed/quality presets, measured on an RTX 3060 with a 4-minute song:
#   max     about 63 s, 7 stems (single pass for the lead-voice model and Demucs, two overlapped ones for backing vocals)
#   fast    about 39 s, 6 stems (no backing-vocals split)
#   turbo   about 12 s, 6 stems (Demucs alone, more bleed between stems). The only one that is practical
#           without an NVIDIA card: the voice models take about a minute per 8 s of music on a Ryzen 5 5600X.
QUALITY = {
    "max": {"backing": True, "vocals": True},
    "fast": {"backing": False, "vocals": True},
    "turbo": {"backing": False, "vocals": False},
}

T0 = time.time()


def say(line: str) -> None:
    print(line, flush=True)


def progress(f: float, stage: str) -> None:
    say(f"PROGRESS {f:.3f} {stage} t={time.time() - T0:.1f}")


def decode(src: Path) -> np.ndarray:
    """Any audio/video file -> 44.1 kHz stereo float samples (PyAV bundles the decoders)."""
    import av

    chunks = []
    with av.open(str(src)) as c:
        res = av.AudioResampler(format="flt", layout="stereo", rate=RATE)
        for frame in c.decode(audio=0):
            for f in res.resample(frame):
                chunks.append(f.to_ndarray().reshape(-1, 2))
        for f in res.resample(None):
            chunks.append(f.to_ndarray().reshape(-1, 2))
    return np.concatenate(chunks)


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


class Step:
    """The part of the progress bar that belongs to the running step, advanced after each audio window."""

    stage, start, end = "", 0.0, 0.0

    @classmethod
    def begin(cls, stage: str, start: float, end: float) -> None:
        cls.stage, cls.start, cls.end = stage, start, end
        progress(start, stage)

    @classmethod
    def track(cls, windows):
        """Stands in for tqdm around the models' window loops."""
        for i, w in enumerate(windows):
            yield w
            progress(cls.start + (cls.end - cls.start) * (i + 1) / len(windows), cls.stage)


def report_windows() -> None:
    import types

    from audio_separator.separator.architectures import demucs_separator, mdxc_separator

    mdxc_separator.tqdm = Step.track
    demucs_separator.apply_model.__globals__["tqdm"] = types.SimpleNamespace(tqdm=Step.track)


class CardError(Exception):
    pass


class Card:
    """A graphics card running the network in its own process (see card.py)."""

    def __init__(self, model: Path, number: int, shapes):
        import atexit

        self.alive = True
        self.memory = shared_memory.SharedMemory(create=True, size=sum(4 * int(np.prod(s)) for s in shapes))
        self.arrays, at = [], 0
        for shape in shapes:
            self.arrays.append(np.ndarray(shape, np.float32, self.memory.buf, at))
            at += self.arrays[-1].nbytes
        self.process = subprocess.Popen(
            [sys.executable, "-u", str(Path(__file__).with_name("card.py")), str(model), str(number), self.memory.name,
             *("x".join(map(str, s)) for s in shapes)],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
        self.lines: queue.Queue = queue.Queue()
        threading.Thread(target=self.listen, daemon=True).start()
        atexit.register(self.close)
        try:
            self.expect("ready")
        except CardError:
            self.close()
            raise

    def listen(self) -> None:
        for line in self.process.stdout:
            self.lines.put(line.strip())
        self.lines.put(None)

    def expect(self, wanted: str) -> None:
        try:
            line = self.lines.get(timeout=60)
        except queue.Empty:
            line = "sem resposta"
        if line != wanted:
            self.close()
            raise CardError("processo fechou" if line is None else line)

    def run(self, mix: np.ndarray, mag: np.ndarray):
        import torch

        spec, wav, mix_in, mag_in = self.arrays
        mix_in[:], mag_in[:] = mix, mag
        try:
            self.process.stdin.write("run\n")
            self.process.stdin.flush()
        except OSError as e:
            self.close()
            raise CardError(type(e).__name__) from e
        self.expect("ok")
        return torch.from_numpy(spec.copy()), torch.from_numpy(wav.copy())

    def close(self) -> None:
        if not self.alive:
            return
        self.alive = False
        self.process.kill()
        self.arrays = []
        try:
            self.memory.close()
        except BufferError:  # an array still points at it; freed when the engine exits
            pass


def snr(ref: np.ndarray, x: np.ndarray) -> float:
    return float(10 * np.log10((ref ** 2).sum() / (((ref - x) ** 2).sum() + 1e-12)))


def use_directml(net, models: Path) -> bool:
    """Moves Demucs to the graphics card through DirectX 12 (AMD, Intel, any brand) when that is worth it.

    The network is exported to ONNX without its Fourier transforms, which stay on the processor: DirectML has
    no FFT, and doing it with matrices runs out of video memory. Every card found is then tried on one
    window; it is used only if it gives the processor's result and takes less time.
    """
    import onnxruntime as ort
    import torch

    if "DmlExecutionProvider" not in ort.get_available_providers():
        return False
    samples = int(net.segment * net.samplerate)
    mix = torch.from_numpy(np.random.default_rng(0).normal(0, 0.1, (1, 2, samples)).astype(np.float32))
    spec, magnitude, mask, ispec = net._spec, net._magnitude, net._mask, net._ispec

    path = models / "htdemucs_6s_core.onnx"
    if not path.exists():
        class Core(torch.nn.Module):
            def __init__(self):
                super().__init__()
                self.net = net

            def forward(self, mix, mag):
                found = {}

                def keep(z, length=None):
                    found["spec"] = z
                    return torch.zeros(1, 1, 1, 1)

                net._spec, net._magnitude = (lambda x: mag), (lambda z: mag)
                net._mask, net._ispec = (lambda z, m: m), keep
                wav = net(mix)
                return found["spec"], wav

        part = path.with_suffix(f".{os.getpid()}.partial")
        fast_attention = torch.backends.mha.get_fastpath_enabled()
        torch.backends.mha.set_fastpath_enabled(False)  # ONNX has no equivalent for it
        try:
            with torch.no_grad():
                torch.onnx.export(Core().eval(), (mix, magnitude(spec(mix))), str(part), input_names=["mix", "mag"],
                                  output_names=["spec", "wav"], opset_version=17, dynamo=False)
            os.replace(part, path)
        finally:
            torch.backends.mha.set_fastpath_enabled(fast_attention)
            for name in ("_spec", "_magnitude", "_mask", "_ispec"):
                net.__dict__.pop(name, None)
            part.unlink(missing_ok=True)

    def forward_with(card: Card):
        def forward(x):
            if card.alive:
                try:
                    z = spec(x)
                    s, w = card.run(x.numpy(), magnitude(z).numpy())
                    return w + ispec(mask(z, s), x.shape[-1])
                except CardError as e:
                    say(f"placa parou, seguindo no processador: {e}")
                    say("DEVICE cpu")
            return on_processor(x)
        return forward

    on_processor = net.forward
    with torch.no_grad():
        mag = magnitude(spec(mix))
        t = time.perf_counter()
        expected = net(mix).numpy()
        best_time, best = time.perf_counter() - t, None
        sources = expected.shape[1]
        shapes = ((1, sources, *mag.shape[1:]), (1, sources, 2, samples), tuple(mix.shape), tuple(mag.shape))
        for number in range(4):
            card = None
            try:
                card = Card(path, number, shapes)
                forward = forward_with(card)
                forward(mix)  # the first run also compiles
                t = time.perf_counter()
                close = snr(expected, forward(mix).numpy())
                took = time.perf_counter() - t
                if not card.alive:
                    raise CardError("fechou no teste")
            except CardError as e:
                if card:
                    card.close()
                if str(e) == "none":  # no more cards
                    break
                say(f"placa {number}: {e}")
                continue
            say(f"placa {number}: {took:.2f} s por trecho (processador {best_time:.2f}), {close:.0f} dB")
            if close > 40 and took < best_time:
                if best:
                    best.close()
                best_time, best = took, card
            else:
                card.close()
    if best is None:
        return False
    net.forward = forward_with(best)
    return True


class Engine:
    """The models, each loaded when first needed and kept in memory between songs."""

    def __init__(self, models: Path):
        stub_diffq()
        report_downloads()
        report_windows()
        from audio_separator.separator import Separator

        # Audio goes in and out as arrays, so ffmpeg is not needed.
        Separator.check_ffmpeg_installed = lambda self: None
        models.mkdir(parents=True, exist_ok=True)
        self.models = models
        self.loaded: dict = {}

    def model(self, name: str):
        if name not in self.loaded:
            import torch
            from audio_separator.separator import Separator

            # Half precision is faster on the graphics card and several times slower on the processor.
            s = Separator(output_dir=tempfile.gettempdir(), output_format="WAV", model_file_dir=str(self.models),
                          log_level=30, use_soundfile=True, normalization_threshold=1.0, use_autocast=torch.cuda.is_available(),
                          mdxc_params={"segment_size": 256, "override_model_segment_size": False,
                                       "batch_size": 1, "overlap": 2, "pitch_shift": 0})
            s.load_model(model_filename=name)
            if name == DEMUCS_MODEL:
                self.place_demucs(s.model_instance)
            self.loaded[name] = s
        return self.loaded[name]

    def place_demucs(self, instance) -> None:
        import torch

        device = "cuda" if torch.cuda.is_available() else "cpu"
        instance.shifts = 1
        if device == "cpu":
            instance._ensure_model_loaded()
            net = instance.demucs_model_instance
            net = net.models[0] if hasattr(net, "models") else net
            try:
                if use_directml(net, self.models):
                    device = "directml"
            except Exception:  # noqa: BLE001 - the processor always works
                traceback.print_exc(file=sys.stdout)
        say(f"DEVICE {device}")

    def load(self, quality: str) -> None:
        """Loads (and downloads, if missing) the models a preset uses."""
        q = QUALITY[quality]
        names = [n for n, used in ((VOCALS_MODEL, q["vocals"]), (KARAOKE_MODEL, q["backing"]),
                                   (DEMUCS_MODEL, True)) if used]
        if any(n not in self.loaded for n in names):
            progress(0.0, "load")
            for n in names:
                self.model(n)

    def run(self, name: str, audio: np.ndarray) -> dict[str, np.ndarray]:
        """One model over (samples, 2) audio -> its stems, by lower-case name."""
        # Not the public separate_numpy(): it imports every architecture, including ONNX ones that need a
        # torchvision build matching PyTorch. audio-separator is pinned, so this stays in step with it.
        return {k.lower(): v for k, v in self.model(name)._separate_file(audio, return_numpy=True).items()}

    def separate(self, src: Path, out: Path, quality: str = "max") -> float:
        if quality not in QUALITY:
            quality = "max"
        q = QUALITY[quality]
        started = time.time()
        self.load(quality)
        out.mkdir(parents=True, exist_ok=True)
        # Share of the progress bar for each step, close to the time each one takes.
        cost = (27 if q["vocals"] else 0, 24 if q["backing"] else 0, 8)
        after_vocals = 0.02 + 0.93 * cost[0] / sum(cost)
        after_backing = after_vocals + 0.93 * cost[1] / sum(cost)

        progress(0.01, "decode")
        rest = decode(src)
        stems = {}

        if q["vocals"]:
            Step.begin("vocals", 0.02, after_vocals)
            self.model(VOCALS_MODEL).model_instance.overlap = 1
            r = self.run(VOCALS_MODEL, rest)
            stems["vocals"], rest = r["vocals"], r["instrumental"]

        if q["backing"]:
            Step.begin("backing", after_vocals, after_backing)
            r = self.run(KARAOKE_MODEL, stems["vocals"])
            stems["vocals"], stems["backing"] = r["vocals"], r["instrumental"]

        Step.begin("instruments", after_backing, 0.95)
        r = self.run(DEMUCS_MODEL, rest)
        for name in ("drums", "bass", "guitar", "piano", "other"):
            stems[name] = r[name]
        if "vocals" in stems:
            stems["other"] = r["other"] + r["vocals"]
        else:
            stems["vocals"] = r["vocals"]

        progress(0.95, "save")

        def save(name: str) -> None:
            # 16-bit is what both players use; 24-bit files were almost 3 times bigger for no audible gain.
            sf.write(out / f"{name}.flac", np.clip(stems[name], -1, 1), RATE, subtype="PCM_16")

        with ThreadPoolExecutor(4) as pool:
            list(pool.map(save, stems))
        return time.time() - started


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


def option(args: list[str], name: str) -> str | None:
    """Takes "name value" out of the arguments."""
    if name not in args:
        return None
    i = args.index(name)
    value = args[i + 1]
    del args[i:i + 2]
    return value


def main() -> None:
    args = sys.argv[1:]
    models = Path(option(args, "--models") or os.environ.get("ENSAIA_MODELS") or DEV_MODELS)
    quality = option(args, "--quality")
    if quality not in QUALITY:
        quality = "max"
    engine = Engine(models)
    if args and args[0] == "--serve":
        engine.load(quality)
        serve(engine)
    elif args and args[0] == "--prepare":
        engine.load(quality)
        say("READY")
    else:
        took = engine.separate(Path(args[0]), Path(args[1]), quality)
        progress(1.0, f"done {took:.1f}")


if __name__ == "__main__":
    main()
