import numpy as np

from .schemas import Scenario, SensorData


class SensorSimulator:

    # Synthetic scenario profiles for demonstration only
    PROFILES = {
        "normal": {
            "flue_temperature": 240.0,
            "co_ppm": 100.0,
            "oxygen_percent": 8.0,
            "water_supply": 70.0,
            "water_return": 55.0
        },
        "oxygen_deficiency": {
            "flue_temperature": 145.0,
            "co_ppm": 850.0,
            "oxygen_percent": 2.5,
            "water_supply": 58.0,
            "water_return": 45.0
        },
        "overheating": {
            "flue_temperature": 390.0,
            "co_ppm": 180.0,
            "oxygen_percent": 12.0,
            "water_supply": 95.0,
            "water_return": 78.0
        }
    }

    def __init__(self, seed: int | None = None):
        # Random number generator
        self.rng = np.random.default_rng(seed)

        self.reset()

    def reset(self):
        # Restore initial simulation state
        self.scenario: Scenario = "normal"

        self.values = self.PROFILES["normal"].copy()

    def set_scenario(self, scenario: Scenario):
        # Select a simulation scenario
        if scenario not in (*self.PROFILES, "recovery"):
            raise ValueError("Unknown scenario")

        self.scenario = scenario

    def step(self) -> SensorData:
        # One simulation step represents one second

        # Save previous readings for rate calculations
        previous = self.values.copy()

        # Recovery gradually returns to normal
        target_name = (
            "normal"
            if self.scenario == "recovery"
            else self.scenario
        )

        target = self.PROFILES[target_name]

        # Response speed of each virtual sensor
        response = {
            "flue_temperature": 0.12,
            "co_ppm": 0.18,
            "oxygen_percent": 0.15,
            "water_supply": 0.05,
            "water_return": 0.04
        }

        # Synthetic sensor noise
        noise = {
            "flue_temperature": 1.5,
            "co_ppm": 5.0,
            "oxygen_percent": 0.1,
            "water_supply": 0.2,
            "water_return": 0.15
        }

        # Gradually approach target values
        for key in self.values:
            current = self.values[key]

            difference = target[key] - current

            change = difference * response[key]

            random_noise = self.rng.normal(0, noise[key])

            self.values[key] = current + change + random_noise

        # Keep synthetic readings within valid ranges
        self.values["co_ppm"] = max(
            0.0, self.values["co_ppm"]
        )

        self.values["oxygen_percent"] = float(
            np.clip(self.values["oxygen_percent"], 0, 100)
        )

        # Calculate temperature change per second
        temp_rate = (
            self.values["flue_temperature"]
            - previous["flue_temperature"]
        )

        # Calculate CO change per second
        co_rate = (
            self.values["co_ppm"]
            - previous["co_ppm"]
        )

        # Return validated sensor readings
        return SensorData(
            flue_temperature=round(self.values["flue_temperature"], 2),
            co_ppm=round(self.values["co_ppm"], 2),
            oxygen_percent=round(self.values["oxygen_percent"], 2),
            water_supply=round(self.values["water_supply"], 2),
            water_return=round(self.values["water_return"], 2),
            temp_rate=round(temp_rate, 2),
            co_rate=round(co_rate, 2)
        )