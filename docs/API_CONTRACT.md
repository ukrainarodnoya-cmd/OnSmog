# OnSmog REST API · Stage 7

The API serves a single shared, synthetic boiler simulation. Every connected
dashboard sees the same run. Commands issued from any client affect all clients.
The local MVP has no authentication, hardware connection or persistent storage.

## Connect

- Server URL is `http://localhost:8000`. API base is `http://localhost:8000/api`.
- [Swagger UI](http://localhost:8000/swagger-ui.html) provides interactive requests.
  [OpenAPI JSON](http://localhost:8000/v3/api-docs) describes the operations.
- Import [OnSmog.postman_collection.json](OnSmog.postman_collection.json) into
  Postman. Its collection variable `base_url` defaults to `http://localhost:8000`
  without a trailing slash or `/api`. Run individual requests to observe transitions.
  Running the entire collection resets the shared history at the end.
- With JDK 21 configured, start from the repository root using `cd backend`
  followed by `./mvnw spring-boot:run` on macOS/Linux or
  `.\mvnw.cmd spring-boot:run` on Windows.
- Send `Accept: application/json`. For the scenario body send
  `Content-Type: application/json`. Other operations need no body.
  Successful operations return HTTP 200 with JSON and snake_case keys.
  Dates are ISO 8601 UTC strings ending in `Z`. Preserve the original string
  for sample identity since fractional seconds can exceed millisecond precision.

## Routes

| Method | Path | Request | Successful response |
| --- | --- | --- | --- |
| GET | `/api/health` | None | `{"status":"ok"}` |
| GET | `/api/state` | None | Current state |
| GET | `/api/history` | Optional `limit` | Array of measurements, oldest first |
| GET | `/api/system` | Optional `details=true` | Predictor mode, optionally runtime metadata |
| POST | `/api/scenario` | JSON object with required `scenario` | State after target selection |
| POST | `/api/simulation/start` | None | State with `running: true` |
| POST | `/api/simulation/pause` | None | State with `running: false` |
| POST | `/api/simulation/reset` | None | Initial state with empty history |

GET requests have no side effects. Each mutation returns a complete state snapshot.
Clients can render that response immediately. A subsequent poll may reflect another
client's command or a newer measurement.

## State and lifecycle

`GET /api/state` and all four POST operations use the same response shape.
The following is the default startup state and the response to
`POST /api/simulation/reset`.

```json
{
  "running": false,
  "scenario": "normal",
  "timestamp": null,
  "sensors": {
    "flue_temperature": 240.0,
    "co_ppm": 100.0,
    "oxygen_percent": 8.0,
    "water_supply": 70.0,
    "water_return": 55.0,
    "temp_rate": 0.0,
    "co_rate": 0.0
  },
  "ai": {
    "state": "normal",
    "confidence": 1.0,
    "probabilities": {"normal": 1.0, "oxygen_deficient": 0.0, "overheating": 0.0}
  },
  "control": {"fan_speed": 50.0, "damper_position": 50.0, "action": "hold"},
  "alerts": []
}
```

| Field | Type | Meaning |
| --- | --- | --- |
| `running` | boolean | Whether the scheduler is active |
| `scenario` | string | Selected target, independent of the current classification |
| `timestamp` | string or null | Last completed reading time, null until the first step after startup or reset |
| `sensors` | object | Seven finite numbers from one snapshot |
| `ai` | object | Classification of those same readings |
| `control` | object or null | Current display indicators and action. Legacy snapshots may contain null |
| `alerts` | array | Active alerts and temporary notifications, empty when none |

### Commands

- `POST /api/simulation/start` schedules one measurement per second by default.
  From the startup example only `running` changes to true. The first tick is due
  one interval later. Repeated starts preserve the existing schedule.
- `POST /api/simulation/pause` stops measurement generation and preserves the
  last readings, prediction, display decision, alerts, timestamp, scenario and history. Its response is the
  current state with `running` false. Start again to resume.
- `POST /api/simulation/reset` stops the run, rewinds the seeded noise sequence,
  resets both rates to zero, restores the normal display and clears alerts and history. Replace the dashboard state
  and clear the chart even if the previous run was paused.
- `POST /api/scenario` selects a new target, even when paused. Example request

```json
{"scenario":"oxygen_deficiency"}
```

From the initial state above, the response differs only in `scenario`,
which becomes `"oxygen_deficiency"`. The prior timestamp, readings and
`ai.state`, `control` and `alerts` remain unchanged. Motion towards the new target occurs on subsequent
ticks. Scenario selection never starts the engine.

| Scenario value | Meaning |
| --- | --- |
| `normal` | Approach the normal sensor profile |
| `oxygen_deficiency` | Approach the synthetic low-oxygen, high-CO profile |
| `overheating` | Approach the synthetic high-temperature profile |
| `recovery` | Gradually return to the normal profile while retaining the recovery label |

**Use `oxygen_deficiency` in the selector and `oxygen_deficient` in prediction displays.**
Sending `oxygen_deficient` as a scenario returns 400. Recovery is a scenario only.
During recovery, the prediction can remain abnormal for several ticks.

### Sensor fields

| Field | JSON type | Unit | Meaning |
| --- | --- | --- | --- |
| `flue_temperature` | number | °C | Flue gas temperature |
| `co_ppm` | number | ppm | Carbon monoxide, non-negative |
| `oxygen_percent` | number | % | Oxygen, from 0 to 100 |
| `water_supply` | number | °C | Supply water temperature |
| `water_return` | number | °C | Return water temperature |
| `temp_rate` | number | °C/s | Signed change in flue temperature per simulated second |
| `co_rate` | number | ppm/s | Signed change in CO per simulated second |

### Classification

`ai.state` is one of `normal`, `oxygen_deficient`, `overheating`.
`ai.confidence` is a number in [0, 1]. `ai.probabilities` maps all three class
names to numbers in [0, 1] summing to one within floating-point tolerance.
Access probabilities by key. JSON object order has no meaning.

The active **Threshold Baseline** sets the selected score to 1 and the others
to 0. Confidence 1.0 means a deterministic rule selected that class. It conveys
no trained-model confidence or statistical accuracy. Label this mode as
“Threshold baseline” in the UI. The synthetic rules select overheating at
315 °C or above, then oxygen deficiency if CO is at least 475 ppm and oxygen
is at most 5.25%, then normal otherwise. These are demonstration parameters
only. Never infer the selected scenario from the result.

## History

`GET /api/history` returns `[]` on startup and after reset. The default buffer
holds the last 600 completed steps (about ten minutes at the default rate).
New measurements evict the oldest entries when full. A history record contains
the state fields except `running`. Its scenario and timestamp belong to that
measurement. A later scenario change leaves stored records intact.

`GET /api/history?limit=60` returns the last 60 retained measurements, ordered
oldest to newest. Omit the parameter for all retained records. Supply one
decimal integer from 1 to 2147483647. Values larger than the retained count
return all available records. Empty, repeated, zero, negative, fractional,
non-numeric and overflowing limits return 400. Reads never truncate history.

Example response to `GET /api/history?limit=1` during oxygen deficiency

```json
[
  {
    "timestamp": "2026-01-01T00:01:05Z",
    "scenario": "oxygen_deficiency",
    "sensors": {
      "flue_temperature": 199.00537196184848,
      "co_ppm": 579.1269728518602,
      "oxygen_percent": 4.928244597641809,
      "water_supply": 66.85472621796583,
      "water_return": 53.40767629099624,
      "temp_rate": -7.896225817890979,
      "co_rate": 63.00939505850067
    },
    "ai": {
      "state": "oxygen_deficient",
      "confidence": 1,
      "probabilities": {
        "oxygen_deficient": 1,
        "overheating": 0,
        "normal": 0
      }
    },
    "control": {
      "fan_speed": 75,
      "damper_position": 65,
      "action": "show_oxygen_deficiency"
    },
    "alerts": [
      {
        "timestamp": "2026-01-01T00:01:05Z",
        "level": "warning",
        "message": "Oxygen deficiency detected",
        "id": "158f8aeb-976c-4a12-ab23-5420476889c4",
        "code": "oxygen_deficiency_detected"
      }
    ]
  }
]
```

## System information

`GET /api/system` preserves the compact response `{"predictor_mode":"threshold"}`.
Use `GET /api/system?details=true` to initialize dashboard settings.

```json
{
  "predictor_mode": "threshold",
  "running": false,
  "interval_ms": 1000,
  "history_capacity": 600,
  "history_size": 0,
  "available_scenarios": ["normal", "oxygen_deficiency", "overheating", "recovery"],
  "model_available": false
}
```

`predictor_mode` names the active implementation. `threshold` is available now.
`onnx` is reserved for future inference. `model_available` indicates a trained
model loaded for inference, so it is false in threshold mode. `running` is
boolean. `interval_ms` is the integer scheduler interval in milliseconds.
`history_capacity` and `history_size` are the maximum and current number of
records. `available_scenarios` contains the strings accepted by the selector.

## Errors

API request errors return an object with `timestamp` (UTC string), `status`
(integer matching the HTTP status) and `message` (safe human-readable string).
Use the status code for application logic. Example for `GET /api/history?limit=0`

```json
{"timestamp":"2026-12-15T18:19:10.520227Z","status":400,"message":"Request validation failed"}
```

| HTTP status | Typical cause | Client action |
| --- | --- | --- |
| 400 | Invalid limit or details value, missing body, malformed JSON, missing, null or unsupported scenario | Check values and request shape |
| 404 | Unknown route | Check API base and path |
| 405 | Wrong HTTP method | Use the route table |
| 406 | Incompatible Accept header | Request JSON |
| 415 | Unsupported scenario body media type | Send JSON with the correct content type |
| 500 | Unexpected server error | Keep the last good snapshot and offer a retry |

A background step failure pauses the engine. GET /api/state still returns HTTP 200
with a technical alert alongside the last valid data. See the lifecycle below.

## Browser integration

The default CORS allowlist for `/api/**` includes the following exact origins.

- `http://localhost:3000`
- `http://localhost:5173`
- `http://127.0.0.1:3000`
- `http://127.0.0.1:5173`

The backend reads `onsmog.cors.allowed-origins` from
`backend/src/main/resources/application.yml`. Spring handles OPTIONS preflight
for GET and POST, including the JSON Content-Type header. An unapproved origin
can receive HTTP 403 from the CORS layer. Browsers may hide this response, so
handle fetch failures as well as JSON errors.

1. Read `/api/system?details=true`, `/api/state` and `/api/history?limit=60` on load.
2. Poll state every **1000 ms** by default. Schedule the next poll after the
   previous request finishes. Avoid overlapping reads and ignore outdated
   responses after a command. Keep polling when paused if other clients may act.
3. Render `scenario` and `ai.state` separately. Update charts only on a new
   non-null timestamp. Use history to fill gaps after network interruptions.
   Clear the chart on reset. Separate HTTP requests may span different ticks.
4. Keep full precision in application state and round only for display.

Example using browser fetch

```js
const api = "http://localhost:8000/api";
async function request(path, options = {}) {
  const response = await fetch(api + path, { cache: "no-store", ...options });
  const data = await response.json();
  if (!response.ok) throw new Error(data.message);
  return data;
}

const initial = await request("/state");
const recent = await request("/history?limit=60");
const selected = await request("/scenario", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ scenario: "oxygen_deficiency" })
});
const started = await request("/simulation/start", { method: "POST" });
```

## Display indicators and alerts

State and history share these outputs. Stage 7 always supplies a control object
and a non-null array. An older snapshot can have null control or omit alert
`id` and `code`. Render an unavailable indicator for legacy null control.

| Control field | Type | Meaning |
| --- | --- | --- |
| `fan_speed` | number | Unitless first UI gauge, 0 to 100 |
| `damper_position` | number | Unitless second UI gauge, 0 to 100 |
| `action` | string | Display state from the table below |

The preset values in `onsmog.control` are arbitrary UI examples. Read them
from each response. They have no physical units, hardware connection or
effect on the next sample.

| Prediction and trend | Action | Default gauges |
| --- | --- | --- |
| Normal at startup, reset or steady operation | `hold` | 50 / 50 |
| `oxygen_deficient` | `show_oxygen_deficiency` | 75 / 65 |
| `overheating` | `show_overheating` | 25 / 35 |
| First normal sample after oxygen deficiency with negative `co_rate`, or after overheating with negative `temp_rate` | `return_to_normal` | 50 / 50 |

Without the corresponding falling trend, a normal prediction uses `hold`.
Selecting `recovery` by itself changes neither the decision nor the alerts.

### Alert fields and lifecycle

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | UUID string | Stable identifier of this occurrence. A recurrence gets a new ID |
| `code` | string | Category for client logic and localization |
| `level` | string | `info`, `warning` or `critical` |
| `message` | string | English display text |
| `timestamp` | UTC ISO 8601 string | Creation time, which can differ from the current sample time |

| Code | Level | Condition |
| --- | --- | --- |
| `oxygen_deficiency_detected` | warning | Prediction is `oxygen_deficient` |
| `overheating_detected` | critical | Prediction is `overheating` |
| `return_to_normal` | info | First normal prediction after an abnormal one, regardless of rate |
| `simulation_data_unavailable` | critical | Sampling, clock or snapshot publication failed |
| `prediction_unavailable` | critical | Predictor failed or did not return a result |
| `control_unavailable` | critical | Display decision failed |
| `alert_processing_unavailable` | critical | Alert update failed |

- Treat `alerts` as the complete current list. Reconcile by `id` and remove
  missing occurrences. Repeated ticks keep the original ID and creation time.
  A switch between abnormal predictions replaces the alert directly.
- A normal prediction resolves the previous abnormal alert. The information
  message lasts one successful sample, then disappears. To catch notifications
  missed between polls, inspect recent history and deduplicate by ID. History
  records retain the alerts that applied when they were written.
- Pause holds the display and alerts. Reset clears alerts and history without
  a recovery message. Clear the client's alert cache on reset.
- Technical errors are separate from prediction alerts. Show the latest
  technical alert alongside the previous classification, even when the sample
  timestamp has not changed. Failed attempts add no history. Start retries
  a pending reading at its original timestamp and scenario if one exists.
  The first successful step clears the technical error. Reset discards pending
  work. HTTP request validation errors use the separate error response above.

### Examples from the seeded run

These excerpts show the display fields at steps 1, 65, 186 and 124, respectively.
The [Postman collection](OnSmog.postman_collection.json) and Swagger UI contain
the corresponding full state examples. UUIDs vary between runs.

```json
[
  {
    "scenario": "normal",
    "ai": {
      "state": "normal"
    },
    "control": {
      "fan_speed": 50,
      "damper_position": 50,
      "action": "hold"
    },
    "alerts": []
  },
  {
    "scenario": "oxygen_deficiency",
    "ai": {
      "state": "oxygen_deficient"
    },
    "control": {
      "fan_speed": 75,
      "damper_position": 65,
      "action": "show_oxygen_deficiency"
    },
    "alerts": [
      {
        "timestamp": "2026-01-01T00:01:05Z",
        "level": "warning",
        "message": "Oxygen deficiency detected",
        "id": "158f8aeb-976c-4a12-ab23-5420476889c4",
        "code": "oxygen_deficiency_detected"
      }
    ]
  },
  {
    "scenario": "overheating",
    "ai": {
      "state": "overheating"
    },
    "control": {
      "fan_speed": 25,
      "damper_position": 35,
      "action": "show_overheating"
    },
    "alerts": [
      {
        "timestamp": "2026-01-01T00:03:06Z",
        "level": "critical",
        "message": "Overheating detected",
        "id": "337c8cfc-dd12-489f-bdfa-71c93642778f",
        "code": "overheating_detected"
      }
    ]
  },
  {
    "scenario": "recovery",
    "ai": {
      "state": "normal"
    },
    "control": {
      "fan_speed": 50,
      "damper_position": 50,
      "action": "return_to_normal"
    },
    "alerts": [
      {
        "timestamp": "2026-01-01T00:02:04Z",
        "level": "info",
        "message": "Returned to normal operation",
        "id": "bcf097bb-0b55-4b36-bf22-59af9b22883e",
        "code": "return_to_normal"
      }
    ]
  }
]
```

## Current limitations

The MVP uses HTTP polling, deterministic classification and one shared
in-memory session. Closing a browser leaves the simulation running.
Restarting the backend clears history. There is no alert acknowledgement,
persistent incident log, trained ONNX inference or physical equipment control.
