from typing import Literal
from pydantic import BaseModel, Field


# Possible combustion states
CombustionState = Literal[
    "normal",
    "oxygen_deficient",
    "overheating"
]


# Probability of each combustion state
class Probabilities(BaseModel):
    normal: float = Field(ge=0, le=1)
    oxygen_deficient: float = Field(ge=0, le=1)
    overheating: float = Field(ge=0, le=1)


# Machine learning prediction result
class Prediction(BaseModel):
    state: CombustionState
    confidence: float = Field(ge=0, le=1)
    probabilities: Probabilities