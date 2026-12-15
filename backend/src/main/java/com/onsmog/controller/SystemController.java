package com.onsmog.controller;

import com.onsmog.config.MlProperties;
import com.onsmog.dto.SystemInfoResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reports the predictor mode selected at startup. */
@RestController
public class SystemController {
    private final SystemInfoResponse info;

    public SystemController(MlProperties properties) {
        this.info = new SystemInfoResponse(properties.mode());
    }

    @GetMapping(value = "/api/system", produces = MediaType.APPLICATION_JSON_VALUE)
    public SystemInfoResponse systemInfo() {
        return info;
    }
}
