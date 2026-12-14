from pydantic import BaseModel, Field


class ControlData(BaseModel):
    # Simulated fan speed (%)
    fan_speed: float = Field(ge=0, le=100)

    # Simulated air damper opening (%)
    damper_position: float = Field(ge=0, le=100)

    # Description of the simulated action
    action: str