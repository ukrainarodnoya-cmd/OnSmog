from typing import Literal

from pydantic import BaseModel, Field


class SensorData(BaseModel):
    # Flue gas temperature (°C)
    flue_temperature: float = Field(ge=-50, le=1500)

    # Carbon monoxide concentration (ppm)
    co_ppm: float = Field(ge=0)

    # Oxygen concentration (%)
    oxygen_percent: float = Field(ge=0, le=100)

    # Water supply temperature (°C)
    water_supply: float

    # Water return temperature (°C)
    water_return: float

    # Flue temperature change rate (°C/s)
    temp_rate: float

    # CO concentration change rate (ppm/s)
    co_rate: float

# Available simulation scenarios
Scenario = Literal[
    "normal",
    "oxygen_deficiency",
    "overheating",
    "recovery"
]
