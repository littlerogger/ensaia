"""Builds the browser version of the separation model (the same HT-Demucs the Android app uses).

    python site/make-web-model.py .tools/model/htdemucs_fp16weights.onnx htdemucs_web.onnx

Two changes, neither of which changes the result (checked below against the original):
- The four STFT/ISTFT tables (67 MB) become inputs: separate.js computes them, so the download is 93 MB.
- Double-precision parts become single precision, which ONNX Runtime Web cannot run otherwise.
The output is then split in 5 pieces (under jsDelivr's 20 MB per file) and published in the
littlerogger/ensaia-modelo repository.
"""
import sys
import numpy as np
import onnx
import onnxruntime as ort
from onnx import helper, numpy_helper, TensorProto

src, dst = sys.argv[1], sys.argv[2]
F, K = 4096, 2049
n = np.arange(F)
k = np.arange(K)[:, None]
win = 0.5 - 0.5 * np.cos(2 * np.pi * n / F)
edge = np.full((K, 1), 1 / 32)
edge[0] = edge[-1] = 1 / 64
TABLES = {
    "/real_stft/Constant_14_output_0": ("stft_cos", win * np.cos(2 * np.pi * k * n / F) / 64),
    "/real_stft/Constant_15_output_0": ("stft_sin", -win * np.sin(2 * np.pi * k * n / F) / 64),
    "/real_istft/Constant_7_output_0": ("istft_cos", win * np.cos(2 * np.pi * k * n / F) * edge),
    "/real_istft/Constant_8_output_0": ("istft_sin", -win * np.sin(2 * np.pi * k * n / F) * edge),
}

m = onnx.load(src)
g = m.graph
for full, (name, _) in TABLES.items():
    const = next(nd for nd in g.node if nd.op_type == "Constant" and nd.output[0] == full + "__fp16")
    cast = next(nd for nd in g.node if nd.op_type == "Cast" and nd.input[0] == full + "__fp16")
    g.node.remove(const)
    g.node.remove(cast)
    for nd in g.node:
        for i, x in enumerate(nd.input):
            if x == full:
                nd.input[i] = name
    g.input.append(helper.make_tensor_value_info(name, TensorProto.FLOAT, [K, 1, F]))


def single(t):
    if t.data_type == TensorProto.DOUBLE:
        t.CopyFrom(numpy_helper.from_array(numpy_helper.to_array(t).astype(np.float32), t.name))


for init in g.initializer:
    single(init)
for nd in g.node:
    for a in nd.attribute:
        if a.type == onnx.AttributeProto.TENSOR:
            single(a.t)
        if a.name == "to" and a.i == TensorProto.DOUBLE:
            a.i = TensorProto.FLOAT
del g.value_info[:]
onnx.save(m, dst)

x = (np.random.RandomState(0).randn(1, 2, 343980) * 0.1).astype(np.float32)
feeds = {"mix": x, **{name: t.astype(np.float32)[:, None, :] for name, t in TABLES.values()}}
a = ort.InferenceSession(src).run(None, {"mix": x})[0]
b = ort.InferenceSession(dst).run(None, feeds)[0]
print(f"{dst}: largest difference from the original {np.abs(a - b).max():.2e}")
