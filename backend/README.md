# OnSmog backend

OnSmog is a software-only boiler monitoring demonstration. This standalone Maven
project provides the HTTP and configuration foundation for future simulation
and classification. It has no equipment connections.

## Setup

Install a JDK 21 distribution. Set JAVA_HOME to its home directory and add
JAVA_HOME/bin to PATH. Check that both commands below report Java 21.
The wrapper downloads Maven 3.9.16 and dependencies from Maven Central on first use.
No system Maven, database or trained model is required.

From the workspace root on macOS or Linux, run

```sh
cd backend
java -version
./mvnw --version
./mvnw clean test
./mvnw clean package
./mvnw spring-boot:run
```

On macOS with a registered JDK, use `export JAVA_HOME=$(/usr/libexec/java_home -v 21)`
and `export PATH="$JAVA_HOME/bin:$PATH"`. For a JDK downloaded by IntelliJ,
select its Contents/Home directory directly if needed.

From the workspace root in Windows PowerShell with JAVA_HOME pointing to JDK 21, run

```powershell
Set-Location .\backend
.\mvnw.cmd --version
.\mvnw.cmd clean test
.\mvnw.cmd clean package
.\mvnw.cmd spring-boot:run
```

After packaging, start the executable JAR with
`java -jar target/backend-0.0.1-SNAPSHOT.jar`. Run one instance at a time.

In IntelliJ IDEA open backend/pom.xml as a Maven project. Select JDK 21 for
the project SDK, Maven importer and runner. Choose the Maven Wrapper, reload
Maven and run com.onsmog.OnSmogApplication.

## HTTP checks

- [GET /api/health](http://localhost:8000/api/health) returns HTTP 200 and `{"status":"ok"}`.
- [GET /api/system](http://localhost:8000/api/system) reports the active predictor as
  `{"predictor_mode":"threshold"}` in the default configuration.
- [Swagger UI](http://localhost:8000/swagger-ui.html) redirects to the interactive documentation.
- [OpenAPI JSON](http://localhost:8000/v3/api-docs) describes the OnSmog API, its version and available routes.
- [Actuator health](http://localhost:8000/actuator/health) returns HTTP 200 and `{"status":"UP"}` when healthy.
  Management exposure is limited to health and info.

MVC errors use a JSON object with `timestamp` (ISO 8601 UTC), `status` (HTTP code)
and `message`. Invalid request bodies and input validation failures return 400.
Unexpected exceptions return 500 with diagnostic details confined to the server logs.

## Stack and configuration

Java 21, Spring Boot 3.5.16 (Web, Jackson, Validation, Actuator, configuration
processor and Test with JUnit Jupiter and Mockito), springdoc 2.8.17 and
ONNX Runtime Java 1.32.0. Maven builds a UTF-8 executable JAR.
Surefire loads Mockito as a Java agent only in the test JVM.

Defaults live in src/main/resources/application.yml. Override the port with
SERVER_PORT. Browser access to /api/** is limited to the origins configured in
onsmog.cors.allowed-origins (localhost ports 3000 and 5173 by default).
JSON properties and enum values use snake_case. Timestamps use UTC Instants.

Simulation settings bind a 1000 ms interval, capacity 600, seed 42 and
auto-start disabled. Spring scheduling is enabled with no simulation tasks registered.

## Prediction baseline

Spring selects one `Predictor` using `onsmog.ml.mode`. The default `threshold`
mode runs without model files. It uses the synthetic rules in AGENTS.md
section 11. The original Python classifier was unavailable for comparison.

| Priority | Condition on the current reading | State |
| --- | --- | --- |
| 1 | flue_temperature >= 315 | overheating |
| 2 | co_ppm >= 475 and oxygen_percent <= 5.25 | oxygen_deficient |
| 3 | Otherwise | normal |

The predictor compares unrounded double values. The scenario and target
profile never enter classification. The baseline assigns 1.0 to the selected
class and 0.0 to the other two. A confidence of 1.0 denotes a deterministic
rule outcome and carries no estimate of trained model accuracy.

`FeatureMapper.toFeatures` prepares a separate float32 row for a future
`float_input` tensor of shape [N, 7]. The column order is `flue_temperature`,
`co_ppm`, `oxygen_percent`, `water_supply`, `water_return`, `temp_rate`,
`co_rate`. Values must be finite and within the float32 range.

Selecting `onnx` fails at startup. The error identifies unreadable resources
at the configured model or metadata path, or reports that inference is still
unimplemented when both are readable. There is no automatic fallback.
Default classpath locations are `models/model.onnx` and `models/model_metadata.json`.

The test suite writes `target/prediction-sequence.jsonl` with 1,000 consecutive
measurements and their predictions. With seed 42, each phase lasts 200 steps.
The first phase stays normal. After each subsequent switch the first reading
retains the preceding class. The four changes occur at steps 5 (oxygen
deficiency), 4 (recovery), 6 (overheating) and 6 (recovery) within each phase.
These times depend on the measurements and seed.

## Sensor simulator

The Spring context provides a single `SensorSimulator` seeded from
`onsmog.simulation.random-seed` (default 42). Each `step()` advances one
simulated second. Reading the current data or changing the scenario consumes
no time or noise. There is no automatic loop or public simulation endpoint yet.
Standalone tests can construct `new SensorSimulator(seed)` directly.

The mathematical specification is AGENTS.md section 7. All values are synthetic.
Initialization and `reset()` select normal, set the five readings to
(240, 100, 8, 70, 55), zero both rates and restart the seeded Java noise
sequence. `setScenario` selects a new target while retaining the readings.
Recovery uses the normal target and keeps its own scenario label.

| Reading | Normal / recovery | Oxygen deficiency | Overheating | Response | Noise SD |
| --- | ---: | ---: | ---: | ---: | ---: |
| flue_temperature | 240 | 145 | 390 | 0.12 | 1.5 |
| co_ppm | 100 | 850 | 180 | 0.18 | 5.0 |
| oxygen_percent | 8 | 2.5 | 12 | 0.15 | 0.1 |
| water_supply | 70 | 58 | 95 | 0.05 | 0.2 |
| water_return | 55 | 45 | 78 | 0.04 | 0.15 |

Each channel applies `x + response * (target - x) + noiseSd * N(0, 1)`
with a separate Gaussian draw. CO is bounded below by zero and oxygen is
clamped to [0, 100]. The last two features are the changes in flue temperature
and constrained CO divided by 1.0 second. All calculations use unrounded doubles.

### Reproducing the statistical checks

Run `./mvnw clean test` or `.\mvnw.cmd clean test` from backend with JDK 21.
The Java-only test writes `target/simulator-comparison.csv`. It uses
`SplittableRandom(42)` to select 2,048 independent simulation seeds for each path.
Each run spends 200 steps in normal, 200 in oxygen deficiency or overheating,
then 200 in recovery. For all seven features, steps 1, 10 and 200 in each phase
are compared across runs using mean, sample SD and linearly interpolated
P05, P50 and P95. The report contains 630 comparisons.

For response k, decay q = 1 - k and noise SD s, the expected phase mean
after n steps is `target + (startMean - target) * q^n`. The variance after
t total steps is `V(t) = s² * (1 - q^(2t)) / (1 - q²)`. A one-second rate
has mean equal to the difference of consecutive means and variance
`k² * V(t-1) + s²`. The Gaussian approximation ignores clipping in the tails
at these targets. Separate tests force the clipping boundaries. Limits are
five approximate standard errors of each statistic, used as regression checks.

**Direct comparison with the original Python training simulator is pending.**
When available, repeat both paths with independent seeds in the training
environment, collect the same checkpoints and compare the same statistics
against the Java column. Use the combined standard errors of the two samples.
Verify initialization, reset seeding, clipping order and derivative precision.
Random generators may produce different individual readings at equal seeds.
This can shift the exact step of a class change near an ML decision boundary.
Trained model predictions have not been evaluated.

## Schema contract and assumptions

The Python schemas and captured Pydantic responses were unavailable in this
workspace. The fallback specification is AGENTS.md and the existing Java
records and enum names. The [state fixture](src/test/resources/contracts/state.json)
and examples in SchemaContractTest are hand-written contract examples. Their
values are test data only. Compare them with actual Python responses when
the reference becomes available, particularly the following assumptions.

- A state includes all seven top-level fields. Before the first reading,
  `timestamp`, `sensors`, `ai` and `control` can be null. A measurement omits
  `running` and requires a timestamp and sensors. Both allow absent AI and
  control results as explicit nulls and require a scenario and an alerts list.
- Each alert requires `timestamp`, `level` (info, warning or critical) and
  `message`. Control requires numeric `fan_speed` and `damper_position` and a
  string `action`. The reference specifies no actuator ranges.
- Scenario requests require `scenario`. The scenario `oxygen_deficiency`
  maps to a different vocabulary from the prediction class `oxygen_deficient`.
  Only scenarios include `recovery`. System info requires `predictor_mode`
  (threshold or onnx). Error status is an integer from 400 through 599.
- All floating-point values must be finite. CO is non-negative, oxygen is
  in [0, 100] and rates may be negative. Confidence and each probability
  are in [0, 1]. A prediction includes all three class keys with a sum
  within 1e-6 of one to accommodate float32 rounding. The predicted class
  must have a maximum probability (ties allowed) and its score must match
  confidence within 1e-6.

Record constructors enforce sensor and prediction numeric invariants and
copy collections. Jakarta Validation checks required fields and cascades
into nested objects when called via `@Valid` or `Validator.validate`.
Jackson rejects missing or null primitives, numeric enum ordinals,
quoted numbers for numeric fields and fractional integer statuses.

## Package guide and status

| Package | Responsibility and status |
| --- | --- |
| config | Validated properties, CORS and predictor selection |
| controller | Health and system information implemented. Simulation routes pending |
| dto | Request and response records, including a required scenario |
| model | Immutable sensor, prediction, control, alert and measurement records |
| enums | Scenario, class, predictor mode and alert level wire values |
| exception | Centralized MVC and domain error responses |
| service | Pending lifecycle, scheduling, history, simulated control and alerts |
| simulator | Seeded one-second dynamics, scenario transitions, recovery and rates |
| ml | Feature mapping and threshold classification implemented. ONNX inference pending |

Before enabling more routes, confirm the control and alert
schemas with the frontend team. Validate feature order, class metadata and
reference predictions with the ML team before enabling ONNX.
