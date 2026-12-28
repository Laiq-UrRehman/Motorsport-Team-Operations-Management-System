package models;

import java.time.Instant;

public record ComponentInstallation(
        Long installationId,
        Long componentId,
        Long carId,
        Instant installedAt,
        Instant removedAt
) {}
