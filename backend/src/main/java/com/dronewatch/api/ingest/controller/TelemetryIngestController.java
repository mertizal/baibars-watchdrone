package com.dronewatch.api.ingest.controller;

import com.dronewatch.api.ingest.dto.TelemetryIngestRequest;
import com.dronewatch.api.ingest.dto.TelemetryIngestResponse;
import com.dronewatch.api.ingest.service.TelemetryIngestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ingest/telemetry")
@RequiredArgsConstructor
@Tag(name = "Telemetry Ingest")
public class TelemetryIngestController {
    private static final Logger log = LoggerFactory.getLogger(TelemetryIngestController.class);
    private final TelemetryIngestService telemetryIngestService;

    @PostMapping
    @Operation(summary = "Accept one telemetry message from an authenticated drone")
    public ResponseEntity<TelemetryIngestResponse> ingest(
            @Parameter(name = "X-Device-Key", in = ParameterIn.HEADER, required = true,
                    description = "Per-drone secret; the key is never stored or logged in raw form.")
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @Valid @RequestBody TelemetryIngestRequest request) {
        log.info("Telemetry controller entered ts={} status={} deviceKeyPresent={}",
                request.ts(), request.status(), deviceKey != null && !deviceKey.isBlank());
        TelemetryIngestResponse response = telemetryIngestService.ingest(deviceKey, request);
        HttpStatus status = response.duplicate() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        try (var droneContext = MDC.putCloseable("droneId", response.droneId().toString())) {
        log.info("Telemetry controller completed droneId={} responseStatus={} duplicate={} version={}",
                response.droneId(), status.value(), response.duplicate(), response.version());
        }
        return ResponseEntity.status(status).body(response);
    }
}
