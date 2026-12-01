"""Ensaia cloud server on Modal: same separation as the PC server, reachable from anywhere.

    POST   /jobs                 body: the original audio file (mp3/m4a/webm...)  -> {"id": ...}
    GET    /jobs/<id>            -> {"status": queued|running|done|error, "progress": 0..1}
    GET    /jobs/<id>/<stem>.m4a -> AAC stem
    DELETE /jobs/<id>

Every request needs the header  X-Ensaia-Key: <ENSAIA_CLOUD_KEY>.
Deploy:  modal deploy ensaia_cloud.py
"""
from __future__ import annotations

import subprocess
import uuid
from pathlib import Path

import os

import modal

# Shared secret for the phone; set ENSAIA_CLOUD_KEY before `modal deploy` (never commit it).
KEY = os.environ.get("ENSAIA_CLOUD_KEY", "")
STEMS = ("drums", "bass", "other", "vocals")
SAMPLE_RATE = 44100
N = 343980
OVERLAP = N // 4
STRIDE = N - OVERLAP
MAX_BYTES = 80 * 1024 * 1024
MODEL_SRC = Path(__file__).resolve().parent.parent / ".tools" / "model" / "htdemucs_fp16weights.onnx"
MODEL = "/model/htdemucs.onnx"

app = modal.App("stemlab")
jobs_vol = modal.Volume.from_name("stemlab-jobs", create_if_missing=True)
progress = modal.Dict.from_name("stemlab-progress", create_if_missing=True)

gpu_image = (
    modal.Image.from_registry("nvidia/cuda:12.6.3-cudnn-runtime-ubuntu22.04", add_python="3.11")
    .apt_install("ffmpeg")
    .pip_install("onnxruntime-gpu==1.22.0", "numpy<2.3")
    .add_local_file(MODEL_SRC, MODEL)
)
web_image = modal.Image.debian_slim(python_version="3.11").pip_install("fastapi[standard]")


@app.cls(image=gpu_image, gpu=os.environ.get("STEMLAB_GPU", "T4") or None, cpu=8, volumes={"/jobs": jobs_vol}, scaledown_window=60, timeout=900)
class Separator:
    @modal.enter()
    def load(self):
        import onnxruntime as ort

        opts = ort.SessionOptions()
        opts.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        self.session = ort.InferenceSession(MODEL, sess_options=opts,
                                            providers=["CUDAExecutionProvider", "CPUExecutionProvider"])

    @modal.method()
    def run(self, job_id: str):
        import numpy as np

        folder = Path("/jobs") / job_id
        try:
            jobs_vol.reload()
            progress[job_id] = {"status": "running", "progress": 0.0}
            raw = subprocess.run(
                ["ffmpeg", "-v", "error", "-i", str(folder / "source"), "-f", "s16le", "-ac", "2",
                 "-ar", str(SAMPLE_RATE), "-"], check=True, capture_output=True).stdout
            mix = np.frombuffer(raw, dtype="<i2").reshape(-1, 2).T.astype(np.float32) / 32768.0
            total = mix.shape[1]
            chunks = max(1, -(-(total - OVERLAP) // STRIDE))
            fade = np.linspace(0, 1, OVERLAP, endpoint=False, dtype=np.float32)
            out = np.zeros((4, 2, total), dtype=np.float32)
            for i in range(chunks):
                start = i * STRIDE
                end = min(start + N, total)
                x = np.zeros((1, 2, N), dtype=np.float32)
                x[0, :, : end - start] = mix[:, start:end]
                stems = self.session.run(["stems"], {"mix": x})[0][0][:, :, : end - start]
                if i > 0:
                    n = min(OVERLAP, end - start)
                    out[:, :, start:start + n] = out[:, :, start:start + n] * (1 - fade[:n]) + stems[:, :, :n] * fade[:n]
                    out[:, :, start + n:end] = stems[:, :, n:]
                else:
                    out[:, :, start:end] = stems
                progress[job_id] = {"status": "running", "progress": 0.9 * (i + 1) / chunks}
            for k, name in enumerate(STEMS):
                pcm = (np.clip(out[k].T, -1.0, 1.0) * 32767.0).astype("<i2").tobytes()
                subprocess.run(
                    ["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ac", "2", "-ar", str(SAMPLE_RATE), "-i", "-",
                     "-c:a", "aac", "-b:a", "256k", str(folder / f"{name}.m4a")], input=pcm, check=True)
            (folder / "source").unlink(missing_ok=True)
            jobs_vol.commit()
            progress[job_id] = {"status": "done", "progress": 1.0, "frames": total}
        except Exception as e:
            progress[job_id] = {"status": "error", "progress": 0.0, "error": f"{type(e).__name__}: {e}"}


@app.function(image=web_image, volumes={"/jobs": jobs_vol}, timeout=600)
@modal.concurrent(max_inputs=20)
@modal.asgi_app(label="stemlab")
def web():
    import shutil

    from fastapi import FastAPI, Header, HTTPException, Request
    from fastapi.responses import FileResponse

    api = FastAPI()

    def check(key: str | None):
        if not KEY or key != KEY:
            raise HTTPException(401, "bad key")

    @api.get("/info")
    def info(x_ensaia_key: str | None = Header(None)):
        check(x_ensaia_key)
        return {"name": "Nuvem (Modal)", "ok": True}

    @api.post("/jobs")
    async def create(request: Request, x_ensaia_key: str | None = Header(None)):
        check(x_ensaia_key)
        body = await request.body()
        if not body or len(body) > MAX_BYTES:
            raise HTTPException(400, "bad length")
        job_id = uuid.uuid4().hex
        folder = Path("/jobs") / job_id
        folder.mkdir(parents=True)
        (folder / "source").write_bytes(body)
        jobs_vol.commit()
        progress[job_id] = {"status": "queued", "progress": 0.0}
        Separator().run.spawn(job_id)
        return {"id": job_id}

    @api.get("/jobs/{job_id}")
    def status(job_id: str, x_ensaia_key: str | None = Header(None)):
        check(x_ensaia_key)
        st = progress.get(job_id)
        if st is None:
            raise HTTPException(404, "not found")
        return st

    @api.get("/jobs/{job_id}/{name}")
    def stem(job_id: str, name: str, x_ensaia_key: str | None = Header(None)):
        check(x_ensaia_key)
        stem_name = name.removesuffix(".m4a")
        if stem_name not in STEMS or len(job_id) != 32 or not job_id.isalnum():
            raise HTTPException(404, "not found")
        jobs_vol.reload()
        path = Path("/jobs") / job_id / f"{stem_name}.m4a"
        if not path.exists():
            raise HTTPException(404, "not ready")
        return FileResponse(path, media_type="audio/mp4")

    @api.delete("/jobs/{job_id}")
    def delete(job_id: str, x_ensaia_key: str | None = Header(None)):
        check(x_ensaia_key)
        if len(job_id) == 32 and job_id.isalnum():
            shutil.rmtree(Path("/jobs") / job_id, ignore_errors=True)
            jobs_vol.commit()
            progress.pop(job_id, None)
        return {"ok": True}

    return api
