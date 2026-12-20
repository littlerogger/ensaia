"""Makes the tiny ONNX models used by SeparatorTest.

modelo-eco.bin: each stem is the mix times a fixed volume.
modelo-rampa.bin: the same, but fading from full to half volume along the segment, so two
neighbouring segments disagree where they meet and only a cross-fade hides the seam.

    python modelo-eco.py   (needs the onnx package)
"""
from pathlib import Path

import onnx
from onnx import TensorProto as T, helper as h

N = 343980


def save(name: str, ramp: bool) -> None:
    nodes = [h.make_node("Unsqueeze", ["mix", "axis"], ["m"]), h.make_node("Mul", ["m", "gain"], ["eco" if ramp else "stems"])]
    consts = [h.make_tensor("axis", T.INT64, [1], [1]), h.make_tensor("gain", T.FLOAT, [1, 4, 1, 1], [1, 0.5, 0.25, 0.125])]
    if ramp:
        nodes += [
            h.make_node("Range", ["start", "end", "step"], ["k"]),
            h.make_node("Cast", ["k"], ["kf"], to=T.FLOAT),
            h.make_node("Mul", ["kf", "slope"], ["down"]),
            h.make_node("Add", ["down", "one"], ["ramp"]),
            h.make_node("Mul", ["eco", "ramp"], ["stems"]),
        ]
        consts += [h.make_tensor(n, T.INT64, [], [v]) for n, v in (("start", 0), ("end", N), ("step", 1))]
        consts += [h.make_tensor("slope", T.FLOAT, [], [-0.5 / N]), h.make_tensor("one", T.FLOAT, [], [1.0])]
    graph = h.make_graph(
        nodes, name,
        [h.make_tensor_value_info("mix", T.FLOAT, [1, 2, N])],
        [h.make_tensor_value_info("stems", T.FLOAT, [1, 4, 2, N])],
        consts,
    )
    model = h.make_model(graph, opset_imports=[h.make_opsetid("", 17)], ir_version=8)
    onnx.checker.check_model(model)
    Path(__file__).with_name(name + ".bin").write_bytes(model.SerializeToString())


save("modelo-eco", False)
save("modelo-rampa", True)
