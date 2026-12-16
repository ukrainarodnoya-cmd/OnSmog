# OnSmog dashboard

React 19, Vite, Tailwind CSS and Recharts power the mobile-first owner dashboard.
The interface supports Russian, English and Kyrgyz. It connects to the shared
Spring Boot simulation through HTTP. Device ONS-001, pairing and the local demo
account are examples. There is no authentication or hardware connection.

## Local setup

Use Node.js 22.12 or newer and npm. In a checkout of the frontend branch run

```sh
cd frontend
npm ci
npm run dev
```

Open [the dashboard](http://localhost:5173). The Java backend runs separately
on port 8000. The frontend branch contains only the dashboard implementation.
If you have the Stage 8 backend checkout, start its packaged JAR from its
`backend` directory in a separate terminal with JDK 21.

```sh
java -jar target/backend-0.0.1-SNAPSHOT.jar --onsmog.ml.mode=onnx
```

Omit the flag to use the default threshold rules. The UI uses
`GET /api/system?details=true` to identify the active predictor. Random Forest
scores are shown only when ONNX is active and the model is loaded. Threshold
outputs are deterministic decisions. Neither mode validates real boiler safety.

## Configuration

The defaults work without an environment file. To override them, copy
`.env.example` to `.env.local` and restart Vite. Build-time values are public.

| Variable | Default | Purpose |
| --- | --- | --- |
| `VITE_API_BASE_URL` | `http://localhost:8000` | Backend origin without the /api suffix |
| `VITE_DATA_MODE` | `api` | Use `mock` to opt into static layout examples |

Dev and preview both use port 5173. Run only one at a time. The backend CORS
allowlist includes both localhost and 127.0.0.1 on this port. Network errors
show a disconnected state and trigger a retry. The dashboard never switches
to static data automatically. Selecting static examples leaves the shared
server simulation running if it was already started.

## Dashboard and API

1. Open Analytics or the sample device. The simulation starts paused.
2. Start the run and select normal, oxygen deficiency, overheating or recovery.
   The selector sends `POST /api/scenario`. The scenario `oxygen_deficiency`
   and predicted class `oxygen_deficient` have distinct keys. The measured state
   can change several times during recovery.
3. Inspect the seven readings, class scores, unitless simulated indicators,
   active alerts and recent events. The dashboard checks `GET /api/health` on
   connection and polls `GET /api/state` about once per second. It reads
   `GET /api/history?limit=60` for new measurements. Events are grouped by ID
   within the chart window. Timestamps are displayed in Bishkek time.
4. The buttons use `POST /api/simulation/start`, `pause` and `reset`.
   Pause preserves readings and history. Reset clears the shared history
   for all clients. Closing a browser does not stop the server simulation.

## Checks

```sh
npm test
npm run lint
npm run build
npm run preview
```

The Node tests exercise the API adapter without a live backend. To check
the complete integration, start the server, repeat the dashboard steps above,
switch languages and temporarily disconnect the browser. Commands should be
disabled while offline. Reconnecting should restore the shared state.
