"""Check the trusted OnSmog v1 release without writing any artifacts."""
import json
from pathlib import Path

import joblib
import numpy as np
import onnx
import onnxruntime as ort
import pandas as pd
from sklearn.model_selection import train_test_split

from generate_dataset import FEATURES, RANDOM_SEED, generate_dataset
from simulation.simulator import SensorSimulator

ROOT = Path(__file__).resolve().parent
MODELS = ROOT / "models"
CLASSES = ["normal", "overheating", "oxygen_deficient"]
TIE = 1e-6
ATOL = 1e-5


def read_json(name):
    def reject(value):
        raise ValueError(value)

    return json.loads((MODELS / name).read_bytes(), parse_constant=reject)


def check_data(samples):
    df = pd.read_csv(ROOT / "data/synthetic_data.csv")
    assert RANDOM_SEED == 42
    assert df.shape == (9000, 10)
    assert list(df) == ["episode_id", "time_step", *FEATURES, "state"]
    assert np.isfinite(df[FEATURES]).all().all()
    assert df.state.value_counts().to_dict() == dict.fromkeys(CLASSES, 3000)
    pd.testing.assert_frame_equal(df, generate_dataset(), check_exact=True)
    episodes = df[["episode_id", "state"]].drop_duplicates()
    assert len(episodes) == episodes.episode_id.nunique() == 90
    train, test = train_test_split(
        episodes, test_size=0.2, random_state=42, stratify=episodes.state
    )
    assert set(train.episode_id).isdisjoint(test.episode_id)
    stable = df[df.episode_id.isin(test.episode_id)]
    assert len(stable) == 1800 and len(train) == 72
    assert stable.state.tolist() == [s["scenario"] for s in samples[:1800]]
    x = np.array([s["features"] for s in samples], dtype=np.float32)
    assert x.shape == (2401, 7) and np.isfinite(x).all()
    np.testing.assert_array_equal(x[:1800], stable[FEATURES].to_numpy("float32"))
    sim = SensorSimulator(seed=2026)
    rows = []
    for step, sample in enumerate(samples[1800:2400]):
        assert sample["time_step"] == step
        sim.set_scenario(sample["scenario"])
        data = sim.step().model_dump()
        rows.append([data[k] for k in FEATURES])
    np.testing.assert_array_equal(x[1800:2400], np.asarray(rows, dtype=np.float32))
    print("Dataset reproduced, 72/18 disjoint episodes, 600 transitions reproduced")
    return x, stable.state.to_numpy()


def check_contract(meta):
    graph = onnx.load(MODELS / "model.onnx")
    onnx.checker.check_model(graph)
    assert {o.version for o in graph.opset_import if not o.domain} == {17}
    assert meta["opset_version"] == 17
    assert meta["classes"] == CLASSES and meta["features"] == FEATURES
    assert meta["preprocessing"] == {"scaling": False, "normalization": False}
    assert meta["postprocessing"] == {
        "tie_breaking": "first_class_within_tolerance", "tie_tolerance": TIE
    }
    node, = graph.graph.node
    assert node.op_type == "TreeEnsembleClassifier"
    labels = next(a.strings for a in node.attribute if a.name == "classlabels_strings")
    assert [v.decode() for v in labels] == CLASSES
    session = ort.InferenceSession(graph.SerializeToString(), providers=["CPUExecutionProvider"])
    inp, = session.get_inputs()
    label, probs = session.get_outputs()
    for tensor, spec, name, dtype, shape in [
        (inp, meta["input"], "float_input", "float32", [None, 7]),
        (label, meta["outputs"]["label"], "label", "string", [None]),
        (probs, meta["outputs"]["probabilities"], "probabilities", "float32", [None, 3]),
    ]:
        assert spec == dict(name=name, dtype=dtype, shape=shape)
        assert tensor.name == name and tensor.shape == shape
        assert tensor.type == ("tensor(float)" if dtype == "float32" else "tensor(string)")
    return session


def main():
    if not __debug__:
        raise RuntimeError("Enable Python assertions to verify the release")
    meta = read_json("model_metadata.json")
    refs = read_json("reference_predictions.json")
    metrics = read_json("metrics.json")
    assert meta["model_version"] == refs["model_version"] == metrics["model_version"] == "1.0.0"
    assert refs["probability_tolerance"] == ATOL
    samples = refs["samples"]
    assert [s["id"] for s in samples] == list(range(1, 2402))
    assert [s["source"] for s in samples] == (
        ["stable_test"] * 1800 + ["transition_test"] * 600 + ["backend_example"]
    )
    x, truth = check_data(samples)
    session = check_contract(meta)
    model = joblib.load(MODELS / "model.joblib")
    assert list(model.feature_names_in_) == FEATURES and list(model.classes_) == CLASSES
    frame = pd.DataFrame(x, columns=FEATURES)
    sk = model.predict_proba(frame)
    pred = model.predict(frame)
    raw, p = session.run(None, {"float_input": x})
    expected = np.array([s["expected_probabilities"] for s in samples])
    for values in (sk, p, expected):
        assert values.shape == (2401, 3) and np.isfinite(values).all()
        assert values.min() >= -ATOL and values.max() <= 1 + ATOL
        np.testing.assert_allclose(values.sum(axis=1), 1, atol=ATOL, rtol=0)
        np.testing.assert_allclose(values, expected, atol=ATOL, rtol=0)
    delta = np.abs(p - sk)
    assert delta.max() <= ATOL
    confidence = p.max(axis=1)
    candidates = confidence[:, None] - p <= TIE
    resolved = np.array(CLASSES)[candidates.argmax(axis=1)]
    np.testing.assert_allclose(confidence, [s["expected_confidence"] for s in samples],
                               atol=ATOL, rtol=0)
    np.testing.assert_array_equal(raw, [s["raw_onnx_label"] for s in samples])
    np.testing.assert_array_equal(resolved, [s["expected_state"] for s in samples])
    np.testing.assert_array_equal(resolved, pred)
    np.testing.assert_array_equal(pred[:1800], truth)
    mismatches = np.flatnonzero(raw != pred)
    print("Raw mismatches (transition steps)", mismatches - 1800)
    assert (mismatches - 1800).tolist() == [186, 187, 189, 424]
    assert (candidates[mismatches].sum(axis=1) == 2).all()
    assert (np.sort(sk[mismatches])[:, -2:] == sk[mismatches].max(axis=1)[:, None]).all()
    baseline = np.select(
        [x[:, 0] >= 315, (x[:, 1] >= 475) & (x[:, 2] <= 5.25)],
        CLASSES[1:], default="normal"
    )
    np.testing.assert_array_equal(baseline[:1800], truth)
    tr = slice(1800, 2400)
    rate = np.mean(baseline[tr] == pred[tr])
    assert rate == metrics["transition_test"]["agreement_rate"] == 0.99
    for row, label, probs in zip(x, raw, p, strict=True):
        one, scores = session.run(None, {"float_input": row[None, :]})
        assert one.tolist() == [label]
        np.testing.assert_array_equal(scores[0], probs)
    print("2401 references and single/batch passed, max deviation", delta.max())
    print("Stable accuracy 1.0 for both models, transition agreement", rate)


if __name__ == "__main__":
    main()
