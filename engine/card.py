"""Runs the Demucs network on a graphics card through DirectML, for engine.py.

    python card.py <model.onnx> <card number> <shared memory name> <spec shape> <wav shape> <mix shape> <mag shape>

A process of its own because a graphics driver (or DirectML next to PyTorch) can crash the whole process:
engine.py then goes on with the processor. The arrays travel in shared memory, in the order spec, wav, mix, mag.
Prints "ready" when the card can run the model, then "ok" after each "run" line on stdin.
"""
import contextlib
import sys
from multiprocessing import shared_memory

import numpy as np
import onnxruntime as ort


def main() -> None:
    model, card, name = sys.argv[1], int(sys.argv[2]), sys.argv[3]
    shapes = [tuple(int(n) for n in a.split("x")) for a in sys.argv[4:8]]
    memory = shared_memory.SharedMemory(name=name)
    arrays, at = [], 0
    for shape in shapes:
        arrays.append(np.ndarray(shape, np.float32, memory.buf, at))
        at += arrays[-1].nbytes
    spec, wav, mix, mag = arrays

    opts = ort.SessionOptions()
    opts.log_severity_level = 4
    opts.enable_mem_pattern = False
    # DirectML's graph fusion gives garbage for this network (onnxruntime-directml 1.24.4).
    opts.add_session_config_entry("ep.dml.disable_graph_fusion", "1")
    with contextlib.redirect_stdout(sys.stderr):  # it prints there when the card does not exist
        session = ort.InferenceSession(model, opts, providers=[("DmlExecutionProvider", {"device_id": card})])
    if session.get_providers()[0] != "DmlExecutionProvider":
        print("none", flush=True)
        return
    print("ready", flush=True)
    for _ in sys.stdin:
        spec[:], wav[:] = session.run(["spec", "wav"], {"mix": mix, "mag": mag})
        print("ok", flush=True)


if __name__ == "__main__":
    main()
