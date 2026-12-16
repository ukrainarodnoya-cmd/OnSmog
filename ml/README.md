# OnSmog ML v1

The local simulator feeds a CSV generator and a scikit-learn training notebook.
The Java backend runs the exported Random Forest with ONNX Runtime to classify
combustion states. A threshold classifier provides the fallback. Independent
backend protection rules always take priority over classification.

## Files

| Path | Purpose |
| --- | --- |
| simulation/ | Original simulator and Pydantic sensor and scenario types |
| generate_dataset.py | Seeded stable episodes |
| data/synthetic_data.csv | Training and evaluation data |
| notebooks/train_model.ipynb | Exploration, episode split, training and baseline comparison |
| models/model.joblib | Python estimator |
| models/model.onnx | Java inference model |
| models/model_metadata.json | Tensor contract, class order and environment |
| models/reference_predictions.json | Stable and transition cases plus one Java example |
| models/metrics.json | Evaluation and conversion results |
| verify.py | Read-only release checks and transition replay |
| requirements.txt | Pinned Python dependencies |

## Reproduction

Use Python 3.13.7 and PowerShell from the repository root.
Only load Joblib files from trusted sources.

~~~powershell
py -3.13 -m venv .venv
.venv/Scripts/python -m pip install -r ml/requirements.txt
.venv/Scripts/python -m pip check
.venv/Scripts/python ml/verify.py
~~~

The verifier regenerates data in memory and checks exact values, the split,
model signatures, all 2,401 references and single versus batch inference.
Keep Python assertions enabled. No backend checkout is required.

For an independent training run, copy the source to a fresh directory.
The generator creates data/synthetic_data.csv beside the script and refuses
to overwrite an existing file.

~~~powershell
$run = ".cache/replay-$([guid]::NewGuid())/ml"
New-Item -ItemType Directory -Path $run
Copy-Item ml/generate_dataset.py,ml/simulation,ml/notebooks $run -Recurse
.venv/Scripts/python "$run/generate_dataset.py"
~~~

Open the copied notebook in a Jupyter-compatible editor, select the .venv
kernel and run all cells from the copied notebooks folder. The notebook ends
with model comparison. To reproduce the ONNX export in memory, run this
scratch cell in the same kernel.

~~~python
from skl2onnx import convert_sklearn
from skl2onnx.common.data_types import FloatTensorType
import onnx

candidate = convert_sklearn(
    rf_model,
    initial_types=[("float_input", FloatTensorType([None, 7]))],
    options={id(rf_model): {"zipmap": False}},
    target_opset=17,
)
onnx.checker.check_model(candidate)
~~~

## Data and features

Each step represents one second. Sensors move toward scenario targets with
Gaussian noise. Each episode uses seed 42 + episode_id (42 through 131).
For each of normal, oxygen_deficiency and overheating, 30 episodes contribute
100 rows each after 200 warmup steps. The oxygen_deficiency scenario maps to
the oxygen_deficient class. Recovery moves toward normal during transitions.

| Index | Feature | Measurement |
| --- | --- | --- |
| 0 | flue_temperature | Flue gas temperature (deg C) |
| 1 | co_ppm | Carbon monoxide (ppm) |
| 2 | oxygen_percent | Oxygen (%) |
| 3 | water_supply | Supply water temperature (deg C) |
| 4 | water_return | Return water temperature (deg C) |
| 5 | temp_rate | Flue temperature change (deg C/s) |
| 6 | co_rate | CO change (ppm/s) |

Rates use consecutive unrounded readings. The simulator rounds outputs to
two decimals. Exclude episode_id, time_step and state from inference.

## Evaluation

A stratified split with seed 42 assigns 72 episodes (7,200 rows) to training
and 18 (1,800 rows) to testing. The forest uses 100 trees, maximum depth 10,
balanced class weights and seed 42. Both the threshold baseline and forest
achieve 100% accuracy, macro precision, macro recall and macro F1 on these
clearly separated stable profiles.

Transition replay uses seed 2026, recovered by matching all reference inputs.
The sequence is normal (60), oxygen deficiency (120), recovery (120),
overheating (120), recovery (120) and normal (60). The classifiers agree
on 594/600 rows. There is no independent transition ground truth.
These experiments establish no advantage over the threshold baseline.

## Java integration

Load model.onnx (opset 17) with ONNX Runtime. Feed float_input as float32
[N, 7] in the table order with dynamic batch size and no scaling or normalization.
Read probabilities as a dense float32 [N, 3] tensor (ZipMap disabled).
Use label (string [N]) for diagnostics only.

For each row, take the maximum unchanged probability as confidence. Scan
normal, overheating, oxygen_deficient in that order and return the first
class whose probability is within 1e-6 inclusive of the maximum.
Recovery is only a scenario. The confusion matrices use a different display
order recorded in metrics.json.

Raw labels match scikit-learn on 1,800/1,800 stable rows and 596/600 transition
rows. Float32 rounding affects ties at zero-based steps 186, 187, 189 and 424.
Resolution restores 600/600 agreement. The maximum absolute probability
difference is 4.768372e-7. Use absolute tolerance 1e-5 for probability checks.
Run the reference cases in Java before deployment.

## Limits and next steps

All results are synthetic. Physical boiler accuracy and safety remain
unvalidated. Real operation requires independent protection mechanisms,
representative sensor data and engineering validation. Future evaluation
should include independently labeled transitions, sensor drift and faults,
different fuels and loads, and comparisons on held-out boilers.
