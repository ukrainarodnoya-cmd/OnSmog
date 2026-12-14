from pydantic import AwareDatetime, Field

from app.schemas.sensors import SensorData
from app.schemas.prediction import Prediction
from app.schemas.control import ControlData
from app.schemas.simulation import SimulationStatus


# Complete system state returned by the API
class SystemState(SimulationStatus):
    # Timestamp with timezone information
    timestamp: AwareDatetime

    # Virtual sensor readings
    sensors: SensorData

    # Machine learning prediction
    ai: Prediction

    # Simulated controller output
    control: ControlData

    # Active system alerts
    alerts: list[str] = Field(default_factory=list)