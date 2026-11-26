package com.dronewatch.api.ingest.dto;

import com.dronewatch.api.drone.model.DroneStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TelemetryIngestRequestValidationTest {
    @Test
    void acceptsDocumentedInclusiveMeasurementBoundaries() {
        TelemetryIngestRequest request = new TelemetryIngestRequest(
                Instant.parse("2026-11-26T10:00:00Z"),
                -90.0,
                180.0,
                0.0,
                0.0,
                359.999,
                100.0,
                DroneStatus.GROUNDED);

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertTrue(validator.validate(request).isEmpty());
        }
    }

    @Test
    void rejectsMeasurementsOutsideDocumentedRanges() {
        TelemetryIngestRequest request = new TelemetryIngestRequest(
                Instant.parse("2026-11-26T10:00:00Z"),
                -90.001,
                180.001,
                -0.001,
                -0.001,
                360.0,
                100.001,
                DroneStatus.GROUNDED);

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Set<ConstraintViolation<TelemetryIngestRequest>> violations = factory.getValidator().validate(request);
            assertEquals(Set.of("lat", "lng", "altitudeM", "speedMs", "headingDeg", "batteryPct"),
                    violations.stream().map(violation -> violation.getPropertyPath().toString()).collect(java.util.stream.Collectors.toSet()));
        }
    }
}
