# OnSmog backend

OnSmog is a software-only boiler monitoring demonstration. This standalone Maven
project runs a seeded sensor simulation, classifies measurements, updates
dashboard indicators and alerts, and stores recent history in memory.
It has no equipment connections.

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
./mvnw clean verify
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
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

After packaging, start the executable JAR with
`java -jar target/backend-0.0.1-SNAPSHOT.jar`. Run one instance at a time.

In IntelliJ IDEA open backend/pom.xml as a Maven project. Select JDK 21 for
the project SDK, Maven importer and runner. Choose the Maven Wrapper, reload
Maven and run com.onsmog.OnSmogApplication.

## Frontend integration and HTTP checks

Use the [API contract](../docs/API_CONTRACT.md) and import the
[Postman collection](../docs/OnSmog.postman_collection.json). Its only
collection variable is `base_url`, initially `http://localhost:8000`.
The collection ends with reset, which clears shared history.
Run `./mvnw clean verify` (Windows `.\mvnw.cmd clean verify`) to build the JAR,
test all endpoints with MockMvc and generate `target/openapi.json`.

- [GET /api/health](http://localhost:8000/api/health) returns HTTP 200 and `{"status":"ok"}`.
- [GET /api/system](http://localhost:8000/api/system) reports the active predictor as
  `{"predictor_mode":"threshold"}` in the default configuration.
- [GET /api/system?details=true](http://localhost:8000/api/system?details=true)
  adds running status, interval, history capacity and size, scenarios and model availability.
- [GET /api/state](http://localhost:8000/api/state) returns the current immutable
  snapshot. Poll every 1000 ms by default. A new scenario can precede a change in prediction.
- [GET /api/history](http://localhost:8000/api/history) returns retained steps
  in chronological order. Use `?limit=60` for the latest 60. A limit must be a
  positive 32-bit integer and can exceed the available count.
- `POST /api/scenario` takes a JSON body such as `{"scenario":"oxygen_deficiency"}`.
  This selects the target. The corresponding predicted class is `oxygen_deficient`.
- `POST /api/simulation/start`, `POST /api/simulation/pause` and
  `POST /api/simulation/reset` take no body. All four POST routes return the
  complete updated state, including the current display decision and alert list.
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
onsmog.cors.allowed-origins (HTTP on localhost and 127.0.0.1, ports 3000 and 5173).
Spring handles OPTIONS preflight for GET and POST.
JSON properties and enum values use snake_case. Timestamps use UTC Instants.

## Simulation lifecycle and history

`SimulationService` owns the shared simulator, invokes the injected `Predictor`
and publishes immutable snapshots. The REST controllers delegate commands and
queries to the services. Each command returns its snapshot under the same
lock used to apply the change.

| Property under `onsmog.simulation` | Default | Purpose |
| --- | ---: | --- |
| `interval-ms` | 1000 | Spring scheduling period in milliseconds |
| `history-capacity` | 600 | Maximum retained measurements |
| `random-seed` | 42 | Reproducible sensor noise |
| `auto-start` | false | Schedule measurements at startup when enabled |

For a local automated run, start the packaged JAR with
`java -jar target/backend-0.0.1-SNAPSHOT.jar --onsmog.simulation.auto-start=true`.
The normal setting keeps one wall-clock second per simulated second.
Shortening the scheduler interval in tests leaves the simulator's one-second
mathematical timestep unchanged.

- Startup computes the initial prediction from the normal sensor profile.
  The initial timestamp is null and history is empty.
- `start()` starts or resumes one fixed-rate Spring task. Its first tick is due
  one interval later. Repeated starts leave the existing schedule in place.
- `pause()` waits for any active step to finish, cancels the task and retains
  the last snapshot and history. Callbacks from older runs cannot advance a new run.
- `setScenario()` changes the target while paused or running, without changing
  the readings, timestamp, prediction or previous measurements. The state reports
  the selected target. History records the scenario used to produce each sample.
- `reset()` pauses, rewinds the simulator and noise sequence, clears history and
  pending work, and restores the initial snapshot with zero rates and the cached
  initial prediction, the normal display preset and an empty alert list.

Lifecycle operations, `tick()` and state reads synchronize on the engine.
A running tick timestamps the reading with an injected UTC clock, predicts once,
selects a display decision and derives alerts from the previous snapshot.
It constructs both immutable snapshots before appending history and publishing
state. Getters never step the simulator or recalculate outputs. `HistoryService` synchronizes
access to a bounded deque and evicts the oldest entry when full. `getHistory()`
returns an immutable copy in chronological order. `getLatestMeasurement()`
returns an empty Optional before the first step or after reset. History is lost
on process exit.

### Simulated control and alerts

`ControlService` uses the predicted class, measured rates and previous decision.
The three `onsmog.control` presets in `application.yml` configure unitless UI
indicators from 0 to 100. These are arbitrary demonstration values with no
physical meaning. Decisions never feed back into the simulator.

| Prediction | Action | Default fan / damper | Alert on entry |
| --- | --- | --- | --- |
| normal | hold | 50 / 50 | None on initialization |
| oxygen_deficient | show_oxygen_deficiency | 75 / 65 | warning |
| overheating | show_overheating | 25 / 35 | critical |

On the first normal prediction after oxygen deficiency with falling CO, or
after overheating with falling flue temperature, the action is `return_to_normal`
for one sample using the normal gauges. Otherwise normal uses `hold`.

`AlertService` retains the same immutable alert, UUID and UTC creation time
until the predicted condition ends. Switching abnormalities replaces the alert.
Returning to normal generates one `info` notification for one completed step,
independently of the rate check used for the display action. Pausing freezes
both outputs. Reset clears all alerts. See the [API examples](../docs/API_CONTRACT.md#display-indicators-and-alerts)
and the four saved examples on **Current state** in the Postman collection.

On a failed step the engine logs the error, pauses, keeps the last good
values and adds a technical alert to current state only. History stays intact.
Start resumes processing. If a reading was generated, the engine retries it
with its original timestamp and scenario before drawing more noise. A successful
step clears the technical alert. Reset discards pending work. Clock regression
pauses the engine before sampling. If reporting itself fails, the log retains
the error and the engine stays paused.

### Reproducing the 300-step run

Run `./mvnw clean test` or `.\mvnw.cmd clean test` from backend.
`SimulationSequenceTest` advances a controlled clock and calls `tick()`
directly for 60 steps per phase. It checks each state and history record against
an independent seeded simulator and the threshold rules. It also checks controls,
alert identity, timestamps and resolution at each transition. The complete history
is written to `target/simulation-history-300.json`.

| Steps | Selected scenario | First change of predicted class with seed 42 |
| --- | --- | --- |
| 1–60 | normal | Remains normal |
| 61–120 | oxygen_deficiency | 65 → oxygen_deficient |
| 121–180 | recovery | 124 → normal |
| 181–240 | overheating | 186 → overheating |
| 241–300 | recovery | 246 → normal |

`SimulationSchedulingTest` separately verifies automatic startup, sampling
without HTTP requests and configured capacity using the real Spring scheduler.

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
no time or noise. Only the engine should advance the shared simulator.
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

- A state includes all seven top-level fields. The engine supplies the initial
  readings and prediction immediately. The timestamp is null before the first
  tick and after reset. A measurement omits `running` and has a UTC timestamp.
  Both include a simulated control decision and an array of alerts.
- Each alert requires `timestamp`, `level` (info, warning or critical) and
  `message`. Stage 7 also supplies `id` and `code`. Legacy fixtures may omit
  these keys or use null control. Control requires numeric `fan_speed` and
  `damper_position` and a string `action`.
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
| controller | Health, state, history, system information, scenarios and lifecycle |
| dto | Request and response records, including a required scenario |
| model | Immutable sensor, prediction, control, alert and measurement records |
| enums | Scenario, class, predictor mode, alert code and level wire values |
| exception | Centralized MVC and domain error responses |
| service | Simulation lifecycle, scheduling, bounded history, display decisions and alerts |
| simulator | Seeded one-second dynamics, scenario transitions, recovery and rates |
| ml | Feature mapping and threshold classification implemented. ONNX inference pending |

Validate feature order, class metadata and
reference predictions with the ML team before enabling ONNX.
