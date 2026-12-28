package models;

import java.time.Instant;

public record Penalty(
        Long penaltyId,
        Long raceId,
        Long driverId,
        Instant issuedAt,
        String reason,
        int secondsAdded
) {}
