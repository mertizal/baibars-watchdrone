package com.dronewatch.api.ingest.dto;

import java.util.UUID;

public record TelemetryIngestResponse(UUID droneId, boolean duplicate, long version) {
}
