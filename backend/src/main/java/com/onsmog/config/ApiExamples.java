package com.onsmog.config;

/** JSON examples used only in OpenAPI responses. */
public final class ApiExamples {
    private ApiExamples() {
    }

    private static final String INITIAL = """
            "timestamp":null,
            "sensors":{"flue_temperature":240.0,"co_ppm":100.0,"oxygen_percent":8.0,
            "water_supply":70.0,"water_return":55.0,"temp_rate":0.0,"co_rate":0.0},
            "ai":{"state":"normal","confidence":1.0,
            "probabilities":{"normal":1.0,"oxygen_deficient":0.0,"overheating":0.0}},
            "control":{"fan_speed":50.0,"damper_position":50.0,"action":"hold"},"alerts":[]}
            """;
    private static final String STEP = """
              "timestamp": "2026-01-01T00:00:01Z",
              "scenario": "normal",
              "sensors": {
                "flue_temperature": 241.7128579732096,
                "co_ppm": 104.59703974491394,
                "oxygen_percent": 7.90501333631091,
                "water_supply": 69.77860194272013,
                "water_return": 55.042146645710915,
                "temp_rate": 1.7128579732095943,
                "co_rate": 4.597039744913943
              },
              "ai": {
                "state": "normal",
                "confidence": 1,
                "probabilities": {
                  "oxygen_deficient": 0,
                  "overheating": 0,
                  "normal": 1
                }
              },
              "control": {
                "fan_speed": 50,
                "damper_position": 50,
                "action": "hold"
              },
              "alerts": []
            }
            """;
    public static final String MEASUREMENT = "{" + STEP;
    public static final String RUNNING = "{\"running\":true," + STEP;
    public static final String PAUSED = "{\"running\":false," + STEP;
    public static final String RESET = "{\"running\":false,\"scenario\":\"normal\"," + INITIAL;
    public static final String SELECTED = "{\"running\":false,\"scenario\":\"oxygen_deficiency\"," + INITIAL;
    public static final String OXYGEN = """
            {
              "running": true,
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
            """;
    public static final String OVERHEATING = """
            {
              "running": true,
              "timestamp": "2026-01-01T00:03:06Z",
              "scenario": "overheating",
              "sensors": {
                "flue_temperature": 317.94394416606116,
                "co_ppm": 145.77350103171935,
                "oxygen_percent": 10.188973967915269,
                "water_supply": 76.67735426533865,
                "water_return": 59.309975075128335,
                "temp_rate": 9.795662648972154,
                "co_rate": 7.942504823510774
              },
              "ai": {
                "state": "overheating",
                "confidence": 1,
                "probabilities": {
                  "oxygen_deficient": 0,
                  "overheating": 1,
                  "normal": 0
                }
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
            }
            """;
    public static final String RECOVERY = """
            {
              "running": true,
              "timestamp": "2026-01-01T00:02:04Z",
              "scenario": "recovery",
              "sensors": {
                "flue_temperature": 186.04745088442883,
                "co_ppm": 441.82965854629214,
                "oxygen_percent": 5.130976114008386,
                "water_supply": 60.68325267182811,
                "water_return": 47.61871786478302,
                "temp_rate": 8.730704221358536,
                "co_rate": -69.50899820341436
              },
              "ai": {
                "state": "normal",
                "confidence": 1,
                "probabilities": {
                  "oxygen_deficient": 0,
                  "overheating": 0,
                  "normal": 1
                }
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
            """;
    public static final String SYSTEM = """
            {"predictor_mode":"threshold","running":false,"interval_ms":1000,"history_capacity":600,
            "history_size":0,"available_scenarios":["normal","oxygen_deficiency","overheating","recovery"],
            "model_available":false}
            """;
}
