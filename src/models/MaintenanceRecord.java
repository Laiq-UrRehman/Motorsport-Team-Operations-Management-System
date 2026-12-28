package models;

import java.time.Instant;

public record MaintenanceRecord(
        Long maintenanceId,
        Long carId,
        Long mechanicId,
        Instant performedAt,
        String workSummary
) {}
