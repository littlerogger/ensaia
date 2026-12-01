"""Converts an audio file for Ensaia's export.

    python export.py <input> <output> <wav|flac|mp3>

WAV and FLAC are written 24-bit, MP3 at 320 kbps. Prints "PROGRESS <0..1>" lines.
"""
from __future__ import annotations

import sys
from pathlib import Path

import numpy as np
import soundfile as sf

RATE = 44100


def main(src: Path, dst: Path, fmt: str) -> None:
    data, sr = sf.read(src, dtype="float32", always_2d=True)
    if data.shape[1] == 1:
        data = np.repeat(data, 2, axis=1)
    data = np.clip(data, -1.0, 1.0)
    tmp = dst.with_name(dst.name + ".part")
    if fmt in ("wav", "flac"):
        sf.write(tmp, data, sr, subtype="PCM_24", format=fmt.upper())
    elif fmt == "mp3":
        import av

        with av.open(str(tmp), "w", format="mp3") as out:
            st = out.add_stream("libmp3lame", rate=sr)
            st.bit_rate = 320_000
            st.layout = "stereo"
            n = st.codec_context.frame_size or 1152
            planar = np.ascontiguousarray(data.T)
            total = planar.shape[1]
            for i in range(0, total, n):
                chunk = planar[:, i:i + n]
                if chunk.shape[1] < n:
                    chunk = np.pad(chunk, ((0, 0), (0, n - chunk.shape[1])))
                frame = av.AudioFrame.from_ndarray(np.ascontiguousarray(chunk), format="fltp", layout="stereo")
                frame.sample_rate = sr
                for p in st.encode(frame):
                    out.mux(p)
                if (i // n) % 400 == 0:
                    print(f"PROGRESS {i / total:.3f}", flush=True)
            for p in st.encode(None):
                out.mux(p)
    else:
        raise SystemExit(f"formato desconhecido: {fmt}")
    if dst.exists():
        dst.unlink()
    tmp.rename(dst)
    print("PROGRESS 1.0", flush=True)


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3].lower())
