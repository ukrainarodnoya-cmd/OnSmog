from typing import Literal
from pydantic import BaseModel


# Available simulation scenarios
Scenario = Literal[
    "normal",
    "oxygen_deficiency",
    "overheating",
    "recovery"
]


# Request to change the current scenario
class ScenarioRequest(BaseModel):
    scenario: Scenario


# Current simulation status
class SimulationStatus(BaseModel):
    running: bool
    scenario: Scenario