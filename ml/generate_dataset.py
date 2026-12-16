from pathlib import Path

import pandas as pd

from simulation.simulator import SensorSimulator

ML_DIR = Path(__file__).resolve().parent


# Dataset configuration
RANDOM_SEED = 42
EPISODES_PER_CLASS = 30
SAMPLES_PER_EPISODE = 100
WARMUP_STEPS = 200

FEATURES = [
    "flue_temperature",
    "co_ppm",
    "oxygen_percent",
    "water_supply",
    "water_return",
    "temp_rate",
    "co_rate"
]

# Map simulator scenarios to ML target classes
SCENARIOS = {
    "normal": "normal",
    "oxygen_deficiency": "oxygen_deficient",
    "overheating": "overheating"
}


def generate_dataset():
    records = []
    episode_id = 0

    for scenario, state in SCENARIOS.items():

        for _ in range(EPISODES_PER_CLASS):

            # Each episode has an independent random seed
            seed = RANDOM_SEED + episode_id

            simulator = SensorSimulator(seed=seed)
            simulator.set_scenario(scenario)

            # Allow sensor readings to reach a stable regime
            for _ in range(WARMUP_STEPS):
                simulator.step()

            # Collect observations
            for time_step in range(SAMPLES_PER_EPISODE):

                sensor_data = simulator.step().model_dump()

                record = {
                    "episode_id": episode_id,
                    "time_step": WARMUP_STEPS + time_step + 1
                }

                for feature in FEATURES:
                    record[feature] = sensor_data[feature]

                record["state"] = state

                records.append(record)

            episode_id += 1

    return pd.DataFrame(records)


if __name__ == "__main__":

    df = generate_dataset()

    # Create output directory if necessary
    output_dir = ML_DIR / "data"
    output_dir.mkdir(parents=True, exist_ok=True)

    output_path = output_dir / "synthetic_data.csv"

    # Save generated dataset
    df.to_csv(output_path, index=False, mode="x")

    # Basic dataset verification
    print("\nDataset successfully generated!")
    print("Dataset shape:", df.shape)
    print("Number of episodes:", df["episode_id"].nunique())

    print("\nClass distribution:")
    print(df["state"].value_counts())

    print("\nMissing values:")
    print(df.isna().sum())

    print("\nFirst five observations:")
    print(df.head())

    print("\nSaved to:", output_path)
