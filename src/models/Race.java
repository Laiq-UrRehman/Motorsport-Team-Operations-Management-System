package models;

import java.time.Instant;

public record Race(
        Long raceId,
        Long seasonId,
        Long circuitId,
        int roundNo,
        String raceName,
        Instant startsAt,
        int scheduledLaps,
        int revision,
        Long approvedBy,
        Instant approvedAt
) {}
