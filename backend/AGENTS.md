# AGENT Instructions
# OnSmog — Backend Development Rules

## 1. Project Overview

OnSmog is a hackathon MVP designed to simulate boiler combustion
monitoring, detect abnormal operating conditions using Machine
Learning, and demonstrate automated control logic through a
web-based dashboard.

The Backend is responsible for:

- Sensor data simulation.
- Simulation lifecycle management.
- Machine Learning inference.
- Simulated control decisions.
- Alert generation.
- Measurement history.
- REST API communication with the Frontend.

The project is a software simulation only.
Do not implement physical hardware communication or real-world
actuator control.

## 2. Technology Stack

Use the following technologies:

- Java 21 LTS
- Spring Boot 3.x
- Maven
- Maven Wrapper
- Spring Web
- Spring Validation
- Jackson
- ONNX Runtime Java
- JUnit 5
- Mockito

Use stable, mutually compatible dependency versions.

Do not change the technology stack without explicit approval.

Do not introduce unnecessary dependencies or infrastructure.

The following technologies are outside the current MVP scope:

- Microservices
- Kafka
- Redis
- External databases
- Kubernetes
- Cloud infrastructure
- Separate Python inference servers

Python remains part of the ML training pipeline only.

## 3. Architecture

Maintain a modular monolithic architecture.

Follow separation of concerns and single responsibility
principles.

Expected package structure:

    com.onsmog
    ├── config
    ├── controller
    ├── service
    ├── simulator
    ├── ml
    ├── dto
    ├── model
    ├── enums
    └── exception

Responsibilities:

- controller — HTTP requests and responses.
- service — business logic and orchestration.
- simulator — sensor simulation and mathematical models.
- ml — prediction interfaces and inference implementations.
- dto — API request and response objects.
- model — internal domain objects.
- enums — scenarios, states and other enumerations.
- config — application configuration and dependency injection.
- exception — custom exceptions and global error handling.

Do not place business logic inside REST controllers.

Do not place ML inference logic inside the simulator.

Do not directly couple controllers to ONNX Runtime.

Avoid circular dependencies between components.

Prefer simple implementations over unnecessary abstractions.

## 4. Java Coding Standards

- Use Java 21 language features where appropriate.
- Use constructor-based dependency injection.
- Avoid field injection.
- Prefer immutable objects.
- Use Java records for immutable DTOs where appropriate.
- Use enums for predefined states and scenarios.
- Use meaningful and descriptive names.
- Follow standard Java naming conventions.
- Use camelCase for fields and methods.
- Use PascalCase for classes and interfaces.
- Use UPPER_SNAKE_CASE for constants.
- Avoid magic numbers.
- Extract configurable parameters into configuration classes.
- Avoid duplicated logic.
- Avoid unnecessary inheritance.
- Prefer composition over inheritance.
- Keep methods focused on a single responsibility.
- Do not create interfaces without a practical purpose.
- Do not introduce unnecessary design patterns.
- Write code and comments in English.
- Explain implementation decisions to the user in Russian.

Use comments to explain important mathematical formulas,
business decisions and non-obvious behavior.

Do not add comments that simply repeat the code.

## 5. REST API Contract

Preserve existing API contracts unless explicitly instructed
to change them.

Default Backend port:

    8000

Base API path:

    /api

Required endpoints:

| Method | Endpoint |
|--------|----------|
| GET | /api/health |
| GET | /api/state |
| GET | /api/history |
| GET | /api/system |
| POST | /api/scenario |
| POST | /api/simulation/start |
| POST | /api/simulation/pause |
| POST | /api/simulation/reset |

Rules:

- Use snake_case for JSON field names.
- Use camelCase internally in Java.
- Preserve existing request and response structures.
- Use application/json for JSON endpoints.
- Use ISO 8601 UTC timestamps.
- Keep GET requests read-only.
- Validate incoming request data.
- Return meaningful HTTP status codes.
- Handle invalid requests consistently.
- Use centralized exception handling.
- Never expose internal stack traces to API consumers.
- Configure CORS for approved Frontend origins.

Do not change the Frontend to accommodate unnecessary
Backend implementation changes.

## 6. System State Contract

The system state must preserve the following top-level fields:

    running
    scenario
    timestamp
    sensors
    ai
    control
    alerts

Sensor fields:

    flue_temperature
    co_ppm
    oxygen_percent
    water_supply
    water_return
    temp_rate
    co_rate

AI prediction fields:

    state
    confidence
    probabilities

Control fields:

    fan_speed
    damper_position
    action

Preserve existing field types and nullability.

Keep the selected simulation scenario separate from the
predicted ML state.

Return a consistent snapshot of the system state.

All values in a snapshot must correspond to the same
simulation step.

## 7. Sensor Simulator

The simulator must reproduce the mathematical behavior
of the agreed Python reference implementation.

Supported simulation scenarios:

- normal
- oxygen_deficiency
- overheating
- recovery

Maintain the following reference target profiles:

| Sensor | Normal | Oxygen deficiency | Overheating |
|--------|--------|-------------------|-------------|
| flue_temperature | 240 | 145 | 390 |
| co_ppm | 100 | 850 | 180 |
| oxygen_percent | 8 | 2.5 | 12 |
| water_supply | 70 | 58 | 95 |
| water_return | 55 | 45 | 78 |

Reference response coefficients and Gaussian noise:

| Sensor | Response | Noise SD |
|--------|----------|----------|
| flue_temperature | 0.12 | 1.5 |
| co_ppm | 0.18 | 5.0 |
| oxygen_percent | 0.15 | 0.1 |
| water_supply | 0.05 | 0.2 |
| water_return | 0.04 | 0.15 |

Simulation formula:

    nextValue = currentValue
              + response * (targetValue - currentValue)
              + gaussianNoise

Measurement interval:

    dt = 1.0 second

Rate calculations:

    tempRate = (currentTemperature - previousTemperature) / dt

    coRate = (currentCO - previousCO) / dt

Measurement units:

| Feature | Unit |
|---------|------|
| flue_temperature | °C |
| co_ppm | ppm |
| oxygen_percent | % |
| water_supply | °C |
| water_return | °C |
| temp_rate | °C/s |
| co_rate | ppm/s |

Implementation requirements:

- Preserve gradual transitions between scenarios.
- Preserve thermal inertia.
- Preserve Gaussian noise.
- Support configurable random seeds.
- Initialize rate features to zero.
- Prevent negative CO readings.
- Keep oxygen percentage between 0 and 100.
- Prevent NaN and infinite sensor values.
- Do not reset readings when switching scenarios.
- Recovery must gradually approach the normal profile.
- Keep simulation parameters centralized.

Java and Python random generators may produce different
sequences. Validate statistical behavior instead of requiring
identical random samples.

Do not modify simulation distributions, feature definitions
or measurement intervals without coordinating with the
ML engineer.

All numerical profiles are synthetic demonstration parameters
and must not be treated as real-world operating limits.

## 8. Simulation Lifecycle

Use a centralized simulation service.

Requirements:

- Generate one measurement per second while running.
- Maintain one shared simulation state.
- Use Spring scheduling.
- Ensure thread-safe state access.
- Prevent multiple concurrent simulation loops.
- Prevent duplicate measurements.
- Ensure consistent state snapshots.
- Keep simulation independent of HTTP polling frequency.

Start:

- Start or resume measurements.
- Preserve current simulation values.
- Do not create duplicate schedules.

Pause:

- Stop generating new measurements.
- Preserve current state and history.

Reset:

- Stop simulation.
- Restore initial sensor values.
- Restore the normal scenario.
- Reset calculated rates.
- Clear measurement history.
- Clear temporary alerts and controller state.

Scenario change:

- Update the target scenario.
- Preserve current sensor readings.
- Continue gradual transitions.

## 9. Machine Learning Architecture

Machine Learning training is handled separately in Python.

The Java Backend is responsible for inference.

Use the following common interface:

    public interface Predictor {
        PredictionResult predict(SensorData sensorData);
    }

Maintain two implementations:

- ThresholdPredictor
- OnnxPredictor

Both implementations must follow the same prediction contract.

Use dependency injection to select the active predictor.

Do not introduce predictor-specific logic into REST controllers.

Do not retrain Machine Learning models inside the Backend.

## 10. ML Feature Contract

The model requires exactly seven numerical features.

Preserve the following order:

| Index | Feature |
|-------|---------|
| 0 | flue_temperature |
| 1 | co_ppm |
| 2 | oxygen_percent |
| 3 | water_supply |
| 4 | water_return |
| 5 | temp_rate |
| 6 | co_rate |

Expected ONNX input:

    Name: float_input
    Type: float32
    Shape: [N, 7]

Supported ML classes:

- normal
- oxygen_deficient
- overheating

The recovery scenario is not an ML class.

Preserve the distinction between:

    oxygen_deficiency — simulation scenario
    oxygen_deficient  — predicted ML class

Do not introduce additional input features without coordinating
with the ML engineer.

Never include the selected simulation scenario as a model input.

Never use the simulator's target state to directly generate
ML predictions.

## 11. Threshold Baseline

The ThresholdPredictor is a temporary development baseline.

Use the agreed synthetic classification rules:

1. If flue_temperature >= 315:
   return overheating.

2. Otherwise, if co_ppm >= 475 and oxygen_percent <= 5.25:
   return oxygen_deficient.

3. Otherwise:
   return normal.

The baseline must preserve the same output structure as the
ONNX predictor.

If binary probabilities are used, clearly identify them as
deterministic baseline outputs.

Do not represent baseline confidence as trained model confidence.

Expose the active predictor type through the system information
endpoint.

The final presentation MVP must support the trained Random
Forest model.

## 12. ONNX Integration

Use ONNX Runtime Java for trained model inference.

Expected model resources:

    src/main/resources/models/model.onnx
    src/main/resources/models/model_metadata.json

Requirements:

- Load the model once during initialization.
- Reuse the inference session.
- Validate input names, types and dimensions.
- Validate output structure.
- Read class ordering from model metadata.
- Never assume alphabetical class ordering.
- Preserve probability-to-class mapping.
- Validate that probabilities are finite.
- Validate that probabilities are within [0, 1].
- Validate probability sums with a floating-point tolerance.
- Properly close native ONNX resources.
- Support inference from packaged JAR resources.

Configuration example:

    onsmog:
      ml:
        mode: threshold
        model-path: classpath:models/model.onnx
        metadata-path: classpath:models/model_metadata.json

Supported modes:

- threshold
- onnx

The application must work without a trained model when
threshold mode is selected.

If ONNX mode is explicitly selected and the model is missing
or incompatible, report a clear initialization error.

Never silently replace ONNX predictions with threshold results.

When reference predictions are available, verify consistency
between Java ONNX inference and Python predictions.

## 13. Control and Alert Services

Keep simulated control decisions separate from ML predictions.

The ML predictor is responsible for classification.

The ControlService is responsible for simulated control outputs.

The AlertService is responsible for generating and managing
simulation alerts.

Requirements:

- Preserve agreed control and alert contracts.
- Avoid duplicated alerts.
- Maintain consistent alert lifecycle behavior.
- Clear temporary alerts on simulation reset.
- Keep control decisions deterministic where possible.
- Document all demonstration assumptions.
- Do not invent unapproved physical control parameters.
- Do not connect to real equipment.

## 14. Measurement History

Maintain an in-memory measurement history.

Default maximum capacity:

    600 measurements

Requirements:

- Store one snapshot per simulation step.
- Preserve chronological ordering.
- Automatically remove the oldest measurements when full.
- Clear history on reset.
- Prevent mutation of stored snapshots.
- Ensure thread-safe access.
- Do not generate measurements through history requests.

Do not introduce a database unless explicitly requested.

## 15. Configuration Management

Use application.yml for application configuration.

Centralize configurable parameters, including:

- Server port.
- Simulation interval.
- History capacity.
- Random seed.
- Predictor mode.
- Model resource paths.
- Allowed CORS origins.
- Logging levels.

Prefer @ConfigurationProperties for grouped configuration.

Do not hardcode environment-specific absolute paths.

Do not commit credentials, secrets or private configuration.

## 16. Error Handling and Logging

Use Spring centralized exception handling.

Prefer @RestControllerAdvice for API error handling.

Use SLF4J for logging.

Do not use System.out.println for application logging.

Log important events:

- Application startup.
- Predictor initialization.
- Simulation start.
- Simulation pause.
- Simulation reset.
- Scenario changes.
- Model loading failures.
- Unexpected simulation errors.

Avoid excessive logging of individual measurements.

Never silently ignore exceptions.

Ensure that unexpected failures do not produce misleading
system state or predictions.

## 17. Testing Requirements

Use JUnit 5 and Mockito where appropriate.

Use Spring Boot Test and MockMvc for API integration testing.

Maintain tests for:

### Simulator

- Initial sensor values.
- All supported scenarios.
- Gradual transitions.
- Recovery behavior.
- Rate calculations.
- Measurement constraints.
- Reproducibility with a fixed seed.
- Statistical consistency with the reference simulator.

### Simulation service

- Start behavior.
- Pause behavior.
- Reset behavior.
- Scenario switching.
- History capacity.
- Thread safety.
- Consistent state snapshots.

### Machine Learning

- Feature ordering.
- Threshold classification.
- Classification boundaries.
- Prediction response structure.
- Probability validation.
- Missing model handling.
- Invalid model handling.
- ONNX inference consistency when artifacts are available.

### REST API

- Required endpoints.
- HTTP methods.
- Response status codes.
- JSON field naming.
- Request validation.
- Invalid scenario handling.
- Read-only GET requests.

Prefer deterministic tests.

Avoid unnecessary Thread.sleep calls in tests.

Do not remove or weaken existing tests to make an implementation
pass.

## 18. Build and Verification

Use Maven Wrapper for building and testing.

Windows commands:

    .\\mvnw.cmd clean test
    .\\mvnw.cmd clean package
    .\\mvnw.cmd spring-boot:run

Linux and macOS commands:

    ./mvnw clean test
    ./mvnw clean package
    ./mvnw spring-boot:run

Before completing implementation tasks:

1. Compile the application.
2. Execute relevant automated tests.
3. Fix compilation errors.
4. Fix failing tests related to the changes.
5. Verify affected API contracts.
6. Update relevant documentation.

For significant changes, run the full test suite.

Never claim that tests passed unless they were executed.

Clearly report any verification that could not be completed.

## 19. Git and Team Collaboration

The Backend is developed as part of a shared team repository.

Rules:

- Inspect the current Git status before making changes.
- Preserve unrelated modifications.
- Respect existing branch conventions.
- Do not overwrite other developers' work.
- Do not modify Frontend code without explicit instructions.
- Do not modify ML training code without explicit instructions.
- Do not delete existing datasets or trained models.
- Preserve Python reference implementations needed for validation.
- Do not force push.
- Do not rewrite Git history.
- Do not commit or push without explicit user authorization.

Keep changes focused on the assigned task.

When API or ML contracts must change, explain the impact on
other team members.

## 20. Documentation

Read relevant project documentation before implementation.

When available, consult:

- ../AGENTS.md
- ../docs/ARCHITECTURE.md
- ../docs/API_CONTRACT.md
- ../docs/ML_INTEGRATION.md
- ../docs/JAVA_MIGRATION.md
- README.md

Keep documentation synchronized with implementation.

Document:

- New endpoints.
- Changed API contracts.
- Configuration changes.
- New dependencies.
- Changes to mathematical simulation behavior.
- ML integration requirements.
- Installation and startup instructions.
- Known limitations.

Write technical documentation in English.

Do not mark unfinished functionality as implemented.

## 21. Codex Working Instructions

Before starting a task:

1. Read applicable AGENTS.md files.
2. Inspect relevant project files.
3. Understand existing implementation and dependencies.
4. Identify affected components.
5. Check existing tests.
6. Provide a short implementation plan for significant changes.

During implementation:

- Continue working until the requested task is complete.
- Implement actual code instead of providing only suggestions.
- Preserve existing architecture.
- Reuse existing components where practical.
- Avoid unnecessary file rewrites.
- Avoid unrelated refactoring.
- Keep the application runnable whenever possible.
- Resolve errors introduced by the changes.
- Avoid unnecessary complexity.

After implementation, provide a concise summary in Russian
covering:

1. What was implemented.
2. Files created or modified.
3. Tests executed and their results.
4. How to run or verify the changes.
5. Remaining limitations.
6. Required coordination with Frontend or ML developers.

Do not ask for confirmation for routine implementation details.

Ask for clarification when a decision would materially change
the agreed architecture, public API, ML feature contract or
project scope.

## 22. MVP Priorities

Development priorities in descending order:

1. Correctness.
2. Stability.
3. Compatibility between team components.
4. Reproducibility.
5. Simplicity.
6. Demonstration readiness.
7. Code readability.
8. Performance optimization.

The final MVP must demonstrate:

- Working sensor simulation.
- Interactive scenario switching.
- Start, pause and reset functionality.
- Real-time dashboard data.
- Measurement history.
- Trained Random Forest inference through ONNX.
- Simulated control decisions.
- Alerts.
- Stable REST API communication.

Avoid premature optimization and enterprise-level complexity.

The primary objective is a functional, reliable and
demonstration-ready hackathon MVP.
